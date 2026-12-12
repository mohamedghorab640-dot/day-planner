package com.mohamed.dayplanner.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * Colours matching the web trial version Mohamed tried and liked:
 * dark teal background, slightly lighter teal cards, cream text and an
 * orange-yellow accent for the selected / active elements.
 */
object DayColors {
    /** Page background — dark teal. */
    val Bg = Color(0xFF0A2E2A)

    /** Main card background. */
    val Card = Color(0xFF123B36)

    /** Inner card / unselected button background. */
    val CardLight = Color(0xFF17453F)

    /** Even lighter teal, for fields inside a card. */
    val Field = Color(0xFF1D4F47)

    /** Orange-yellow accent (selected day, selected ringtone, save). */
    val Accent = Color(0xFFF6A21C)

    /** Dark text that sits on the orange accent. */
    val OnAccent = Color(0xFF2A1A00)

    /** Main cream/white text. */
    val Cream = Color(0xFFFFF6E8)

    /** Secondary, muted text. */
    val Muted = Color(0xFFB9CFC9)

    /** Soft red for conflicts and delete. */
    val Danger = Color(0xFFFF7A6B)

    /** Dark red-brown tint behind a conflicting item. */
    val DangerCard = Color(0xFF4A2A26)
}

private val DayColorScheme = darkColorScheme(
    primary = DayColors.Accent,
    onPrimary = DayColors.OnAccent,
    primaryContainer = DayColors.CardLight,
    onPrimaryContainer = DayColors.Cream,
    secondary = DayColors.Muted,
    onSecondary = DayColors.Bg,
    background = DayColors.Bg,
    onBackground = DayColors.Cream,
    surface = DayColors.Card,
    onSurface = DayColors.Cream,
    surfaceVariant = DayColors.CardLight,
    onSurfaceVariant = DayColors.Muted,
    outline = DayColors.Field,
    error = DayColors.Danger,
    onError = DayColors.Bg,
    errorContainer = DayColors.DangerCard,
    onErrorContainer = DayColors.Cream
)

/** App theme: dark teal like the web version, forced RTL for Arabic. */
@Composable
fun Theme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = DayColorScheme, content = content)
    }
}
