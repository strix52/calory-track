package com.harut.calorytrack.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harut.calorytrack.AppState

@Composable
fun SettingsScreen(state: AppState) {
    val c = LocalFjColors.current
    var showWipeDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var wipeConfirmationText by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }

    if (showWipeDialog) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showWipeDialog = false }) {
            Column(
                Modifier
                    .background(c.bg)
                    .border(BorderStroke(1.5.dp, c.line))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Mono("WIPE ALL LOCAL DATA", color = c.warn, size = 11, weight = FontWeight.Bold)
                androidx.compose.material3.Text(
                    "This will delete all daily logs and target overrides. This action is permanent and cannot be undone.",
                    color = c.fgDim,
                    fontFamily = FjType.sans,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Mono("TYPE 'CLEAR' TO CONFIRM:", color = c.fgFaint, size = 10)
                BasicTextField(
                    value = wipeConfirmationText,
                    onValueChange = { wipeConfirmationText = it },
                    textStyle = TextStyle(fontFamily = FjType.mono, fontSize = 14.sp, color = c.fg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(c.panel)
                        .border(BorderStroke(1.dp, c.line))
                        .padding(10.dp),
                )
                Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
                    HairlineButton("CANCEL", Modifier.weight(1f)) {
                        showWipeDialog = false
                        wipeConfirmationText = ""
                    }
                    HairlineButton("CONFIRM WIPE", Modifier.weight(1.2f), danger = true, enabled = wipeConfirmationText == "CLEAR") {
                        state.wipeLocalData("CLEAR")
                        showWipeDialog = false
                        wipeConfirmationText = ""
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Personal food journal", "Set", "up", right = { Mono("personal use", color = c.fgDim, size = 10, weight = FontWeight.Bold) })

        SectionRule("DAILY REFERENCE · OPTIONAL", "soft guide, not a limit · 0 to hide")
        FieldJournalInput("Calorie reference (kcal)", state.reference.calories.toString()) { value ->
            value.toIntOrNull()?.let { if (it >= 0) state.setReference(calories = it) }
        }
        FieldJournalInput("Protein goal (g)", state.reference.proteinG.toString()) { value ->
            value.toIntOrNull()?.let { if (it >= 0) state.setReference(proteinG = it) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
            Mono(
                "These are just a glance-reference. The app tracks what you eat — it won't warn you for going over.",
                color = c.fgFaint, size = 10,
            )
        }
        Spacer(Modifier.height(8.dp))

        SectionRule("HEALTH CONNECT", "android system sync")
        Column(Modifier.padding(18.dp).background(c.panel).padding(14.dp)) {
            val hasPerms = state.hasHealthConnectPermissions
            val statusColor = if (hasPerms) c.ok else c.warn
            val statusText = if (hasPerms) "● CONNECTED" else "○ NOT AUTHORIZED"
            Mono(statusText, color = statusColor, size = 10, weight = FontWeight.Bold)
            androidx.compose.material3.Text("Health Connect optional daily summary sync", color = c.fg, fontFamily = FjType.sans, fontSize = 13.sp)
            DividerLine()
            Mono("Total calories · Protein", color = c.fgDim, size = 10)
        }
        Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
            val hasPerms = state.hasHealthConnectPermissions
            val syncLabel = if (hasPerms) "↳ SYNC NOW" else "↳ AUTHORIZE"
            HairlineButton(syncLabel, Modifier.weight(1.4f), primary = true) {
                if (hasPerms) {
                    state.syncReviewedDay()
                } else {
                    state.onRequestPermissions?.invoke()
                }
            }
            HairlineButton("RE-AUTH", Modifier.weight(1f)) {
                state.onRequestPermissions?.invoke()
            }
            HairlineButton("DISCONNECT", Modifier.weight(1f), danger = true) {
                state.toast = "To disconnect, please revoke permissions in Android App Info -> Permissions -> Health Connect."
            }
        }
        AssumptionRow("Review is optional. Home SYNC confirms and writes the current day directly; Review gives you the full check first.")

        SectionRule("BEHAVIOR")
        SettingRow("Auto-validate JSON on paste", if (state.autoValidateOnPaste) "ON" else "OFF", "") {
            state.autoValidateOnPaste = !state.autoValidateOnPaste
        }
        SettingRow("Show LLM confidence per item", if (state.showLlmConfidence) "ON" else "OFF", "") {
            state.showLlmConfidence = !state.showLlmConfidence
        }

        SectionRule("SHARE / EXPORT", "for LLMs · copy or .md")
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { state.showingShare = true }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Mono("SHARE JOURNAL", color = c.fg, size = 12, weight = FontWeight.Medium)
            Mono("SHARE →", color = c.fgDim, size = 11, weight = FontWeight.Bold)
        }
        DividerLine()

        SectionRule("DATA", "backup and restore")
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { state.exportBackup() }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Mono("EXPORT BACKUP", color = c.fg, size = 12, weight = FontWeight.Medium)
            Mono("EXPORT →", color = c.fgDim, size = 11, weight = FontWeight.Bold)
        }
        DividerLine()
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { state.importBackup() }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Mono("IMPORT BACKUP", color = c.fg, size = 12, weight = FontWeight.Medium)
            Mono("IMPORT →", color = c.fgDim, size = 11, weight = FontWeight.Bold)
        }
        DividerLine()
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { showWipeDialog = true }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Mono("CLEAR ALL LOCAL DATA", color = c.warn, size = 12, weight = FontWeight.Medium)
            Mono("WIPE →", color = c.warn, size = 11, weight = FontWeight.Bold)
        }
        DividerLine()

        Column(Modifier.padding(18.dp).border(BorderStroke(1.dp, c.line)).padding(14.dp)) {
            Mono("WHY HEALTH CONNECT?", color = c.fg, size = 10, weight = FontWeight.Bold)
            androidx.compose.material3.Text("Reviewed daily totals can be written to Health Connect as one nutrition summary. Individual meal notes and imported JSON stay in this journal unless you export or copy them yourself.", color = c.fgDim, fontFamily = FjType.sans, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
fun SettingRow(label: String, value: String, suffix: String, onClick: (() -> Unit)? = null) {
    val c = LocalFjColors.current
    val modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Text(label, color = c.fg, fontFamily = FjType.sans, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SerifNumber(value, color = c.fg, size = 22)
            if (suffix.isNotBlank()) Mono(suffix, color = c.fgDim, size = 10)
        }
    }
    DividerLine()
}
