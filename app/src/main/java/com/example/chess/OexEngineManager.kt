package com.example.chess

import android.content.Context
import android.os.Build
import android.util.Log
import com.kalab.chess.enginesupport.ChessEngine
import com.kalab.chess.enginesupport.ChessEngineResolver
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Discovers locally installed Android Open Exchange (OEX) UCI chess engine packages via
 * `com.kalab.chess.enginesupport.ChessEngineResolver` (`intent.chess.provider.ENGINE` and
 * `res/xml/enginelist.xml`), without downloading any remote executable code.
 */
object OexEngineDiscovery {
    const val ACTION_CHESS_ENGINES = ChessEngineResolver.ENGINE_PROVIDER_MARKER

    fun discoverEngines(context: Context): List<ChessEngineInfo> {
        val discovered = mutableListOf(BuiltInEngine.ENGINE_INFO)
        val seenIds = mutableSetOf(BuiltInEngine.ENGINE_INFO.id)
        val resolver = ChessEngineResolver(context)

        for (engine in resolver.resolveEngines()) {
            val id = buildEngineId(engine)
            if (!seenIds.add(id)) continue
            val nativePath = engine.resolveNativeEnginePath(context)
            discovered.add(
                ChessEngineInfo(
                    id = id,
                    name = engine.name,
                    author = engine.packageName,
                    packageName = engine.packageName,
                    executablePath = nativePath,
                    builtIn = false,
                    version = if (engine.versionCode > 0) "v${engine.versionCode}" else "",
                    authority = engine.authority.ifBlank { null },
                    fileName = engine.fileName,
                    versionCode = engine.versionCode,
                    targetAbi = engine.targetAbi,
                    licenseCheckActivity = engine.licenseCheckActivity,
                    nativeExecutable = nativePath != null,
                    oexEngine = engine
                )
            )
        }
        return discovered
    }

    private fun buildEngineId(engine: ChessEngine): String =
        "oex_${engine.packageName}_${engine.fileName}_${engine.name}"
}

internal data class ParsedUciOption(
    val name: String,
    val type: String,
    val min: Int? = null,
    val max: Int? = null
)

/**
 * Coordinates the active chess engine (installed OEX UCI binary via `ChessEngineSupportLibrary`
 * or built-in Staunton engine), managing binary resolution/extraction, UCI protocol I/O, live
 * option updates, selected-engine persistence, and graceful fallback on process errors.
 */
class EngineCoordinator(private val appContext: Context) {
    private val builtIn = BuiltInEngine()
    private val builtInMutex = Mutex()
    private val resolver = ChessEngineResolver(appContext)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val sessionsLock = Any()
    private val sessions = mutableMapOf<String, UciSession>()
    private val watchdogScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var activeSearchSession: UciSession? = null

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

        val savedId = prefs.getString(KEY_SELECTED_ENGINE_ID, null)
        val currentId = _selectedEngine.value.id
        val preferred = found.firstOrNull { it.id == currentId && !it.builtIn }
            ?: savedId?.let { id -> found.firstOrNull { it.id == id } }
            ?: found.firstOrNull { it.id == currentId }
            ?: BuiltInEngine.ENGINE_INFO

        if (_selectedEngine.value.id != preferred.id) {
            mutex.withLock { closeSession(DEFAULT_SESSION) }
            _selectedEngine.value = preferred
        }
        appendLog("SYS ChessEngineResolver found ${found.size - 1} OEX engine(s)")
        found
    }

    fun selectEngine(engine: ChessEngineInfo) {
        if (_selectedEngine.value.id != engine.id) {
            closeSession(DEFAULT_SESSION)
            _selectedEngine.value = engine
            _statusNote.value = null
            synchronized(sessionsLock) {
                sessions[DEFAULT_SESSION]?.needsNewGame = true
            }
            prefs.edit().putString(KEY_SELECTED_ENGINE_ID, engine.id).apply()
            appendLog("SYS selected engine: ${engine.name} (${if (engine.builtIn) "built-in" else engine.packageName})")
        }
    }

    fun updateOptions(newOptions: EngineOptions) {
        _options.value = newOptions
    }

    fun newGame() {
        synchronized(sessionsLock) {
            sessions.values.forEach { it.needsNewGame = true }
        }
    }

    fun closeMatchSessions() {
        closeSession(SESSION_WHITE)
        closeSession(SESSION_BLACK)
    }

    fun clearStatusNote() {
        _statusNote.value = null
    }

    suspend fun search(
        position: ChessPosition,
        overrideOptions: EngineOptions? = null,
        onInfo: (EngineEvaluation) -> Unit = {}
    ): EngineEvaluation = searchWithEngine(
        engine = _selectedEngine.value,
        position = position,
        overrideOptions = overrideOptions,
        sessionKey = DEFAULT_SESSION,
        onInfo = onInfo
    )

    suspend fun searchWithEngine(
        engine: ChessEngineInfo,
        position: ChessPosition,
        overrideOptions: EngineOptions? = null,
        sessionKey: String = DEFAULT_SESSION,
        onInfo: (EngineEvaluation) -> Unit = {}
    ): EngineEvaluation {
        val opts = overrideOptions ?: _options.value
        if (engine.builtIn) {
            return builtInMutex.withLock {
                withContext(Dispatchers.Default) {
                    builtIn.search(position, opts, onInfo)
                }
            }
        }
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                val session = getOrCreateSession(sessionKey)
                try {
                    runUciSearch(session, engine, position, opts, onInfo)
                } catch (e: CancellationException) {
                    sendCommandSafe(session, "stop")
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "OEX engine ${engine.name} failed, falling back to built-in: ${e.message}", e)
                    appendLog("${session.logPrefix}ERR ${e.message ?: "OEX launch failed"} — falling back to built-in")
                    _statusNote.value = e.message?.takeIf { it.isNotBlank() }
                        ?: "${engine.name} could not start on this device. Using Staunton Classic."
                    session.close()
                    builtInMutex.withLock {
                        withContext(Dispatchers.Default) {
                            builtIn.search(position, opts, onInfo)
                        }
                    }
                }
            }
        }
    }

    suspend fun evaluateQuick(position: ChessPosition, depth: Int = 2): EngineEvaluation {
        val engine = _selectedEngine.value
        if (engine.builtIn) {
            return builtInMutex.withLock {
                withContext(Dispatchers.Default) {
                    builtIn.evaluateQuick(position, depth)
                }
            }
        }
        val cur = _options.value
        val quickOpts = EngineOptions(
            skillLevel = 20,
            searchDepth = depth.coerceAtLeast(10),
            moveTimeMs = 160,
            threads = cur.threads,
            hashMb = cur.hashMb
        )
        return search(position, overrideOptions = quickOpts)
    }

    fun stopCurrentSearch() {
        val active = activeSearchSession
        if (active != null) {
            sendCommandSafe(active, "stop")
        } else {
            val snapshot = synchronized(sessionsLock) { sessions.values.toList() }
            snapshot.forEach { sendCommandSafe(it, "stop") }
        }
    }

    fun shutdown() {
        val snapshot = synchronized(sessionsLock) {
            val list = sessions.values.toList()
            sessions.clear()
            list
        }
        activeSearchSession = null
        snapshot.forEach { it.close() }
        watchdogScope.coroutineContext[Job]?.cancel()
    }

    private fun prepareExecutable(engine: ChessEngineInfo): PreparedBinary {
        val oex = engine.oexEngine
        if (oex != null) {
            val nativePath = oex.resolveNativeEnginePath(appContext)
            if (nativePath != null) {
                return PreparedBinary(File(nativePath), fromNativeLibDir = true)
            }
            val targetDir = File(appContext.filesDir, "oex_engines/${oex.packageName}")
            val verKey = versionPrefKey(oex.packageName, oex.fileName)
            val cachedVer = prefs.getInt(verKey, 0)
            val updatedVer = resolver.ensureEngineVersion(oex, cachedVer, targetDir)
            if (updatedVer < 0) {
                throw IOException("Could not extract ${engine.name} from ${oex.authority}. Ensure the engine app is installed and grants access.")
            }
            if (updatedVer > 0 && updatedVer != cachedVer) {
                prefs.edit().putInt(verKey, updatedVer).apply()
            }
            val copied = File(targetDir, oex.safeBaseFileName())
            if (!copied.isFile) {
                val direct = oex.copyToFiles(appContext.contentResolver, targetDir)
                return PreparedBinary(direct, fromNativeLibDir = false)
            }
            return PreparedBinary(copied, fromNativeLibDir = false)
        }
        val path = engine.executablePath ?: throw IOException("Missing executable path for ${engine.name}.")
        return PreparedBinary(File(path), fromNativeLibDir = engine.nativeExecutable)
    }

    private fun startProcess(binary: PreparedBinary, engine: ChessEngineInfo): Process {
        val file = binary.file
        val pb = ProcessBuilder(file.absolutePath).apply {
            redirectErrorStream(true)
            file.parentFile?.let { parent ->
                directory(parent)
                if (binary.fromNativeLibDir) {
                    val existing = environment()["LD_LIBRARY_PATH"].orEmpty()
                    environment()["LD_LIBRARY_PATH"] = if (existing.isBlank()) {
                        parent.absolutePath
                    } else {
                        "${parent.absolutePath}:$existing"
                    }
                }
            }
        }
        return try {
            appendLog("SYS exec ${file.absolutePath}")
            pb.start()
        } catch (e: IOException) {
            val msg = e.message.orEmpty()
            val isWxBlocked = !binary.fromNativeLibDir &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                (msg.contains("Permission denied", ignoreCase = true) || msg.contains("error=13"))
            if (isWxBlocked) {
                throw IOException(
                    "${engine.name} stores its binary in APK assets, which Android 10+ blocks from running inside app storage. Install an updated Android 10+ OEX engine that packages its binary as lib*.so.",
                    e
                )
            }
            throw IOException("${engine.name} failed to start (${msg.ifBlank { "I/O error" }}).", e)
        }
    }

    private fun getOrCreateSession(key: String): UciSession = synchronized(sessionsLock) {
        sessions.getOrPut(key) { UciSession(key) }
    }

    private fun closeSession(key: String) {
        val session = synchronized(sessionsLock) { sessions.remove(key) } ?: return
        if (activeSearchSession === session) {
            activeSearchSession = null
        }
        session.close()
    }

    private fun ensureProcessStarted(session: UciSession, engine: ChessEngineInfo, opts: EngineOptions) {
        val running = session.process
        if (session.activeEngineId == engine.id && running != null && isProcessAlive(running)) {
            applyOptionsIfNeeded(session, opts)
            if (session.needsNewGame) {
                sendCommand(session, "ucinewgame")
                sendCommand(session, "isready")
                readUntilWithWatchdog(session, "readyok", 4000L, running)
                session.needsNewGame = false
            }
            return
        }

        session.close()
        val binary = prepareExecutable(engine)
        val proc = startProcess(binary, engine)
        synchronized(session) {
            session.process = proc
            session.writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
            session.reader = BufferedReader(InputStreamReader(proc.inputStream))
            session.activeEngineId = engine.id
            session.appliedOptions = null
            session.uciOptions = emptyMap()
            session.lastEngineInfoId = null
            session.needsNewGame = false
        }

        val parsedOpts = mutableMapOf<String, ParsedUciOption>()
        sendCommand(session, "uci")
        val gotUciOk = readUntilWithWatchdog(session, "uciok", 5000L, proc) { line ->
            if (line.startsWith("option name ")) {
                parseUciOptionLine(line)?.let { parsedOpts[it.name.lowercase()] = it }
            } else if (line.startsWith("id name ")) {
                session.lastEngineInfoId = line.removePrefix("id name ").trim()
            }
        }
        if (!gotUciOk) {
            throw IOException("${engine.name} did not respond to UCI handshake (uciok).")
        }
        session.uciOptions = parsedOpts
        applyOptionsIfNeeded(session, opts)
        sendCommand(session, "ucinewgame")
        sendCommand(session, "isready")
        if (!readUntilWithWatchdog(session, "readyok", 5000L, proc)) {
            throw IOException("${engine.name} timed out waiting for readyok.")
        }
        _statusNote.value = null
    }

    private fun applyOptionsIfNeeded(session: UciSession, opts: EngineOptions) {
        val prev = session.appliedOptions
        if (prev != null &&
            prev.hashMb == opts.hashMb &&
            prev.threads == opts.threads &&
            prev.skillLevel == opts.skillLevel
        ) return
        val uciOptions = session.uciOptions
        val hasCatalog = uciOptions.isNotEmpty()
        var sentAny = false

        if (!hasCatalog || "hash" in uciOptions) {
            val hashSpec = uciOptions["hash"]
            val hash = clampOption(opts.hashMb, hashSpec?.min ?: 1, hashSpec?.max ?: 1024)
            sendCommand(session, "setoption name Hash value $hash")
            sentAny = true
        }
        if (!hasCatalog || "threads" in uciOptions) {
            val threadSpec = uciOptions["threads"]
            val threads = clampOption(opts.threads, threadSpec?.min ?: 1, threadSpec?.max ?: 16)
            sendCommand(session, "setoption name Threads value $threads")
            sentAny = true
        }

        val skillSpec = uciOptions["skill level"]
        val limitSpec = uciOptions["uci_limitstrength"]
        val eloSpec = uciOptions["uci_elo"]
        when {
            skillSpec != null -> {
                val minS = skillSpec.min ?: 0
                val maxS = skillSpec.max ?: 20
                val scaled = minS + ((opts.skillLevel.coerceIn(1, 20) - 1) * (maxS - minS)) / 19
                sendCommand(session, "setoption name ${skillSpec.name} value ${scaled.coerceIn(minS, maxS)}")
                sentAny = true
            }
            limitSpec != null && eloSpec != null -> {
                if (opts.skillLevel >= 20) {
                    sendCommand(session, "setoption name ${limitSpec.name} value false")
                } else {
                    val minE = eloSpec.min ?: 800
                    val maxE = eloSpec.max ?: 2800
                    val targetElo = (800 + opts.skillLevel * 100).coerceIn(minE, maxE)
                    sendCommand(session, "setoption name ${limitSpec.name} value true")
                    sendCommand(session, "setoption name ${eloSpec.name} value $targetElo")
                }
                sentAny = true
            }
        }

        if (sentAny) {
            val proc = session.process
            sendCommand(session, "isready")
            if (proc != null) {
                readUntilWithWatchdog(session, "readyok", 4000L, proc)
            }
        }
        session.appliedOptions = opts
    }

    private suspend fun runUciSearch(
        session: UciSession,
        engine: ChessEngineInfo,
        position: ChessPosition,
        opts: EngineOptions,
        onInfo: (EngineEvaluation) -> Unit
    ): EngineEvaluation {
        ensureProcessStarted(session, engine, opts)
        val proc = session.process ?: throw IOException("Engine process stopped unexpectedly.")
        val r = session.reader ?: throw IOException("Engine reader closed.")
        val displayName = session.lastEngineInfoId?.takeIf { it.isNotBlank() } ?: engine.name
        val timeMs = opts.moveTimeMs.coerceIn(100, 15_000)

        activeSearchSession = session
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                sendCommandSafe(session, "stop")
            }
        }
        val watchdog = watchdogScope.launch {
            delay(timeMs.toLong() + 1800L)
            sendCommandSafe(session, "stop")
            delay(2500L)
            if (session.process === proc && isProcessAlive(proc)) {
                proc.destroyForcibly()
            }
        }

        try {
            sendCommand(session, "position fen ${position.toFen()}")
            val goCmd = if (opts.searchDepth <= 0) {
                "go movetime $timeMs"
            } else {
                "go movetime $timeMs depth ${opts.searchDepth.coerceIn(1, 30)}"
            }
            sendCommand(session, goCmd)

            var latest = EngineEvaluation(engineName = displayName)
            val whiteToMove = position.sideToMove == PieceColor.WHITE

            while (true) {
                val line = r.readLine() ?: break
                appendLog("${session.logPrefix}<< $line")
                if (line.startsWith("info ")) {
                    parseInfoLine(line, whiteToMove, displayName)?.let { info ->
                        latest = info
                        onInfo(info)
                    }
                } else if (line.startsWith("bestmove ")) {
                    val best = line.split(WHITESPACE_REGEX)
                        .getOrNull(1)
                        ?.takeIf { it != "(none)" && it != "0000" }
                    latest = latest.copy(bestMoveUci = best ?: latest.pvUci.firstOrNull())
                    break
                }
            }
            if (latest.bestMoveUci == null && !isProcessAlive(proc)) {
                throw IOException("${engine.name} exited before returning a move.")
            }
            return latest
        } finally {
            watchdog.cancel()
            cancelHandle?.dispose()
            if (activeSearchSession === session) {
                activeSearchSession = null
            }
        }
    }

    private fun readUntilWithWatchdog(
        session: UciSession,
        marker: String,
        timeoutMs: Long,
        proc: Process,
        onLine: (String) -> Unit = {}
    ): Boolean {
        val r = session.reader ?: return false
        val watchdog = watchdogScope.launch {
            delay(timeoutMs)
            if (session.process === proc && isProcessAlive(proc)) {
                proc.destroyForcibly()
            }
        }
        try {
            while (true) {
                val line = r.readLine() ?: return false
                appendLog("${session.logPrefix}<< $line")
                onLine(line)
                if (line.trim() == marker) return true
            }
        } catch (_: IOException) {
            return false
        } finally {
            watchdog.cancel()
        }
    }

    private fun sendCommand(session: UciSession, cmd: String) {
        synchronized(session) {
            val w = session.writer ?: throw IOException("Engine stdin is closed.")
            appendLog("${session.logPrefix}>> $cmd")
            w.write(cmd)
            w.newLine()
            w.flush()
        }
    }

    private fun sendCommandSafe(session: UciSession, cmd: String) {
        try {
            sendCommand(session, cmd)
        } catch (_: Exception) {
        }
    }

    private class UciSession(val key: String) {
        @Volatile var process: Process? = null
        @Volatile var writer: BufferedWriter? = null
        @Volatile var reader: BufferedReader? = null
        var activeEngineId: String? = null
        var appliedOptions: EngineOptions? = null
        var uciOptions: Map<String, ParsedUciOption> = emptyMap()
        var needsNewGame: Boolean = true
        var lastEngineInfoId: String? = null

        val logPrefix: String
            get() = when (key) {
                SESSION_WHITE -> "[W] "
                SESSION_BLACK -> "[B] "
                else -> ""
            }

        @Synchronized
        fun close() {
            val proc = process
            try {
                if (proc != null && isProcessAlive(proc)) {
                    writer?.let { w ->
                        w.write("quit")
                        w.newLine()
                        w.flush()
                    }
                }
            } catch (_: Exception) {
            }
            runCatching { writer?.close() }
            runCatching { reader?.close() }
            runCatching {
                if (proc != null && isProcessAlive(proc)) {
                    proc.destroy()
                }
            }
            writer = null
            reader = null
            process = null
            activeEngineId = null
            appliedOptions = null
            uciOptions = emptyMap()
            lastEngineInfoId = null
        }
    }

    @Synchronized
    private fun appendLog(entry: String) {
        val next = (_uciLog.value + entry).takeLast(120)
        _uciLog.value = next
    }

    private fun clampOption(value: Int, min: Int, max: Int): Int {
        val safeMax = maxOf(min, max)
        return value.coerceIn(min, safeMax)
    }

    private fun versionPrefKey(packageName: String, fileName: String): String =
        "ver_${packageName}_${fileName}"

    private data class PreparedBinary(
        val file: File,
        val fromNativeLibDir: Boolean
    )

    companion object {
        const val DEFAULT_SESSION = "primary"
        const val SESSION_WHITE = "white"
        const val SESSION_BLACK = "black"
        private const val TAG = "EngineCoordinator"
        private const val PREFS_NAME = "staunton_oex_prefs"
        private const val KEY_SELECTED_ENGINE_ID = "selected_engine_id"
        private val WHITESPACE_REGEX = Regex("\\s+")

        private fun isProcessAlive(proc: Process): Boolean {
            return try {
                proc.exitValue()
                false
            } catch (_: IllegalThreadStateException) {
                true
            }
        }

        internal fun parseUciOptionLine(line: String): ParsedUciOption? {
            if (!line.startsWith("option name ")) return null
            val typeIdx = line.indexOf(" type ")
            if (typeIdx <= "option name ".length) return null
            val name = line.substring("option name ".length, typeIdx).trim()
            if (name.isEmpty()) return null
            val rest = line.substring(typeIdx + " type ".length).trim().split(WHITESPACE_REGEX)
            val type = rest.firstOrNull().orEmpty()
            var min: Int? = null
            var max: Int? = null
            var i = 1
            while (i < rest.size - 1) {
                when (rest[i]) {
                    "min" -> min = rest[i + 1].toIntOrNull()
                    "max" -> max = rest[i + 1].toIntOrNull()
                }
                i++
            }
            return ParsedUciOption(name = name, type = type, min = min, max = max)
        }

        internal fun parseInfoLine(line: String, whiteToMove: Boolean, engineName: String): EngineEvaluation? {
            val tokens = line.trim().split(WHITESPACE_REGEX)
            var depth = 0
            var cp: Int? = null
            var mate: Int? = null
            var nodes = 0L
            var nps = 0L
            var multiPv = 1
            val pv = mutableListOf<String>()
            var i = 0
            while (i < tokens.size) {
                when (tokens[i]) {
                    "multipv" -> multiPv = tokens.getOrNull(i + 1)?.toIntOrNull() ?: 1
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
            if (multiPv != 1) return null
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
    }
}
