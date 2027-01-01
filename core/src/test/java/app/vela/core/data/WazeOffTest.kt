package app.vela.core.data

import app.vela.core.model.LatLng
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream

/** With "Live Waze alerts" off, no request goes to a Waze host, the guest registration included. */
class WazeOffTest {
    private val asked = ArrayList<String>()
    private var onRequest: () -> Unit = {}

    /** Every request ends here, written down with Waze's kind of answer. None reaches the network. */
    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val url = chain.request().url
        asked += url.host + url.encodedPath
        onRequest()
        val body = when {
            url.host == "rt.waze.com" -> field(1001, field(2220, field(1, "guest") + field(2, "pass") + field(3, "refresh")))
            url.encodedPath.endsWith("GetEnvironmentDiscovery") -> WazeInsightsClient.frameGrpcMessage(field(1, "wig-am.waze.com"))
            url.encodedPath.endsWith("getToken") -> WazeInsightsClient.frameGrpcMessage(field(1, "token"))
            else -> WazeInsightsClient.frameGrpcMessage(ByteArray(0))
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_2).code(200).message("")
            .header("grpc-status", "0").body(body.toResponseBody("application/grpc".toMediaType())).build()
    }.build()

    private fun field(n: Int, s: String) = field(n, s.toByteArray())
    private fun field(n: Int, b: ByteArray) = ByteArrayOutputStream().apply {
        fun varint(v: Int) { var x = v; while (x > 127) { write((x and 127) or 128); x = x ushr 7 }; write(x) }
        varint((n shl 3) or 2); varint(b.size); write(b)
    }.toByteArray()

    private fun look() = WazePoliceAlerts.fetchInBox(http, 38.54, -121.75, 38.56, -121.73)

    @Before fun fresh() { WazeInsightsClient.onSessionChanged = null; WazeInsightsClient.clear(); WazeInsightsClient.allowed = { false } }
    @After fun off() = fresh()

    @Test fun `off, nothing is asked and no guest is made`() {
        assertNull(look())
        assertNull(WazePoliceAlerts.fetchAlongCorridor(http, listOf(LatLng(38.54, -121.75), LatLng(38.56, -121.73))))
        WazePoliceAlerts.fetchAlongCorridor(http, listOf(LatLng(38.54, -121.75), LatLng(39.2, -121.0), LatLng(39.5, -120.5)))
        assertEquals(emptyList<String>(), asked)
        assertTrue(!WazeInsightsClient.hasCredentials())
    }

    @Test fun `on, a guest is made and the area asked for, and off again nothing more`() {
        WazeInsightsClient.allowed = { true }
        assertNotNull(look())
        assertEquals("rt.waze.com/rtserver/distrib/command", asked.first())
        assertTrue(asked.any { it.endsWith("getInsightsTile") })
        val n = asked.size
        WazeInsightsClient.allowed = { false }
        WazeInsightsClient.invalidateCache()
        assertNull(look())
        assertEquals(n, asked.size)
    }

    @Test fun `turned off in the middle of a fetch, the fetch stops there`() {
        var on = true
        WazeInsightsClient.allowed = { on }
        onRequest = { on = false }
        assertNull(look())
        assertEquals(1, asked.size)
    }
}
