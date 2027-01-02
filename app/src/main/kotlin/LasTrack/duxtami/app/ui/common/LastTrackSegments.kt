package LasTrack.duxtami.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * Fixed-width outer pill capsule whose inner segmented chips scroll horizontally.
 * The pill container stays anchored within the screen bounds while its options move smoothly inside.
 */
@Composable
internal fun LastTrackSegments(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val trackColor = if (dark) scheme.surfaceContainer else scheme.surfaceContainerHighest
    val inactiveSegmentColor = if (dark) scheme.surfaceContainerHighest else scheme.surfaceContainerLow
    val scrollState = rememberScrollState()
    val segmentRequesters = remember(labels) { List(labels.size) { BringIntoViewRequester() } }
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl

    LaunchedEffect(selected, labels) {
        segmentRequesters.getOrNull(selected)?.bringIntoView()
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = trackColor,
    ) {
        Box(
            modifier = Modifier
                .padding(5.dp)
                .clip(CircleShape),
        ) {
            Row(
                modifier = Modifier
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val fadePx = 18.dp.toPx().coerceAtMost(size.width * 0.15f)
                        if (fadePx > 0f && (scrollState.canScrollBackward || scrollState.canScrollForward)) {
                            val fadesLeft = if (rightToLeft) scrollState.canScrollForward else scrollState.canScrollBackward
                            val fadesRight = if (rightToLeft) scrollState.canScrollBackward else scrollState.canScrollForward
                            val startStop = if (fadesLeft) Color.Transparent else Color.Black
                            val endStop = if (fadesRight) Color.Transparent else Color.Black
                            val startFrac = (fadePx / size.width).coerceIn(0f, 0.4f)
                            val endFrac = (1f - startFrac).coerceIn(0.6f, 1f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to startStop,
                                    startFrac to Color.Black,
                                    endFrac to Color.Black,
                                    1f to endStop,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    }
                    .horizontalScroll(scrollState)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEachIndexed { i, label ->
                    val active = i == selected
                    val segmentShape = when {
                        labels.size == 1 -> CircleShape
                        i == 0 -> RoundedCornerShape(
                            topStart = 24.dp,
                            bottomStart = 24.dp,
                            topEnd = 8.dp,
                            bottomEnd = 8.dp,
                        )
                        i == labels.lastIndex -> RoundedCornerShape(
                            topStart = 8.dp,
                            bottomStart = 8.dp,
                            topEnd = 24.dp,
                            bottomEnd = 24.dp,
                        )
                        else -> RoundedCornerShape(8.dp)
                    }
                    val bgColor by animateColorAsState(
                        targetValue = if (active) scheme.primary else inactiveSegmentColor,
                        animationSpec = tween(180),
                        label = "segmentBg",
                    )
                    val fgColor by animateColorAsState(
                        targetValue = if (active) scheme.onPrimary else scheme.onSurface,
                        animationSpec = tween(180),
                        label = "segmentFg",
                    )
                    Box(
                        modifier = Modifier
                            .widthIn(min = 54.dp, max = 168.dp)
                            .heightIn(min = 48.dp)
                            .bringIntoViewRequester(segmentRequesters[i])
                            .clip(segmentShape)
                            .background(bgColor)
                            .selectable(active, role = Role.Tab) { onSelect(i) }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = style,
                            color = fgColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
