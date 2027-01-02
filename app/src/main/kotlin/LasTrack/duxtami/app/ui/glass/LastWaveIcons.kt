package LasTrack.duxtami.app.ui.glass

import LasTrack.duxtami.app.R
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource

val LocalIosIcons = staticCompositionLocalOf { false }

@DrawableRes
internal fun lastWaveCupertinoSymbol(name: String, tabSelected: Boolean? = null): Int? =
    when (name.substringAfterLast('.')) {
        "Add" -> R.drawable.ic_cupertino_add_outline
        "ArrowBack" -> R.drawable.ic_cupertino_back
        "ArrowForward", "ArrowForwardIos", "KeyboardArrowRight", "ChevronRight" -> R.drawable.ic_cupertino_forward
        "ArrowDownward" -> R.drawable.ic_cupertino_arrow_down_outline
        "ArrowUpward" -> R.drawable.ic_cupertino_arrow_up_outline
        "Backup", "CloudUpload" -> R.drawable.ic_cupertino_cloud_upload_outline
        "Bookmark", "BookmarkAdd" -> R.drawable.ic_cupertino_bookmark
        "BrightnessAuto", "LightMode", "WbSunny" -> R.drawable.ic_cupertino_sunny_outline
        "BugReport" -> R.drawable.ic_cupertino_bug
        "CalendarMonth", "DateRange" -> R.drawable.ic_cupertino_calendar_outline
        "Check" -> R.drawable.ic_cupertino_check
        "CheckCircle" -> R.drawable.ic_cupertino_check_circle
        "Clear", "Close" -> R.drawable.ic_cupertino_close_outline
        "Cloud" -> R.drawable.ic_cupertino_cloud
        "ContentCopy" -> R.drawable.ic_cupertino_copy
        "ContentPaste" -> R.drawable.ic_cupertino_clipboard_outline
        "Contrast" -> R.drawable.ic_cupertino_contrast_outline
        "DarkMode" -> R.drawable.ic_cupertino_moon
        "Delete", "DeleteOutline" -> R.drawable.ic_cupertino_remove
        "Description" -> R.drawable.ic_cupertino_document_text_outline
        "Download" -> R.drawable.ic_cupertino_download_outline
        "Edit" -> R.drawable.ic_cupertino_create_outline
        "ErrorOutline", "Warning" -> R.drawable.ic_cupertino_error
        "Explore" -> R.drawable.ic_cupertino_compass_outline
        "Favorite" -> R.drawable.ic_cupertino_heart
        "FolderOpen" -> R.drawable.ic_cupertino_folder_open_outline
        "FormatListBulleted" -> R.drawable.ic_cupertino_list_outline
        "Home" -> if (tabSelected == false || name.contains("Outlined")) {
            R.drawable.ic_cupertino_home_outline
        } else {
            R.drawable.ic_cupertino_home
        }
        "Info" -> R.drawable.ic_cupertino_info
        "Language" -> R.drawable.ic_cupertino_globe_outline
        "Lock" -> R.drawable.ic_cupertino_lock
        "MoreVert", "MoreHoriz" -> R.drawable.ic_cupertino_more
        "MyLocation" -> R.drawable.ic_cupertino_locate_outline
        "Palette" -> R.drawable.ic_cupertino_color_palette
        "Pause" -> R.drawable.ic_cupertino_pause_bars
        "Photo", "Image" -> R.drawable.ic_cupertino_image_outline
        "PlayArrow" -> R.drawable.ic_cupertino_play
        "Refresh" -> R.drawable.ic_cupertino_refresh
        "Restore" -> R.drawable.ic_cupertino_restore
        "Save" -> R.drawable.ic_cupertino_save_outline
        "Schedule" -> R.drawable.ic_cupertino_clock
        "Search" -> R.drawable.ic_cupertino_magnifier
        "Settings" -> R.drawable.ic_cupertino_settings
        "Share" -> R.drawable.ic_cupertino_share
        "Speed" -> R.drawable.ic_cupertino_speedometer_outline
        "Star" -> R.drawable.ic_cupertino_star
        "StarOutline" -> R.drawable.ic_cupertino_star_outline
        "Storage" -> R.drawable.ic_cupertino_server_outline
        "Storefront" -> R.drawable.ic_cupertino_storefront_outline
        "SwapVert" -> R.drawable.ic_cupertino_swap_vertical_outline
        "Timer" -> R.drawable.ic_cupertino_alarm
        "TrendingUp" -> R.drawable.ic_cupertino_trending_up_outline
        "Videocam" -> R.drawable.ic_cupertino_videocam_outline
        "Visibility" -> R.drawable.ic_cupertino_eye_outline
        "VisibilityOff" -> R.drawable.ic_cupertino_eye_off_outline
        "OpenInNew", "Launch" -> R.drawable.ic_cupertino_open
        else -> null
    }

@Composable
fun LastWaveIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    tabSelected: Boolean? = null,
) {
    val symbol = if (LocalIosIcons.current) lastWaveCupertinoSymbol(imageVector.name, tabSelected) else null
    if (symbol == null) {
        Icon(imageVector, contentDescription, modifier, tint)
        return
    }
    val scale = if (tabSelected != null) {
        animateFloatAsState(
            targetValue = if (tabSelected) 1.08f else 1f,
            animationSpec = spring(dampingRatio = 0.60f, stiffness = 380f),
            label = "iosTabSymbolScale",
        ).value
    } else {
        when (imageVector.name.substringAfterLast('.')) {
            "Search", "MoreVert", "MoreHoriz" -> 1f
            "Settings", "Cloud", "Palette", "Download" -> 1.09f
            else -> 1.04f
        }
    }
    Icon(
        painter = painterResource(symbol),
        contentDescription = contentDescription,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        tint = tint,
    )
}

@Composable
fun LastWaveIcon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) = Icon(painter, contentDescription, modifier, tint)

@Composable
fun LastWaveIcon(
    bitmap: ImageBitmap,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) = Icon(bitmap, contentDescription, modifier, tint)
