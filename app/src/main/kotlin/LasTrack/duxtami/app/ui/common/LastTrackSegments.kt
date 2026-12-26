package LasTrack.duxtami.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Segmented chips inside a single outer pill capsule container.
 * The parent scrolls horizontally so longer labels and large fonts remain reachable.
 */
@Composable
internal fun LastTrackSegments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val measure = rememberTextMeasurer()
    val widthPx = remember(labels, measure, style) {
        labels.maxOfOrNull { measure.measure(it, style, maxLines = 1).size.width } ?: 0
    }
    val segmentWidth = with(LocalDensity.current) { (widthPx.toDp() + 28.dp).coerceIn(74.dp, 168.dp) }
    val trackColor = if (dark) scheme.surfaceContainer else scheme.surfaceContainerHighest
    val inactiveSegmentColor = if (dark) scheme.surfaceContainerHighest else scheme.surfaceContainerLow

    Surface(
        shape = CircleShape,
        color = trackColor,
    ) {
        Row(
            modifier = Modifier
                .selectableGroup()
                .padding(5.dp),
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
                    targetValue = when {
                        active -> scheme.primary
                        else -> inactiveSegmentColor
                    },
                    animationSpec = tween(180),
                    label = "segmentBg",
                )
                val fgColor by animateColorAsState(
                    targetValue = when {
                        active -> scheme.onPrimary
                        else -> scheme.onSurface
                    },
                    animationSpec = tween(180),
                    label = "segmentFg",
                )
                Box(
                    modifier = Modifier
                        .width(segmentWidth)
                        .height(44.dp)
                        .clip(segmentShape)
                        .background(bgColor)
                        .selectable(active, role = Role.RadioButton) { onSelect(i) }
                        .padding(horizontal = 10.dp),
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
