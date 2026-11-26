package com.remaply.maps.compose.internal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Marker and puck images, drawn in code so the style needs no sprite of its own. */
internal object MapImages {
    const val PIN = "app-pin"
    const val PIN_ACTIVE = "app-pin-active"
    const val PUCK_ARROW = "app-puck-arrow"
    const val PUCK_DOT = "app-puck-dot"

    const val MARKER_COLOR = 0xFF1A73E8.toInt()
    const val ACTIVE_MARKER_COLOR = 0xFFD93025.toInt()
    private const val PUCK_COLOR = 0xFF1A73E8.toInt()

    /** A map pin: a circle with a point at the bottom, the anchor. */
    fun pin(color: Int, density: Float): Bitmap {
        val w = 28 * density
        val h = 40 * density
        val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val r = w / 2 - density
        val path = Path().apply {
            addArc(RectF(w / 2 - r, density, w / 2 + r, density + 2 * r), 150f, 240f)
            lineTo(w / 2, h - density)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0x33000000
            style = Paint.Style.STROKE
            strokeWidth = density
        })
        canvas.drawCircle(w / 2, density + r, r * 0.38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFFFFFFF.toInt() })
        return bitmap
    }

    /** The navigation puck: a blue disc with a white arrow pointing up (north before rotation). */
    fun puckArrow(density: Float): Bitmap {
        val size = 44 * density
        val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2
        canvas.drawCircle(c, c, c - density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 })
        canvas.drawCircle(c, c, c - 3 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
        canvas.drawCircle(c, c, c - 6 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PUCK_COLOR })
        val arrow = Path().apply {
            moveTo(c, c - 11 * density)
            lineTo(c + 8 * density, c + 9 * density)
            lineTo(c, c + 4 * density)
            lineTo(c - 8 * density, c + 9 * density)
            close()
        }
        canvas.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
        return bitmap
    }

    /** The user's position without a direction: a blue dot with a white ring. */
    fun puckDot(density: Float): Bitmap {
        val size = 24 * density
        val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2
        canvas.drawCircle(c, c, c - density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 })
        canvas.drawCircle(c, c, c - 2 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
        canvas.drawCircle(c, c, c - 5 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PUCK_COLOR })
        return bitmap
    }
}
