package com.watchbridge.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Shapes
import androidx.wear.compose.material.Typography

/** The dark-mode system colors of iOS and watchOS, shared in spirit with the iPhone app. */
object SystemColors {
    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF30D158)
    val Red = Color(0xFFFF453A)
    val Orange = Color(0xFFFF9F0A)
    val Pink = Color(0xFFFF375F)
    val Indigo = Color(0xFF5E5CE6)
    val Teal = Color(0xFF40C8E0)
    val Gray = Color(0xFF8E8E93)
    /** A list row or card on the black background. */
    val Card = Color(0xFF1C1C1E)
    val SecondaryLabel = Color(0xFFAEAEB2)
}

private val WatchBridgeColors = Colors(
    primary = SystemColors.Blue,
    primaryVariant = SystemColors.Blue,
    secondary = SystemColors.Green,
    secondaryVariant = SystemColors.Green,
    error = SystemColors.Red,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onError = Color.White,
    surface = SystemColors.Card,
    onSurface = Color.White,
    onSurfaceVariant = SystemColors.SecondaryLabel,
    background = Color.Black,
    onBackground = Color.White
)

private fun style(size: TextUnit, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontWeight = weight, fontSize = size, letterSpacing = (-0.1).sp)

private val WatchBridgeTypography = Typography(
    display3 = style(32.sp, FontWeight.SemiBold),
    title1 = style(26.sp, FontWeight.SemiBold),
    title2 = style(21.sp, FontWeight.SemiBold),
    title3 = style(17.sp, FontWeight.SemiBold),
    body1 = style(16.sp),
    body2 = style(15.sp),
    button = style(16.sp, FontWeight.Medium),
    caption1 = style(13.sp),
    caption2 = style(13.sp),
    caption3 = style(12.sp)
)

/** Rows are rounded cards, not pills. */
private val WatchBridgeShapes = Shapes(large = RoundedCornerShape(22.dp))

// Semantic extension colors
val StatusConnected = SystemColors.Green
val StatusDisconnected = SystemColors.Red
val StatusConnecting = SystemColors.Orange
val StatusIdle = SystemColors.Gray
val SurfaceCard = SystemColors.Card

@Composable
fun WatchBridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = WatchBridgeColors,
        typography = WatchBridgeTypography,
        shapes = WatchBridgeShapes,
        content = content
    )
}
