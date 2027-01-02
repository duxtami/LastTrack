/*
 * Liquid Glass Navigation Bar for LastTrack.
 * Acyclic A -> B -> C optical lens architecture adapted from Clash-Projects/LastWave-Native
 * (LiquidNavigationBar.kt), running natively on LastTrack's built-in Kyant0/backdrop renderer
 * with AGSL lens refraction, specular bubble lighting, spring scrubbing, and RTL support.
 */

package LasTrack.duxtami.app.ui.glass

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.layerBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.drawPlainBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.effects.blur
import LasTrack.duxtami.app.ui.glass.backdrop.effects.colorControls
import LasTrack.duxtami.app.ui.glass.backdrop.effects.lens
import LasTrack.duxtami.app.ui.glass.backdrop.isRenderEffectSupported
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

private val NavBarRailHeight = 64.dp
private val NavBarPadding = 4.dp
private val NavBarMaxWidth = 360.dp
private val LensShape = CircleShape
private val LensAmbientShadow = Color.Black.copy(alpha = 0.10f)
private val LensSpotShadow = Color.Black.copy(alpha = 0.18f)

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

/**
 * Floating iOS-26-style Liquid Glass bottom navigation bar for LastTrack.
 *
 * Uses an acyclic A -> B -> C optical pipeline (screen backdrop A -> clearer rail glyph plane B
 * -> draggable refractive lens pill C), with spring scrubbing, rubber-band resistance, press lift,
 * convex specular bubble rim, chromatic dispersion strictly during manipulation, and adaptive
 * dark/light ink contrast over live maps and scrollable lists.
 */
@Composable
fun LastTrackGlassNavBar(
    items: List<GlassNavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    forceDarkBackdrop: Boolean? = null,
    glassConfig: GlassEffectConfig = LocalGlassEffectConfig.current,
) {
    if (items.isEmpty()) return

    val useGlass = glassConfig.isEnabledFor(GlassComponent.NAV_BAR)
    val useOpticalGlass = useGlass && isGlassAllowed() && isRenderEffectSupported() &&
        glassConfig.style != GlassStyle.TRANSPARENT
    val isDark = (if (useGlass) forceDarkBackdrop else null) ?: (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val pageBackdrop = LocalAppBackdrop.current
    val count = items.size

    val selected by rememberUpdatedState(selectedIndex.coerceIn(0, count - 1))
    val select by rememberUpdatedState(onItemSelected)

    val startVisual = liquidNavigationVisualIndex(selectedIndex, count, isRtl)
    val settledPosition = remember(count, isRtl) { Animatable(startVisual) }
    val trailingPosition = remember(count, isRtl) { Animatable(startVisual) }
    var pressed by remember { mutableStateOf(false) }
    var touchPosition by remember { mutableFloatStateOf(Float.NaN) }
    var touchY by remember { mutableFloatStateOf(0f) }
    var releaseGeneration by remember { mutableStateOf(0) }

    val liftState = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f),
        label = "liquidDropLift",
    )

    val currentPosition = {
        if (touchPosition.isFinite()) touchPosition else settledPosition.value
    }

    LaunchedEffect(selectedIndex, pressed, releaseGeneration) {
        if (!pressed) {
            if (touchPosition.isFinite()) {
                settledPosition.snapTo(touchPosition)
                touchPosition = Float.NaN
            }
            settledPosition.animateTo(
                targetValue = liquidNavigationVisualIndex(selectedIndex, count, isRtl),
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 680f),
            )
        }
    }

    LaunchedEffect(count, isRtl) {
        snapshotFlow { currentPosition() }.collectLatest {
            trailingPosition.animateTo(it, spring(dampingRatio = 0.92f, stiffness = 540f))
        }
    }

    val activeInk = when (if (useGlass) forceDarkBackdrop else null) {
        true -> Color.White
        false -> Color(0xFF121417)
        null -> MaterialTheme.colorScheme.onSurface
    }
    val inactiveInk = when (if (useGlass) forceDarkBackdrop else null) {
        true -> Color.White.copy(alpha = 0.58f)
        false -> Color(0xFF121417).copy(alpha = 0.58f)
        null -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
    }
    val railColor = when {
        !useGlass -> MaterialTheme.colorScheme.surfaceContainerHigh
        glassConfig.surfaceTintColor.isSpecified -> glassConfig.surfaceTintColor
        isDark -> Color(0xFF1D2025)
        else -> Color(0xFFFDFDFD)
    }
    val railOpacity = glassConfig.surfaceOpacity.coerceIn(0f, 1f)
    val railTint = railColor.copy(
        alpha = when {
            !useGlass -> 1f
            !useOpticalGlass && glassConfig.style != GlassStyle.TRANSPARENT -> railOpacity.coerceAtLeast(0.86f)
            else -> railOpacity
        },
    )
    val layerBBaseColor = railColor
    val lensColor = if (glassConfig.puckColor.isSpecified) glassConfig.puckColor else if (isDark) Color.White else Color.Black
    val lensTint = lensColor.copy(alpha = glassConfig.puckOpacity.coerceIn(0f, 1f))
    val blurScale = glassResolutionScale(glassConfig.blurRadius)
    val blurPx = with(density) { glassConfig.blurRadius.dp.toPx() } * blurScale
    val railSaturation = glassSaturation(glassConfig.vibrancy)
    val pressedScale = NavBarRailHeight.value / (NavBarRailHeight.value - 8f)
    val useLensRefraction = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && glassConfig.style == GlassStyle.LIQUID

    val railBackdrop = rememberLayerBackdrop()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = NavBarMaxWidth)
                .fillMaxWidth()
                .height(NavBarRailHeight),
        ) {
            val tabWidth = (maxWidth - NavBarPadding * 2) / count
            val tabPx = with(density) { tabWidth.toPx() }
            val lensPx = tabPx

            // Layer B (hidden behind visible rail): clearer glass copy + icons sampled by Layer C lens.
            if (useOpticalGlass) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clearAndSetSemantics { }
                        .clip(LensShape)
                        .captureHeadroom(18.dp)
                        .layerBackdrop(railBackdrop)
                        .background(layerBBaseColor.copy(alpha = 0.92f))
                        .drawPlainBackdrop(
                            backdrop = pageBackdrop,
                            shape = { CircleShape },
                            effects = {
                                if (railSaturation != 1f) colorControls(saturation = railSaturation)
                                blur(with(density) { 2.dp.toPx() })
                            },
                            onDrawSurface = { drawRect(railTint.copy(alpha = railTint.alpha * 0.65f)) },
                            backdropScale = 0.65f,
                        )
                        .padding(18.dp),
                ) {
                    GlassNavGlyphRow(
                        items = items,
                        selectedIndex = selectedIndex,
                        inactiveColor = activeInk,
                        activeColor = activeInk,
                        captured = true,
                        onSelect = {},
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(NavBarPadding),
                    )
                }
            }

            // Visible Frosted Liquid Glass Rail (covers Layer B completely with smooth blur & rim).
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .shadow(
                        elevation = if (useGlass) 10.dp else 4.dp,
                        shape = LensShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.30f else 0.12f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.36f else 0.16f),
                    )
                    .then(
                        if (useOpticalGlass) {
                            Modifier.drawPlainBackdrop(
                                backdrop = pageBackdrop,
                                shape = { LensShape },
                                effects = {
                                    if (railSaturation != 1f) colorControls(saturation = railSaturation)
                                    if (blurPx > 0f) blur(blurPx)
                                    if (useLensRefraction) {
                                        lens(
                                            refractionHeight = with(density) { 10.dp.toPx() } * blurScale,
                                            refractionAmount = with(density) { 16.dp.toPx() } * blurScale,
                                            depthEffect = glassConfig.depthEffect,
                                            chromaticAberration = false,
                                        )
                                    }
                                },
                                onDrawSurface = { drawRect(railTint) },
                                backdropScale = blurScale,
                            )
                        } else {
                            Modifier
                                .clip(LensShape)
                                .background(railTint)
                        },
                    )
                    .border(
                        width = 0.85.dp,
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isDark) 0.38f else 0.88f),
                            0.45f to Color.White.copy(alpha = if (isDark) 0.12f else 0.30f),
                            1f to (if (isDark) Color.White else Color.Black).copy(alpha = if (isDark) 0.14f else 0.10f),
                        ),
                        shape = LensShape,
                    ),
            )

            // Interactive Tab Row + Draggable Refractive Lens Pill (Layer C)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(NavBarPadding)
                    .selectableGroup()
                    .pointerInput(count, isRtl, lensPx, tabPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val width = size.width.toFloat()
                            val height = size.height.toFloat()
                            val fingerStart = liquidNavigationRawPosition(down.position.x, width, count)
                            val visualStart = currentPosition()
                            val onLens = abs(fingerStart - visualStart) <= lensPx / (2f * tabPx.coerceAtLeast(1f))
                            val grabOffset = if (onLens) visualStart - fingerStart else 0f
                            touchPosition = liquidNavigationRubberBand(fingerStart + grabOffset, count)
                            touchY = 0f
                            pressed = true
                            var dragged = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (event.changes.count { it.pressed } > 1 ||
                                        size.width.toFloat() != width || size.height.toFloat() != height ||
                                        change.isConsumed ||
                                        change.position.y < -28.dp.toPx() ||
                                        change.position.y > height + 28.dp.toPx()
                                    ) {
                                        event.changes.forEach { it.consume() }
                                        break
                                    }
                                    if (!dragged && abs(dy) > viewConfiguration.touchSlop && abs(dy) >= abs(dx)) {
                                        change.consume()
                                        break
                                    }
                                    touchPosition = liquidNavigationRubberBand(
                                        liquidNavigationRawPosition(change.position.x, width, count) + grabOffset,
                                        count,
                                    )
                                    touchY = (dy / height.coerceAtLeast(1f)).coerceIn(-0.2f, 0.2f)
                                    if (!change.pressed) {
                                        if (dragged) {
                                            change.consume()
                                            val destination = liquidNavigationIndex(touchPosition, count, isRtl)
                                            if (destination != selected) select(destination)
                                        }
                                        break
                                    }
                                    if (abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) dragged = true
                                    if (dragged) change.consume()
                                }
                            } finally {
                                pressed = false
                                touchY = 0f
                                releaseGeneration += 1
                            }
                        }
                    },
            ) {
                // Static crisp pill backing for Layer C when optical refraction is unavailable
                val lensPositionModifier = Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset {
                        IntOffset((currentPosition() * tabPx).roundToInt(), 0)
                    }
                    .width(tabWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val amount = liftState.value.coerceIn(0f, 1f)
                        val flow = ((currentPosition() - trailingPosition.value) * 2f).coerceIn(-1f, 1f)
                        scaleX = 1f + amount * (pressedScale - 1f + 0.012f * abs(flow))
                        scaleY = scaleX
                        translationY = (-1.5.dp.toPx() + touchY * 4.dp.toPx()) * amount
                        shape = LensShape
                        clip = false
                        shadowElevation = (1.5.dp.toPx() + 4.dp.toPx() * amount)
                        ambientShadowColor = LensAmbientShadow
                        spotShadowColor = LensSpotShadow
                    }

                // Underlay subtle selection capsule on older APIs / non-optical fallback
                if (!useOpticalGlass) {
                    Box(
                        modifier = lensPositionModifier
                            .clip(LensShape)
                            .background(
                                if (isDark) Color.White.copy(alpha = 0.16f)
                                else Color.Black.copy(alpha = 0.08f),
                            )
                            .liquidBubbleHighlight(isDark) { 0.45f + 0.55f * liftState.value.coerceIn(0f, 1f) },
                    )
                }

                // Visible labels & icons (interactive touch targets + TalkBack semantics)
                GlassNavGlyphRow(
                    items = items,
                    selectedIndex = selectedIndex,
                    inactiveColor = inactiveInk,
                    activeColor = if (pressed) inactiveInk else activeInk,
                    captured = false,
                    onSelect = { select(it) },
                    modifier = Modifier.fillMaxSize(),
                )

                // Layer C: Refractive Liquid Lens Pill gliding over the selected / dragged tab
                if (useOpticalGlass) {
                    Box(
                        modifier = lensPositionModifier
                            .liquidBubbleHighlight(isDark) { 0.35f + 0.65f * liftState.value.coerceIn(0f, 1f) }
                            .drawPlainBackdrop(
                                backdrop = railBackdrop,
                                shape = { LensShape },
                                effects = {
                                    val amount = liftState.value.coerceIn(0f, 1f)
                                    colorControls(saturation = 1.15f)
                                    if (useLensRefraction) {
                                        lens(
                                            refractionHeight = with(density) { (10f + 16f * amount).dp.toPx() },
                                            refractionAmount = with(density) { (12f + 20f * amount).dp.toPx() },
                                            depthEffect = glassConfig.depthEffect,
                                            chromaticAberration = glassConfig.chromaticAberration && amount > 0.12f,
                                        )
                                    }
                                },
                                onDrawSurface = { drawRect(lensTint) },
                                backdropScale = 1f,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassNavGlyphRow(
    items: List<GlassNavItem>,
    selectedIndex: Int,
    inactiveColor: Color,
    activeColor: Color,
    captured: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { index, item ->
            val isSelected = selectedIndex == index
            val iconScale by animateFloatAsState(
                targetValue = if (isSelected) 1.06f else 1f,
                animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
                label = "glassTabIconScale_$index",
            )
            val tint by animateColorAsState(
                targetValue = if (isSelected) activeColor else inactiveColor,
                animationSpec = tween(durationMillis = 180),
                label = "navGlyphTint_$index",
            )
            val inputModifier = if (captured) {
                Modifier.clearAndSetSemantics { }
            } else {
                Modifier.selectable(
                    selected = isSelected,
                    onClick = { onSelect(index) },
                    role = Role.Tab,
                    interactionSource = remember(index) { MutableInteractionSource() },
                    indication = null,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(inputModifier)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = null,
                        tabSelected = isSelected,
                        tint = tint,
                        modifier = Modifier.size(23.dp).graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        color = tint,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (captured) Modifier.clearAndSetSemantics { } else Modifier,
                    )
                }
            }
        }
    }
}

/** Provides offscreen sample headroom for lens refraction without altering hit targets. */
private fun Modifier.captureHeadroom(padding: Dp): Modifier = layout { measurable, constraints ->
    val inset = padding.roundToPx()
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val placeable = measurable.measure(Constraints.fixed((width + inset * 2).coerceAtLeast(1), (height + inset * 2).coerceAtLeast(1)))
    layout(width, height) { placeable.place(-inset, -inset) }
}
