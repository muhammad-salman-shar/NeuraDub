package com.neurasamu.build.neura_dub.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns

object MediaMetadataHelper {

    fun takePersistableReadPermission(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Picker may provide temporary URI grant; still valid for active session
        } catch (_: Exception) {
        }
    }

    fun extractMediaInfo(
        context: Context,
        uri: Uri,
        fallbackName: String,
        fallbackDurationMs: Long
    ): Pair<String, Long> {
        var resolvedName = fallbackName
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) {
                            resolvedName = name
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        var resolvedDuration = fallbackDurationMs
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val parsed = durationStr?.toLongOrNull()
            if (parsed != null && parsed > 0L) {
                resolvedDuration = parsed.coerceAtLeast(1000L)
            }
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        return resolvedName to resolvedDuration
    }
}
