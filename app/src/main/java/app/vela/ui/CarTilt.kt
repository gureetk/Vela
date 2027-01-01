package app.vela.ui

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import app.vela.car.CarFraming

/**
 * How far the car map tilts while it follows the car. [button] puts a tilt button among the drive's
 * map buttons, off by default: the strip there is kept to recenter and the overview. Each press of
 * the button takes the next angle of [CarFraming.TILTS], and the angle stays for later drives.
 * With the button off the map takes the phone's drive tilt, so an angle picked once never stays
 * behind with no button to change it.
 */
object CarTilt {
    val button = mutableStateOf(false)
    private val picked = mutableStateOf(CarFraming.NAV_TILT_DEG)

    /** The tilt the following view wants, degrees. */
    val deg: Double get() = if (button.value) picked.value else CarFraming.NAV_TILT_DEG

    fun init(context: Context) {
        button.value = prefs(context).getBoolean(BUTTON_KEY, false)
        picked.value = CarFraming.tiltNear(prefs(context).getFloat(DEG_KEY, CarFraming.NAV_TILT_DEG.toFloat()).toDouble())
    }

    fun setButton(context: Context, value: Boolean) {
        button.value = value
        prefs(context).edit().putBoolean(BUTTON_KEY, value).apply()
    }

    /** The button: the next angle. */
    fun next(context: Context) {
        picked.value = CarFraming.tiltAfter(picked.value)
        prefs(context).edit().putFloat(DEG_KEY, picked.value.toFloat()).apply()
    }

    private fun prefs(c: Context) = c.getSharedPreferences("vela_settings", Context.MODE_PRIVATE)
    private const val BUTTON_KEY = "car_tilt_button"
    private const val DEG_KEY = "car_tilt_deg"
}
