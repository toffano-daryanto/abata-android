package sa.toffano.abata

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

/** One photo in the phone's gallery (read from Android MediaStore). */
data class Photo(
    val id: Long,
    val uri: Uri,
    val name: String,
    val album: String,
    val relPath: String,
    val date: Long,      // millis
    val size: Long,
    val width: Int,
    val height: Int,
) {
    val isScreenshot: Boolean
        get() = relPath.contains("Screenshot", ignoreCase = true) ||
                album.contains("Screenshot", ignoreCase = true) ||
                name.startsWith("Screenshot", ignoreCase = true)
}

object MediaRepo {
    fun loadAll(ctx: Context): List<Photo> {
        val out = ArrayList<Photo>()
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val cols = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
        )
        ctx.contentResolver.query(
            collection, cols, null, null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(cols[0])
            val iName = c.getColumnIndexOrThrow(cols[1])
            val iBucket = c.getColumnIndexOrThrow(cols[2])
            val iRel = c.getColumnIndexOrThrow(cols[3])
            val iTaken = c.getColumnIndexOrThrow(cols[4])
            val iAdded = c.getColumnIndexOrThrow(cols[5])
            val iSize = c.getColumnIndexOrThrow(cols[6])
            val iW = c.getColumnIndexOrThrow(cols[7])
            val iH = c.getColumnIndexOrThrow(cols[8])
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val taken = c.getLong(iTaken)
                out += Photo(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    name = c.getString(iName) ?: "",
                    album = c.getString(iBucket) ?: "",
                    relPath = c.getString(iRel) ?: "",
                    date = if (taken > 0) taken else c.getLong(iAdded) * 1000,
                    size = c.getLong(iSize),
                    width = c.getInt(iW),
                    height = c.getInt(iH),
                )
            }
        }
        return out.sortedByDescending { it.date }
    }
}
