package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val IndigoPrimary = Color(0xFF24389C)
private val IndigoPrimaryContainer = Color(0xFF3F51B5)
private val LightSurface = Color(0xFFF9F9F9)
private val CardSurface = Color(0xFFFFFFFF)
private val OnSurfaceColor = Color(0xFF1A1C1C)

private val DarkColorScheme =
  darkColorScheme(
    primary = Color(0xFFBAC3FF),
    primaryContainer = Color(0xFF3F51B5),
    secondary = Color(0xFF91F78E),
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    onSurface = Color.White
  )

private val LightColorScheme =
  lightColorScheme(
    primary = IndigoPrimary,
    primaryContainer = IndigoPrimaryContainer,
    secondary = Color(0xFF006E1C),
    background = LightSurface,
    surface = CardSurface,
    onSurface = OnSurfaceColor,
    error = Color(0xFFBA1A1A)
  )


@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  // Dynamic color is available on Android 12+
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
