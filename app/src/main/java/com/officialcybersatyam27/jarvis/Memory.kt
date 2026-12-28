package com.officialcybersatyam27.jarvis

import android.content.*
import android.database.sqlite.*
import org.json.JSONArray

const val OWNER = "Name: Satyam Raj. Identity: OFFICIAL_cyber_satyam27. Developer, ethical cybersecurity enthusiast, business-minded creator and video editor. GitHub: https://github.com/OFFICIALcybersatyam27"

data class Item(val id: Long, val role: String, val text: String)

/** role is "user", "model" or "memory" */
class Memory(c: Context) : SQLiteOpenHelper(c, "jarvis.db", null, 1) {
    override fun onCreate(d: SQLiteDatabase) =
        d.execSQL("CREATE TABLE items(id INTEGER PRIMARY KEY, role TEXT, text TEXT)")
    override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {}
    fun add(role: String, text: String) =
        writableDatabase.insert("items", null, ContentValues().apply { put("role", role); put("text", text) }) != -1L
    fun all(): List<Item> = readableDatabase.rawQuery("SELECT id,role,text FROM items ORDER BY id", null).use {
        buildList { while (it.moveToNext()) add(Item(it.getLong(0), it.getString(1), it.getString(2))) }
    }
    fun delete(id: Long) { writableDatabase.delete("items", "id=?", arrayOf("$id")) }
    fun clear() { writableDatabase.delete("items", null, null) }
    fun export() = JSONArray(all().filter { it.role == "memory" }.map { it.text }).toString()
    fun restore(json: String) = JSONArray(json).let { a -> repeat(a.length()) { add("memory", a.getString(it)) } }
}
