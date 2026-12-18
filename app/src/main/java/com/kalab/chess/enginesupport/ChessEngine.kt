/*
 * Adapted from ChessEngineSupportLibrary (Open Exchange / OEX protocol)
 * https://github.com/garawaa/chessenginesupport-androidlib
 * Original work Copyright (C) Gerhard Kalab, Apache License 2.0.
 */
package com.kalab.chess.enginesupport

import android.app.Activity
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Represents a single Open Exchange (OEX) chess engine exposed by an installed Android package.
 * Mirrors the API of `com.kalab.chess.enginesupport.ChessEngine` with Android 10+ W^X
 * `nativeLibraryDir` resolution and strict filename sanitization.
 */
class ChessEngine @JvmOverloads constructor(
    val name: String,
    val fileName: String,
    val authority: String,
    val packageName: String,
    val versionCode: Int,
    val licenseCheckActivity: String? = null,
    val targetAbi: String? = null,
    val enginePath: String? = null
) {
    /**
     * Content URI pointing to this engine's binary served by the package's [ChessEngineProvider].
     */
    val uri: Uri
        get() {
            val builder = Uri.Builder()
                .scheme(ContentResolver.SCHEME_CONTENT)
                .authority(authority)
            for (segment in safePathSegments(fileName)) {
                builder.appendPath(segment)
            }
            return builder.build()
        }

    /**
     * Returns the sanitized terminal filename suitable for placing inside a local directory.
     */
    fun safeBaseFileName(): String = Companion.safeBaseFileName(fileName)

    /**
     * Returns the executable path inside the provider app's read-only `nativeLibraryDir` when
     * available (the required execution path on Android 10+ due to W^X), or `null` if the package
     * only distributes the binary as a ContentProvider asset.
     */
    fun resolveNativeEnginePath(context: Context): String? {
        enginePath?.let { existing ->
            val file = File(existing)
            if (file.isFile && file.canExecute()) return existing
        }
        return try {
            val pm = context.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            findExecutableInNativeDir(appInfo.nativeLibraryDir, fileName)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Copies the engine binary from its [ChessEngineProvider] content URI into [target] directory
     * and marks it executable. Used when an engine package serves its binary from assets rather
     * than `nativeLibraryDir`.
     */
    @Throws(IOException::class)
    fun copyToFiles(contentResolver: ContentResolver, target: File): File {
        if (authority.isBlank()) {
            throw IOException("Engine $name does not declare a ContentProvider authority.")
        }
        if (!target.exists() && !target.mkdirs()) {
            throw IOException("Unable to create engine directory: ${target.absolutePath}")
        }
        val baseName = safeBaseFileName()
        val canonicalTarget = target.canonicalFile
        val outFile = File(canonicalTarget, baseName)
        if (outFile.canonicalFile.parentFile != canonicalTarget) {
            throw IOException("Invalid engine filename: $fileName")
        }
        val tempFile = File(canonicalTarget, ".$baseName.tmp")
        val contentUri = uri

        try {
            val afd = try {
                contentResolver.openAssetFileDescriptor(contentUri, "r")
            } catch (_: Exception) {
                null
            }
            if (afd != null) {
                afd.use { descriptor ->
                    descriptor.createInputStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output, BUFFER_SIZE)
                            output.fd.sync()
                        }
                    }
                }
            } else {
                val stream = contentResolver.openInputStream(contentUri)
                    ?: throw IOException("Could not open engine stream at $contentUri")
                stream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, BUFFER_SIZE)
                        output.fd.sync()
                    }
                }
            }

            if (outFile.exists() && !outFile.delete()) {
                throw IOException("Could not replace existing engine binary: ${outFile.name}")
            }
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
            outFile.setReadable(true, false)
            outFile.setExecutable(true, false)
            return outFile
        } catch (e: SecurityException) {
            tempFile.delete()
            throw IOException("Permission denied reading engine provider $authority: ${e.message}", e)
        } catch (e: Exception) {
            tempFile.delete()
            if (e is IOException) throw e
            throw IOException("Failed to copy engine $name: ${e.message}", e)
        }
    }

    fun requiresLicenseCheck(): Boolean = !licenseCheckActivity.isNullOrBlank()

    /**
     * Creates an explicit [Intent] targeting the engine's optional license check activity,
     * suitable for Compose's `ActivityResultContracts.StartActivityForResult`.
     */
    fun createLicenseCheckIntent(): Intent? {
        val raw = licenseCheckActivity?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val fullClassName = if (raw.startsWith(".")) packageName + raw else raw
        return Intent().setComponent(ComponentName(packageName, fullClassName))
    }

    /**
     * Standard `ChessEngineSupportLibrary` helper that launches the optional license check
     * activity if configured. Returns `true` if a license check activity was started.
     */
    fun checkLicense(caller: Activity, requestCode: Int): Boolean {
        val intent = createLicenseCheckIntent() ?: return false
        @Suppress("DEPRECATION")
        caller.startActivityForResult(intent, requestCode)
        return true
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChessEngine) return false
        return packageName == other.packageName &&
            fileName == other.fileName &&
            name == other.name &&
            authority == other.authority
    }

    override fun hashCode(): Int {
        var result = packageName.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + authority.hashCode()
        return result
    }

    override fun toString(): String =
        "ChessEngine(name='$name', fileName='$fileName', packageName='$packageName', versionCode=$versionCode, targetAbi=$targetAbi)"

    companion object {
        private const val BUFFER_SIZE = 16 * 1024

        internal fun safePathSegments(raw: String): List<String> {
            return raw.split('/', '\\')
                .map { it.trim() }
                .filter { seg ->
                    seg.isNotEmpty() &&
                        seg != "." &&
                        seg != ".." &&
                        seg.none { it.code < 32 }
                }
        }

        internal fun safeBaseFileName(raw: String): String {
            val base = safePathSegments(raw).lastOrNull()
                ?: throw IllegalArgumentException("Empty or unsafe engine filename")
            return base
        }

        internal fun findExecutableInNativeDir(nativeLibraryDir: String?, rawFileName: String?): String? {
            if (nativeLibraryDir.isNullOrBlank() || rawFileName.isNullOrBlank()) return null
            val base = try {
                safeBaseFileName(rawFileName)
            } catch (_: IllegalArgumentException) {
                return null
            }
            val nativeDir = try {
                File(nativeLibraryDir).canonicalFile
            } catch (_: IOException) {
                return null
            }
            if (!nativeDir.isDirectory) return null

            val candidates = buildList {
                add(base)
                if (!base.startsWith("lib") || !base.endsWith(".so")) {
                    add("lib${base.removePrefix("lib").removeSuffix(".so")}.so")
                }
            }
            for (candidateName in candidates) {
                val file = try {
                    File(nativeDir, candidateName).canonicalFile
                } catch (_: IOException) {
                    continue
                }
                if (file.parentFile == nativeDir && file.isFile && file.canExecute()) {
                    return file.path
                }
            }
            return null
        }
    }
}
