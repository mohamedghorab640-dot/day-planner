package com.mohamed.dayplanner.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * Colours of the «مواعيدي» design Mohamed tried in the web version and
 * approved: a deep indigo-to-violet gradient header, a light lavender
 * body, white rounded cards and purple accents.
 *
 * The old DayColors names are kept (Bg/Card/Cream/…) with the new values,
 * so the alarm screen and permission cards follow the same design
 * without a separate palette.
 */
object DayColors {
    /** Page background — light lavender. */
    val Bg = Color(0xFFF4F2FB)

    /** Main card background — white. */
    val Card = Color(0xFFFFFFFF)

    /** Inner card / unselected button / field background. */
    val CardLight = Color(0xFFF1EEFA)

    /** Field border. */
    val Field = Color(0xFFE2DCF5)

    /** Purple accent (selected chip, toggles, save button). */
    val Accent = Color(0xFF6C4CF1)

    /** Text that sits on the purple accent. */
    val OnAccent = Color(0xFFFFFFFF)

    /** Main dark text. */
    val Cream = Color(0xFF1E1B2E)

    /** Secondary, muted text. */
    val Muted = Color(0xFF7A7590)

    /** Red for conflicts and delete. */
    val Danger = Color(0xFFE5484D)

    /** Light pink tint behind delete / a conflicting item. */
    val DangerCard = Color(0xFFFDECEC)

    /** Header gradient start — deep indigo. */
    val PurpleDark = Color(0xFF2E1A7A)

    /** Header gradient middle. */
    val Purple = Color(0xFF4B2FBF)

    /** Header / button gradient end — violet. */
    val PurpleLight = Color(0xFF7B5CFA)

    /** Translucent white for the glass stat cards in the header. */
    val Glass = Color(0x33FFFFFF)

    /** Light purple info box («النطق بيقرأ عنوان الموعد…»). */
    val InfoBox = Color(0xFFEFEBFD)

    val HeaderGradient: Brush
        get() = Brush.linearGradient(
            colors = listOf(PurpleDark, Purple, PurpleLight)
        )

    val ButtonGradient: Brush
        get() = Brush.horizontalGradient(
            colors = listOf(Purple, PurpleLight)
        )
}

private val DayColorScheme = lightColorScheme(
    primary = DayColors.Accent,
    onPrimary = DayColors.OnAccent,
    primaryContainer = DayColors.CardLight,
    onPrimaryContainer = DayColors.Cream,
    secondary = DayColors.Muted,
    onSecondary = DayColors.Card,
    background = DayColors.Bg,
    onBackground = DayColors.Cream,
    surface = DayColors.Card,
    onSurface = DayColors.Cream,
    surfaceVariant = DayColors.CardLight,
    onSurfaceVariant = DayColors.Muted,
    outline = DayColors.Field,
    error = DayColors.Danger,
    onError = DayColors.Card,
    errorContainer = DayColors.DangerCard,
    onErrorContainer = DayColors.Cream
)

/** App theme: «مواعيدي» purple/light design, forced RTL for Arabic. */
@Composable
fun Theme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = DayColorScheme, content = content)
    }
}
