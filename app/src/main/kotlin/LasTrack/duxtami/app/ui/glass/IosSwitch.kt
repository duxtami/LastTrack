/*
 * iOS-style Liquid Glass Switch adapted from duxtami/Rapleify (commit a9075da),
 * originally derived from Clash-Projects/LastWave-Native LiquidControls.kt.
 */

package LasTrack.duxtami.app.ui.glass

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.rememberCanvasBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.drawPlainBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.effects.blur
import LasTrack.duxtami.app.ui.glass.backdrop.effects.lens
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

private val TrackWidth = 60.dp
private val TrackHeight = 28.dp
private val ThumbWidth = 38.dp
private val ThumbInset = 2.dp
private val ThumbTravel = TrackWidth - ThumbWidth - ThumbInset * 2

internal fun liquidSwitchAmount(position: Float, contact: Float): Float =
    maxOf(contact, 4f * position * (1f - position)).coerceIn(0f, 1f)

internal fun liquidSwitchStretch(position: Float, shell: Float): Float =
    ((position - shell) * 1.65f).coerceIn(-0.55f, 0.65f)

internal fun liquidSwitchLift(position: Float, shell: Float, contact: Float): Float {
    val crossing = 0.5f.coerceIn(minOf(position, shell), maxOf(position, shell))
    val travel = liquidSwitchAmount(crossing, 0f)
    return travel + (1f - travel) * contact.coerceIn(0f, 1f)
}

internal fun liquidLensScaleX(contact: Float, velocity: Float): Float =
    1f + contact * (0.42f + 0.28f * velocity.coerceIn(-1f, 1f))

internal fun liquidLensScaleY(contact: Float, velocity: Float): Float =
    1f + contact * (0.48f - 0.14f * velocity.coerceIn(-1f, 1f))

@Composable
private fun rememberSwitchMotionEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var enabled by remember(resolver) { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = ValueAnimator.areAnimatorsEnabled()
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        enabled = ValueAnimator.areAnimatorsEnabled()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return enabled
}

private fun DrawScope.drawSwitchTrack(position: Float, off: Color, on: Color, left: Float = 0f) {
    val height = TrackHeight.toPx()
    val width = TrackWidth.toPx()
    drawRoundRect(
        color = lerp(off, on, position.coerceIn(0f, 1f)),
        topLeft = Offset(left, center.y - height / 2f),
        size = Size(width, height),
        cornerRadius = CornerRadius(height / 2f),
    )
}

@Composable
fun IosLiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val direction = LocalLayoutDirection.current
    val onCommit by rememberUpdatedState(onCheckedChange)
    var drag by remember(enabled, direction) { mutableStateOf<Float?>(null) }
    val rest by rememberUpdatedState(if (checked) 1f else 0f)
    var touching by remember(enabled, direction) { mutableStateOf(false) }
    val motionEnabled = rememberSwitchMotionEnabled()
    val motion = enabled && motionEnabled
    val target = drag ?: rest

    val position = animateFloatAsState(
        targetValue = target,
        animationSpec = when {
            !motion -> snap()
            drag != null -> spring(1f, 4800f)
            else -> spring(0.73f, 490f)
        },
        visibilityThreshold = 0.001f,
        label = "liquidSwitchPosition",
    )
    val shell = animateFloatAsState(
        targetValue = target,
        animationSpec = if (motion) spring(0.82f, 165f) else snap(),
        visibilityThreshold = 0.001f,
        label = "liquidSwitchShell",
    )
    val tint = animateFloatAsState(
        targetValue = target,
        animationSpec = if (motion) spring(0.9f, 1150f) else snap(),
        label = "liquidSwitchTint",
    )
    val contact = animateFloatAsState(
        targetValue = if (motion && touching) 1f else 0f,
        animationSpec = when {
            !motion -> snap()
            touching -> spring(0.8f, 850f)
            else -> spring(0.85f, 310f)
        },
        label = "liquidSwitchContact",
    )

    val gesture = if (onCheckedChange != null) {
        Modifier.pointerInput(enabled, direction) {
            if (!enabled) return@pointerInput
            val range = ThumbTravel.toPx() * if (direction == LayoutDirection.Rtl) -1f else 1f
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touching = true
                var previousX = down.position.x
                try {
                    while (true) {
                        val point = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (point.isConsumed) break
                        if (!point.pressed) {
                            drag?.let {
                                point.consume()
                                val next = it >= 0.5f
                                if (next != (rest > 0f)) onCommit?.invoke(next)
                            }
                            break
                        }
                        val delta = point.position - down.position
                        if (drag == null) {
                            if (abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) >= abs(delta.x)) break
                            if (abs(delta.x) <= viewConfiguration.touchSlop) continue
                            previousX += sign(delta.x) * viewConfiguration.touchSlop
                        }
                        point.consume()
                        val step = (point.position.x - previousX) / range
                        drag = ((drag ?: position.value) + step).coerceIn(0f, 1f)
                        previousX = point.position.x
                    }
                } finally {
                    drag = null
                    touching = false
                }
            }
        }
    } else {
        Modifier
    }

    val focused by interactionSource.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val off = colors.onSurface.copy(alpha = if (isDark) 0.24f else 0.18f)
    val on = if (isDark) Color(0xFF30D158) else Color(0xFF34C759)
    val amount: () -> Float = { if (motion) liquidSwitchLift(position.value, shell.value, contact.value) else 0f }
    val stretch: () -> Float = { if (motion) liquidSwitchStretch(position.value, shell.value) else 0f }
    val currentAmount by rememberUpdatedState(amount)
    val moving by remember { derivedStateOf { currentAmount() > 0.01f } }
    val refraction = if (moving && isGlassAllowed() &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        LocalView.current.isHardwareAccelerated
    ) {
        val track = rememberCanvasBackdrop {
            val progress = if (direction == LayoutDirection.Rtl) 1f - position.value else position.value
            val left = ThumbInset.toPx() + ThumbTravel.toPx() * progress
            scale(1f / liquidLensScaleX(amount(), stretch()), 1f / liquidLensScaleY(amount(), stretch()), center) {
                drawSwitchTrack(tint.value, off, on, -left)
            }
        }
        Modifier.drawPlainBackdrop(
            backdrop = track,
            shape = { CircleShape },
            effects = {
                blur(0.35.dp.toPx())
                lens(8.dp.toPx(), 12.dp.toPx(), depthEffect = true)
            },
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(TrackWidth, 40.dp)
            .then(gesture),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(TrackWidth, TrackHeight)
                .drawBehind { drawSwitchTrack(tint.value, off, on) }
                .then(if (focused) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier),
        )
        Box(
            Modifier
                .offset { IntOffset((ThumbInset.toPx() + ThumbTravel.toPx() * position.value).roundToInt(), 0) }
                .size(ThumbWidth, TrackHeight - ThumbInset * 2)
                .graphicsLayer {
                    val strength = amount()
                    scaleX = liquidLensScaleX(strength, stretch())
                    scaleY = liquidLensScaleY(strength, stretch())
                    shape = CircleShape
                    shadowElevation = (2.2f - strength).dp.toPx()
                }
                .clip(CircleShape)
                .then(refraction)
                .drawWithCache {
                    val frost = Brush.verticalGradient(listOf(Color.White, Color(0xFFF3F5F8)))
                    val reflection = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.36f), Color.Transparent, Color.White.copy(alpha = 0.18f)),
                    )
                    val rim = Brush.linearGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.White.copy(alpha = 0.10f),
                            Color.White.copy(alpha = 0.36f),
                        ),
                    )
                    val edge = Stroke(1.dp.toPx())
                    onDrawBehind {
                        val strength = amount().coerceIn(0f, 1f)
                        drawRect(frost, alpha = (1f - strength) * (1f - strength))
                        drawRect(reflection, alpha = strength * 0.28f)
                        drawRoundRect(rim, cornerRadius = CornerRadius(size.height / 2f), style = edge, alpha = strength)
                    }
                },
        )
    }
}
