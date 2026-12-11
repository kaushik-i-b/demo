package com.crimson.launcher.search

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Local search storage (no network, never exported):
 *  - docs: FTS4 index of document *names* from folders the user granted via SAF.
 *  - history: optional recent searches.
 */
class SearchDb(context: Context) : SQLiteOpenHelper(context, "crimson_search.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE VIRTUAL TABLE docs USING fts4(name, folder, uri, mime, modified, tree, notindexed=uri, notindexed=mime, notindexed=modified, notindexed=tree)")
        db.execSQL("CREATE TABLE trees(tree TEXT PRIMARY KEY, indexed_at INTEGER, files INTEGER)")
        db.execSQL("CREATE TABLE history(q TEXT PRIMARY KEY, ts INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    data class Doc(val name: String, val folder: String, val uri: String, val mime: String?)

    fun searchDocs(query: String, limit: Int): List<Doc> {
        val tokens = Ranking.normalize(query).split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        // Prefix match on every token: "res" finds "Resume_2026.pdf".
        val match = tokens.joinToString(" ") { "${it.replace("\"", "")}*" }
        return runCatching {
            readableDatabase.rawQuery("SELECT name, folder, uri, mime FROM docs WHERE docs MATCH ? LIMIT ?", arrayOf(match, limit.toString())).use { c ->
                buildList { while (c.moveToNext()) add(Doc(c.getString(0), c.getString(1), c.getString(2), c.getString(3))) }
            }
        }.getOrDefault(emptyList())
    }

    fun replaceTree(tree: String, docs: List<Doc>, modified: List<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("docs", "tree = ?", arrayOf(tree))
            val cv = ContentValues()
            docs.forEachIndexed { i, d ->
                cv.clear()
                cv.put("name", d.name.replace('_', ' ').replace('-', ' ') + " " + d.name)
                cv.put("folder", d.folder); cv.put("uri", d.uri); cv.put("mime", d.mime ?: ""); cv.put("modified", modified.getOrElse(i) { 0L }); cv.put("tree", tree)
                db.insert("docs", null, cv)
            }
            db.insertWithOnConflict("trees", null, ContentValues().apply { put("tree", tree); put("indexed_at", System.currentTimeMillis()); put("files", docs.size) }, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun treeInfo(): Map<String, Pair<Long, Int>> = runCatching {
        readableDatabase.rawQuery("SELECT tree, indexed_at, files FROM trees", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1) to c.getInt(2)) }
        }
    }.getOrDefault(emptyMap())

    fun forgetTree(tree: String) {
        writableDatabase.delete("docs", "tree = ?", arrayOf(tree))
        writableDatabase.delete("trees", "tree = ?", arrayOf(tree))
    }

    /** "Delete indexed personal data". */
    fun clearIndex() { writableDatabase.execSQL("DELETE FROM docs"); writableDatabase.execSQL("DELETE FROM trees") }

    fun docCount(): Int = runCatching { readableDatabase.rawQuery("SELECT COUNT(*) FROM docs", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 } }.getOrDefault(0)

    // ---- History ----
    fun addHistory(q: String) {
        val n = q.trim().take(80)
        if (n.length < 2) return
        writableDatabase.insertWithOnConflict("history", null, ContentValues().apply { put("q", n); put("ts", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
        writableDatabase.execSQL("DELETE FROM history WHERE q NOT IN (SELECT q FROM history ORDER BY ts DESC LIMIT 30)")
    }

    fun history(limit: Int = 8): List<String> = runCatching {
        readableDatabase.rawQuery("SELECT q FROM history ORDER BY ts DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
    }.getOrDefault(emptyList())

    fun clearHistory() { writableDatabase.delete("history", null, null) }
}
