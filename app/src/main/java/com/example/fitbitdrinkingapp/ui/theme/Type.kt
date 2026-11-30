package com.example.fitbitdrinkingapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * Roboto Flex is a variable system font. Devices without it use their default typeface at the
 * same weight, so the type scale holds either way.
 */
@OptIn(ExperimentalTextApi::class)
private fun robotoFlex(weight: FontWeight, width: Float) = FontFamily(
    Font(
        familyName = DeviceFontFamilyName("roboto-flex"),
        weight = weight,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(weight.weight),
            FontVariation.width(width)
        )
    )
)

private fun TextStyle.brand(weight: FontWeight, width: Float) =
    copy(fontFamily = robotoFlex(weight, width), fontWeight = weight)

private val baseline = Typography()

// Sizes, line heights and tracking stay on the M3 type scale. Only the brand typeface changes:
// wider and heavier for the emphasized display, headline and title styles.
internal val WaterTypography = baseline.copy(
    displayLargeEmphasized = baseline.displayLargeEmphasized.brand(FontWeight.Bold, 112f),
    displayMediumEmphasized = baseline.displayMediumEmphasized.brand(FontWeight.Bold, 112f),
    displaySmallEmphasized = baseline.displaySmallEmphasized.brand(FontWeight.Bold, 112f),
    headlineLargeEmphasized = baseline.headlineLargeEmphasized.brand(FontWeight.Bold, 108f),
    headlineMediumEmphasized = baseline.headlineMediumEmphasized.brand(FontWeight.Bold, 108f),
    headlineSmallEmphasized = baseline.headlineSmallEmphasized.brand(FontWeight.Bold, 108f),
    titleLargeEmphasized = baseline.titleLargeEmphasized.brand(FontWeight.SemiBold, 104f),
    titleMediumEmphasized = baseline.titleMediumEmphasized.brand(FontWeight.SemiBold, 104f)
)
