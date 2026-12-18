/*
 * Adapted from ChessEngineSupportLibrary (Open Exchange / OEX protocol)
 * https://github.com/garawaa/chessenginesupport-androidlib
 * Original work Copyright (C) Gerhard Kalab, Apache License 2.0.
 */
package com.kalab.chess.enginesupport

import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Base read-only [ContentProvider] from `ChessEngineSupportLibrary` used by OEX engine provider
 * packages to serve engine binaries from their APK `assets/` directory.
 */
open class ChessEngineProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = MIME_TYPE

    @Throws(FileNotFoundException::class)
    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (mode != "r") {
            throw SecurityException("ChessEngineProvider is read-only")
        }
        val ctx = context ?: throw FileNotFoundException("Provider context unavailable")
        val segments = uri.pathSegments.orEmpty().filter { seg ->
            seg.isNotBlank() && seg != "." && seg != ".." && seg.none { it.code < 32 }
        }
        if (segments.isEmpty()) {
            throw FileNotFoundException("Missing engine asset path in URI: $uri")
        }
        val assetPath = segments.joinToString("/")
        return try {
            ctx.assets.openFd(assetPath)
        } catch (e: IOException) {
            throw FileNotFoundException("Unable to open engine asset '$assetPath': ${e.message}")
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        const val MIME_TYPE = "application/x-chess-engine"
    }
}
