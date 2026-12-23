package com.example.okxkelly.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

internal data class Palette(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
    val win: Color,
    val loss: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

internal val DarkPalette = Palette(
    background = Color(0xFF0A0A0B),
    surface = Color(0xFF141416),
    surfaceVariant = Color(0xFF1C1C1F),
    border = Color(0xFF2B2B30),
    accent = Color(0xFFD4FF00),
    onAccent = Color(0xFF000000),
    win = Color(0xFF34D399),
    loss = Color(0xFFF87171),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFA6A6AD),
    textMuted = Color(0xFF8A8A92)
)

internal val LightPalette = Palette(
    background = Color(0xFFF3F3F6),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFECECF1),
    border = Color(0xFFD5D5DC),
    accent = Color(0xFF4D6800),
    onAccent = Color(0xFFFFFFFF),
    win = Color(0xFF047857),
    loss = Color(0xFFB91C1C),
    textPrimary = Color(0xFF111113),
    textSecondary = Color(0xFF55555E),
    textMuted = Color(0xFF666670)
)

/** Snapshot state, so everything drawn with the colors below follows a theme change, canvases included. */
internal var activePalette by mutableStateOf(DarkPalette)

val BgColor get() = activePalette.background
val SurfaceColor get() = activePalette.surface
val SurfaceVariantColor get() = activePalette.surfaceVariant
val BorderColor get() = activePalette.border
val Accent get() = activePalette.accent
val OnAccent get() = activePalette.onAccent
val WinGreen get() = activePalette.win
val LossRed get() = activePalette.loss
val TextPrimary get() = activePalette.textPrimary
val TextSecondary get() = activePalette.textSecondary
val TextMuted get() = activePalette.textMuted
