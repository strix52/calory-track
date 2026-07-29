package com.harut.calorytrack.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "daily_targets")
data class DailyTargetEntity(
    @PrimaryKey val dayType: String,
    val calories: Int,
    val proteinG: Int,
)

@Serializable
@Entity(tableName = "day_logs")
data class DayLogEntity(
    @PrimaryKey val date: String,
    val entryNumber: Int,
    val dayType: String,
    val status: String,
    val healthConnectRecordId: String? = null,
    // The goal in effect when this day was committed (reviewed/synced). Null until
    // committed; once set it is frozen so changing the global goal never re-grades
    // past days.
    val targetCalories: Int? = null,
    val targetProteinG: Int? = null,
)

@Serializable
@Entity(
    tableName = "meal_entries",
    indices = [Index("date")],
    foreignKeys = [
        ForeignKey(
            entity = DayLogEntity::class,
            parentColumns = ["date"],
            childColumns = ["date"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
)
data class MealEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val mealType: String,
    val mealName: String,
    val source: String,
    val confidence: String?,
    val assumptionsJson: String,
    val reviewQuestionsJson: String,
)

@Serializable
@Entity(
    tableName = "food_item_entries",
    indices = [Index("mealEntryId")],
    foreignKeys = [
        ForeignKey(
            entity = MealEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["mealEntryId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
)
data class FoodItemEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealEntryId: Long,
    val name: String,
    val calories: Double,
    val proteinG: Double?,
    val carbsG: Double?,
    val fatG: Double?,
    val fiberG: Double?,
    val sugarG: Double? = null,
    val addedSugarG: Double? = null,
    val sodiumMg: Double? = null,
    val quantity: String? = null,
    val confidence: Double?,
    val notes: String?,
)
