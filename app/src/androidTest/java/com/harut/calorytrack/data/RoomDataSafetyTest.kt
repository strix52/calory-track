package com.harut.calorytrack.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harut.calorytrack.data.db.AppDatabase
import com.harut.calorytrack.model.FoodItem
import com.harut.calorytrack.model.MealEntry
import com.harut.calorytrack.model.MealSource
import com.harut.calorytrack.model.MealType
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomDataSafetyTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migration6To7PreservesRowsAndAddsAddedSugar() {
        helper.createDatabase(TEST_DB, 6).apply {
            execSQL("INSERT INTO daily_targets(dayType, calories, proteinG) VALUES('DEFAULT', 2000, 120)")
            execSQL("INSERT INTO day_logs(date, entryNumber, dayType, status, healthConnectRecordId) VALUES('2026-06-12', 1, 'GYM', 'DRAFT', NULL)")
            execSQL("INSERT INTO meal_entries(id, date, mealType, mealName, source, confidence, assumptionsJson, reviewQuestionsJson) VALUES(1, '2026-06-12', 'BREAKFAST', 'Breakfast', 'MANUAL', NULL, '[]', '[]')")
            execSQL("INSERT INTO food_item_entries(id, mealEntryId, name, calories, proteinG, carbsG, fatG, fiberG, sugarG, sodiumMg, quantity, confidence, notes) VALUES(1, 1, 'Eggs', 143.0, 12.6, 0.8, 9.5, 0.0, 0.4, 142.0, '2 eggs', 0.88, NULL)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 7, true, *DatabaseProvider.MIGRATIONS)
        val cursor = db.query("SELECT addedSugarG, sodiumMg FROM food_item_entries WHERE id = 1")

        cursor.use {
            it.moveToFirst()
            assertEquals(true, it.isNull(0))
            assertEquals(142.0, it.getDouble(1), 0.01)
        }
    }

    @Test
    fun migration1To7OpensOldPhoneSchema() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "old-phone-schema"
        context.deleteDatabase(dbName)
        val path = context.getDatabasePath(dbName)
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("PRAGMA user_version = 1")
            db.execSQL("CREATE TABLE `daily_targets` (`dayType` TEXT NOT NULL, `calories` INTEGER NOT NULL, `proteinG` INTEGER NOT NULL, PRIMARY KEY(`dayType`))")
            db.execSQL("CREATE TABLE `day_logs` (`date` TEXT NOT NULL, `entryNumber` INTEGER NOT NULL, `dayType` TEXT NOT NULL, `status` TEXT NOT NULL, `healthConnectRecordId` TEXT, PRIMARY KEY(`date`))")
            db.execSQL("CREATE TABLE `meal_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, `mealType` TEXT NOT NULL, `mealName` TEXT NOT NULL, `source` TEXT NOT NULL, `confidence` TEXT, `assumptionsJson` TEXT NOT NULL, `reviewQuestionsJson` TEXT NOT NULL, FOREIGN KEY(`date`) REFERENCES `day_logs`(`date`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE INDEX `index_meal_entries_date` ON `meal_entries` (`date`)")
            db.execSQL("CREATE TABLE `food_item_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `mealEntryId` INTEGER NOT NULL, `name` TEXT NOT NULL, `quantity` TEXT NOT NULL, `calories` REAL NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL, `fatG` REAL, `fiberG` REAL, `sugarG` REAL, `sodiumMg` REAL, `confidence` REAL, `notes` TEXT, `metadataJson` TEXT, FOREIGN KEY(`mealEntryId`) REFERENCES `meal_entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE INDEX `index_food_item_entries_mealEntryId` ON `food_item_entries` (`mealEntryId`)")
            db.execSQL("CREATE TABLE `templates` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` TEXT NOT NULL, `itemsJson` TEXT NOT NULL)")
            db.execSQL("INSERT INTO daily_targets(dayType, calories, proteinG) VALUES('GYM', 2400, 180)")
            db.execSQL("INSERT INTO day_logs(date, entryNumber, dayType, status, healthConnectRecordId) VALUES('2026-06-12', 1, 'GYM', 'DRAFT', NULL)")
            db.execSQL("INSERT INTO meal_entries(id, date, mealType, mealName, source, confidence, assumptionsJson, reviewQuestionsJson) VALUES(1, '2026-06-12', 'BREAKFAST', 'Breakfast', 'MANUAL', NULL, '[]', '[]')")
            db.execSQL("INSERT INTO food_item_entries(id, mealEntryId, name, quantity, calories, proteinG, carbsG, fatG, fiberG, sugarG, sodiumMg, confidence, notes, metadataJson) VALUES(1, 1, 'Eggs', '2 eggs', 143.0, 12.6, 0.8, 9.5, 0.0, 0.4, 142.0, 0.88, NULL, '{}')")
        }

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*DatabaseProvider.MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        val day = AppRepository(migrated.dao()).getDay(LocalDate(2026, 6, 12))
        assertEquals(1, day.meals.size)
        assertEquals(142.0, day.sodiumMg, 0.01)
        migrated.close()
    }

    @Test
    fun realRoomSavingSecondMealKeepsFirstMeal() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = AppRepository(db.dao())
        val date = LocalDate(2026, 6, 12)

        repo.saveMeal(MealEntry(0, date, MealType.BREAKFAST, "Breakfast", MealSource.MANUAL, items = listOf(FoodItem("Eggs", 143.0, 12.6))))
        repo.saveMeal(MealEntry(0, date, MealType.LUNCH, "Lunch", MealSource.MANUAL, items = listOf(FoodItem("Milk", 116.0, 5.2))))

        assertEquals(2, repo.getDay(date).meals.size)
        db.close()
    }

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
