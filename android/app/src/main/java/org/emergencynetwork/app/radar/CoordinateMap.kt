package org.emergencynetwork.app.radar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import org.emergencynetwork.app.R
import org.emergencynetwork.app.peer.MapPin
import org.emergencynetwork.app.ui.NetworkUi
import kotlin.math.*

data class MapMarker(val label: String, val pin: MapPin, val own: Boolean, val name: String = label, val id: String = label)

/** North-up local coordinate map. The same metre scale is used on both axes. */
class CoordinateMap(context: Context) : View(context) {
    var markers = emptyList<MapMarker>()
        set(value) { field = value; invalidate() }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density

    init {
        background = NetworkUi.shape(context, R.color.info_surface, 18)
        clipToOutline = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width / density
        val h = height / density
        canvas.save()
        canvas.scale(density, density)
        pen.color = context.getColor(R.color.outline)
        pen.strokeWidth = 0.8f
        var x = w / 2 % 24
        while (x < w) { canvas.drawLine(x, 0f, x, h, pen); x += 24 }
        var y = h / 2 % 24
        while (y < h) { canvas.drawLine(0f, y, w, y, pen); y += 24 }
        pen.color = context.getColor(R.color.text_secondary)
        pen.textSize = 12f
        pen.textAlign = Paint.Align.LEFT
        canvas.drawText("↑ N", 14f, 22f, pen)
        if (markers.isEmpty()) {
            pen.textAlign = Paint.Align.CENTER
            canvas.drawText(NetworkUi.words(context,"Waiting for a location","स्थान की प्रतीक्षा है"), w / 2, h / 2, pen)
        } else drawPins(canvas, w, h)
        canvas.restore()
    }

    private fun drawPins(canvas: Canvas, w: Float, h: Float) {
        val origin = markers.first().pin
        val metres = 111_195.0
        val lonScale = metres * cos(Math.toRadians(origin.latitude)).coerceAtLeast(0.000001)
        val points = markers.map {
            val longitudeOffset = ((it.pin.longitude - origin.longitude + 540) % 360) - 180
            longitudeOffset * lonScale to (it.pin.latitude - origin.latitude) * metres
        }
        val left = points.indices.minOf { points[it].first - markers[it].pin.accuracy }
        val right = points.indices.maxOf { points[it].first + markers[it].pin.accuracy }
        val bottom = points.indices.minOf { points[it].second - markers[it].pin.accuracy }
        val top = points.indices.maxOf { points[it].second + markers[it].pin.accuracy }
        val scale = min((w - 52).coerceAtLeast(1f) / max(100.0, right - left),
            (h - 70).coerceAtLeast(1f) / max(100.0, top - bottom))
        points.forEachIndexed { i, (east, north) ->
            val marker = markers[i]
            val x = (w / 2 + (east - (left + right) / 2) * scale).toFloat()
            val y = (h / 2 - (north - (bottom + top) / 2) * scale).toFloat()
            val color = context.getColor(if (marker.own) R.color.secondary else R.color.primary)
            val radius = (marker.pin.accuracy * scale).toFloat()
            pen.color = color
            pen.alpha = 38
            canvas.drawCircle(x, y, radius, pen)
            pen.alpha = 255
            canvas.drawCircle(x, y, 10f, pen)
            pen.color = context.getColor(if (marker.own) R.color.card_background else R.color.on_primary)
            pen.textAlign = Paint.Align.CENTER
            pen.textSize = 12f
            canvas.drawText(marker.label, x, y + 4f, pen)
        }
        val length = 10.0.pow(floor(log10(64 / scale)))
        val bar = (length * scale).toFloat()
        pen.color = context.getColor(R.color.on_surface)
        pen.strokeWidth = 2f
        pen.textAlign = Paint.Align.LEFT
        canvas.drawLine(14f, h - 12, 14 + bar, h - 12, pen)
        canvas.drawText(if (length >= 1000) "${(length / 1000).toInt()} km" else "${length.toInt()} m", 14f, h - 18, pen)
    }
}
