package app.vela.car

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.vela.core.data.WazeInsightsClient
import app.vela.core.data.WazePoliceAlerts
import app.vela.ui.GoogleFree
import app.vela.ui.WazeAlertsPrefs
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** The app's own settings code on an empty phone: what reaches Waze on a first run and after each
 *  switch. Every request is caught and refused here. On the fork's test branches only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WazeFirstRun {
    @Test fun firstRun() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val hosts = ArrayList<String>()
        val http = OkHttpClient.Builder().addInterceptor { hosts += it.request().url.host; throw IOException("caught") }.build()
        // A failed guest registration is not tried again for a minute: start each look fresh.
        fun look(): Int { hosts.clear(); WazeInsightsClient.clear(); WazePoliceAlerts.fetchInBox(http, 38.54, -121.75, 38.56, -121.73); return hosts.size }

        val beforeSettings = look()
        WazeAlertsPrefs.init(ctx); GoogleFree.init(ctx)
        assertFalse(WazeAlertsPrefs.masterOn.value)
        assertTrue(WazeAlertsPrefs.enabledCategories().isEmpty())
        val first = look()
        WazeAlertsPrefs.setEvadePolice(ctx, true)
        assertFalse(WazeAlertsPrefs.evadePoliceEffective())
        val evadeAlone = look()
        WazeAlertsPrefs.setMaster(ctx, true)
        val on = look()
        val onHosts = hosts.toSet()
        GoogleFree.set(ctx, true)
        val noGoogle = look()
        GoogleFree.set(ctx, false)
        WazeAlertsPrefs.setMaster(ctx, false)
        val off = look()
        WazeAlertsPrefs.masterOn.value = true
        WazeAlertsPrefs.init(ctx)
        val restarted = look()
        File("build/pictures").mkdirs()
        File("build/pictures/facts-waze.txt").writeText("requests to Waze: before settings $beforeSettings, first run $first, evade alone $evadeAlone, on $on $onHosts, no Google $noGoogle, off $off, restarted while off $restarted")
        assertEquals(listOf(0, 0, 0, 0, 0, 0), listOf(beforeSettings, first, evadeAlone, noGoogle, off, restarted))
        assertEquals(setOf("rt.waze.com"), onHosts)
    }
    private fun File(p: String) = java.io.File(p)
}
