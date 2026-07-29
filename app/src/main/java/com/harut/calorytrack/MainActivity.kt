package com.harut.calorytrack

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.harut.calorytrack.data.AppRepository
import com.harut.calorytrack.data.DatabaseProvider
import com.harut.calorytrack.ui.CaloryTrackApp
import com.harut.calorytrack.ui.FieldJournalTheme
import com.harut.calorytrack.ui.Mono
import com.harut.calorytrack.ui.ScreenHeader

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.NutritionRecord
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val repository = remember { AppRepository(DatabaseProvider.database(this).dao()) }
            val state = remember { AppState(this, repository) }

            val requestPermissionsLauncher = rememberLauncherForActivityResult(
                contract = PermissionController.createRequestPermissionResultContract()
            ) { grantedPermissions ->
                if (grantedPermissions.contains(HealthPermission.getWritePermission(NutritionRecord::class))) {
                    state.hasHealthConnectPermissions = true
                    state.toast = "Health Connect permission granted!"
                } else {
                    state.hasHealthConnectPermissions = false
                    state.toast = "Health Connect permission denied."
                }
            }

            state.onRequestPermissions = {
                requestPermissionsLauncher.launch(
                    setOf(HealthPermission.getWritePermission(NutritionRecord::class))
                )
            }

            val ioScope = rememberCoroutineScope()

            val exportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                ioScope.launch {
                    try {
                        val json = state.buildBackupJson()
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: run { state.toast = "Could not open file for writing."; return@launch }
                        state.toast = "Backup exported."
                    } catch (e: Exception) {
                        state.toast = "Export failed: ${e.message}"
                    }
                }
            }

            val importLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                ioScope.launch {
                    try {
                        val json = contentResolver.openInputStream(uri)?.use { input ->
                            input.readBytes().toString(Charsets.UTF_8)
                        } ?: run { state.toast = "Could not open file for reading."; return@launch }
                        state.restoreBackupJson(json)
                    } catch (e: Exception) {
                        state.toast = "Import failed: ${e.message}"
                    }
                }
            }

            state.onExportBackup = {
                val today = java.time.LocalDate.now()
                exportLauncher.launch("calory-track-backup-$today.json")
            }
            state.onImportBackup = {
                importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
            }

            state.onShareFile = { fileName, content ->
                try {
                    val dir = java.io.File(cacheDir, "share").apply { mkdirs() }
                    val file = java.io.File(dir, fileName)
                    file.writeText(content)
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        this, "$packageName.fileprovider", file,
                    )
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        putExtra(android.content.Intent.EXTRA_TITLE, fileName)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(android.content.Intent.createChooser(send, "Share journal"))
                } catch (e: Exception) {
                    state.toast = "Share failed: ${e.message}"
                }
            }

            FieldJournalTheme {
                CaloryTrackApp(state)
            }
        }
    }
}

class HealthConnectRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FieldJournalTheme {
                Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.Center) {
                    ScreenHeader("Health Connect", "Why", "sync?")
                    Mono("Reviewed daily totals can be written to Health Connect on this phone. The app writes one daily nutrition summary only; it does not write raw JSON or individual meal notes.", size = 13)
                }
            }
        }
    }
}
