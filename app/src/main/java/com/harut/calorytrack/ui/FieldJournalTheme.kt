package com.harut.calorytrack.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harut.calorytrack.model.DayStatus

data class FjColors(
    val bg: Color,
    val panel: Color,
    val panelStrong: Color,
    val fg: Color,
    val fgDim: Color,
    val fgFaint: Color,
    val line: Color,
    val lineDim: Color,
    val lineFaint: Color,
    val accent: Color,
    val accentInk: Color,
    val accentSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val ok: Color,
    val okSoft: Color,
    val info: Color,
    val infoSoft: Color,
)

val LightJournal = FjColors(
    bg = Color(0xFFF2EEE3),
    panel = Color(0xFFEBE6D7),
    panelStrong = Color(0xFFE2DCC8),
    fg = Color(0xFF15110A),
    fgDim = Color(0xFF5A5345),
    fgFaint = Color(0xFF8A8273),
    line = Color(0xFF15110A),
    lineDim = Color(0x2915110A),
    lineFaint = Color(0x1415110A),
    accent = Color(0xFF1F4D26),
    accentInk = Color.White,
    accentSoft = Color(0xFFD8E6CA),
    warn = Color(0xFFA2350F),
    warnSoft = Color(0xFFF1DBC9),
    ok = Color(0xFF1F4D26),
    okSoft = Color(0xFFD8E6CA),
    info = Color(0xFF1F3F70),
    infoSoft = Color(0xFFD6DDE7),
)

val DarkJournal = FjColors(
    bg = Color(0xFF0C0B07),
    panel = Color(0xFF15140E),
    panelStrong = Color(0xFF1E1C13),
    fg = Color(0xFFEDE7D2),
    fgDim = Color(0xFF9A9281),
    fgFaint = Color(0xFF5E5849),
    line = Color(0xFFEDE7D2),
    lineDim = Color(0x33EDE7D2),
    lineFaint = Color(0x14EDE7D2),
    accent = Color(0xFFCFE85A),
    accentInk = Color(0xFF1A1A0A),
    accentSoft = Color(0xFF2B331A),
    warn = Color(0xFFFF7E48),
    warnSoft = Color(0xFF3A2014),
    ok = Color(0xFFCFE85A),
    okSoft = Color(0xFF2B331A),
    info = Color(0xFF9FB6E0),
    infoSoft = Color(0xFF1B2336),
)

val LocalFjColors = staticCompositionLocalOf { LightJournal }

object FjType {
    val serif = FontFamily.Serif
    val sans = FontFamily.SansSerif
    val mono = FontFamily.Monospace
}

@Composable
fun FieldJournalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkJournal else LightJournal
    androidx.compose.runtime.CompositionLocalProvider(LocalFjColors provides colors) {
        MaterialTheme {
            Surface(color = colors.bg, contentColor = colors.fg) {
                content()
            }
        }
    }
}

@Composable
fun SectionRule(label: String, right: String? = null) {
    val c = LocalFjColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.panel)
            .border(BorderStroke(1.dp, c.lineDim))
            .padding(horizontal = 18.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mono(label, color = c.fgDim, size = 10, weight = FontWeight.SemiBold)
        if (right != null) Mono(right, color = c.fgFaint, size = 9)
    }
}

@Composable
fun ScreenHeader(
    eyebrow: String,
    titleItalic: String,
    title: String,
    right: @Composable (() -> Unit)? = null,
    meta: String? = null,
) {
    val c = LocalFjColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(BorderStroke(1.dp, c.line))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Mono(eyebrow.uppercase(), color = c.fgDim, size = 10, weight = FontWeight.SemiBold)
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(titleItalic)
                        append(" ")
                    }
                    append(title)
                },
                style = TextStyle(
                    fontFamily = FjType.serif,
                    fontSize = 32.sp,
                    color = c.fg,
                    lineHeight = 34.sp,
                ),
                softWrap = true,
            )
            if (meta != null) Mono(meta, color = c.fgFaint, size = 10)
        }
        if (right != null) right()
    }
}

@Composable
fun StatusTag(label: String, status: DayStatus? = null, kind: String? = null) {
    val c = LocalFjColors.current
    val color = when {
        kind == "ok" || status == DayStatus.SYNCED -> c.ok
        kind == "info" || status == DayStatus.REVIEWED -> c.info
        else -> c.warn
    }
    Text(
        text = label,
        color = color,
        fontFamily = FjType.mono,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .border(BorderStroke(1.dp, color))
            .padding(horizontal = 9.dp, vertical = 5.dp),
    )
}

@Composable
fun Mono(
    text: String,
    color: Color = LocalFjColors.current.fg,
    size: Int = 10,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    Text(
        text,
        modifier = modifier,
        color = color,
        fontFamily = FjType.mono,
        fontSize = size.sp,
        fontWeight = weight,
        maxLines = maxLines,
        overflow = overflow,
    )
}

@Composable
fun SerifNumber(text: String, color: Color = LocalFjColors.current.fg, size: Int = 24, italic: Boolean = false) {
    Text(
        text = text,
        color = color,
        fontFamily = FjType.serif,
        fontSize = size.sp,
        lineHeight = (size * 0.95).sp,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    )
}

@Composable
fun HairlineButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit = {},
) {
    val c = LocalFjColors.current
    val bg = if (primary && enabled) c.accent else Color.Transparent
    val fg = when {
        primary && enabled -> c.accentInk
        danger -> c.warn
        enabled -> c.fg
        else -> c.fgFaint
    }
    Box(
        modifier = modifier
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Mono(text, color = fg, size = 10, weight = FontWeight.Bold)
    }
}

@Composable
fun ProgressLine(progress: Float, color: Color = LocalFjColors.current.fg) {
    val c = LocalFjColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(c.lineFaint),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(6.dp)
                .background(color),
        )
    }
}

@Composable
fun DividerLine() {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(LocalFjColors.current.lineFaint))
}

@Composable
fun RowDivider() {
    Spacer(Modifier.width(1.dp).height(999.dp).background(LocalFjColors.current.lineDim))
}
