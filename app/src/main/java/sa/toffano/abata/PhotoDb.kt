package sa.toffano.abata

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** What Abata has learned about a photo. Kept on the phone only. */
data class PhotoInfo(
    val id: Long,
    val dhash: Long? = null,
    val sharpness: Double? = null,
    val caption: String = "",
    val tags: String = "",
    val category: String = "",
) {
    val tagged get() = caption.isNotEmpty() || category.isNotEmpty()
    fun text() = "$caption $tags $category".lowercase()
}

class PhotoDb(ctx: Context) : SQLiteOpenHelper(ctx, "abata_gallery.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE info(
                id INTEGER PRIMARY KEY,
                dhash INTEGER, sharp REAL,
                caption TEXT DEFAULT '', tags TEXT DEFAULT '', category TEXT DEFAULT '')"""
        )
    }
    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    fun all(): MutableMap<Long, PhotoInfo> {
        val m = HashMap<Long, PhotoInfo>()
        readableDatabase.rawQuery("SELECT id,dhash,sharp,caption,tags,category FROM info", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                m[id] = PhotoInfo(
                    id,
                    if (c.isNull(1)) null else c.getLong(1),
                    if (c.isNull(2)) null else c.getDouble(2),
                    c.getString(3) ?: "", c.getString(4) ?: "", c.getString(5) ?: "",
                )
            }
        }
        return m
    }

    private fun ensure(db: SQLiteDatabase, id: Long) {
        db.execSQL("INSERT OR IGNORE INTO info(id) VALUES(?)", arrayOf(id))
    }

    fun putLocal(items: List<Triple<Long, Long, Double>>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((id, h, s) in items) {
                ensure(db, id)
                db.update("info", ContentValues().apply { put("dhash", h); put("sharp", s) },
                    "id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun putTags(id: Long, caption: String, tags: String, category: String) {
        val db = writableDatabase
        ensure(db, id)
        db.update("info", ContentValues().apply {
            put("caption", caption); put("tags", tags); put("category", category)
        }, "id=?", arrayOf(id.toString()))
    }

    fun forget(ids: Collection<Long>) {
        val db = writableDatabase
        for (id in ids) db.delete("info", "id=?", arrayOf(id.toString()))
    }
}
