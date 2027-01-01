package app.vela.car

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import app.vela.ui.map.NAV_TURN_EDGE_DP
import app.vela.ui.map.NAV_TURN_BACK_SLACK_DP
import app.vela.ui.map.NAV_TURN_MAX_EM
import app.vela.ui.map.NAV_TURN_NUDGE_DP
import app.vela.ui.map.NAV_TURN_TAIL_DP
import app.vela.ui.map.NAV_TURN_TEXT_DP
import app.vela.ui.map.TURN_CARD_SCALE
import app.vela.ui.map.TURN_CARD_SCALE_MAX
import app.vela.ui.map.TURN_CARD_SCALE_MIN
import app.vela.ui.map.TURN_CARD_SHADOW_ROOM_DP
import app.vela.ui.map.TurnCallout
import app.vela.ui.map.turnCalloutSide
import app.vela.ui.map.turnCardBitmap

/**
 * The bubble on the car map that names the street the next turn enters, its tail on the corner and
 * the turn's light or stop sign in it: the phone's ([TurnCallout], SPEC 4.9, Street callouts), in
 * the same frame with a sign or without one. The car's map paints it on its canvas, over the
 * snapshot and over the live map alike, so it is one bitmap made once per turn and side.
 */
internal class CarTurnBubble {
    private var of: TurnCallout? = null
    private var side = TurnCallout.CENTER
    private var art: Bitmap? = null
    private var artKey: List<Any>? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    /**
     * Draws [c] with its tail's tip at [tip], the corner on the surface, at [d] px a dp, on a map
     * turned to [bearing]. [area] is the part of the surface the map shows in: a corner outside it
     * has no bubble, and near its edge the bubble reaches the other way or stops at the edge.
     */
    fun draw(canvas: Canvas, c: TurnCallout, tip: PointF, area: Rect, bearing: Double, d: Float, night: Boolean, rtl: Boolean) {
        if (c !== of) { of = c; side = c.side }
        if (!area.contains(tip.x.toInt(), tip.y.toInt())) return
        val scale = app.vela.ui.AppTune.value("turnCardScale", TURN_CARD_SCALE.toDouble())
            .coerceIn(TURN_CARD_SCALE_MIN.toDouble(), TURN_CARD_SCALE_MAX.toDouble()).toFloat()
        // A light, a stop sign or a camera on the corner: the bubble moves off it over the street
        // the car does not take, as on the phone.
        val (nx, ny) = c.nudgeDeg?.let { CarLiveMath.nudge(it, bearing, NAV_TURN_NUDGE_DP * d) } ?: (0f to 0f)
        val room = TURN_CARD_SHADOW_ROOM_DP * d
        var bmp = artFor(c, scale, d, night, rtl)
        val fits = turnCalloutSide(
            c.side, side, tip.x + nx - area.left, area.width().toFloat(), bmp.width - 2f * room,
            NAV_TURN_EDGE_DP * d, NAV_TURN_BACK_SLACK_DP * d,
        )
        if (fits != side) { side = fits; bmp = artFor(c, scale, d, night, rtl) }
        val (left, top) = CarLiveMath.bubbleAt(
            tip.x + nx, tip.y + ny, bmp.width - 2f * room, bmp.height - 2f * room, NAV_TURN_TAIL_DP * d, side,
            floatArrayOf(area.left.toFloat(), area.top.toFloat(), area.right.toFloat(), area.bottom.toFloat()),
        )
        canvas.drawBitmap(bmp, left - room, top - room, paint)
    }

    private fun artFor(c: TurnCallout, scale: Float, d: Float, night: Boolean, rtl: Boolean): Bitmap {
        val key = listOf(c.label, c.control.orEmpty(), side, scale, d, night, rtl)
        art?.let { if (key == artKey) return it }
        return turnCardBitmap(c.label, c.control, side, rtl, night, d, NAV_TURN_TEXT_DP, NAV_TURN_MAX_EM, NAV_TURN_TAIL_DP, scale = scale)
            .also { art = it; artKey = key }
    }
}
