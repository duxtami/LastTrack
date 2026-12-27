@file:OptIn(ExperimentalSharedTransitionApi::class)

/*
 * Adapted from Hotaro26/brik (BrikGlassNavBar.kt), Apache License 2.0.
 * https://github.com/Hotaro26/brik
 *
 * Uses the vendored FloatingTabBar (elyesmansour/compose-floating-tab-bar),
 * Kyant0/backdrop, and Kyant0/Capsule liquid glass stack (all Apache 2.0).
 */

package LasTrack.duxtami.app.ui.glass

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import LasTrack.duxtami.app.ui.glass.floatingtabbar.FloatingTabBar
import LasTrack.duxtami.app.ui.glass.floatingtabbar.FloatingTabBarDefaults
import LasTrack.duxtami.app.ui.glass.floatingtabbar.FloatingTabBarInlineBehavior
import LasTrack.duxtami.app.ui.glass.floatingtabbar.LocalTabBarBackdropFrozen
import LasTrack.duxtami.app.ui.glass.floatingtabbar.rememberFloatingTabBarScrollConnection
import LasTrack.duxtami.app.ui.glass.shapes.ContinuousRoundedRectangle

private val NavBarShape = ContinuousRoundedRectangle(percent = 50)
private val NavBarMinTabWidth = 64.dp
private val NavBarMaxTabWidth = 98.dp

/**
 * Navigation item rendered inside [LastTrackGlassNavBar].
 */
@Immutable
data class GlassNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * Builds LastTrack's monochrome liquid glass configuration matched to the active surface theme.
 */
@Composable
fun rememberLastTrackGlassConfig(forceDarkBackdrop: Boolean? = null): GlassEffectConfig {
    val isDark = forceDarkBackdrop ?: (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    return remember(isDark) {
        if (isDark) {
            GlassEffectConfig(
                globalEnabled = true,
                vibrancy = 1.2f,
                blurRadius = 3f,
                lensHeight = 0.42f,
                lensAmount = 0.62f,
                chromaticAberration = true,
                depthEffect = true,
                surfaceTintColor = Color(0xFF1F2227),
                highlightColor = Color.White,
                highlightOpacity = 0.55f,
                style = GlassStyle.LIQUID,
                puckColor = Color.White,
                puckOpacity = 0.20f,
                surfaceOpacity = 0.52f,
                navBarEnabled = true
            )
        } else {
            GlassEffectConfig(
                globalEnabled = true,
                vibrancy = 1.1f,
                blurRadius = 3f,
                lensHeight = 0.38f,
                lensAmount = 0.55f,
                chromaticAberration = true,
                depthEffect = true,
                surfaceTintColor = Color(0xFFFDFDFD),
                highlightColor = Color.White,
                highlightOpacity = 0.70f,
                style = GlassStyle.LIQUID,
                puckColor = Color(0xFF141414),
                puckOpacity = 0.12f,
                surfaceOpacity = 0.62f,
                navBarEnabled = true
            )
        }
    }
}

/**
 * Floating Liquid Glass bottom navigation tabs for LastTrack.
 *
 * Automatically inverts text and icon contrast when [forceDarkBackdrop] reports that the map
 * surface underneath is bright white vs dark night/satellite.
 */
@Composable
fun LastTrackGlassNavBar(
    items: List<GlassNavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    forceDarkBackdrop: Boolean? = null,
    glassConfig: GlassEffectConfig = LocalGlassEffectConfig.current
) {
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val useGlass = glassConfig.isEnabledFor(GlassComponent.NAV_BAR) && isGlassAllowed()

    val backgroundColor = if (useGlass) {
        Color.Transparent
    } else if (forceDarkBackdrop != null) {
        if (forceDarkBackdrop) Color(0xD91A1C20) else Color(0xE8F8F9FA)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val selectedContentColor = when (forceDarkBackdrop) {
        true -> Color(0xFFFFFFFF)
        false -> Color(0xFF121417)
        null -> MaterialTheme.colorScheme.onSurface
    }
    val unselectedContentColor = when (forceDarkBackdrop) {
        true -> Color(0xCCFFFFFF)
        false -> Color(0xB8121417)
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val scrollConnection = rememberFloatingTabBarScrollConnection(
        initialIsInline = false,
        inlineBehavior = FloatingTabBarInlineBehavior.Never
    )

    CompositionLocalProvider(LocalGlassEffectConfig provides glassConfig) {
        val tabBarContentModifier = if (useGlass) {
            Modifier.liquidGlass(
                config = glassConfig,
                shape = NavBarShape,
                highlightAlpha = glassConfig.highlightOpacity,
                frozen = LocalTabBarBackdropFrozen.current
            )
        } else {
            Modifier
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = navBarBottomInset + 12.dp, start = 20.dp, end = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints {
                val tabWidth = if (items.isEmpty()) {
                    NavBarMaxTabWidth
                } else {
                    val availablePerTab = ((maxWidth - 10.dp) / items.size).coerceAtLeast(48.dp)
                    availablePerTab.coerceAtMost(NavBarMaxTabWidth).let { capped ->
                        if (availablePerTab >= NavBarMinTabWidth) capped.coerceAtLeast(NavBarMinTabWidth) else capped
                    }
                }

                FloatingTabBar(
                    selectedTabKey = selectedIndex,
                    scrollConnection = scrollConnection,
                    modifier = Modifier.wrapContentWidth(),
                    tabBarContentModifier = tabBarContentModifier,
                    elevations = FloatingTabBarDefaults.elevations(
                        inlineElevation = 0.dp,
                        expandedElevation = 0.dp
                    ),
                    colors = FloatingTabBarDefaults.colors(
                        backgroundColor = backgroundColor,
                        accessoryBackgroundColor = backgroundColor
                    ),
                    sizes = FloatingTabBarDefaults.sizes(
                        tabBarContentPadding = PaddingValues(vertical = 5.dp, horizontal = 5.dp),
                        tabExpandedContentPadding = PaddingValues(vertical = 7.dp, horizontal = 7.dp),
                        tabInlineContentPadding = PaddingValues(8.dp),
                        tabWidth = tabWidth
                    ),
                    backdrop = if (useGlass) LocalAppBackdrop.current else null,
                    accentColor = selectedContentColor
                ) {
                    items.forEachIndexed { index, item ->
                        val isSelected = selectedIndex == index
                        tab(
                            key = index,
                            title = {
                                val itemColor by animateColorAsState(
                                    targetValue = if (isSelected) selectedContentColor else unselectedContentColor,
                                    animationSpec = tween(durationMillis = 220),
                                    label = "glassTabTitleColor_$index"
                                )
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = itemColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            icon = {
                                val itemColor by animateColorAsState(
                                    targetValue = if (isSelected) selectedContentColor else unselectedContentColor,
                                    animationSpec = tween(durationMillis = 220),
                                    label = "glassTabIconColor_$index"
                                )
                                Icon(
                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = null,
                                    tint = itemColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            onClick = { onItemSelected(index) }
                        )
                    }
                }
            }
        }
    }
}
