package com.compass.app.ui.theme

import androidx.compose.ui.graphics.Color

// Google Pay-inspired Dark Mode palette (deep slate charcoal + elevated cards + sky-blue accent)
val DarkBackground = Color(0xFF131314)
val DarkBackgroundLowest = Color(0xFF121212)
val DarkBackgroundGlow = Color(0xFF1A1C1E)
val DarkSurface = Color(0xFF1E1F20)
val DarkSurfaceVariant = Color(0xFF28292A)
val DarkSurfaceHighest = Color(0xFF333537)
val DarkOnSurface = Color(0xFFE3E3E3)
val DarkOnSurfaceVariant = Color(0xFF9AA0A6)
val DarkPrimary = Color(0xFF8AB4F8)
val DarkOnPrimary = Color(0xFF062E6F)
val DarkPrimaryContainer = Color(0xFF1F3760)
val DarkOnPrimaryContainer = Color(0xFFD2E3FC)
val DarkSecondary = Color(0xFF9AA0A6)
val DarkSecondaryContainer = Color(0xFF1F3760)
val DarkOnSecondaryContainer = Color(0xFF8AB4F8)
val DarkTertiary = Color(0xFF81C995)
val DarkTertiaryContainer = Color(0xFF133822)
val DarkOnTertiaryContainer = Color(0xFFA8DAB5)
val DarkOutline = Color(0xFF3C4043)
val DarkOutlineVariant = Color(0xFF2C2D2E)
val DarkError = Color(0xFFF28B82)
val DarkOnError = Color(0xFF601410)
val DarkErrorContainer = Color(0xFF3F161A)
val DarkOnErrorContainer = Color(0xFFF9DEDC)

// Google Pay-inspired Light Mode palette (pure white cards + soft off-white canvas + Google Blue)
val LightBackground = Color(0xFFF8F9FA)
val LightBackgroundGlow = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF1F3F4)
val LightSurfaceHighest = Color(0xFFE8EAED)
val LightOnSurface = Color(0xFF202124)
val LightOnSurfaceVariant = Color(0xFF5F6368)
val LightPrimary = Color(0xFF1A73E8)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFE8F0FE)
val LightOnPrimaryContainer = Color(0xFF174EA6)
val LightSecondary = Color(0xFF5F6368)
val LightSecondaryContainer = Color(0xFFE8F0FE)
val LightOnSecondaryContainer = Color(0xFF1A73E8)
val LightTertiary = Color(0xFF1E8E3E)
val LightTertiaryContainer = Color(0xFFE6F4EA)
val LightOnTertiaryContainer = Color(0xFF137333)
val LightOutline = Color(0xFFDADCE0)
val LightOutlineVariant = Color(0xFFE8EAED)
val LightError = Color(0xFFD93025)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFCE8E6)
val LightOnErrorContainer = Color(0xFFA50E0E)

// Compass physical North marker & semantic status colors aligned with Google Material 3
val NorthNeedleDark = Color(0xFFF28B82)
val NorthNeedleLight = Color(0xFFD93025)

val AccuracyGoodDark = Color(0xFF81C995)
val AccuracyGoodContainerDark = Color(0xFF133822)
val AccuracyGoodLight = Color(0xFF1E8E3E)
val AccuracyGoodContainerLight = Color(0xFFE6F4EA)

val AccuracyModerateDark = Color(0xFFFDD663)
val AccuracyModerateContainerDark = Color(0xFF3A2E0D)
val AccuracyModerateLight = Color(0xFFB06000)
val AccuracyModerateContainerLight = Color(0xFFFEF7E0)

val AccuracyPoorDark = Color(0xFFF28B82)
val AccuracyPoorContainerDark = Color(0xFF3F161A)
val AccuracyPoorLight = Color(0xFFD93025)
val AccuracyPoorContainerLight = Color(0xFFFCE8E6)

val QiblaGoldDark = Color(0xFFFDD663)
val QiblaGoldLight = Color(0xFFB06000)

fun semanticGoodColors(isDarkTheme: Boolean): Pair<Color, Color> = if (isDarkTheme) {
    AccuracyGoodContainerDark to AccuracyGoodDark
} else {
    AccuracyGoodContainerLight to AccuracyGoodLight
}

fun semanticWarningColors(isDarkTheme: Boolean): Pair<Color, Color> = if (isDarkTheme) {
    AccuracyModerateContainerDark to AccuracyModerateDark
} else {
    AccuracyModerateContainerLight to AccuracyModerateLight
}

fun semanticErrorColors(isDarkTheme: Boolean): Pair<Color, Color> = if (isDarkTheme) {
    AccuracyPoorContainerDark to AccuracyPoorDark
} else {
    AccuracyPoorContainerLight to AccuracyPoorLight
}

fun qiblaAccentColor(isDarkTheme: Boolean, isAligned: Boolean): Color = when {
    isAligned -> if (isDarkTheme) AccuracyGoodDark else AccuracyGoodLight
    else -> if (isDarkTheme) QiblaGoldDark else QiblaGoldLight
}

fun northNeedleColor(isDarkTheme: Boolean): Color =
    if (isDarkTheme) NorthNeedleDark else NorthNeedleLight
