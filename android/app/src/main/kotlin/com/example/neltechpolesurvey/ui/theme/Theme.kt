package com.example.neltechpolesurvey.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * High-contrast daylight field survey color scheme so buttons, inputs, chips, and Tamil/English
 * labels stay crisp outdoors even when the user's phone has Android Dark Mode enabled.
 */
private val FieldLightColorScheme = lightColorScheme(
  primary = NelGreen,
  onPrimary = Color.White,
  primaryContainer = NelMint,
  onPrimaryContainer = NelGreen,
  secondary = NelGreenLight,
  onSecondary = Color.White,
  secondaryContainer = NelMint,
  onSecondaryContainer = NelInk,
  tertiary = NelGoldBg,
  onTertiary = NelGoldInk,
  background = NelBg,
  onBackground = NelInk,
  surface = Color.White,
  onSurface = NelInk,
  surfaceVariant = Color(0xFFF1F6F2),
  onSurfaceVariant = NelMuted,
  outline = Color(0xFFB8CBBF),
  error = NelRed,
  onError = Color.White
)

@Composable
fun NelTechPoleSurveyTheme(
  darkTheme: Boolean = false,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = FieldLightColorScheme,
    typography = Typography,
    content = content
  )
}
