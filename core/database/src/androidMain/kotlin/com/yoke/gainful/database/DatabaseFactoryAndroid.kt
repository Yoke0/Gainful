package com.yoke.gainful.database

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase

fun getDatabaseBuilder(context: Context): RoomDatabase.Builder<GainfulDatabase> {
    val dbFile = context.getDatabasePath(DATABASE_NAME)
    return Room.databaseBuilder<GainfulDatabase>(
        context = context,
        name = dbFile.absolutePath,
    )
}
