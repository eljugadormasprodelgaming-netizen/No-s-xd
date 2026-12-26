package com.example.data.repository

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.R
import com.example.data.local.ImportedTrackEntity
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class LocalAudioScanner(private val context: Context) {

    suspend fun scanDeviceAudio(skipShortClips: Boolean): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        val unknownArtist = context.getString(R.string.library_unknown_artist)
        val unknownAlbum = context.getString(R.string.library_unknown_album)

        val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
            }
        }.toTypedArray()

        val selection = buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            if (skipShortClips) {
                append(" AND ${MediaStore.Audio.Media.DURATION} >= 15000")
            }
        }

        val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val folderCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val duration = cursor.getLong(durationCol)
                    if (skipShortClips && duration < 15_000L) continue

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val albumId = cursor.getLong(albumIdCol)
                    val rawTitle = cursor.getString(titleCol).orEmpty().trim()
                    val rawArtist = cursor.getString(artistCol).orEmpty().trim()
                    val rawAlbum = cursor.getString(albumCol).orEmpty().trim()

                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") unknownArtist else rawArtist
                    val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") unknownAlbum else rawAlbum

                    val folderName = if (folderCol >= 0) {
                        extractFolderName(cursor.getString(folderCol).orEmpty())
                    } else {
                        "Música"
                    }

                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(albumArtBaseUri, albumId).toString()
                    } else {
                        null
                    }

                    tracks.add(
                        Track(
                            id = "ms_$id",
                            uri = contentUri.toString(),
                            title = rawTitle.ifBlank { "Pista $id" },
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            artworkUri = artUri,
                            durationMs = duration,
                            sizeBytes = cursor.getLong(sizeCol),
                            mimeType = cursor.getString(mimeCol).orEmpty(),
                            dateAddedSec = cursor.getLong(dateCol),
                            folderName = folderName,
                            isImported = false
                        )
                    )
                }
            }
        }

        tracks
    }

    suspend fun extractMetadataFromUri(uri: Uri): ImportedTrackEntity = withContext(Dispatchers.IO) {
        // Persist read access across restarts when possible (SAF URIs)
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val unknownArtist = context.getString(R.string.library_unknown_artist)
        val unknownAlbum = context.getString(R.string.library_unknown_album)

        var displayName = ""
        var sizeBytes = 0L

        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        val mimeType = context.contentResolver.getType(uri).orEmpty()
        var title = ""
        var artist = ""
        var album = ""
        var durationMs = 0L

        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty().trim()
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty().trim()
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty().trim()
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        }
        runCatching { retriever.release() }

        val fallbackTitle = displayName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .trim()
            .ifBlank { "Audio importado" }

        ImportedTrackEntity(
            uri = uri.toString(),
            title = title.ifBlank { fallbackTitle },
            artist = artist.ifBlank { unknownArtist },
            album = album.ifBlank { unknownAlbum },
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
            addedAtSec = System.currentTimeMillis() / 1000L
        )
    }

    private fun extractFolderName(path: String): String {
        val cleaned = path.trim().trimEnd('/')
        if (cleaned.isBlank()) return "Música"
        return if (cleaned.contains('/')) {
            val file = File(cleaned)
            val candidate = if (file.name.contains('.')) file.parentFile?.name else file.name
            candidate?.takeIf { it.isNotBlank() } ?: "Música"
        } else {
            cleaned
        }
    }
}
