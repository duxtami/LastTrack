@file:OptIn(ExperimentalTextApi::class)

package LasTrack.duxtami.app.theme

import LasTrack.duxtami.app.R
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Google Sans Flex variable font families tuned with expressive roundness (ROND)
 * and optical sizing (opsz) axes across display and body text hierarchies.
 */
private fun googleSansFlexFamily(roundness: Float, opticalSize: Float): FontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.Setting("ROND", roundness),
            FontVariation.Setting("opsz", opticalSize),
        ),
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.Setting("ROND", roundness),
            FontVariation.Setting("opsz", opticalSize),
        ),
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.Setting("ROND", roundness),
            FontVariation.Setting("opsz", opticalSize),
        ),
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.Setting("ROND", roundness),
            FontVariation.Setting("opsz", opticalSize),
        ),
    ),
)

val DisplayFontFamily: FontFamily = googleSansFlexFamily(roundness = 100f, opticalSize = 32f)
val BodyFontFamily: FontFamily = googleSansFlexFamily(roundness = 55f, opticalSize = 16f)

private val Base = Typography()

val LastTrackTypography = Typography(
    displayLarge = Base.displayLarge.copy(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-1.0).sp,
    ),
    displayMedium = Base.displayMedium.copy(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.75).sp,
    ),
    displaySmall = Base.displaySmall.copy(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = Base.headlineLarge.copy(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        lineHeight = 38.sp,
    ),
    headlineMedium = Base.headlineMedium.copy(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp,
    ),
    headlineSmall = Base.headlineSmall.copy(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
    ),
    titleLarge = Base.titleLarge.copy(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = Base.titleMedium.copy(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = Base.titleSmall.copy(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = Base.bodyLarge.copy(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = Base.bodyMedium.copy(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = Base.bodySmall.copy(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = Base.labelLarge.copy(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = Base.labelMedium.copy(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
    ),
    labelSmall = Base.labelSmall.copy(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
    ),
)
