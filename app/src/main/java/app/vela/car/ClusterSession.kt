package app.vela.car

import android.content.Intent
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.vela.core.location.LocationProvider
import app.vela.core.nav.NavSession
import app.vela.core.voice.VoiceGuide
import app.vela.offline.BasemapTileStore

/**
 * The instrument cluster's session: the driver's own map behind the wheel, with the route during a
 * drive. It has its own [CarMapRenderer], so its camera, size and surface are apart from the main
 * screen's, and it only reads the drive: [VelaCarSession] feeds [NavSession], speaks and publishes
 * the trip, from which the host draws the turn and the arrival. The host may open it with no drive,
 * and closes it when it likes.
 *
 * Off (dial `carClusterMap`), the screen is the bare template alone, with no map.
 */
internal class ClusterSession(
    private val locationProvider: LocationProvider,
    private val navSession: NavSession,
    private val basemapStore: BasemapTileStore,
    private val voice: VoiceGuide,
) : Session(), DefaultLifecycleObserver {

    private var renderer: CarMapRenderer? = null

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreateScreen(intent: Intent): Screen {
        if (app.vela.ui.AppTune.on("carClusterMap", true)) {
            CarLocationAccess.check(carContext)
            renderer = CarMapRenderer(carContext, locationProvider, navSession, basemapStore, voice = voice, cluster = true).also {
                // Tilted and heading-up with no route too, as the main screen's map-only landing.
                it.setDriveScreen(true)
                it.follow()
            }
        }
        return ClusterScreen(carContext, renderer)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        renderer?.stop()
        renderer = null
    }
}

/** A bare navigation template, the one kind the cluster allows, over [renderer]'s map. */
private class ClusterScreen(carContext: CarContext, private val renderer: CarMapRenderer?) :
    Screen(carContext), DefaultLifecycleObserver {

    init {
        lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        val map = renderer ?: return
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(map)
        map.start()
    }

    override fun onGetTemplate(): Template =
        NavigationTemplate.Builder()
            .setActionStrip(ActionStrip.Builder().addAction(Action.APP_ICON).build())
            .build()
}
