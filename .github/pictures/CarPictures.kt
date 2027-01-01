package app.vela.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import androidx.car.app.CarContext
import androidx.test.core.app.ApplicationProvider
import app.vela.core.data.MapDataSource
import app.vela.core.data.TrafficControl
import app.vela.core.diag.DiagLog
import app.vela.core.feedback.Haptics
import app.vela.core.location.LocationProvider
import app.vela.core.model.LatLng
import app.vela.core.model.Maneuver
import app.vela.core.model.ManeuverType
import app.vela.core.model.Route
import app.vela.core.model.RouteLeg
import app.vela.core.nav.NavSession
import app.vela.core.nav.NavState
import app.vela.core.voice.VoiceGuide
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Pictures of what the car map's overlay code draws, over a made-up grid of streets seen through
 *  the map's own camera. For a look before a drive; on the fork's test branches only. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class CarPictures {
    private val lat0 = 38.5449
    private val lng0 = -121.7405
    private val mLat = 111_320.0
    private val mLng = mLat * cos(Math.toRadians(lat0))
    private fun at(e: Double, n: Double) = LatLng(lat0 + n / mLat, lng0 + e / mLng)

    private fun set(o: Any, name: String, v: Any?) =
        o.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(o, v)

    private fun call(o: Any, name: String, vararg a: Any?): Any? {
        val m = o.javaClass.declaredMethods.first { it.name.substringBefore('$') == name && it.parameterCount == a.size }
        return m.apply { isAccessible = true }.invoke(o, *a)
    }

    private fun renderer(ctx: Context, state: NavSession.State): CarMapRenderer {
        val data = java.lang.reflect.Proxy.newProxyInstance(MapDataSource::class.java.classLoader, arrayOf(MapDataSource::class.java)) { _, _, _ -> null } as MapDataSource
        val diag = DiagLog(ctx)
        val session = NavSession(data, VoiceGuide(ctx), Haptics(ctx), diag)
        @Suppress("UNCHECKED_CAST")
        (NavSession::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(session) as MutableStateFlow<NavSession.State>).value = state
        val owner = object : androidx.lifecycle.LifecycleOwner { override val lifecycle = androidx.lifecycle.LifecycleRegistry(this) }
        val car = CarContext.create(owner.lifecycle)
        android.content.ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java).apply { isAccessible = true }.invoke(car, ctx)
        return CarMapRenderer(car, LocationProvider(ctx, diag), session)
    }

    /** The ground seen by [cam] on a [w] by [h] map, MapLibre's perspective. */
    private fun projector(cam: CarCam, w: Int, h: Int) = CarProjector { lat, lng ->
        val mpp = CarLiveMath.metersPerPixel(cam.lat, cam.zoom)
        val e = (lng - cam.lng) * mLng / mpp; val n = (lat - cam.lat) * mLat / mpp
        val b = Math.toRadians(cam.bearing)
        val right = e * cos(b) - n * sin(b); val ahead = e * sin(b) + n * cos(b)
        val p = Math.toRadians(cam.tilt); val d = CarFraming.cameraDistancePx(h.toDouble())
        val depth = d + ahead * sin(p)
        if (depth < 1.0) null else PointF((w / 2.0 + (cam.padLeft - cam.padRight) / 2 + right * d / depth).toFloat(), (h / 2.0 - ahead * cos(p) * d / depth).toFloat())
    }

    private fun picture(
        name: String, w: Int, h: Int, toTurnM: Double, left: Boolean = false, control: TrafficControl.Kind? = TrafficControl.Kind.SIGNAL,
        road: String = "Covell Boulevard", turn: String = "Anderson Road", tilt: Double = 55.0, visible: Rect = Rect(0, 0, w, h),
        stable: Rect = visible, night: Boolean = true, zoom: Double = 17.0, following: Boolean = true,
    ) {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        app.vela.ui.theme.AppTheme.mode.value = if (night) app.vela.ui.theme.ThemeMode.DARK else app.vela.ui.theme.ThemeMode.LIGHT
        val side = if (left) -1.0 else 1.0
        // North for a kilometer, then off to the side.
        val line = (0..100).map { at(0.0, it * 10.0) } + (1..60).map { at(side * it * 10.0, 1000.0) }
        val steps = listOf(
            Maneuver(ManeuverType.DEPART, "Head north", line.first(), 1000.0, 90.0, road = road),
            Maneuver(if (left) ManeuverType.TURN_LEFT else ManeuverType.TURN_RIGHT, "Turn onto $turn", line[100], 600.0, 60.0, road = turn),
            Maneuver(ManeuverType.ARRIVE, "Arrive", line.last(), 0.0, 0.0),
        )
        val route = Route(line, listOf(RouteLeg(1600.0, 150.0, null, steps)), 1600.0, 150.0, null)
        val here = at(0.0, 1000.0 - toTurnM)
        val r = renderer(ctx, NavSession.State(navigating = true, route = route, nav = NavState(stepIndex = 1, distanceToNextManeuver = toTurnM, traveledM = 1000.0 - toTurnM)))
        CarBridge.controls.value = line to listOfNotNull(control?.let { TrafficControl(at(side * -4.0, 998.0), it) })
        set(r, "width", w); set(r, "height", h); set(r, "surfaceDpi", 160)
        set(r, "visible", visible); set(r, "stable", stable)
        set(r, "puck", here); set(r, "center", here); set(r, "zoom", zoom); set(r, "tilt", if (following) tilt else 0.0)
        set(r, "following", following); set(r, "speedLimitKmh", 50.0)
        val cam = r.liveCamera()!!
        val proj = projector(cam, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(if (night) Color.parseColor("#1b2433") else Color.parseColor("#f3f4f6"))
        fun stroke(a: LatLng, b: LatLng, px: Float, color: Int) {
            val path = Path(); var on = false
            for (i in 0..200) {
                val t = i / 200.0
                val p = proj.toScreen(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t)
                if (p == null) { on = false; continue }
                if (on) path.lineTo(p.x, p.y) else { path.moveTo(p.x, p.y); on = true }
            }
            c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px; this.color = color; strokeJoin = Paint.Join.ROUND })
        }
        val street = if (night) Color.parseColor("#3a4759") else Color.WHITE
        for (k in -6..10) { stroke(at(-900.0, 1000.0 + k * 120.0), at(900.0, 1000.0 + k * 120.0), 14f, street); stroke(at(k * 110.0, -200.0), at(k * 110.0, 2200.0), 14f, street) }
        stroke(here, at(0.0, 1000.0), 20f, Color.parseColor("#1f6feb")); stroke(at(0.0, 1000.0), at(side * 600.0, 1000.0), 20f, Color.parseColor("#1f6feb"))
        // What the live map's own layer shows at the corner, by the renderer's list.
        for (m in r.corridor()) proj.toScreen(m.at.lat, m.at.lng)?.let { p ->
            val g = if (m.kind == CarMapRenderer.KIND_LIGHT) r.lightBitmap() else r.stopBitmap()
            val gh = CarMapRenderer.controlGlyphPx(r.scale(), zoom) * if (m.kind == CarMapRenderer.KIND_LIGHT) CarMapRenderer.LIGHT_TALL else 1f
            val gw = gh * g.width / g.height
            c.drawBitmap(g, null, android.graphics.RectF(p.x - gw / 2, p.y - gh / 2, p.x + gw / 2, p.y + gh / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        r.drawLiveOverlay(c, proj, cam, here)
        // The overlay swallows what a piece throws: call the two that matter once more, bare.
        call(r, "drawRoadName", Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        if (r.javaClass.declaredMethods.any { it.name == "drawTurnBubble" }) call(r, "drawTurnBubble", Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)), proj, cam.bearing)
        val dir = File("build/pictures").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        assertTrue("$name is blank", px.toSet().size > 20)
        // What was drawn where, in words.
        fun f(n: String) = (r.javaClass.getDeclaredField(n).apply { isAccessible = true }.get(r) as android.graphics.RectF).let { "${it.left.toInt()},${it.top.toInt()},${it.right.toInt()},${it.bottom.toInt()}" }
        fun box(color: Int): String {
            var l = w; var t = h; var rr = -1; var b = -1
            for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] == color) { l = minOf(l, x); t = minOf(t, y); rr = maxOf(rr, x); b = maxOf(b, y) }
            return if (rr < 0) "none" else "$l,$t,$rr,$b"
        }
        val corner = proj.toScreen(at(0.0, 1000.0).lat, lng0)
        File(dir, "facts.txt").appendText("$name map=${w}x$h arrow=${f("puckBox")} roadpill=${f("roadPillRect")} corner=${corner?.x?.toInt()},${corner?.y?.toInt()} bubbleblue=${box(0xFF1A66D9.toInt())} stopred=${box(0xFFD32F2F.toInt())} housing=${box(0xFF263238.toInt())} mapglyphs=${r.corridor().size}\n")
    }

    @Test fun tall() = picture("tall-light", 1000, 1600, 130.0)
    @Test fun tallNarrowStable() = picture("tall-stable-narrower", 1000, 1600, 130.0, stable = Rect(0, 0, 800, 1600))
    @Test fun tallDay() = picture("tall-day-stop-left", 1000, 1600, 130.0, left = true, control = TrafficControl.Kind.STOP, night = false)
    @Test fun tallPlain() = picture("tall-no-sign", 1000, 1600, 130.0, control = null)
    @Test fun tallPanned() = picture("tall-panned", 1000, 1600, 130.0, following = false)
    @Test fun tallLong() = picture("tall-long-names", 1000, 1600, 130.0, road = "Martin Luther King Junior Boulevard North", turn = "Old Davis Road and Research Park Drive")
    @Test fun wide() = picture("wide", 1280, 720, 90.0, visible = Rect(400, 0, 1200, 720))
    @Test fun short() = picture("short", 800, 480, 60.0, visible = Rect(0, 0, 720, 412))
    @Test fun tilt30() = picture("tilt-30", 1000, 1600, 130.0, tilt = 30.0)
    @Test fun tilt0() = picture("tilt-0", 1000, 1600, 130.0, tilt = 0.0)
}
