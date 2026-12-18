package com.mission90.tracker.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class WeightDb private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE official (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "weight_centi INTEGER NOT NULL, " +
                "date TEXT NOT NULL UNIQUE, " +
                "note TEXT NOT NULL DEFAULT '', " +
                "created_at INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE extra (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "weight_centi INTEGER NOT NULL, " +
                "date TEXT NOT NULL, " +
                "time TEXT NOT NULL DEFAULT '', " +
                "context TEXT NOT NULL, " +
                "note TEXT NOT NULL DEFAULT '', " +
                "created_at INTEGER NOT NULL)"
        )
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // version 1 only
    }

    companion object {
        private const val DB_NAME = "mission90.db"
        private const val DB_VERSION = 1

        /** Official Mission 90 starting history. */
        val SEED: List<Pair<Long, String>> = listOf(
            13680L to "2026-11-28",
            13210L to "2026-12-07",
            13150L to "2026-12-09",
            13095L to "2026-12-12",
            12900L to "2026-12-18"
        )

        fun seed(db: SQLiteDatabase) {
            val now = System.currentTimeMillis()
            for ((w, d) in SEED) {
                val cv = ContentValues()
                cv.put("weight_centi", w)
                cv.put("date", d)
                cv.put("note", "")
                cv.put("created_at", now)
                db.insert("official", null, cv)
            }
        }

        @Volatile
        private var instance: WeightDb? = null

        fun get(context: Context): WeightDb =
            instance ?: synchronized(this) {
                instance ?: WeightDb(context).also { instance = it }
            }
    }
}
