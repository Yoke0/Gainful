package com.yoke.gainful.database

import androidx.room3.RoomDatabase

const val DATABASE_NAME = "gainful.db"

fun createDatabase(builder: RoomDatabase.Builder<GainfulDatabase>): GainfulDatabase {
    return builder
        .addMigrations(
            GainfulDatabase.MIGRATION_1_2,
            GainfulDatabase.MIGRATION_2_3,
            GainfulDatabase.MIGRATION_3_4,
            GainfulDatabase.MIGRATION_4_5,
            GainfulDatabase.MIGRATION_5_6,
            GainfulDatabase.MIGRATION_6_7,
            GainfulDatabase.MIGRATION_7_8,
            GainfulDatabase.MIGRATION_8_9,
            GainfulDatabase.MIGRATION_9_10,
        )
        .build()
}
