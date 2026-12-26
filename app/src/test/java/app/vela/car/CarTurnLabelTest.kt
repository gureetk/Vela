package app.vela.car

import app.vela.core.model.LatLng
import app.vela.core.model.Maneuver
import app.vela.core.model.ManeuverType
import app.vela.core.model.Route
import app.vela.core.model.RouteLeg
import app.vela.core.nav.NavSession
import app.vela.core.nav.NavState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarTurnLabelTest {
    private val corner = LatLng(38.55, -121.75)

    private fun state(
        meters: Double, type: ManeuverType = ManeuverType.TURN_LEFT, road: String? = "Main Street", offRoute: Boolean = false,
    ): NavSession.State {
        val steps = listOf(
            Maneuver(ManeuverType.DEPART, "", LatLng(38.54, -121.75), 1_100.0, 90.0, road = "First Street"),
            Maneuver(type, "", corner, 500.0, 40.0, road = road),
            Maneuver(ManeuverType.ARRIVE, "", LatLng(38.55, -121.756), 0.0, 0.0),
        )
        val route = Route(emptyList(), listOf(RouteLeg(1_600.0, 130.0, null, steps)), 1_600.0, 130.0, null)
        return NavSession.State(navigating = true, route = route, nav = NavState(stepIndex = 1, distanceToNextManeuver = meters, offRoute = offRoute))
    }

    @Test fun `the coming turn is labeled at its place with the road it enters`() {
        val label = CarTurnLabel.of(state(100.0), 10.0) { it.uppercase() }!!
        assertEquals(corner, label.at)
        assertEquals(ManeuverType.TURN_LEFT, label.type)
        assertEquals("MAIN", label.text.substringBefore(' '))
        assertEquals("", CarTurnLabel.of(state(100.0, road = null), 10.0)!!.text)
    }

    @Test fun `no label far from the turn, off the route, at a step with no turn or with no drive`() {
        assertNull(CarTurnLabel.of(state(1_000.0), 10.0))
        assertNull(CarTurnLabel.of(state(100.0, offRoute = true), 10.0))
        assertNull(CarTurnLabel.of(state(100.0, type = ManeuverType.CONTINUE), 10.0))
        assertNull(CarTurnLabel.of(state(100.0).copy(navigating = false), 10.0))
        assertNull(CarTurnLabel.of(state(100.0).copy(paused = true), 10.0))
    }

    private val area = floatArrayOf(600f, 150f, 1320f, 560f)
    private val puck = floatArrayOf(930f, 440f, 990f, 500f)

    private fun place(x: Float, y: Float, puck: FloatArray? = this.puck) = CarTurnLabel.place(x, y, 200f, 40f, 10f, area, puck)

    @Test fun `the label sits up and right of the turn, and left of it at the right edge`() {
        assertArrayEquals(floatArrayOf(970f, 250f), place(960f, 300f), 0f)
        assertArrayEquals(floatArrayOf(1040f, 250f), place(1250f, 300f), 0f)
        assertArrayEquals(floatArrayOf(970f, 150f), place(960f, 160f), 0f)
    }

    @Test fun `the label clears the arrow, and a turn out of view has none`() {
        assertArrayEquals(floatArrayOf(970f, 390f), place(960f, 470f), 0f)
        assertArrayEquals(floatArrayOf(970f, 420f), place(960f, 470f, puck = null), 0f)
        assertNull(place(960f, 100f))
        assertNull(place(1400f, 300f))
    }
}
