package LasTrack.duxtami.app.ui.glass

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import LasTrack.duxtami.app.ui.glass.backdrop.effects.blur
import LasTrack.duxtami.app.ui.glass.backdrop.effects.lens
import LasTrack.duxtami.app.ui.glass.backdrop.isRenderEffectSupported
import kotlin.math.abs

/**
 * Navigation item rendered inside [LastTrackGlassNavBar].
 */
@Immutable
data class GlassNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

/**
 * Builds LastTrack's luminous Liquid Glass configuration matched to the active surface brightness.
 */
@Composable
fun rememberLastTrackGlassConfig(forceDarkBackdrop: Boolean? = null): GlassEffectConfig {
    val isDark = forceDarkBackdrop ?: (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    return remember(isDark) {
        GlassEffectConfig(
            globalEnabled = true,
            vibrancy = 1f,
            blurRadius = 12f,
            lensHeight = 0.38f,
            lensAmount = 0.52f,
            chromaticAberration = true,
            depthEffect = true,
            surfaceTintColor = if (isDark) Color(0xFF1D2025) else Color(0xFFFDFDFD),
            surfaceOpacity = if (isDark) 0.42f else 0.58f,
            highlightColor = Color.White,
            highlightOpacity = if (isDark) 0.52f else 0.70f,
            puckColor = Color.White,
            puckOpacity = if (isDark) 0.012f else 0.018f,
        )
    }
}

@Composable
fun LastTrackGlassNavBar(
    items: List<GlassNavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    forceDarkBackdrop: Boolean? = null,
    glassConfig: GlassEffectConfig = LocalGlassEffectConfig.current,
) {
    val feedback = androidx.compose.ui.platform.LocalHapticFeedback.current
    val select: (Int) -> Unit = { index ->
        feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
        onItemSelected(index)
    }
    LiquidBottomTabsBar(
        compact = true,
        backdrop = LocalAppBackdrop.current,
        tabs = items,
        selectedIndex = selectedIndex,
        onSelect = select,
        onScrubSelect = select,
        modifier = modifier,
        isDark = forceDarkBackdrop ?: (MaterialTheme.colorScheme.surface.luminance() < 0.5f),
        glassCapable = glassConfig.isEnabledFor(GlassComponent.NAV_BAR) && isGlassAllowed() &&
            isRenderEffectSupported() && glassConfig.style != GlassStyle.TRANSPARENT,
    )
}
