package com.harut.calorytrack.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harut.calorytrack.AppState
import com.harut.calorytrack.data.ShareDepth
import com.harut.calorytrack.data.ShareRange

@Composable
fun ShareScreen(state: AppState) {
    val c = LocalFjColors.current
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenHeader(
                eyebrow = "Export · for LLMs",
                titleItalic = "Share",
                title = "journal",
                right = { StatusTag("MARKDOWN", kind = "accent") },
                meta = "copies, or shares a .md file",
            )

            SectionRule("RANGE")
            Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
                HairlineButton("TODAY", Modifier.weight(1f), primary = state.shareRange == ShareRange.TODAY) {
                    state.shareRange = ShareRange.TODAY
                }
                HairlineButton("7 DAYS", Modifier.weight(1f), primary = state.shareRange == ShareRange.LAST_7) {
                    state.shareRange = ShareRange.LAST_7
                }
                HairlineButton("ALL", Modifier.weight(1f), primary = state.shareRange == ShareRange.ALL) {
                    state.shareRange = ShareRange.ALL
                }
            }

            SectionRule("DETAIL")
            Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
                HairlineButton("MINIMAL", Modifier.weight(1f), primary = state.shareDepth == ShareDepth.MINIMAL) {
                    state.shareDepth = ShareDepth.MINIMAL
                }
                HairlineButton("FULL", Modifier.weight(1f), primary = state.shareDepth == ShareDepth.FULL) {
                    state.shareDepth = ShareDepth.FULL
                }
            }
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Mono(
                    if (state.shareDepth == ShareDepth.MINIMAL)
                        "MINIMAL · daily calories & protein vs target, plus averages."
                    else
                        "FULL · the above plus every meal, item, quantity and prep note.",
                    color = c.fgDim, size = 10,
                )
                Mono("Small exports copy to the clipboard; large ones share as a .md file.", color = c.fgFaint, size = 9)
            }
        }

        Row(Modifier.fillMaxWidth().border(BorderStroke(1.dp, c.line))) {
            HairlineButton("CANCEL", Modifier.weight(0.8f)) { state.showingShare = false }
            HairlineButton("↳ SHARE", Modifier.weight(2.0f), primary = true) {
                state.share(state.shareRange, state.shareDepth)
            }
        }
    }
}
