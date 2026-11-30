package com.example.fitbitdrinkingapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
fun FitBitDrinkingAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && darkTheme -> dynamicDarkColorScheme(LocalContext.current)
        dynamicColor -> dynamicLightColorScheme(LocalContext.current)
        darkTheme -> WaterDarkColorScheme
        else -> WaterLightColorScheme
    }

    // Shapes are left at the M3 defaults so components keep their specified corner tokens.
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        typography = WaterTypography,
        motionScheme = MotionScheme.expressive(),
        content = content
    )
}
