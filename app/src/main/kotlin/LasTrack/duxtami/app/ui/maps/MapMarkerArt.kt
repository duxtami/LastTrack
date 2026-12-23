package LasTrack.duxtami.app.ui.maps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

/**
 * Shared custom vector-drawn map markers used by both osmdroid (Google/OSM/ArcGIS) and Mapbox.
 * Eliminates osmdroid's default green hand/person pin for Start, End, Parking, Waypoints, and Selected Place.
 */
object MapMarkerArt {

    fun createStartMarker(context: Context): Bitmap {
        val d = context.resources.displayMetrics.density
        val size = (38 * d).toInt().coerceAtLeast(36)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size * 0.36f

        // Soft shadow
        c.drawCircle(cx, cy + 1.5f * d, r + 3f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 0, 0, 0)
        })
        // White border ring
        c.drawCircle(cx, cy, r + 2.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        })
        // Emerald fill
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00A859")
        })
        // White play triangle inside
        val tri = Path().apply {
            moveTo(cx - r * 0.25f, cy - r * 0.42f)
            lineTo(cx + r * 0.46f, cy)
            lineTo(cx - r * 0.25f, cy + r * 0.42f)
            close()
        }
        c.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        })
        return bmp
    }

    fun createEndMarker(context: Context): Bitmap {
        val d = context.resources.displayMetrics.density
        val size = (38 * d).toInt().coerceAtLeast(36)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size * 0.36f

        c.drawCircle(cx, cy + 1.5f * d, r + 3f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 0, 0, 0)
        })
        c.drawCircle(cx, cy, r + 2.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        })
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D93025")
        })
        // Crisp 2x2 checkered finish glyph inside
        val sq = r * 0.40f
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5C120E") }
        c.drawRect(cx - sq, cy - sq, cx, cy, whitePaint)
        c.drawRect(cx, cy - sq, cx + sq, cy, darkPaint)
        c.drawRect(cx - sq, cy, cx, cy + sq, darkPaint)
        c.drawRect(cx, cy, cx + sq, cy + sq, whitePaint)
        return bmp
    }

    fun createParkingMarker(context: Context): Bitmap {
        val d = context.resources.displayMetrics.density
        val w = (40 * d).toInt().coerceAtLeast(40)
        val h = (48 * d).toInt().coerceAtLeast(48)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val cy = 18f * d
        val r = 14.5f * d

        // Drop pin shadow
        c.drawCircle(cx, h - 4f * d, 5.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 0, 0, 0)
        })
        // Teardrop pin path
        val pinPath = Path().apply {
            moveTo(cx, h - 4f * d)
            quadTo(cx - r * 0.35f, cy + r * 0.9f, cx - r * 0.92f, cy + r * 0.35f)
            arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 160f, 220f, false)
            quadTo(cx + r * 0.35f, cy + r * 0.9f, cx, h - 4f * d)
            close()
        }
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3.5f * d
            strokeJoin = Paint.Join.ROUND
        })
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1565C0")
            style = Paint.Style.FILL
        })
        // Bold white "P" centered inside
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f * d
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        c.drawText("P", cx, textY, textPaint)
        return bmp
    }

    fun createSelectedPin(context: Context): Bitmap {
        val d = context.resources.displayMetrics.density
        val w = (42 * d).toInt().coerceAtLeast(42)
        val h = (52 * d).toInt().coerceAtLeast(52)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val cy = 19f * d
        val r = 14f * d

        // Ground shadow ellipse
        c.drawOval(RectF(cx - 8f * d, h - 8f * d, cx + 8f * d, h - 1.5f * d), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 0, 0, 0)
        })

        // Modern teardrop pin
        val pinPath = Path().apply {
            moveTo(cx, h - 4.5f * d)
            cubicTo(cx - r * 0.25f, cy + r * 1.15f, cx - r, cy + r * 0.65f, cx - r, cy)
            arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f, false)
            cubicTo(cx + r, cy + r * 0.65f, cx + r * 0.25f, cy + r * 1.15f, cx, h - 4.5f * d)
            close()
        }
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3f * d
            strokeJoin = Paint.Join.ROUND
        })
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EA4335")
            style = Paint.Style.FILL
        })
        // Inner white circle
        c.drawCircle(cx, cy, r * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        })
        // Tiny crimson core dot
        c.drawCircle(cx, cy, r * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B3261E")
        })
        return bmp
    }

    fun createWaypointMarker(context: Context): Bitmap {
        val d = context.resources.displayMetrics.density
        val size = (28 * d).toInt().coerceAtLeast(28)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size * 0.34f
        c.drawCircle(cx, cy, r + 2.2f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7E57C2") })
        c.drawCircle(cx, cy, r * 0.38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        return bmp
    }

    fun createRecordingHead(context: Context): Bitmap {
        val d = context.resources.displayMetrics.density
        val size = (26 * d).toInt().coerceAtLeast(26)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        c.drawCircle(cx, cy, size * 0.48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(65, 255, 23, 68) })
        c.drawCircle(cx, cy, size * 0.30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        c.drawCircle(cx, cy, size * 0.21f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF1744") })
        return bmp
    }
}
