package com.example.chess

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Discovers locally installed Android Open Exchange (OEX) UCI chess engine packages
 * using the standard `intent.action.chess.engines` manifest intent filter and
 * `chess.provider.engine.authority` metadata, without downloading remote code.
 */
object OexEngineDiscovery {
    private const val TAG = "OexDiscovery"
    const val ACTION_CHESS_ENGINES = "intent.action.chess.engines"
    private const val META_ENGINE_AUTHORITY = "chess.provider.engine.authority"

    fun discoverEngines(context: Context): List<ChessEngineInfo> {
        val discovered = mutableListOf(BuiltInEngine.ENGINE_INFO)
        val seenIds = mutableSetOf(BuiltInEngine.ENGINE_INFO.id)
        val pm = context.packageManager

        try {
            val intent = Intent(ACTION_CHESS_ENGINES)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
            }

            for (info in resolved) {
                val activityInfo = info.activityInfo ?: continue
                val pkg = activityInfo.packageName ?: continue
                val meta = activityInfo.metaData
                val authority = meta?.getString(META_ENGINE_AUTHORITY) ?: "$pkg.engineprovider"
                val appInfo = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(pkg, 0)
                    }
                } catch (_: Exception) {
                    continue
                }
                val nativeDir = appInfo.nativeLibraryDir
                val queried = queryProvider(context, authority, pkg, nativeDir)
                if (queried.isNotEmpty()) {
                    for (engine in queried) {
                        if (seenIds.add(engine.id)) discovered.add(engine)
                    }
                } else {
                    // Fallback: scan nativeLibraryDir of declared OEX package for executable .so binaries
                    val dir = nativeDir?.let { File(it) }
                    val libs = dir?.listFiles { f -> f.isFile && f.name.endsWith(".so") && f.canExecute() }.orEmpty()
                    for (lib in libs) {
                        val id = "oex_${pkg}_${lib.name}"
                        if (seenIds.add(id)) {
                            val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() }
                                ?: lib.name.removePrefix("lib").removeSuffix(".so")
                            discovered.add(
                                ChessEngineInfo(
                                    id = id,
                                    name = label,
                                    author = pkg,
                                    packageName = pkg,
                                    executablePath = lib.absolutePath,
                                    builtIn = false
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error scanning OEX engines: ${e.message}", e)
        }

        return discovered
    }

    private fun queryProvider(
        context: Context,
        authority: String,
        packageName: String,
        nativeDir: String?
    ): List<ChessEngineInfo> {
        val list = mutableListOf<ChessEngineInfo>()
        val uri = Uri.parse("content://$authority")
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameCol = cursor.getColumnIndex("name")
                val fileCol = cursor.getColumnIndex("filename")
                val pkgCol = cursor.getColumnIndex("package")
                val verCol = cursor.getColumnIndex("versionCode")
                val abiCol = cursor.getColumnIndex("targetAbi")
                val pathCol = cursor.getColumnIndex("enginePath")
                val supportedAbis = Build.SUPPORTED_ABIS.toSet()

                while (cursor.moveToNext()) {
                    val targetAbi = if (abiCol >= 0) cursor.getString(abiCol) else null
                    if (!targetAbi.isNullOrBlank() && supportedAbis.isNotEmpty() && targetAbi !in supportedAbis) {
                        continue
                    }
                    val fileName = if (fileCol >= 0) cursor.getString(fileCol) else null
                    val rawPath = if (pathCol >= 0) cursor.getString(pathCol) else null
                    val execFile = when {
                        !rawPath.isNullOrBlank() && File(rawPath).canExecute() -> File(rawPath)
                        !nativeDir.isNullOrBlank() && !fileName.isNullOrBlank() -> {
                            val direct = File(nativeDir, fileName)
                            val libPrefixed = File(nativeDir, "lib${fileName.removePrefix("lib").removeSuffix(".so")}.so")
                            when {
                                direct.canExecute() -> direct
                                libPrefixed.canExecute() -> libPrefixed
                                else -> direct
                            }
                        }
                        else -> null
                    } ?: continue

                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null)
                        ?.takeIf { it.isNotBlank() } ?: execFile.name
                    val pkg = (if (pkgCol >= 0) cursor.getString(pkgCol) else null)
                        ?.takeIf { it.isNotBlank() } ?: packageName
                    val ver = if (verCol >= 0) cursor.getString(verCol).orEmpty() else ""

                    list.add(
                        ChessEngineInfo(
                            id = "oex_${pkg}_${execFile.name}",
                            name = name,
                            author = pkg,
                            packageName = pkg,
                            executablePath = execFile.absolutePath,
                            builtIn = false,
                            version = ver
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Provider $authority query unavailable: ${e.message}")
        }
        return list
    }
}

/**
 * Coordinates the active chess engine (installed local OEX UCI binary or built-in Staunton engine),
 * handling UCI protocol I/O, option configuration, and graceful fallback on process errors.
 */
class EngineCoordinator(private val appContext: Context) {
    private val builtIn = BuiltInEngine()
    private val mutex = Mutex()

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null
    private var activeProcessEngineId: String? = null

    private val _engines = MutableStateFlow(listOf(BuiltInEngine.ENGINE_INFO))
    val engines: StateFlow<List<ChessEngineInfo>> = _engines.asStateFlow()

    private val _selectedEngine = MutableStateFlow(BuiltInEngine.ENGINE_INFO)
    val selectedEngine: StateFlow<ChessEngineInfo> = _selectedEngine.asStateFlow()

    private val _options = MutableStateFlow(EngineOptions())
    val options: StateFlow<EngineOptions> = _options.asStateFlow()

    private val _uciLog = MutableStateFlow<List<String>>(emptyList())
    val uciLog: StateFlow<List<String>> = _uciLog.asStateFlow()

    private val _statusNote = MutableStateFlow<String?>(null)
    val statusNote: StateFlow<String?> = _statusNote.asStateFlow()

    suspend fun scanEngines(): List<ChessEngineInfo> = withContext(Dispatchers.IO) {
        val found = OexEngineDiscovery.discoverEngines(appContext)
        _engines.value = found
        val current = _selectedEngine.value
        if (found.none { it.id == current.id }) {
            _selectedEngine.value = BuiltInEngine.ENGINE_INFO
        }
        appendLog("SYS scanned ${found.size - 1} external OEX engine(s)")
        found
    }

    fun selectEngine(engine: ChessEngineInfo) {
        if (_selectedEngine.value.id != engine.id) {
            closeProcessLocked()
            _selectedEngine.value = engine
            _statusNote.value = null
            appendLog("SYS selected engine: ${engine.name}")
        }
    }

    fun updateOptions(newOptions: EngineOptions) {
        _options.value = newOptions
    }

    fun clearStatusNote() {
        _statusNote.value = null
    }

    suspend fun search(
        position: ChessPosition,
        overrideOptions: EngineOptions? = null,
        onInfo: (EngineEvaluation) -> Unit = {}
    ): EngineEvaluation = withContext(Dispatchers.Default) {
        val engine = _selectedEngine.value
        val opts = overrideOptions ?: _options.value
        if (engine.builtIn || engine.executablePath.isNullOrBlank()) {
            return@withContext builtIn.search(position, opts, onInfo)
        }
        mutex.withLock {
            try {
                runUciSearch(engine, position, opts, onInfo)
            } catch (e: CancellationException) {
                sendCommandSafe("stop")
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "OEX engine ${engine.name} failed, falling back to built-in: ${e.message}")
                appendLog("ERR ${e.message ?: "OEX launch failed"} — using built-in engine")
                _statusNote.value = "${engine.name} unavailable on this device (${e.localizedMessage ?: "cannot execute"}). Using Staunton Classic."
                closeProcessLocked()
                builtIn.search(position, opts, onInfo)
            }
        }
    }

    suspend fun evaluateQuick(position: ChessPosition, depth: Int = 2): EngineEvaluation =
        withContext(Dispatchers.Default) {
            builtIn.evaluateQuick(position, depth)
        }

    fun stopCurrentSearch() {
        sendCommandSafe("stop")
    }

    fun shutdown() {
        closeProcessLocked()
    }

    private fun ensureProcessStarted(engine: ChessEngineInfo, opts: EngineOptions) {
        if (activeProcessEngineId == engine.id && process != null && isProcessAlive(process!!)) {
            return
        }
        closeProcessLocked()
        val path = engine.executablePath ?: error("Missing executable path")
        val pb = ProcessBuilder(path).apply {
            redirectErrorStream(true)
            File(path).parentFile?.let { directory(it) }
        }
        val proc = pb.start()
        process = proc
        writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
        reader = BufferedReader(InputStreamReader(proc.inputStream))
        activeProcessEngineId = engine.id

        sendCommand("uci")
        readUntil("uciok", 3000L)
        sendCommand("setoption name Hash value ${opts.hashMb}")
        sendCommand("setoption name Threads value ${opts.threads}")
        sendCommand("setoption name Skill Level value ${opts.skillLevel}")
        sendCommand("isready")
        readUntil("readyok", 3000L)
    }

    private fun runUciSearch(
        engine: ChessEngineInfo,
        position: ChessPosition,
        opts: EngineOptions,
        onInfo: (EngineEvaluation) -> Unit
    ): EngineEvaluation {
        ensureProcessStarted(engine, opts)
        val r = reader ?: error("Engine reader closed")
        sendCommand("position fen ${position.toFen()}")
        sendCommand("go movetime ${opts.moveTimeMs} depth ${opts.searchDepth.coerceIn(1, 20)}")

        var latest = EngineEvaluation(engineName = engine.name)
        val whiteToMove = position.sideToMove == PieceColor.WHITE
        val deadline = System.currentTimeMillis() + opts.moveTimeMs + 3500L

        while (System.currentTimeMillis() < deadline) {
            val line = r.readLine() ?: break
            appendLog("<< $line")
            if (line.startsWith("info ")) {
                parseInfoLine(line, whiteToMove, engine.name)?.let { info ->
                    latest = info
                    onInfo(info)
                }
            } else if (line.startsWith("bestmove ")) {
                val best = line.split(' ').getOrNull(1)?.takeIf { it != "(none)" && it != "0000" }
                latest = latest.copy(bestMoveUci = best ?: latest.pvUci.firstOrNull())
                break
            }
        }
        return latest
    }

    private fun parseInfoLine(line: String, whiteToMove: Boolean, engineName: String): EngineEvaluation? {
        val tokens = line.split(Regex("\\s+"))
        var depth = 0
        var cp: Int? = null
        var mate: Int? = null
        var nodes = 0L
        var nps = 0L
        val pv = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> depth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: depth
                "nodes" -> nodes = tokens.getOrNull(i + 1)?.toLongOrNull() ?: nodes
                "nps" -> nps = tokens.getOrNull(i + 1)?.toLongOrNull() ?: nps
                "score" -> {
                    val kind = tokens.getOrNull(i + 1)
                    val rawVal = tokens.getOrNull(i + 2)?.toIntOrNull()
                    if (rawVal != null) {
                        val signed = if (whiteToMove) rawVal else -rawVal
                        if (kind == "cp") cp = signed else if (kind == "mate") mate = signed
                    }
                    i += 2
                }
                "pv" -> {
                    for (j in i + 1 until tokens.size) pv.add(tokens[j])
                    break
                }
            }
            i++
        }
        if (depth == 0 && cp == null && mate == null) return null
        return EngineEvaluation(
            depth = depth,
            scoreCp = cp,
            mateIn = mate,
            nodes = nodes,
            nps = nps,
            pvUci = pv,
            bestMoveUci = pv.firstOrNull(),
            engineName = engineName
        )
    }

    private fun readUntil(marker: String, timeoutMs: Long) {
        val r = reader ?: return
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val line = r.readLine() ?: break
            appendLog("<< $line")
            if (line.trim() == marker) return
        }
    }

    private fun sendCommand(cmd: String) {
        val w = writer ?: return
        appendLog(">> $cmd")
        w.write(cmd)
        w.newLine()
        w.flush()
    }

    private fun sendCommandSafe(cmd: String) {
        try {
            sendCommand(cmd)
        } catch (_: Exception) {
        }
    }

    private fun closeProcessLocked() {
        try {
            sendCommandSafe("quit")
            writer?.close()
            reader?.close()
            process?.destroy()
        } catch (_: Exception) {
        } finally {
            writer = null
            reader = null
            process = null
            activeProcessEngineId = null
        }
    }

    private fun isProcessAlive(proc: Process): Boolean {
        return try {
            proc.exitValue()
            false
        } catch (_: IllegalThreadStateException) {
            true
        }
    }

    private fun appendLog(entry: String) {
        val next = (_uciLog.value + entry).takeLast(80)
        _uciLog.value = next
    }

    companion object {
        private const val TAG = "EngineCoordinator"
    }
}
