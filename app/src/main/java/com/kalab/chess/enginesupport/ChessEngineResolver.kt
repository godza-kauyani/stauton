/*
 * Adapted from ChessEngineSupportLibrary (Open Exchange / OEX protocol)
 * https://github.com/garawaa/chessenginesupport-androidlib
 * Original work Copyright (C) Gerhard Kalab, Apache License 2.0.
 */
package com.kalab.chess.enginesupport

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import java.io.File
import java.io.IOException
import org.xmlpull.v1.XmlPullParser

/**
 * Discovers installed Android Open Exchange (OEX) chess engine packages declaring
 * `intent.chess.provider.ENGINE` and parses their `res/xml/enginelist.xml` descriptors,
 * matching the API and protocol of `com.kalab.chess.enginesupport.ChessEngineResolver`.
 */
class ChessEngineResolver @JvmOverloads constructor(
    private val context: Context,
    private val supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList()
) {
    /**
     * Scans installed packages that expose OEX chess engines compatible with this device's ABIs.
     */
    fun resolveEngines(): List<ChessEngine> {
        val pm = context.packageManager
        val candidates = linkedMapOf<Pair<String, String>, ProviderCandidate>()

        // 1. Primary ChessEngineSupportLibrary discovery: Activity intent filter
        collectFromActivities(pm, ENGINE_PROVIDER_MARKER, candidates)

        // 2. Also inspect ContentProviders declaring the intent directly
        collectFromProviders(pm, ENGINE_PROVIDER_MARKER, candidates)

        // 3. Secondary compatibility for legacy `intent.action.chess.engines` wrappers
        collectFromActivities(pm, LEGACY_ENGINE_PROVIDER_MARKER, candidates)

        val resolved = mutableListOf<ChessEngine>()
        for (candidate in candidates.values) {
            val pkg = candidate.packageName
            val versionCode = readVersionCode(pm, pkg)
            val nativeDir = readNativeLibraryDir(pm, pkg)
            val rawEntries = readEngineListEntries(pm, pkg, candidate)

            val selected = if (rawEntries.isNotEmpty()) {
                selectBestEngines(
                    entries = rawEntries,
                    supportedAbis = supportedAbis,
                    nativePathResolver = { file -> ChessEngine.findExecutableInNativeDir(nativeDir, file) }
                )
            } else {
                // Minimal OEX package without enginelist.xml: inspect metadata or native libs
                fallbackEntries(candidate, nativeDir)
            }

            for (entry in selected) {
                resolved.add(
                    ChessEngine(
                        name = entry.name,
                        fileName = entry.fileName,
                        authority = entry.authority,
                        packageName = pkg,
                        versionCode = versionCode,
                        licenseCheckActivity = entry.licenseCheckActivity,
                        targetAbi = entry.matchedAbi,
                        enginePath = entry.nativePath
                    )
                )
            }
        }

        return resolved
            .distinctBy { "${it.packageName}:${it.name.lowercase()}:${it.fileName}" }
            .sortedBy { it.name.lowercase() }
    }

    /**
     * Ensures the copied engine binary in [target] matches the latest installed [versionCode]
     * of the specified OEX package. Returns the up-to-date version code on success, `0` if the
     * engine is no longer installed, or `-1` if copying failed.
     */
    fun ensureEngineVersion(
        fileName: String,
        packageName: String,
        versionCode: Int,
        target: File
    ): Int {
        val match = resolveEngines().firstOrNull {
            it.packageName == packageName && it.fileName == fileName
        } ?: return 0
        return ensureEngineVersion(match, versionCode, target)
    }

    /**
     * Overload that reuses an already-resolved [ChessEngine] instance without re-querying
     * [PackageManager].
     */
    fun ensureEngineVersion(engine: ChessEngine, versionCode: Int, target: File): Int {
        return try {
            val dest = File(target, engine.safeBaseFileName())
            if (engine.versionCode > versionCode || !dest.isFile || dest.length() == 0L) {
                engine.copyToFiles(context.contentResolver, target)
                engine.versionCode.coerceAtLeast(1)
            } else {
                versionCode
            }
        } catch (e: IOException) {
            Log.w(TAG, "ensureEngineVersion failed for ${engine.name}: ${e.message}")
            -1
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Invalid engine filename for ${engine.name}: ${e.message}")
            -1
        }
    }

    private fun collectFromActivities(
        pm: PackageManager,
        action: String,
        out: MutableMap<Pair<String, String>, ProviderCandidate>
    ) {
        val intent = Intent(action)
        val infos = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
            }
        } catch (e: Exception) {
            Log.w(TAG, "queryIntentActivities($action) failed: ${e.message}")
            emptyList()
        }

        for (info in infos) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            val meta = activityInfo.metaData
            val authority = meta?.getString(ENGINE_AUTHORITY_METADATA)?.trim().orEmpty()
                .ifEmpty { findPackageProviderAuthority(pm, pkg) }
            val key = pkg to authority
            if (key !in out) {
                out[key] = ProviderCandidate(
                    packageName = pkg,
                    authority = authority,
                    licenseCheckActivity = meta?.getString(ENGINE_LICENSE_ACTIVITY_METADATA)?.trim(),
                    fallbackLabel = runCatching { info.loadLabel(pm).toString() }.getOrNull().orEmpty(),
                    metaData = meta
                )
            }
        }
    }

    private fun collectFromProviders(
        pm: PackageManager,
        action: String,
        out: MutableMap<Pair<String, String>, ProviderCandidate>
    ) {
        val intent = Intent(action)
        val infos = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentContentProviders(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentContentProviders(intent, PackageManager.GET_META_DATA)
            }
        } catch (e: Exception) {
            Log.d(TAG, "queryIntentContentProviders($action) unavailable: ${e.message}")
            emptyList()
        }

        for (info in infos) {
            val providerInfo = info.providerInfo ?: continue
            val pkg = providerInfo.packageName ?: continue
            val meta = providerInfo.metaData
            val authority = meta?.getString(ENGINE_AUTHORITY_METADATA)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: providerInfo.authority?.substringBefore(';')?.trim().orEmpty()
            val key = pkg to authority
            if (key !in out) {
                out[key] = ProviderCandidate(
                    packageName = pkg,
                    authority = authority,
                    licenseCheckActivity = meta?.getString(ENGINE_LICENSE_ACTIVITY_METADATA)?.trim(),
                    fallbackLabel = runCatching { info.loadLabel(pm).toString() }.getOrNull().orEmpty(),
                    metaData = meta
                )
            }
        }
    }

    private fun findPackageProviderAuthority(pm: PackageManager, packageName: String): String {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PROVIDERS.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_PROVIDERS)
            }
            pkgInfo.providers
                ?.firstOrNull { it.exported && !it.authority.isNullOrBlank() }
                ?.authority
                ?.substringBefore(';')
                ?.trim()
                .orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun readEngineListEntries(
        pm: PackageManager,
        packageName: String,
        candidate: ProviderCandidate
    ): List<RawEngineEntry> {
        return try {
            val resources = pm.getResourcesForApplication(packageName)
            val resId = resources.getIdentifier("enginelist", "xml", packageName)
            if (resId == 0) return emptyList()
            val parser = resources.getXml(resId)
            try {
                parseEngineListXml(
                    parser = parser,
                    defaultAuthority = candidate.authority,
                    defaultLicenseActivity = candidate.licenseCheckActivity
                )
            } finally {
                parser.close()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading res/xml/enginelist.xml from $packageName: ${e.message}")
            emptyList()
        }
    }

    private fun fallbackEntries(candidate: ProviderCandidate, nativeDir: String?): List<SelectedEngineEntry> {
        val metaName = candidate.metaData?.getString(ENGINE_NAME_METADATA)?.trim()
        val metaFile = candidate.metaData?.getString(ENGINE_FILE_METADATA)?.trim()
        if (!metaFile.isNullOrBlank()) {
            val nativePath = ChessEngine.findExecutableInNativeDir(nativeDir, metaFile)
            val label = metaName?.takeIf { it.isNotEmpty() }
                ?: candidate.fallbackLabel.takeIf { it.isNotEmpty() }
                ?: metaFile
            return listOf(
                SelectedEngineEntry(
                    name = label,
                    fileName = metaFile,
                    authority = candidate.authority,
                    licenseCheckActivity = candidate.licenseCheckActivity,
                    matchedAbi = supportedAbis.firstOrNull(),
                    abiRank = supportedAbis.size,
                    nativePath = nativePath
                )
            )
        }
        val dir = nativeDir?.let { File(it) } ?: return emptyList()
        if (!dir.isDirectory) return emptyList()
        val libs = dir.listFiles { f -> f.isFile && f.name.endsWith(".so") && f.canExecute() }.orEmpty()
        return libs.map { lib ->
            val label = if (libs.size == 1 && candidate.fallbackLabel.isNotBlank()) {
                candidate.fallbackLabel
            } else {
                lib.name.removePrefix("lib").removeSuffix(".so")
            }
            SelectedEngineEntry(
                name = label,
                fileName = lib.name,
                authority = candidate.authority,
                licenseCheckActivity = candidate.licenseCheckActivity,
                matchedAbi = supportedAbis.firstOrNull(),
                abiRank = supportedAbis.size,
                nativePath = lib.absolutePath
            )
        }
    }

    private fun readVersionCode(pm: PackageManager, packageName: String): Int {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun readNativeLibraryDir(pm: PackageManager, packageName: String): String? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            info.nativeLibraryDir
        } catch (_: Exception) {
            null
        }
    }

    private data class ProviderCandidate(
        val packageName: String,
        val authority: String,
        val licenseCheckActivity: String?,
        val fallbackLabel: String,
        val metaData: Bundle?
    )

    data class RawEngineEntry(
        val name: String,
        val fileName: String,
        val target: String?,
        val authority: String,
        val licenseCheckActivity: String?
    )

    data class SelectedEngineEntry(
        val name: String,
        val fileName: String,
        val authority: String,
        val licenseCheckActivity: String?,
        val matchedAbi: String?,
        val abiRank: Int,
        val nativePath: String?
    )

    companion object {
        private const val TAG = "ChessEngineResolver"

        /** Standard `ChessEngineSupportLibrary` intent action for OEX engine discovery. */
        const val ENGINE_PROVIDER_MARKER = "intent.chess.provider.ENGINE"

        /** Activity `<meta-data>` key pointing to the package's [ChessEngineProvider] authority. */
        const val ENGINE_AUTHORITY_METADATA = "chess.provider.engine.authority"

        /** Optional `<meta-data>` key pointing to a paid engine's license check activity. */
        const val ENGINE_LICENSE_ACTIVITY_METADATA = "chess.provider.engine.license_check_activity"

        private const val ENGINE_NAME_METADATA = "chess.provider.engine.name"
        private const val ENGINE_FILE_METADATA = "chess.provider.engine.file"
        private const val LEGACY_ENGINE_PROVIDER_MARKER = "intent.action.chess.engines"

        /**
         * Parses an OEX `res/xml/enginelist.xml` stream (works with `<enginelist>`, `<resources>`,
         * or `<engines>` root elements).
         */
        @JvmStatic
        fun parseEngineListXml(
            parser: XmlPullParser,
            defaultAuthority: String,
            defaultLicenseActivity: String? = null
        ): List<RawEngineEntry> {
            val entries = mutableListOf<RawEngineEntry>()
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name.equals("engine", ignoreCase = true)) {
                    val fileName = attr(parser, "filename", "fileName", "file")?.trim().orEmpty()
                    val name = attr(parser, "name")?.trim().orEmpty().ifEmpty { fileName }
                    val target = attr(parser, "target", "targetSpec", "abi")?.trim()
                    val authority = attr(parser, "authority")?.trim().orEmpty().ifEmpty { defaultAuthority }
                    val license = attr(parser, "licenseCheckActivity", "license_check_activity")?.trim()
                        ?.takeIf { it.isNotEmpty() } ?: defaultLicenseActivity
                    if (fileName.isNotEmpty() && name.isNotEmpty()) {
                        entries.add(
                            RawEngineEntry(
                                name = name,
                                fileName = fileName,
                                target = target,
                                authority = authority,
                                licenseCheckActivity = license
                            )
                        )
                    }
                }
                eventType = parser.next()
            }
            return entries
        }

        private fun attr(parser: XmlPullParser, vararg names: String): String? {
            for (n in names) {
                parser.getAttributeValue(null, n)?.let { return it }
            }
            return null
        }

        /**
         * Returns the best (lowest) matching index inside [supportedAbis] for a `target` attribute
         * from `enginelist.xml`, or `supportedAbis.size` for wildcard/unspecified targets, or
         * `null` if none of the listed targets match the device's supported ABIs.
         */
        @JvmStatic
        fun matchAbi(targetSpec: String?, supportedAbis: List<String>): Pair<Int, String?>? {
            if (supportedAbis.isEmpty()) return 0 to null
            val cleaned = targetSpec?.trim().orEmpty()
            if (cleaned.isEmpty() || cleaned == "*" || cleaned.equals("all", ignoreCase = true)) {
                return supportedAbis.size to supportedAbis.firstOrNull()
            }
            val normalizedSupported = supportedAbis.map { normalizeAbi(it) }
            val tokens = cleaned.split('|', ',', ';', ' ')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return supportedAbis.size to supportedAbis.firstOrNull()

            var bestRank = Int.MAX_VALUE
            var bestAbi: String? = null
            for (token in tokens) {
                if (token == "*" || token.equals("all", ignoreCase = true)) {
                    if (supportedAbis.size < bestRank) {
                        bestRank = supportedAbis.size
                        bestAbi = supportedAbis.firstOrNull()
                    }
                    continue
                }
                val norm = normalizeAbi(token)
                val idx = normalizedSupported.indexOf(norm)
                if (idx in 0 until bestRank) {
                    bestRank = idx
                    bestAbi = supportedAbis[idx]
                }
            }
            return if (bestRank == Int.MAX_VALUE) null else bestRank to bestAbi
        }

        private fun normalizeAbi(raw: String): String {
            val lower = raw.trim().lowercase()
            return when {
                lower.startsWith("arm64") || lower.startsWith("aarch64") || lower.startsWith("armv8") -> "arm64-v8a"
                lower.startsWith("armeabi-v7") || lower.startsWith("armv7") -> "armeabi-v7a"
                lower.startsWith("armeabi") || lower.startsWith("armv6") || lower.startsWith("armv5") -> "armeabi"
                lower == "x86_64" || lower == "amd64" || lower == "x64" -> "x86_64"
                lower == "x86" || lower == "i386" || lower == "i686" -> "x86"
                lower == "mips64" -> "mips64"
                lower == "mips" -> "mips"
                else -> lower
            }
        }

        /**
         * Filters parsed `enginelist.xml` entries to supported ABIs and collapses duplicate engine
         * names within the same package to the best-matching ABI (preferring native executables
         * inside `nativeLibraryDir` on ties).
         */
        @JvmStatic
        fun selectBestEngines(
            entries: List<RawEngineEntry>,
            supportedAbis: List<String>,
            nativePathResolver: (String) -> String?
        ): List<SelectedEngineEntry> {
            val bestByName = linkedMapOf<String, SelectedEngineEntry>()
            for (entry in entries) {
                val matched = matchAbi(entry.target, supportedAbis) ?: continue
                val nativePath = nativePathResolver(entry.fileName)
                val candidate = SelectedEngineEntry(
                    name = entry.name,
                    fileName = entry.fileName,
                    authority = entry.authority,
                    licenseCheckActivity = entry.licenseCheckActivity,
                    matchedAbi = matched.second,
                    abiRank = matched.first,
                    nativePath = nativePath
                )
                val key = entry.name.trim().lowercase()
                val existing = bestByName[key]
                if (existing == null || isBetter(candidate, existing)) {
                    bestByName[key] = candidate
                }
            }
            return bestByName.values.toList()
        }

        private fun isBetter(candidate: SelectedEngineEntry, existing: SelectedEngineEntry): Boolean {
            if (candidate.abiRank != existing.abiRank) {
                return candidate.abiRank < existing.abiRank
            }
            val candNative = candidate.nativePath != null
            val existNative = existing.nativePath != null
            return candNative && !existNative
        }
    }
}
