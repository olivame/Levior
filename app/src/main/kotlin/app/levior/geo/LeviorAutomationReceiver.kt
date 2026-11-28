package app.levior.geo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.levior.core.data.prefs.LeviorPreferencesRepository
import app.levior.core.location.LocationEngineController
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.MotionMode
import app.levior.feature.joystick.JoystickOverlayService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Opt-in external automation interface for ADB scripts, Tasker, MacroDroid, and CI UI testing.
 * Strictly gated by `config.automationApiEnabled` (OFF by default).
 *
 * Example ADB commands:
 *   adb shell am broadcast -a app.levior.geo.action.START -n app.levior.geo/.LeviorAutomationReceiver \
 *     --ed lat 39.90872 --ed lon 116.39748 --es system WGS84 --es name "Tiananmen"
 *   adb shell am broadcast -a app.levior.geo.action.MOVE -n app.levior.geo/.LeviorAutomationReceiver \
 *     --ed lat 39.90919 --ed lon 116.46184
 *   adb shell am broadcast -a app.levior.geo.action.STOP -n app.levior.geo/.LeviorAutomationReceiver
 */
@AndroidEntryPoint
class LeviorAutomationReceiver : BroadcastReceiver() {

    @Inject
    lateinit var locationController: LocationEngineController

    @Inject
    lateinit var preferences: LeviorPreferencesRepository

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cfg = preferences.configFlow.first()
                if (!cfg.automationApiEnabled) return@launch
                locationController.updateConfig(cfg)

                when (action) {
                    ACTION_START -> {
                        val point = extractGeoPoint(intent) ?: GeoPoint(cfg.lastAnchorLat, cfg.lastAnchorLon)
                        val name = intent.getStringExtra(EXTRA_NAME)?.trim()?.takeIf { it.isNotEmpty() } ?: "自动化落点"
                        extractMode(intent)?.let { locationController.setMotionMode(it) }
                        extractDouble(intent, EXTRA_SPEED)?.let { speed ->
                            preferences.setSpeed(locationController.motionMode.value, speed)
                        }
                        extractDouble(intent, EXTRA_ALTITUDE)?.let { alt ->
                            preferences.setAltitude(alt)
                        }
                        preferences.setLastAnchor(point, name)
                        locationController.startSimulation(point, name)
                    }
                    ACTION_MOVE -> {
                        val point = extractGeoPoint(intent) ?: return@launch
                        val name = intent.getStringExtra(EXTRA_NAME)?.trim()?.takeIf { it.isNotEmpty() }
                        preferences.setLastAnchor(point, name ?: "自动化落点")
                        locationController.teleport(point, name)
                    }
                    ACTION_PAUSE -> locationController.setPaused(true)
                    ACTION_RESUME -> locationController.setPaused(false)
                    ACTION_STOP -> {
                        locationController.stopSimulation()
                        if (locationController.joystickVisible.value) {
                            JoystickOverlayService.hide(context.applicationContext)
                        }
                    }
                    ACTION_JOYSTICK -> {
                        val show = intent.getBooleanExtra(EXTRA_SHOW, true)
                        if (show) {
                            JoystickOverlayService.show(context.applicationContext)
                        } else {
                            JoystickOverlayService.hide(context.applicationContext)
                        }
                    }
                    ACTION_SET_SPEED -> {
                        val mode = extractMode(intent) ?: locationController.motionMode.value
                        locationController.setMotionMode(mode)
                        extractDouble(intent, EXTRA_SPEED)?.let { speed ->
                            preferences.setSpeed(mode, speed)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun extractGeoPoint(intent: Intent): GeoPoint? {
        val lat = extractDouble(intent, EXTRA_LAT) ?: return null
        val lon = extractDouble(intent, EXTRA_LON) ?: return null
        val systemName = intent.getStringExtra(EXTRA_SYSTEM)?.trim()?.uppercase()
        val system = CoordinateSystem.entries.firstOrNull { it.name == systemName } ?: CoordinateSystem.WGS84
        return GeoPoint(lat, lon, system).takeIf { it.isValid }?.toWgs84()
    }

    private fun extractMode(intent: Intent): MotionMode? {
        val raw = intent.getStringExtra(EXTRA_MODE)?.trim()?.uppercase() ?: return null
        return MotionMode.entries.firstOrNull { it.name == raw }
    }

    private fun extractDouble(intent: Intent, key: String): Double? {
        val extras = intent.extras ?: return null
        if (!extras.containsKey(key)) return null
        return when (val v = extras.get(key)) {
            is Double -> v
            is Float -> v.toDouble()
            is Int -> v.toDouble()
            is Long -> v.toDouble()
            is String -> v.trim().toDoubleOrNull()
            else -> null
        }?.takeIf { it.isFinite() }
    }

    companion object {
        const val ACTION_START = "app.levior.geo.action.START"
        const val ACTION_MOVE = "app.levior.geo.action.MOVE"
        const val ACTION_PAUSE = "app.levior.geo.action.PAUSE"
        const val ACTION_RESUME = "app.levior.geo.action.RESUME"
        const val ACTION_STOP = "app.levior.geo.action.STOP"
        const val ACTION_JOYSTICK = "app.levior.geo.action.JOYSTICK"
        const val ACTION_SET_SPEED = "app.levior.geo.action.SET_SPEED"

        const val EXTRA_LAT = "lat"
        const val EXTRA_LON = "lon"
        const val EXTRA_SYSTEM = "system"
        const val EXTRA_NAME = "name"
        const val EXTRA_MODE = "mode"
        const val EXTRA_SPEED = "speed"
        const val EXTRA_ALTITUDE = "altitude"
        const val EXTRA_SHOW = "show"
    }
}
