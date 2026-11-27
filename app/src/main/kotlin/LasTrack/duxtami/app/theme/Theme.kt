@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.theme

import LasTrack.duxtami.app.core.model.ThemeMode
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Harmonious Material You Expressive fallback color palette inspired by the LastTrack emblem:
 * emerald forest terrain paired with crisp cobalt-azure navigation accents.
 */
private val ExpressiveLightColors = lightColorScheme(
    primary = Color(0xFF006B58),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF7AF8D8),
    onPrimaryContainer = Color(0xFF002019),
    secondary = Color(0xFF43645B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC5EADF),
    onSecondaryContainer = Color(0xFF002019),
    tertiary = Color(0xFF155CC9),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD8E4FF),
    onTertiaryContainer = Color(0xFF001A43),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF3FBF7),
    onBackground = Color(0xFF141E1B),
    surface = Color(0xFFF3FBF7),
    onSurface = Color(0xFF141E1B),
    surfaceVariant = Color(0xFFD8E6E0),
    onSurfaceVariant = Color(0xFF3E4A46),
    outline = Color(0xFF6E7A75),
    outlineVariant = Color(0xFFBCC9C3),
    inverseSurface = Color(0xFF29332F),
    inverseOnSurface = Color(0xFFEAF3EE),
    inversePrimary = Color(0xFF5ADBBC),
    surfaceTint = Color(0xFF006B58),
    surfaceDim = Color(0xFFD3DDD8),
    surfaceBright = Color(0xFFF3FBF7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF6F1),
    surfaceContainer = Color(0xFFE6F0EB),
    surfaceContainerHigh = Color(0xFFE0EAE5),
    surfaceContainerHighest = Color(0xFFDAE4DF),
)

private val ExpressiveDarkColors = darkColorScheme(
    primary = Color(0xFF5ADBBC),
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF005142),
    onPrimaryContainer = Color(0xFF7AF8D8),
    secondary = Color(0xFFA9CEC3),
    onSecondary = Color(0xFF13372E),
    secondaryContainer = Color(0xFF2B4D44),
    onSecondaryContainer = Color(0xFFC5EADF),
    tertiary = Color(0xFFAEC6FF),
    onTertiary = Color(0xFF002E6E),
    tertiaryContainer = Color(0xFF00439B),
    onTertiaryContainer = Color(0xFFD8E4FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0B1411),
    onBackground = Color(0xFFDCE5E0),
    surface = Color(0xFF0B1411),
    onSurface = Color(0xFFDCE5E0),
    surfaceVariant = Color(0xFF3E4A46),
    onSurfaceVariant = Color(0xFFBCC9C3),
    outline = Color(0xFF87948E),
    outlineVariant = Color(0xFF3E4A46),
    inverseSurface = Color(0xFFDCE5E0),
    inverseOnSurface = Color(0xFF29332F),
    inversePrimary = Color(0xFF006B58),
    surfaceTint = Color(0xFF5ADBBC),
    surfaceDim = Color(0xFF0B1411),
    surfaceBright = Color(0xFF303A36),
    surfaceContainerLowest = Color(0xFF070E0C),
    surfaceContainerLow = Color(0xFF131D1A),
    surfaceContainer = Color(0xFF17221E),
    surfaceContainerHigh = Color(0xFF212C28),
    surfaceContainerHighest = Color(0xFF2C3733),
)

val LastTrackShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

/** Expressive grouped list item corner shapes (Android 16 M3 Expressive grouped settings pattern). */
object GroupedItemShapes {
    val Single = RoundedCornerShape(22.dp)
    val Top = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    val Middle = RoundedCornerShape(6.dp)
    val Bottom = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)

    fun forIndex(index: Int, count: Int): RoundedCornerShape = when {
        count <= 1 -> Single
        index == 0 -> Top
        index == count - 1 -> Bottom
        else -> Middle
    }
}

/** Pure-black surfaces for OLED panels, preserving tonal container contrast hierarchy. */
private fun ColorScheme.toAmoled(): ColorScheme {
    val black = Color.Black
    return copy(
        background = black,
        surface = black,
        surfaceDim = black,
        surfaceContainerLowest = black,
        surfaceContainerLow = lerp(surfaceContainerLow, black, 0.72f),
        surfaceContainer = lerp(surfaceContainer, black, 0.56f),
        surfaceContainerHigh = lerp(surfaceContainerHigh, black, 0.40f),
        surfaceContainerHighest = lerp(surfaceContainerHighest, black, 0.25f),
    )
}

@Composable
fun isDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun LastTrackTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    amoled: Boolean,
    content: @Composable () -> Unit,
) {
    val dark = isDarkTheme(themeMode)
    val context = LocalContext.current
    var scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> ExpressiveDarkColors
        else -> ExpressiveLightColors
    }
    if (dark && amoled) scheme = scheme.toAmoled()

    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        shapes = LastTrackShapes,
        typography = LastTrackTypography,
        content = content,
    )
}
