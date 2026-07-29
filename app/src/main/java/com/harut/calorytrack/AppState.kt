package com.harut.calorytrack

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.harut.calorytrack.data.AppRepository
import com.harut.calorytrack.data.BackupPayload
import com.harut.calorytrack.data.CALORY_TRACK_LLM_PROMPT
import com.harut.calorytrack.data.ImportParser
import com.harut.calorytrack.data.ImportResult
import com.harut.calorytrack.data.ShareDepth
import com.harut.calorytrack.data.ShareExportBuilder
import com.harut.calorytrack.data.ShareRange
import com.harut.calorytrack.health.HealthConnectSync
import com.harut.calorytrack.model.DayLog
import com.harut.calorytrack.model.DayStatus
import com.harut.calorytrack.model.DayType
import com.harut.calorytrack.model.ImportPreview
import com.harut.calorytrack.model.MealEntry
import com.harut.calorytrack.model.MealSource
import com.harut.calorytrack.model.MealType
import com.harut.calorytrack.model.FoodItem
import com.harut.calorytrack.model.WeekDaySummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

enum class Tab { TODAY, ADD, WEEK, SETTINGS }
enum class AddMode { PASTE, MANUAL }

class AppState(val context: Context, private val repository: AppRepository? = null) {
    private val parser = ImportParser()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val backupJson = Json { prettyPrint = true; ignoreUnknownKeys = true }

    // Health Connect Sync Integration
    val healthSync = HealthConnectSync(context)
    var healthConnectAvailability by mutableStateOf(healthSync.availability())
    var hasHealthConnectPermissions by mutableStateOf(false)
    var onRequestPermissions by mutableStateOf<(() -> Unit)?>(null)

    // SAF backup hooks — wired by MainActivity, which owns the document launchers.
    var onExportBackup by mutableStateOf<(() -> Unit)?>(null)
    var onImportBackup by mutableStateOf<(() -> Unit)?>(null)
    // Share-as-file hook — wired by MainActivity (writes a cache file + opens the share sheet).
    var onShareFile by mutableStateOf<((fileName: String, content: String) -> Unit)?>(null)

    // Share/Export overlay state.
    var showingShare by mutableStateOf(false)
    var shareRange by mutableStateOf(ShareRange.LAST_7)
    var shareDepth by mutableStateOf(ShareDepth.MINIMAL)

    var selectedTab by mutableStateOf(Tab.TODAY)
    var currentDate by mutableStateOf(Clock.System.todayIn(TimeZone.currentSystemDefault()))
    var showingReview by mutableStateOf(false)
    var reviewConfirmed by mutableStateOf(false)
    var importText by mutableStateOf("")
    var importPreview by mutableStateOf<ImportPreview?>(null)
    var importError by mutableStateOf<String?>(null)
    var addMode by mutableStateOf(AddMode.PASTE)
    var toast by mutableStateOf<String?>(null)

    // Manual Meal Entry State
    var manualSource by mutableStateOf(MealSource.MANUAL)
    var manualMealType by mutableStateOf(MealType.BREAKFAST)
    var manualName by mutableStateOf("")
    var manualCalories by mutableStateOf("")
    var manualProtein by mutableStateOf("")
    var manualCarbs by mutableStateOf("")
    var manualFat by mutableStateOf("")
    var manualFiber by mutableStateOf("")
    var manualSugar by mutableStateOf("")
    var manualAddedSugar by mutableStateOf("")
    var manualSodium by mutableStateOf("")
    var editingFoodItem by mutableStateOf<FoodItem?>(null)
    var editingFoodItemDate by mutableStateOf<LocalDate?>(null)

    // Behavior Settings Toggles
    var autoValidateOnPaste by mutableStateOf(true)
    var showLlmConfidence by mutableStateOf(true)

    var streak by mutableStateOf(0)
    // Start from a clean empty day so we never flash placeholder sample meals
    // before Room loads. The repository overwrites these in init {}.
    var day by mutableStateOf(emptyDay(currentDate))
    var reference by mutableStateOf(AppRepository.defaultReference)
    var weekSummaries by mutableStateOf<List<WeekDaySummary>>(emptyList())

    val week: List<WeekDaySummary> get() = weekSummaries

    init {
        repository?.let { repo ->
            scope.launch {
                repo.initializeDefaultsIfNeeded()
                try {
                    repo.pruneEmptyDraftDays(currentDate)
                } catch (_: Exception) {
                    // Non-destructive cleanup must never block launch.
                }
                reference = repo.getReference()
                reloadDayAndWeek()
                checkPermissions()
                autoBackupIfNeeded()
            }
        }
    }

    fun checkPermissions() {
        scope.launch {
            hasHealthConnectPermissions = healthSync.hasPermissions()
        }
    }

    /** The dietitian prompt with the active entry date injected so the LLM emits the right "date". */
    val llmPrompt: String
        get() = CALORY_TRACK_LLM_PROMPT +
            "\n\n### CONTEXT\nThe user's active entry date is $currentDate. " +
            "Use \"$currentDate\" as the \"date\" field unless the user clearly describes a different day."

    fun changeDate(newDate: LocalDate) {
        currentDate = newDate
        repository?.let { repo ->
            scope.launch {
                reloadDayAndWeek()
            }
        }
    }

    fun navigateDays(days: Int) {
        changeDate(currentDate + DatePeriod(days = days))
    }

    fun validateImport(isAuto: Boolean = false) {
        if (importText.isBlank()) {
            importError = null
            importPreview = null
            return
        }
        when (val result = parser.parse(importText)) {
            is ImportResult.Error -> {
                importError = result.message
                importPreview = null
                if (!isAuto) {
                    toast = result.message
                }
            }
            is ImportResult.Success -> {
                importError = null
                importPreview = result.preview
                if (!isAuto) {
                    toast = "JSON validated."
                }
            }
        }
    }

    fun useActiveDayDateInImport() {
        val preview = importPreview ?: return
        importPreview = preview.copy(
            date = currentDate,
            meals = preview.meals.map { it.copy(date = currentDate) },
        )
        toast = "Imported date aligned with active day date (${currentDate})."
    }

    fun saveImport() {
        val preview = importPreview ?: return
        addMeals(preview.meals)
        toast = if (preview.meals.size == 1) "Imported meal saved." else "Imported ${preview.meals.size} meals saved."
        importText = ""
        importPreview = null
        importError = null
        selectedTab = Tab.TODAY
    }

    fun addMeal(meal: MealEntry) = addMeals(listOf(meal))

    fun addMeals(meals: List<MealEntry>) {
        if (meals.isEmpty()) return
        val repo = repository
        if (repo != null) {
            scope.launch {
                meals.forEach { repo.saveMeal(it.copy(date = currentDate)) }
                reloadDayAndWeek()
            }
            return
        }
        val nextStatus = if (day.status == DayStatus.SYNCED) DayStatus.REVIEWED_NEEDS_RESYNC else day.status
        day = day.copy(meals = day.meals + meals.map { it.copy(date = currentDate) }, status = nextStatus)
        weekSummaries = weekSummaries.dropLast(1) + WeekDaySummary(day.date, day.dayType, day.status, day.calories, day.proteinG)
    }

    fun deleteMeal(meal: MealEntry) {
        val repo = repository
        if (repo != null) {
            scope.launch {
                repo.deleteMeal(meal.id, meal.date)
                reloadDayAndWeek()
                toast = "Deleted ${meal.mealName}."
            }
            return
        }
        day = day.copy(meals = day.meals.filterNot { it.id == meal.id })
    }

    fun addManualMeal(): Boolean {
        val calories = manualCalories.toDoubleOrNull()
        val protein = manualProtein.toDoubleOrNull()
        val carbs = manualCarbs.toDoubleOrNull()
        val fat = manualFat.toDoubleOrNull()
        val fiber = manualFiber.toDoubleOrNull()
        val sugar = manualSugar.toDoubleOrNull()
        val addedSugar = manualAddedSugar.toDoubleOrNull()
        val sodium = manualSodium.toDoubleOrNull()

        if (manualName.isBlank() || calories == null || calories < 0.0) {
            toast = "Enter a valid name and calories."
            return false
        }
        if (protein != null && protein < 0.0) {
            toast = "Protein must be non-negative."
            return false
        }
        if (carbs != null && carbs < 0.0) {
            toast = "Carbs must be non-negative."
            return false
        }
        if (fat != null && fat < 0.0) {
            toast = "Fat must be non-negative."
            return false
        }
        if (fiber != null && fiber < 0.0) {
            toast = "Fiber must be non-negative."
            return false
        }
        if (sugar != null && sugar < 0.0) {
            toast = "Sugar must be non-negative."
            return false
        }
        if (addedSugar != null && addedSugar < 0.0) {
            toast = "Added sugar must be non-negative."
            return false
        }
        if (sodium != null && sodium < 0.0) {
            toast = "Sodium must be non-negative."
            return false
        }

        val edited = editingFoodItem
        val item = FoodItem(
            name = manualName.trim(),
            calories = calories,
            proteinG = protein,
            carbsG = carbs,
            fatG = fat,
            fiberG = fiber,
            sugarG = sugar,
            addedSugarG = addedSugar,
            sodiumMg = sodium,
            id = edited?.id ?: 0,
        )
        if (edited != null) {
            val repo = repository
            val date = editingFoodItemDate ?: currentDate
            if (repo != null) {
                scope.launch {
                    repo.updateFoodItem(item, date)
                    clearManualForm()
                    reloadDayAndWeek()
                    selectedTab = Tab.TODAY
                    toast = "Updated ${item.name}."
                }
            } else {
                day = day.copy(
                    meals = day.meals.map { meal ->
                        meal.copy(items = meal.items.map { existing -> if (existing.id == edited.id) item else existing })
                    }
                )
                clearManualForm()
                selectedTab = Tab.TODAY
                toast = "Updated ${item.name}."
            }
            return true
        }

        addMeal(
            MealEntry(
                id = System.currentTimeMillis(),
                date = currentDate,
                mealType = manualMealType,
                mealName = item.name,
                source = manualSource,
                items = listOf(item),
            )
        )
        clearManualForm()
        toast = "Manual item saved."
        selectedTab = Tab.TODAY
        return true
    }

    fun startEditFoodItem(item: FoodItem, date: LocalDate = currentDate) {
        editingFoodItem = item
        editingFoodItemDate = date
        manualName = item.name
        manualCalories = item.calories.cleanInput()
        manualProtein = item.proteinG.cleanInput()
        manualCarbs = item.carbsG.cleanInput()
        manualFat = item.fatG.cleanInput()
        manualFiber = item.fiberG.cleanInput()
        manualSugar = item.sugarG.cleanInput()
        manualAddedSugar = item.addedSugarG.cleanInput()
        manualSodium = item.sodiumMg.cleanInput()
        addMode = AddMode.MANUAL
        selectedTab = Tab.ADD
    }

    fun cancelManualEdit() {
        clearManualForm()
        selectedTab = Tab.TODAY
    }

    fun duplicateMeal(meal: MealEntry) {
        addMeal(
            meal.copy(
                id = 0,
                date = currentDate,
                mealName = "${meal.mealName} copy",
                items = meal.items.map { it.copy(id = 0) },
            )
        )
        toast = "Duplicated ${meal.mealName}."
    }

    fun markReviewed() {
        day = day.copy(status = DayStatus.REVIEWED)
        reviewConfirmed = true
        repository?.let { repo ->
            scope.launch {
                repo.markDayStatus(day.date, DayStatus.REVIEWED, null)
                reloadDayAndWeek()
            }
        }
    }

    fun syncReviewedDay() {
        syncDay(requireReview = true)
    }

    fun syncDayDirectly() {
        syncDay(requireReview = false)
    }

    private fun syncDay(requireReview: Boolean) {
        if (requireReview && !(reviewConfirmed || day.status == DayStatus.REVIEWED || day.status == DayStatus.REVIEWED_NEEDS_RESYNC)) {
            toast = "Mark the day reviewed before syncing."
            return
        }
        if (day.meals.isEmpty()) {
            toast = "Nothing to sync — this day has no meals."
            return
        }
        scope.launch {
            val syncResult = healthSync.writeDailySummary(day)
            if (syncResult.success) {
                day = day.copy(status = DayStatus.SYNCED)
                toast = "Synced daily summary to Health Connect."
                repository?.let { repo ->
                    repo.markDayStatus(day.date, DayStatus.SYNCED, syncResult.recordId)
                    reloadDayAndWeek()
                }
            } else {
                // Do NOT mark the day SYNCED — it never reached Health Connect.
                // Leave it REVIEWED so the user can retry.
                toast = "Health Connect sync failed: ${syncResult.message}"
            }
        }
    }

    /** Update the soft reference. 0 hides that line. Passing null leaves a field unchanged. */
    fun setReference(calories: Int? = null, proteinG: Int? = null) {
        val updated = reference.copy(
            calories = (calories ?: reference.calories).coerceAtLeast(0),
            proteinG = (proteinG ?: reference.proteinG).coerceAtLeast(0),
        )
        reference = updated
        repository?.let { repo ->
            scope.launch { repo.updateReference(updated) }
        }
    }

    /**
     * Build a Markdown export of the chosen range/depth and deliver it "smart": small
     * output is copied to the clipboard; large output is written to a file and handed to
     * the Android share sheet (for pasting/attaching into an LLM chat).
     */
    fun share(range: ShareRange, depth: ShareDepth) {
        val repo = repository ?: run { toast = "Sharing is unavailable on this build."; return }
        scope.launch {
            val days = repo.getLoggedDays(range, currentDate)
            if (days.isEmpty()) {
                toast = "No logged days to share in this range."
                return@launch
            }
            val label = shareRangeLabel(days.first().date, days.last().date)
            val md = ShareExportBuilder.build(days, reference, depth, label)
            showingShare = false
            if (md.length <= SHARE_CLIPBOARD_LIMIT) {
                copyToClipboard(md)
                toast = "Copied ${md.length} chars to clipboard."
            } else {
                val launch = onShareFile
                if (launch == null) {
                    copyToClipboard(md)
                    toast = "Copied ${md.length} chars (file share unavailable)."
                } else {
                    val slug = when (range) {
                        ShareRange.TODAY -> "today"
                        ShareRange.LAST_7 -> "7days"
                        ShareRange.ALL -> "all"
                    }
                    launch("calory-journal-$slug-$currentDate.md", md)
                    toast = "Sharing ${md.length}-char journal as .md…"
                }
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Calory Track journal", text))
    }

    private fun shareRangeLabel(start: LocalDate, end: LocalDate): String {
        fun fmt(d: LocalDate): String {
            val m = d.month.name.take(3).lowercase().replaceFirstChar { it.titlecase() }
            return "$m ${d.dayOfMonth}"
        }
        return if (start == end) "${fmt(start)}, ${end.year}" else "${fmt(start)}–${fmt(end)}, ${end.year}"
    }

    fun exportBackup() {
        if (repository == null) return
        val launch = onExportBackup
        if (launch == null) {
            toast = "Backup is unavailable on this build."
            return
        }
        launch()
    }

    fun importBackup() {
        if (repository == null) return
        val launch = onImportBackup
        if (launch == null) {
            toast = "Backup is unavailable on this build."
            return
        }
        launch()
    }

    /** Serialize the whole local database to a backup JSON string. */
    suspend fun buildBackupJson(): String {
        val repo = repository ?: error("No repository")
        return backupJson.encodeToString(BackupPayload.serializer(), repo.getBackupData())
    }

    /** Replace all local data with the contents of a backup JSON string. */
    suspend fun restoreBackupJson(jsonStr: String) {
        val repo = repository ?: return
        val backup = backupJson.decodeFromString(BackupPayload.serializer(), jsonStr)
        backup.validationError()?.let {
            toast = "Import rejected: $it"
            return
        }
        writeBackupFile(prefix = "calory-track-before-restore")
        repo.restoreBackup(backup)
        reloadDayAndWeek()
        toast = "Backup restored."
    }

    fun wipeLocalData(confirmation: String) {
        if (confirmation != "CLEAR") {
            toast = "Type CLEAR to confirm."
            return
        }
        val repo = repository ?: return
        scope.launch {
            try {
                repo.wipeDatabase()
                repo.initializeDefaultsIfNeeded()
                reloadDayAndWeek()
                toast = "All local data wiped."
            } catch (e: Exception) {
                toast = "Failed to wipe data: ${e.message}"
            }
        }
    }

    /**
     * Best-effort safety net: once per day, on launch, write a full backup JSON to
     * the app's own storage (Android/data/<pkg>/files/backups). Keeps the last 7.
     * This is separate from the user's manual Export — it needs no file picker and
     * no permission, and guards against accidental data loss between manual backups.
     */
    private suspend fun autoBackupIfNeeded() {
        val repo = repository ?: return
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
        val prefs = context.getSharedPreferences("calory_track_prefs", Context.MODE_PRIVATE)
        if (prefs.getString("last_auto_backup_date", null) == today) return
        try {
            writeBackupFile(prefix = "calory-track-auto-$today")
            prefs.edit().putString("last_auto_backup_date", today).apply()
            val dir = (context.getExternalFilesDir(null) ?: context.filesDir).resolve("backups")
            dir.listFiles { f -> f.name.startsWith("calory-track-auto-") }
                ?.sortedByDescending { it.name }
                ?.drop(7)
                ?.forEach { it.delete() }
        } catch (_: Exception) {
            // Auto-backup is best-effort; never crash the app over it.
        }
    }

    private suspend fun writeBackupFile(prefix: String) {
        val repo = repository ?: return
        val json = backupJson.encodeToString(BackupPayload.serializer(), repo.getBackupData())
        val dir = (context.getExternalFilesDir(null) ?: context.filesDir).resolve("backups")
        if (!dir.exists()) dir.mkdirs()
        val safePrefix = prefix.replace(Regex("[^A-Za-z0-9._-]"), "-")
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val name = if (Regex("\\d{4}-\\d{2}-\\d{2}$").containsMatchIn(safePrefix)) "$safePrefix.json" else "$safePrefix-$stamp.json"
        dir.resolve(name).writeText(json)
    }

    private fun clearManualForm() {
        editingFoodItem = null
        editingFoodItemDate = null
        manualSource = MealSource.MANUAL
        manualName = ""
        manualCalories = ""
        manualProtein = ""
        manualCarbs = ""
        manualFat = ""
        manualFiber = ""
        manualSugar = ""
        manualAddedSugar = ""
        manualSodium = ""
    }

    private suspend fun reloadDayAndWeek() {
        val repo = repository ?: return
        day = repo.getDay(currentDate)
        weekSummaries = repo.getWeek(currentDate + DatePeriod(days = -6))
        streak = repo.getStreak(currentDate)
        // reviewConfirmed is per-day: derive it from the loaded day's status so
        // the review checkbox doesn't leak a "confirmed" state across dates.
        reviewConfirmed = day.status == DayStatus.REVIEWED || day.status == DayStatus.SYNCED
    }
}

val LLM_PROMPT = CALORY_TRACK_LLM_PROMPT

// Outputs at or under this many characters are copied to the clipboard; larger
// exports are shared as a .md file instead.
private const val SHARE_CLIPBOARD_LIMIT = 4000

private fun emptyDay(date: LocalDate) = DayLog(
    date = date,
    entryNumber = 1,
    dayType = DayType.GYM,
    status = DayStatus.DRAFT,
    meals = emptyList(),
)

private fun Double?.cleanInput(): String {
    if (this == null) return ""
    return if (this % 1.0 == 0.0) toInt().toString() else toString()
}
