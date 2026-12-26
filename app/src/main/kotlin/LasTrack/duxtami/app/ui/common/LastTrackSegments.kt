package LasTrack.duxtami.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp

/** The parent scrolls horizontally so longer labels and large fonts remain reachable. */
@Composable
internal fun LastTrackSegments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val measure = rememberTextMeasurer()
    val widthPx = remember(labels, measure, style) {
        labels.maxOf { measure.measure(it, style, maxLines = 1).size.width }
    }
    val width = with(LocalDensity.current) { (widthPx.toDp() + 28.dp).coerceIn(76.dp, 180.dp) }
    Row(Modifier.selectableGroup().clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        labels.forEachIndexed { i, label ->
            val active = i == selected
            val start = if (i == 0) 100.dp else 7.dp
            val end = if (i == labels.lastIndex) 100.dp else 7.dp
            Box(
                Modifier.width(width).heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(start, end, end, start))
                    .background(when {
                        active && dark -> scheme.primary
                        active -> scheme.primaryContainer
                        dark -> scheme.surfaceContainerHigh
                        else -> scheme.inverseSurface
                    })
                    .selectable(active, role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = style, textAlign = TextAlign.Center, color = when {
                    active && dark -> scheme.onPrimary
                    active -> scheme.onPrimaryContainer
                    dark -> scheme.onSurface
                    else -> scheme.inverseOnSurface
                })
            }
        }
    }
}
