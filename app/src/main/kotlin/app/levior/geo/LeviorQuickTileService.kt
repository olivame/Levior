package app.levior.geo

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.levior.core.data.prefs.LeviorPreferencesRepository
import app.levior.core.location.LocationEngineController
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.MockSessionState
import app.levior.feature.joystick.JoystickOverlayService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android Quick Settings Tile ("悬锚") for 1-tap start/stop of the last simulated anchor from anywhere.
 */
@AndroidEntryPoint
class LeviorQuickTileService : TileService() {

    @Inject
    lateinit var locationController: LocationEngineController

    @Inject
    lateinit var preferences: LeviorPreferencesRepository

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        syncTileUi()
    }

    override fun onClick() {
        super.onClick()
        val running = locationController.sessionState.value is MockSessionState.Running
        if (running) {
            locationController.stopSimulation()
            if (locationController.joystickVisible.value) {
                JoystickOverlayService.hide(applicationContext)
            }
            syncTileUi()
            return
        }

        tileScope.launch {
            val cfg = runCatching { preferences.configFlow.first() }.getOrNull()
            if (cfg != null) {
                locationController.updateConfig(cfg)
            }
            val lastPoint = if (cfg != null) {
                GeoPoint(cfg.lastAnchorLat, cfg.lastAnchorLon, CoordinateSystem.WGS84)
            } else {
                GeoPoint.DEFAULT_BEIJING
            }
            val label = cfg?.lastAnchorName?.ifBlank { "上次落点" } ?: "北京市中心"
            val started = locationController.startSimulation(lastPoint, label)
            if (!started) {
                openAppSafely()
            }
            syncTileUi()
        }
    }

    private fun syncTileUi() {
        val tile = qsTile ?: return
        val session = locationController.sessionState.value
        when (session) {
            is MockSessionState.Running -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "悬锚"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = when {
                        session.isPaused -> "已暂停"
                        !session.anchorName.isNullOrBlank() -> session.anchorName
                        else -> "运行中"
                    }
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "悬锚"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "未运行"
                }
            }
        }
        tile.updateTile()
    }

    private fun openAppSafely() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                2001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }
}
