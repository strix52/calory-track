package com.harut.calorytrack.data

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.harut.calorytrack.data.db.AppDatabase

object DatabaseProvider {
    @Volatile
    private var instance: AppDatabase? = null

    /**
     * Schema migrations. RULE: every time you change an @Entity (add/remove/rename a
     * column or table) you MUST (1) bump the version in AppDatabase, and (2) add a
     * Migration here from the old version to the new one. Do NOT add
     * fallbackToDestructiveMigration() back — that would erase the user's history on
     * every schema change. With migrations, existing data is preserved.
     *
     * Example for a future change (version 6 -> 7 adding a column):
     *   object : Migration(6, 7) {
     *       override fun migrate(db: SupportSQLiteDatabase) {
     *           db.execSQL("ALTER TABLE food_item_entries ADD COLUMN cholesterol_mg REAL")
     *       }
     *   }
     */
    internal val MIGRATIONS: Array<Migration> = arrayOf(
        object : Migration(1, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `food_item_entries_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `mealEntryId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `calories` REAL NOT NULL,
                        `proteinG` REAL,
                        `carbsG` REAL,
                        `fatG` REAL,
                        `fiberG` REAL,
                        `sugarG` REAL,
                        `addedSugarG` REAL,
                        `sodiumMg` REAL,
                        `quantity` TEXT,
                        `confidence` REAL,
                        `notes` TEXT,
                        FOREIGN KEY(`mealEntryId`) REFERENCES `meal_entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `food_item_entries_new` (
                        `id`, `mealEntryId`, `name`, `calories`, `proteinG`, `carbsG`, `fatG`, `fiberG`,
                        `sugarG`, `addedSugarG`, `sodiumMg`, `quantity`, `confidence`, `notes`
                    )
                    SELECT
                        `id`, `mealEntryId`, `name`, `calories`, `proteinG`, `carbsG`, `fatG`, `fiberG`,
                        `sugarG`, NULL, `sodiumMg`, `quantity`, `confidence`, `notes`
                    FROM `food_item_entries`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `food_item_entries`")
                db.execSQL("ALTER TABLE `food_item_entries_new` RENAME TO `food_item_entries`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_food_item_entries_mealEntryId` ON `food_item_entries` (`mealEntryId`)")
                db.execSQL("DROP TABLE IF EXISTS `templates`")
            }
        },
        object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE food_item_entries ADD COLUMN addedSugarG REAL")
            }
        },
        // v8: per-day frozen goals. Add nullable target columns and backfill already
        // committed days with the current global reference (correct, since the user
        // hasn't changed goals before this migration).
        object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE day_logs ADD COLUMN targetCalories INTEGER")
                db.execSQL("ALTER TABLE day_logs ADD COLUMN targetProteinG INTEGER")
                db.execSQL(
                    """
                    UPDATE day_logs SET
                        targetCalories = (SELECT calories FROM daily_targets LIMIT 1),
                        targetProteinG = (SELECT proteinG FROM daily_targets LIMIT 1)
                    WHERE status IN ('REVIEWED', 'SYNCED', 'REVIEWED_NEEDS_RESYNC')
                      AND EXISTS (SELECT 1 FROM daily_targets)
                    """.trimIndent()
                )
            }
        },
    )

    fun database(context: Context): AppDatabase {
        return instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "calory-track.db",
            )
                .addMigrations(*MIGRATIONS)
                // Only wipe on a DOWNGRADE (installing an older build than the data),
                // which should never happen in normal use. Upgrades require a real
                // migration above and will otherwise fail loudly rather than silently
                // deleting data.
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build().also { instance = it }
        }
    }
}
