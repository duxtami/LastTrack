package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.EndMarkerStyle
import LasTrack.duxtami.app.core.model.ParkingMarkerStyle
import LasTrack.duxtami.app.core.model.StartMarkerStyle
import LasTrack.duxtami.app.core.model.WaypointMarkerStyle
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
 * Supports user-selected styles from Settings for Start, End, Parking, Waypoint, and route direction arrows.
 */
object MapMarkerArt {

    fun createStartMarker(context: Context, style: StartMarkerStyle = StartMarkerStyle.PLAY_CIRCLE): Bitmap {
        val d = context.resources.displayMetrics.density
        return when (style) {
            StartMarkerStyle.PLAY_CIRCLE -> createCircleBadge(d, Color.parseColor("#00A859")) { c, cx, cy, r ->
                val tri = Path().apply {
                    moveTo(cx - r * 0.25f, cy - r * 0.42f)
                    lineTo(cx + r * 0.46f, cy)
                    lineTo(cx - r * 0.25f, cy + r * 0.42f)
                    close()
                }
                c.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; this.style = Paint.Style.FILL })
            }
            StartMarkerStyle.GREEN_FLAG -> createFlagMarker(d, Color.parseColor("#00A859"), checkered = false)
            StartMarkerStyle.PIN_A -> createLetterPin(d, Color.parseColor("#00A859"), "A")
            StartMarkerStyle.CHEVRON -> createCircleBadge(d, Color.parseColor("#00C853")) { c, cx, cy, r ->
                val chev = Path().apply {
                    moveTo(cx - r * 0.26f, cy - r * 0.36f)
                    lineTo(cx + r * 0.26f, cy)
                    lineTo(cx - r * 0.26f, cy + r * 0.36f)
                }
                c.drawPath(chev, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3f * d
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                })
            }
            StartMarkerStyle.START_RING -> createShapeBadge(d, "#00875A", BadgeShape.CIRCLE, BadgeGlyph.RING)
            StartMarkerStyle.START_HEX -> createShapeBadge(d, "#00A859", BadgeShape.HEX, BadgeGlyph.LETTER, "A")
            StartMarkerStyle.START_ROCKET -> createShapeBadge(d, "#006B49", BadgeShape.SHIELD, BadgeGlyph.ARROW)
            StartMarkerStyle.START_TILE -> createShapeBadge(d, "#00875A", BadgeShape.TILE, BadgeGlyph.PLAY)
        }
    }

    fun createEndMarker(context: Context, style: EndMarkerStyle = EndMarkerStyle.CHECKERED_CIRCLE): Bitmap {
        val d = context.resources.displayMetrics.density
        return when (style) {
            EndMarkerStyle.CHECKERED_CIRCLE -> createCircleBadge(d, Color.parseColor("#D93025")) { c, cx, cy, r ->
                val sq = r * 0.40f
                val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5C120E") }
                c.drawRect(cx - sq, cy - sq, cx, cy, whitePaint)
                c.drawRect(cx, cy - sq, cx + sq, cy, darkPaint)
                c.drawRect(cx - sq, cy, cx, cy + sq, darkPaint)
                c.drawRect(cx, cy, cx + sq, cy + sq, whitePaint)
            }
            EndMarkerStyle.RED_FLAG -> createFlagMarker(d, Color.parseColor("#D93025"), checkered = true)
            EndMarkerStyle.PIN_B -> createLetterPin(d, Color.parseColor("#D93025"), "B")
            EndMarkerStyle.STOP_SQUARE -> createCircleBadge(d, Color.parseColor("#C62828")) { c, cx, cy, r ->
                val sq = r * 0.36f
                c.drawRoundRect(
                    RectF(cx - sq, cy - sq, cx + sq, cy + sq),
                    2f * d, 2f * d,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE },
                )
            }
            EndMarkerStyle.FINISH_RING -> createShapeBadge(d, "#B3261E", BadgeShape.CIRCLE, BadgeGlyph.RING)
            EndMarkerStyle.FINISH_HEX -> createShapeBadge(d, "#D93025", BadgeShape.HEX, BadgeGlyph.LETTER, "B")
            EndMarkerStyle.FINISH_TARGET -> createShapeBadge(d, "#B3261E", BadgeShape.SHIELD, BadgeGlyph.TARGET)
            EndMarkerStyle.FINISH_TILE -> createShapeBadge(d, "#C62828", BadgeShape.TILE, BadgeGlyph.CHECK)
        }
    }

    fun createParkingMarker(context: Context, style: ParkingMarkerStyle = ParkingMarkerStyle.TEARDROP_P): Bitmap {
        val d = context.resources.displayMetrics.density
        return when (style) {
            ParkingMarkerStyle.TEARDROP_P -> createLetterPin(d, Color.parseColor("#1565C0"), "P")
            ParkingMarkerStyle.CIRCLE_P -> createCircleBadge(d, Color.parseColor("#1565C0")) { c, cx, cy, r ->
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = r * 1.15f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                c.drawText("P", cx, cy - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            }
            ParkingMarkerStyle.BIKE_BADGE -> createVehiclePin(d, Color.parseColor("#00796B"), isCar = false)
            ParkingMarkerStyle.CAR_BADGE -> createVehiclePin(d, Color.parseColor("#3949AB"), isCar = true)
            ParkingMarkerStyle.PARKING_SHIELD -> createShapeBadge(d, "#1565C0", BadgeShape.SHIELD, BadgeGlyph.LETTER, "P")
            ParkingMarkerStyle.PARKING_HEX -> createShapeBadge(d, "#3949AB", BadgeShape.HEX, BadgeGlyph.LETTER, "P")
            ParkingMarkerStyle.PARKING_GARAGE -> createShapeBadge(d, "#006875", BadgeShape.CIRCLE, BadgeGlyph.GARAGE)
            ParkingMarkerStyle.PARKING_SIGN -> createShapeBadge(d, "#0B57D0", BadgeShape.TILE, BadgeGlyph.LETTER, "P")
        }
    }

    fun createWaypointMarker(context: Context, style: WaypointMarkerStyle = WaypointMarkerStyle.PURPLE_DOT): Bitmap {
        val d = context.resources.displayMetrics.density
        val size = (28 * d).toInt().coerceAtLeast(28)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size * 0.34f
        return when (style) {
            WaypointMarkerStyle.PURPLE_DOT -> {
                c.drawCircle(cx, cy, r + 2.2f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7E57C2") })
                c.drawCircle(cx, cy, r * 0.38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                bmp
            }
            WaypointMarkerStyle.STAR_BADGE -> {
                c.drawCircle(cx, cy, r + 2.2f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") })
                val star = Path()
                val outer = r * 0.62f
                val inner = r * 0.28f
                for (i in 0 until 10) {
                    val angle = Math.toRadians((i * 36 - 90).toDouble())
                    val rad = if (i % 2 == 0) outer else inner
                    val x = cx + (Math.cos(angle) * rad).toFloat()
                    val y = cy + (Math.sin(angle) * rad).toFloat()
                    if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                c.drawPath(star, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                bmp
            }
            WaypointMarkerStyle.DIAMOND -> {
                val dia = Path().apply {
                    moveTo(cx, cy - r - 2f * d)
                    lineTo(cx + r + 2f * d, cy)
                    lineTo(cx, cy + r + 2f * d)
                    lineTo(cx - r - 2f * d, cy)
                    close()
                }
                c.drawPath(dia, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                val inner = Path().apply {
                    moveTo(cx, cy - r + 0.5f * d)
                    lineTo(cx + r - 0.5f * d, cy)
                    lineTo(cx, cy + r - 0.5f * d)
                    lineTo(cx - r + 0.5f * d, cy)
                    close()
                }
                c.drawPath(inner, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00897B") })
                bmp
            }
            WaypointMarkerStyle.PIN_DOT -> {
                createLetterPin(d, Color.parseColor("#7E57C2"), "•")
            }
            WaypointMarkerStyle.WAYPOINT_RING -> createShapeBadge(d, "#7E57C2", BadgeShape.CIRCLE, BadgeGlyph.RING)
            WaypointMarkerStyle.WAYPOINT_HEX -> createShapeBadge(d, "#6750A4", BadgeShape.HEX, BadgeGlyph.DOT)
            WaypointMarkerStyle.WAYPOINT_CROSS -> createShapeBadge(d, "#6D28D9", BadgeShape.CIRCLE, BadgeGlyph.TARGET)
            WaypointMarkerStyle.WAYPOINT_TILE -> createShapeBadge(d, "#7E57C2", BadgeShape.TILE, BadgeGlyph.DOT)
        }
    }

    /** Crisp directional arrow pointing UP (north = 0°) so map overlays rotate it by segment bearing. */
    fun createDirectionArrow(context: Context, colorArgb: Int = Color.parseColor("#1E88E5")): Bitmap {
        val d = context.resources.displayMetrics.density
        val size = (22 * d).toInt().coerceAtLeast(22)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val h = size * 0.38f
        val w = size * 0.34f

        val arrow = Path().apply {
            moveTo(cx, cy - h)
            lineTo(cx + w, cy + h * 0.65f)
            lineTo(cx, cy + h * 0.15f)
            lineTo(cx - w, cy + h * 0.65f)
            close()
        }
        // Thick white halo for high contrast on satellite & road maps
        c.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * d
            strokeJoin = Paint.Join.ROUND
        })
        c.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            style = Paint.Style.FILL
        })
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

        c.drawOval(RectF(cx - 8f * d, h - 8f * d, cx + 8f * d, h - 1.5f * d), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 0, 0, 0)
        })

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
        c.drawCircle(cx, cy, r * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        c.drawCircle(cx, cy, r * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B3261E") })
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

    private enum class BadgeShape { CIRCLE, TILE, HEX, SHIELD }
    private enum class BadgeGlyph { LETTER, RING, DOT, TARGET, PLAY, ARROW, CHECK, GARAGE }

    // Normalized vector artwork with a white outline so every style stays readable on imagery.
    private fun createShapeBadge(
        density: Float,
        color: String,
        shape: BadgeShape,
        glyph: BadgeGlyph,
        letter: String = "",
    ): Bitmap {
        val size = (42 * density).toInt().coerceAtLeast(42)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(size / 42f, size / 42f)
        val outline = Path().apply {
            when (shape) {
                BadgeShape.CIRCLE -> addCircle(21f, 21f, 16f, Path.Direction.CW)
                BadgeShape.TILE -> addRoundRect(RectF(5f, 5f, 37f, 37f), 8f, 8f, Path.Direction.CW)
                BadgeShape.HEX -> {
                    moveTo(21f, 3.5f); lineTo(36.2f, 12.2f); lineTo(36.2f, 29.8f)
                    lineTo(21f, 38.5f); lineTo(5.8f, 29.8f); lineTo(5.8f, 12.2f); close()
                }
                BadgeShape.SHIELD -> {
                    moveTo(21f, 4f); lineTo(36f, 8f); lineTo(34f, 24f)
                    quadTo(32f, 33f, 21f, 38f); quadTo(10f, 33f, 8f, 24f)
                    lineTo(6f, 8f); close()
                }
            }
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.parseColor(color) }
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE }
        val stroke = Paint(white).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(outline, fill)
        canvas.drawPath(outline, Paint(stroke).apply { strokeWidth = 3f })
        when (glyph) {
            BadgeGlyph.LETTER -> {
                white.textSize = 19f; white.typeface = Typeface.DEFAULT_BOLD; white.textAlign = Paint.Align.CENTER
                canvas.drawText(letter, 21f, 21f - (white.ascent() + white.descent()) / 2f, white)
            }
            BadgeGlyph.RING -> canvas.drawCircle(21f, 21f, 7f, Paint(stroke).apply { strokeWidth = 4f })
            BadgeGlyph.DOT -> canvas.drawCircle(21f, 21f, 5f, white)
            BadgeGlyph.TARGET -> {
                canvas.drawCircle(21f, 21f, 8f, stroke); canvas.drawCircle(21f, 21f, 2.5f, white)
                canvas.drawLine(21f, 9f, 21f, 13f, stroke); canvas.drawLine(21f, 29f, 21f, 33f, stroke)
                canvas.drawLine(9f, 21f, 13f, 21f, stroke); canvas.drawLine(29f, 21f, 33f, 21f, stroke)
            }
            BadgeGlyph.PLAY -> canvas.drawPath(Path().apply {
                moveTo(17f, 12f); lineTo(29f, 21f); lineTo(17f, 30f); close()
            }, white)
            BadgeGlyph.ARROW -> canvas.drawPath(Path().apply {
                moveTo(21f, 10f); lineTo(29f, 24f); lineTo(21f, 20f); lineTo(13f, 24f); close()
            }, white)
            BadgeGlyph.CHECK -> canvas.drawPath(Path().apply {
                moveTo(13f, 21f); lineTo(18f, 26f); lineTo(29f, 15f)
            }, Paint(stroke).apply { strokeWidth = 3.5f })
            BadgeGlyph.GARAGE -> {
                canvas.drawPath(Path().apply {
                    moveTo(11f, 19f); lineTo(21f, 11f); lineTo(31f, 19f)
                    lineTo(31f, 29f); lineTo(11f, 29f); close()
                }, stroke)
                canvas.drawRect(16f, 21f, 26f, 29f, stroke)
                canvas.drawLine(16f, 25f, 26f, 25f, stroke)
            }
        }
        return bitmap
    }

    private fun createCircleBadge(
        d: Float,
        bgColor: Int,
        drawGlyph: (Canvas, Float, Float, Float) -> Unit,
    ): Bitmap {
        val size = (38 * d).toInt().coerceAtLeast(36)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size * 0.36f
        c.drawCircle(cx, cy + 1.5f * d, r + 3f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(65, 0, 0, 0) })
        c.drawCircle(cx, cy, r + 2.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor })
        drawGlyph(c, cx, cy, r)
        return bmp
    }

    private fun createLetterPin(d: Float, bgColor: Int, label: String): Bitmap {
        val w = (40 * d).toInt().coerceAtLeast(40)
        val h = (48 * d).toInt().coerceAtLeast(48)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val cy = 18f * d
        val r = 14.5f * d

        c.drawCircle(cx, h - 4f * d, 5.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 0, 0, 0) })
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
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor; style = Paint.Style.FILL })
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f * d
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        c.drawText(label, cx, textY, textPaint)
        return bmp
    }

    private fun createFlagMarker(d: Float, bgColor: Int, checkered: Boolean): Bitmap {
        val w = (38 * d).toInt().coerceAtLeast(36)
        val h = (42 * d).toInt().coerceAtLeast(40)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val poleX = 11f * d
        c.drawLine(poleX, 6f * d, poleX, h - 5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; strokeWidth = 5.5f * d; strokeCap = Paint.Cap.ROUND
        })
        c.drawLine(poleX, 6f * d, poleX, h - 5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#263238"); strokeWidth = 2.8f * d; strokeCap = Paint.Cap.ROUND
        })
        val flagRect = RectF(poleX + 1.5f * d, 7f * d, w - 5f * d, 24f * d)
        c.drawRoundRect(
            RectF(flagRect.left - 1.5f * d, flagRect.top - 1.5f * d, flagRect.right + 1.5f * d, flagRect.bottom + 1.5f * d),
            3f * d, 3f * d,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE },
        )
        c.drawRoundRect(flagRect, 2f * d, 2f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor })
        if (checkered) {
            val midX = (flagRect.left + flagRect.right) / 2f
            val midY = (flagRect.top + flagRect.bottom) / 2f
            val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            c.drawRect(flagRect.left, flagRect.top, midX, midY, white)
            c.drawRect(midX, midY, flagRect.right, flagRect.bottom, white)
        }
        return bmp
    }

    private fun createVehiclePin(d: Float, bgColor: Int, isCar: Boolean): Bitmap {
        val w = (40 * d).toInt().coerceAtLeast(40)
        val h = (48 * d).toInt().coerceAtLeast(48)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val cy = 18f * d
        val r = 14.5f * d

        c.drawCircle(cx, h - 4f * d, 5.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 0, 0, 0) })
        val pinPath = Path().apply {
            moveTo(cx, h - 4f * d)
            quadTo(cx - r * 0.35f, cy + r * 0.9f, cx - r * 0.92f, cy + r * 0.35f)
            arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 160f, 220f, false)
            quadTo(cx + r * 0.35f, cy + r * 0.9f, cx, h - 4f * d)
            close()
        }
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 3.5f * d; strokeJoin = Paint.Join.ROUND
        })
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor; style = Paint.Style.FILL })

        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2f * d; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        if (isCar) {
            c.drawRoundRect(RectF(cx - 7f * d, cy - 1f * d, cx + 7f * d, cy + 4.5f * d), 1.5f * d, 1.5f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            val roof = Path().apply {
                moveTo(cx - 5f * d, cy - 1f * d)
                lineTo(cx - 3f * d, cy - 5.5f * d)
                lineTo(cx + 3f * d, cy - 5.5f * d)
                lineTo(cx + 5f * d, cy - 1f * d)
                close()
            }
            c.drawPath(roof, p)
        } else {
            // Crisp bicycle glyph
            c.drawCircle(cx - 5.2f * d, cy + 3.2f * d, 3.3f * d, p)
            c.drawCircle(cx + 5.2f * d, cy + 3.2f * d, 3.3f * d, p)
            c.drawLine(cx - 5.2f * d, cy + 3.2f * d, cx - 1f * d, cy - 2.5f * d, p)
            c.drawLine(cx - 1f * d, cy - 2.5f * d, cx + 5.2f * d, cy + 3.2f * d, p)
            c.drawLine(cx - 1f * d, cy - 2.5f * d, cx + 2.5f * d, cy - 4.5f * d, p)
        }
        return bmp
    }
}
