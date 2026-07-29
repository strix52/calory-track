package com.harut.calorytrack.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import com.harut.calorytrack.model.DayLog
import java.time.LocalDate
import java.time.ZoneId

import androidx.health.connect.client.permission.HealthPermission.Companion.getWritePermission

enum class HealthConnectAvailability {
    AVAILABLE,
    UNAVAILABLE,
    PROVIDER_UPDATE_REQUIRED,
}

data class HealthSyncResult(
    val success: Boolean,
    val recordId: String? = null,
    val message: String,
)

class HealthConnectSync(private val context: Context) {
    fun availability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    suspend fun hasPermissions(): Boolean {
        if (availability() != HealthConnectAvailability.AVAILABLE) return false
        val client = HealthConnectClient.getOrCreate(context)
        val granted = client.permissionController.getGrantedPermissions()
        return granted.contains(getWritePermission(NutritionRecord::class))
    }

    suspend fun writeDailySummary(day: DayLog): HealthSyncResult {
        if (availability() != HealthConnectAvailability.AVAILABLE) {
            return HealthSyncResult(false, message = "Health Connect is not available on this device.")
        }
        if (!hasPermissions()) {
            return HealthSyncResult(false, message = "Write nutrition permission is not granted.")
        }
        return try {
            val client = HealthConnectClient.getOrCreate(context)

            // Delete old record if it exists to avoid duplication
            day.healthConnectRecordId?.let { recordId ->
                if (recordId.isNotBlank()) {
                    try {
                        client.deleteRecords(
                            NutritionRecord::class,
                            recordIdsList = listOf(recordId),
                            clientRecordIdsList = emptyList()
                        )
                    } catch (e: Exception) {
                        // Ignore delete errors
                    }
                }
            }

            // Anchor the record to the local day boundaries, not UTC, so the
            // summary lands on the correct calendar day in Health Connect.
            val zone = ZoneId.systemDefault()
            val date = LocalDate.parse(day.date.toString())
            val startZdt = date.atStartOfDay(zone)
            val endZdt = date.plusDays(1).atStartOfDay(zone).minusSeconds(1)

            val record = NutritionRecord(
                startTime = startZdt.toInstant(),
                endTime = endZdt.toInstant(),
                startZoneOffset = startZdt.offset,
                endZoneOffset = endZdt.offset,
                // day.calories is in kilocalories — use kilocalories(), NOT calories()
                // (the latter would under-report by 1000x).
                energy = Energy.kilocalories(day.calories),
                protein = Mass.grams(day.proteinG),
                totalCarbohydrate = day.carbsG.takeIf { it > 0.0 }?.let { Mass.grams(it) },
                totalFat = day.fatG.takeIf { it > 0.0 }?.let { Mass.grams(it) },
                dietaryFiber = day.fiberG.takeIf { it > 0.0 }?.let { Mass.grams(it) },
                sugar = day.sugarG.takeIf { it > 0.0 }?.let { Mass.grams(it) },
                // Health Connect sodium is a Mass; convert milligrams -> grams.
                sodium = day.sodiumMg.takeIf { it > 0.0 }?.let { Mass.grams(it / 1000.0) },
                name = "Calory Track daily summary",
            )

            val response = client.insertRecords(listOf(record))
            val recordId = response.recordIdsList.firstOrNull()

            HealthSyncResult(
                success = true,
                recordId = recordId,
                message = "Successfully synced daily summary to Health Connect."
            )
        } catch (e: Exception) {
            HealthSyncResult(false, message = "Sync failed: ${e.message}")
        }
    }
}
