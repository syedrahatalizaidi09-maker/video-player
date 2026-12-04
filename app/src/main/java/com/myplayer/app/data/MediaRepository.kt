package com.myplayer.app.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ek video ya audio file. */
data class Media(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val folder: String,
    val duration: Long,
    val size: Long,
    val dateAdded: Long,
    val isVideo: Boolean
)

data class Folder(val name: String, val items: List<Media>)

/** Phone ki MediaStore se videos aur gaane. */
class MediaRepository(context: Context) {
    private val resolver = context.contentResolver

    suspend fun loadVideos(): List<Media> = withContext(Dispatchers.IO) {
        query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            selection = null
        )
    }

    suspend fun loadAudio(): List<Media> = withContext(Dispatchers.IO) {
        query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            // Ringtones / notification sounds nahi chahiye
            selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 60000"
        )
    }

    private fun query(collection: Uri, isVideo: Boolean, selection: String?): List<Media> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.TITLE,
            MediaStore.Audio.AudioColumns.ARTIST,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED
        ).let { cols -> if (isVideo) cols.filterNot { it == MediaStore.Audio.AudioColumns.ARTIST }.toTypedArray() else cols }

        val out = ArrayList<Media>()
        try {
            resolver.query(collection, projection, selection, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val titleCol = c.getColumnIndex(MediaStore.MediaColumns.TITLE)
                val artistCol = c.getColumnIndex(MediaStore.Audio.AudioColumns.ARTIST)
                val folderCol = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val durCol = c.getColumnIndex(MediaStore.MediaColumns.DURATION)
                val sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val dateCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: ""
                    val title = if (isVideo) name.substringBeforeLast('.')
                    else (if (titleCol >= 0) c.getString(titleCol) else null) ?: name.substringBeforeLast('.')
                    val artist = if (artistCol >= 0) c.getString(artistCol).orEmpty()
                        .let { if (it == "<unknown>") "" else it } else ""
                    out += Media(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        title = title,
                        artist = artist,
                        folder = (if (folderCol >= 0) c.getString(folderCol) else null) ?: "Other",
                        duration = if (durCol >= 0) c.getLong(durCol) else 0L,
                        size = if (sizeCol >= 0) c.getLong(sizeCol) else 0L,
                        dateAdded = if (dateCol >= 0) c.getLong(dateCol) else 0L,
                        isVideo = isVideo
                    )
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return out
    }
}
