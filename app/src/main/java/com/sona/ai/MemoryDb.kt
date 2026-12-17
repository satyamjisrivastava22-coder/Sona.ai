package com.sona.ai

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MemoryDb(context: Context) : SQLiteOpenHelper(context, "sona_memory.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE memories (id INTEGER PRIMARY KEY AUTOINCREMENT, fact TEXT, ts INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS memories")
        onCreate(db)
    }

    fun saveFact(fact: String) {
        val cv = ContentValues().apply {
            put("fact", fact)
            put("ts", System.currentTimeMillis())
        }
        writableDatabase.insert("memories", null, cv)
    }

    fun getRecentFacts(limit: Int = 20): List<String> {
        val list = mutableListOf<String>()
        val cursor = readableDatabase.rawQuery(
            "SELECT fact FROM memories ORDER BY ts DESC LIMIT ?",
            arrayOf(limit.toString())
        )
        while (cursor.moveToNext()) {
            list.add(cursor.getString(0))
        }
        cursor.close()
        return list
    }

    fun clearAll() {
        writableDatabase.execSQL("DELETE FROM memories")
    }
}
