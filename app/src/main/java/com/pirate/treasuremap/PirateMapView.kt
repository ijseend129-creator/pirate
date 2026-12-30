package com.pirate.treasuremap

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.*

class PirateMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // Coördinaten: geen live locatie! Alleen startpunt (eenmalig) en schatpunt (NFC scan)
    var treasureLat: Double? = null
    var treasureLon: Double? = null
    var startLat: Double? = null
    var startLon: Double? = null
    var tagIdText: String? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5C3A21")
        style = Paint.Style.STROKE
        strokeWidth = 14f
    }
    private val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8B5A2B")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#335C3A21")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6B3E26")
        style = Paint.Style.STROKE
        strokeWidth = 7f
        pathEffect = DashPathEffect(floatArrayOf(22f, 16f), 0f)
    }
    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B22222")
        style = Paint.Style.STROKE
        strokeWidth = 14f
        strokeCap = Paint.Cap.ROUND
    }
    private val startDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1B4F72")
        style = Paint.Style.FILL
    }
    private val startRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3B2314")
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3B2314")
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCEBDCB2")
        style = Paint.Style.FILL
    }
    private val compassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4E3219")
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    fun updatePoints(
        tLat: Double?, tLon: Double?,
        sLat: Double?, sLon: Double?,
        tagId: String?
    ) {
        treasureLat = tLat
        treasureLon = tLon
        startLat = sLat
        startLon = sLon
        tagIdText = tagId
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. Perkament achtergrond met radiale vignette
        val shader = RadialGradient(
            w / 2f, h / 2f, max(w, h) * 0.72f,
            intArrayOf(
                Color.parseColor("#F3E3BE"),
                Color.parseColor("#E2C68D"),
                Color.parseColor("#B98B52")
            ),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        bgPaint.shader = shader
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // 2. Oude randen
        canvas.drawRect(18f, 18f, w - 18f, h - 18f, borderPaint)
        canvas.drawRect(34f, 34f, w - 34f, h - 34f, innerBorderPaint)

        // 3. Subtiel raster
        val step = 120f
        var gx = 34f + step
        while (gx < w - 34f) {
            canvas.drawLine(gx, 34f, gx, h - 34f, gridPaint)
            gx += step
        }
        var gy = 34f + step
        while (gy < h - 34f) {
            canvas.drawLine(34f, gy, w - 34f, gy, gridPaint)
            gy += step
        }

        // 4. Decoratieve kompasroos rechtsboven
        drawCompass(canvas, w - 125f, 130f, 65f)

        val tLat = treasureLat
        val tLon = treasureLon
        val sLat = startLat
        val sLon = startLon

        if (tLat == null || tLon == null) {
            textPaint.textSize = 44f
            canvas.drawText("Geen schat ingesteld", w / 2f, h / 2f - 20f, textPaint)
            textPaint.textSize = 30f
            canvas.drawText("Scan een NFC-tag om het", w / 2f, h / 2f + 35f, textPaint)
            canvas.drawText("rode kruis (X) te plaatsen!", w / 2f, h / 2f + 78f, textPaint)
            return
        }

        // Bereken posities op de kaart
        val pad = 150f
        val usableW = w - pad * 2f
        val usableH = h - pad * 2f

        val tx: Float
        val ty: Float
        var sx: Float? = null
        var sy: Float? = null

        if (sLat != null && sLon != null) {
            val midLat = (tLat + sLat) / 2.0
            val midLon = (tLon + sLon) / 2.0
            val cosLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.1)

            // Zet afstand om naar meters (noord = -Y, oost = +X)
            val tEast = (tLon - midLon) * 111320.0 * cosLat
            val tNorth = (tLat - midLat) * 111320.0
            val sEast = (sLon - midLon) * 111320.0 * cosLat
            val sNorth = (sLat - midLat) * 111320.0

            val maxSpanX = max(abs(tEast - sEast), 20.0) * 1.45
            val maxSpanY = max(abs(tNorth - sNorth), 20.0) * 1.45
            val scale = min(usableW / maxSpanX, usableH / maxSpanY).toFloat()

            tx = w / 2f + (tEast * scale).toFloat()
            ty = h / 2f - (tNorth * scale).toFloat()
            sx = w / 2f + (sEast * scale).toFloat()
            sy = h / 2f - (sNorth * scale).toFloat()

            // Gestippelde piratenroute tussen startpunt en schat
            val routePath = Path().apply {
                moveTo(sx, sy)
                val cx = (sx + tx) / 2f + (ty - sy) * 0.14f
                val cy = (sy + ty) / 2f - (tx - sx) * 0.14f
                quadTo(cx, cy, tx, ty)
            }
            canvas.drawPath(routePath, routePaint)

            // Afstand in meters
            val dist = calculateDistanceMeters(sLat, sLon, tLat, tLon)
            val distText = if (dist >= 1000) {
                String.format("%.2f km", dist / 1000.0)
            } else {
                String.format("%.0f meter", dist)
            }
            drawBadge(canvas, "Afstand vanaf start: $distText", w / 2f, h - 78f, 30f)

            // Startpunt (statische stip, geen live tracking)
            canvas.drawCircle(sx, sy, 22f, startDotPaint)
            canvas.drawCircle(sx, sy, 22f, startRingPaint)
            drawBadge(canvas, "START", sx, sy + 52f, 26f)
        } else {
            // Alleen de schat staat op de kaart
            tx = w / 2f
            ty = h / 2f
            drawBadge(canvas, "Druk op 'Start Treasure Hunt' voor jouw startpunt", w / 2f, h - 78f, 26f)
        }

        // Het rode kruis (X) voor de schat (NFC tag)
        val r = 34f
        canvas.drawLine(tx - r, ty - r, tx + r, ty + r, crossPaint)
        canvas.drawLine(tx - r, ty + r, tx + r, ty - r, crossPaint)
        drawBadge(canvas, "SCHAT (X)", tx, ty - 56f, 28f)
    }

    private fun drawCompass(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        canvas.drawCircle(cx, cy, radius, compassPaint)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, compassPaint)
        canvas.drawLine(cx - radius, cy, cx + radius, cy, compassPaint)

        val arrowPath = Path().apply {
            moveTo(cx, cy - radius + 6f)
            lineTo(cx - 12f, cy)
            lineTo(cx + 12f, cy)
            close()
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B22222")
            style = Paint.Style.FILL
        }
        canvas.drawPath(arrowPath, arrowPaint)

        textPaint.textSize = 26f
        canvas.drawText("N", cx, cy - radius - 10f, textPaint)
    }

    private fun drawBadge(canvas: Canvas, text: String, cx: Float, cy: Float, size: Float) {
        textPaint.textSize = size
        val textW = textPaint.measureText(text)
        val rect = RectF(cx - textW / 2f - 16f, cy - size, cx + textW / 2f + 16f, cy + 12f)
        canvas.drawRoundRect(rect, 12f, 12f, labelBgPaint)
        canvas.drawText(text, cx, cy, textPaint)
    }

    private fun calculateDistanceMeters(
        lat1: Double, lon1: Double,
        lat2: Double, lon2: Double
    ): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}
