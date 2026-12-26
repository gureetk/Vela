package app.vela.car

import app.vela.core.model.LatLng
import app.vela.core.model.ManeuverType
import app.vela.core.nav.CardSteps
import app.vela.core.nav.NavSession
import app.vela.core.nav.TurnCard
import app.vela.core.nav.roadLabelAt
import app.vela.core.util.RoadNameShort

/**
 * The label on the cluster's map at the coming turn: the turn's glyph ([type]) and the road it
 * enters ([text], blank for an unnamed one), drawn beside the turn ([at]).
 */
internal data class CarTurnLabel(val at: LatLng, val type: ManeuverType, val text: String) {
    companion object {
        /** A step with no turn to point at. */
        private val UNLABELED = setOf(
            ManeuverType.DEPART, ManeuverType.ARRIVE, ManeuverType.CONTINUE, ManeuverType.STRAIGHT, ManeuverType.UNKNOWN,
        )

        /**
         * The label for the drive [s] at [speedMps], from the distance the turn card shows its
         * lanes at ([TurnCard.laneShowM]). None while the turn card leads with something else than
         * the turn ([CardSteps.lead]): off the route, away from a GPX track, or a stop before it.
         * [shown] gives a name as the app's language reads it ([app.vela.ui.nav.DriveNames.text]).
         */
        fun of(s: NavSession.State, speedMps: Double, shown: (String) -> String = { it }): CarTurnLabel? {
            if (!s.navigating || s.paused || s.arrived) return null
            val lead = CardSteps.lead(s.nav, s.nextStop?.label) as? CardSteps.Lead.Step ?: return null
            if (lead.meters > TurnCard.laneShowM(speedMps)) return null
            val mans = s.route?.maneuvers ?: return null
            val i = s.nav.stepIndex
            val turn = mans.getOrNull(i)?.takeIf { it.type !in UNLABELED } ?: return null
            // The road at the start of the turn's own leg.
            val road = roadLabelAt(mans, i + 1, turn.distanceMeters)?.let { RoadNameShort.shorten(shown(it)) }
            return CarTurnLabel(turn.location, turn.type, road.orEmpty())
        }

        /**
         * The left and top of a [w] by [h] label for a turn at [x], [y], [gap] off it: up and to the
         * right of it, or to the left where the right has no room, inside [area] and above the car's
         * arrow ([puck], null with none drawn). Null when the turn is outside [area] or the label
         * cannot clear the arrow. Boxes are left, top, right, bottom.
         */
        fun place(x: Float, y: Float, w: Float, h: Float, gap: Float, area: FloatArray, puck: FloatArray?): FloatArray? {
            if (x < area[0] || x > area[2] || y < area[1] || y > area[3]) return null
            if (w > area[2] - area[0] || h > area[3] - area[1]) return null
            val right = x + gap
            val left = (if (right + w <= area[2]) right else x - gap - w).coerceIn(area[0], area[2] - w)
            var top = (y - gap - h).coerceAtLeast(area[1])
            fun onPuck() = puck != null && left < puck[2] + gap && left + w > puck[0] - gap && top < puck[3] + gap && top + h > puck[1] - gap
            if (onPuck()) top = puck!![1] - gap - h
            return if (top < area[1] || onPuck()) null else floatArrayOf(left, top)
        }
    }
}
