package com.rafaaudio.rafadsp.ui.theme

import android.app.Activity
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

private val DarkColorScheme = darkColorScheme(
	primary = Color(0xFF00E5FF),
	onPrimary = Color(0xFF0B0D10),
	primaryContainer = Color(0xFF1E3A44),
	onPrimaryContainer = Color(0xFFB8F4FF),
	secondary = Color(0xFF00E676),
	onSecondary = Color(0xFF0B0D10),
	background = Color(0xFF0B0D10),
	onBackground = Color(0xFFECEDEF),
	surface = Color(0xFF14171F),
	onSurface = Color(0xFFECEDEF),
	surfaceVariant = Color(0xFF1E2330),
	onSurfaceVariant = Color(0xFF8A94A6),
	outline = Color(0xFF2A3140)
)

private val LightColorScheme = lightColorScheme(
	primary = Purple40,
	secondary = PurpleGrey40,
	tertiary = Pink40
)

@Composable
fun RafadspTheme(
	darkTheme: Boolean = isSystemInDarkTheme(),
	// Keep the fixed pro-audio dark palette by default; Material You dynamic
	// colors can replace the surface/background colors with light tones.
	dynamicColor: Boolean = false,
	content: @Composable () -> Unit
) {
	val colorScheme = when {
		dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
			val context = LocalContext.current
			if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
		}
		
		darkTheme -> DarkColorScheme
		else -> LightColorScheme
	}
	
	MaterialTheme(
		colorScheme = colorScheme,
		typography = Typography,
		content = content
	)
}