package LasTrack.duxtami.app.ui.trains

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

internal fun createNetworkTrainBitmap(live: Boolean, density: Float): Bitmap {
    val scale = density.coerceAtLeast(1f)
    val size = (32 * scale).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap).apply { scale(scale, scale) }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = Color.WHITE
    canvas.drawRoundRect(1f, 1f, 31f, 31f, 10f, 10f, paint)
    paint.color = if (live) Color.rgb(0, 105, 151) else Color.rgb(88, 99, 111)
    canvas.drawRoundRect(3f, 3f, 29f, 29f, 8f, 8f, paint)
    paint.color = Color.WHITE
    canvas.drawRoundRect(9f, 7f, 23f, 23f, 4f, 4f, paint)
    paint.color = if (live) Color.rgb(0, 105, 151) else Color.rgb(88, 99, 111)
    canvas.drawRoundRect(11f, 10f, 21f, 15f, 1.5f, 1.5f, paint)
    canvas.drawCircle(12f, 19f, 1.3f, paint)
    canvas.drawCircle(20f, 19f, 1.3f, paint)
    paint.color = Color.WHITE
    paint.strokeWidth = 2f
    paint.strokeCap = Paint.Cap.ROUND
    canvas.drawLine(12f, 22f, 10f, 25f, paint)
    canvas.drawLine(20f, 22f, 22f, 25f, paint)
    return bitmap
}
