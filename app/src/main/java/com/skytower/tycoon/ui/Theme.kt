package com.skytower.tycoon.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

/** Dark Navy cartoon palette matching the reference Idle Tower Tycoon video HUD. */
object TowerColors {
    val NavyDeep = Color(0xFF0E1630)
    val NavyCard = Color(0xFF172347)
    val NavyPanel = Color(0xFF1E2D58)
    val NavyBorder = Color(0xFF334982)
    val Gold = Color(0xFFFFD54A)
    val GoldDark = Color(0xFFD99A00)
    val GemCyan = Color(0xFF29D3FF)
    val Green = Color(0xFF4ADE80)
    val GreenDark = Color(0xFF16A34A)
    val RedAlert = Color(0xFFFF5A5F)
    val PurpleBasement = Color(0xFFB87BFF)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextMuted = Color(0xFFA6B4D6)
    val LockedGray = Color(0xFF4B587C)
}

private val SkyTowerColorScheme = darkColorScheme(
    primary = TowerColors.Gold,
    onPrimary = TowerColors.NavyDeep,
    secondary = TowerColors.GemCyan,
    background = TowerColors.NavyDeep,
    surface = TowerColors.NavyCard,
    onBackground = TowerColors.TextPrimary,
    onSurface = TowerColors.TextPrimary,
    error = TowerColors.RedAlert,
)

@Composable
fun SkyTowerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SkyTowerColorScheme, content = content)
}

/** Formats large coin values cleanly: 500, 4.17K, 1.2M, 3.4B. */
fun formatCompactNumber(value: Double): String {
    val neg = value < 0
    val absVal = abs(value)
    val str = when {
        absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%.2fB", absVal / 1_000_000_000.0).trimTrailingZeros()
        absVal >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", absVal / 1_000_000.0).trimTrailingZeros()
        absVal >= 1_000.0 -> String.format(Locale.US, "%.2fK", absVal / 1_000.0).trimTrailingZeros()
        else -> absVal.toLong().toString()
    }
    return if (neg) "-$str" else str
}

private fun String.trimTrailingZeros(): String {
    if (!contains('.')) return this
    val suffix = last()
    val num = dropLast(1).trimEnd('0').trimEnd('.')
    return "$num$suffix"
}

fun formatDuration(seconds: Double): String {
    val total = ceil(seconds).toLong().coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${s}s"
        else -> "${s}s"
    }
}
