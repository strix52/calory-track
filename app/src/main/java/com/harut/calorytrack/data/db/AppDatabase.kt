package com.harut.calorytrack.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        DailyTargetEntity::class,
        DayLogEntity::class,
        MealEntryEntity::class,
        FoodItemEntryEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
}
