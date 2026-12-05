package app.levior.core.location

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.levior.core.model.GeoPoint
import app.levior.core.model.JoystickVector
import app.levior.core.model.MockConfig
import app.levior.core.model.MockErrorReason
import app.levior.core.model.MockSessionState
import app.levior.core.model.MotionMode
import app.levior.core.model.RouteInterpolator
import app.levior.core.model.RouteLoopMode
import app.levior.core.model.RoutePlaybackState
import app.levior.core.model.SimulatedRoute
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-process reactive bridge coordinating Main UI, Floating Joystick Overlay, Quick Settings Tile,
 * Automation Receiver, and LeviorLocationService.
 */
@Singleton
class LocationEngineController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionChecker: PermissionPreflightChecker,
) {
    private val _sessionState = MutableStateFlow<MockSessionState>(MockSessionState.Idle)
    val sessionState: StateFlow<MockSessionState> = _sessionState.asStateFlow()

    private val _config = MutableStateFlow(MockConfig())
    val config: StateFlow<MockConfig> = _config.asStateFlow()

    private val _motionMode = MutableStateFlow(MotionMode.WALK)
    val motionMode: StateFlow<MotionMode> = _motionMode.asStateFlow()

    private val _joystickVector = MutableStateFlow(JoystickVector.ZERO)
    val joystickVector: StateFlow<JoystickVector> = _joystickVector.asStateFlow()

    private val _joystickVisible = MutableStateFlow(false)
    val joystickVisible: StateFlow<Boolean> = _joystickVisible.asStateFlow()

    private val _routePlayback = MutableStateFlow<RoutePlaybackState?>(null)
    val routePlayback: StateFlow<RoutePlaybackState?> = _routePlayback.asStateFlow()

    @Volatile
    internal var pendingStartPoint: GeoPoint? = null
        private set

    @Volatile
    internal var pendingStartName: String? = null
        private set

    fun startSimulation(point: GeoPoint, label: String? = null): Boolean {
        val health = permissionChecker.inspect()
        if (!health.fineLocationGranted && !health.coarseLocationGranted) {
            _sessionState.value = MockSessionState.Error(MockErrorReason.MISSING_LOCATION_PERMISSION)
            return false
        }
        if (!health.notificationGranted) {
            _sessionState.value = MockSessionState.Error(MockErrorReason.MISSING_NOTIFICATION_PERMISSION)
            return false
        }
        if (!health.mockAppSelected) {
            _sessionState.value = MockSessionState.Error(MockErrorReason.MOCK_APP_NOT_SELECTED)
            return false
        }

        val wgs = point.toWgs84()
        pendingStartPoint = wgs
        pendingStartName = label

        val current = _sessionState.value
        if (current is MockSessionState.Running) {
            teleport(wgs, label)
            return true
        }

        return try {
            val intent = Intent(context, LeviorLocationService::class.java).apply {
                action = LeviorLocationService.ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
            true
        } catch (t: Throwable) {
            _sessionState.value = MockSessionState.Error(
                reason = MockErrorReason.FOREGROUND_START_BLOCKED,
                detail = t.message,
            )
            false
        }
    }

    fun startRouteSimulation(
        route: SimulatedRoute,
        mode: MotionMode = _motionMode.value,
        loopMode: RouteLoopMode = RouteLoopMode.ONCE,
        speedMultiplier: Float = 1.0f,
    ): Boolean {
        if (!route.isPlayable) return false
        setMotionMode(mode)
        val initialPlayback = RoutePlaybackState(
            route = route,
            distanceTraveledMeters = 0.0,
            speedMultiplier = speedMultiplier.coerceIn(0.5f, 10f),
            loopMode = loopMode,
            isReversing = false,
            isFinished = false,
        )
        _routePlayback.value = initialPlayback
        val startSample = RouteInterpolator.sampleAt(route, 0.0)
        val ok = startSimulation(startSample.point, route.name)
        if (!ok) {
            _routePlayback.value = null
            return false
        }
        // Unpause automatically when starting a route
        _sessionState.update { state ->
            if (state is MockSessionState.Running) {
                state.copy(isPaused = false, bearingDegrees = startSample.bearingDegrees)
            } else {
                state
            }
        }
        return true
    }

    fun stopRoutePlayback() {
        _routePlayback.value = null
    }

    fun setRouteSpeedMultiplier(multiplier: Float) {
        val clamped = multiplier.coerceIn(0.5f, 10f)
        _routePlayback.update { it?.copy(speedMultiplier = clamped) }
    }

    fun setRouteLoopMode(loopMode: RouteLoopMode) {
        _routePlayback.update { state ->
            state?.copy(loopMode = loopMode, isFinished = false)
        }
    }

    fun seekRouteProgress(progress: Float) {
        val playback = _routePlayback.value ?: return
        val clampedDist = (progress.coerceIn(0f, 1f) * playback.route.totalDistanceMeters)
        val updated = playback.copy(
            distanceTraveledMeters = clampedDist,
            isFinished = false,
        )
        _routePlayback.value = updated
        val sample = RouteInterpolator.sampleAt(updated.route, clampedDist, updated.isReversing)
        _sessionState.update { state ->
            if (state is MockSessionState.Running) {
                state.copy(
                    anchorPoint = sample.point,
                    currentPoint = sample.point,
                    bearingDegrees = sample.bearingDegrees,
                )
            } else {
                state
            }
        }
    }

    fun teleport(point: GeoPoint, label: String? = null) {
        val wgs = point.toWgs84()
        pendingStartPoint = wgs
        pendingStartName = label
        var wasRunning = false
        _sessionState.update { state ->
            if (state is MockSessionState.Running) {
                wasRunning = true
                state.copy(
                    anchorPoint = wgs,
                    currentPoint = wgs,
                    anchorName = label ?: state.anchorName,
                    speedMps = 0f,
                )
            } else {
                state
            }
        }
        if (wasRunning) {
            runCatching {
                val intent = Intent(context, LeviorLocationService::class.java).apply {
                    action = LeviorLocationService.ACTION_TELEPORT
                }
                context.startService(intent)
            }
        }
    }

    fun stopSimulation() {
        _joystickVector.value = JoystickVector.ZERO
        _routePlayback.value = null
        _sessionState.value = MockSessionState.Idle
        runCatching {
            val intent = Intent(context, LeviorLocationService::class.java).apply {
                action = LeviorLocationService.ACTION_STOP
            }
            context.stopService(intent)
        }
    }

    fun togglePause() {
        _sessionState.update { state ->
            if (state is MockSessionState.Running) {
                state.copy(isPaused = !state.isPaused, speedMps = 0f)
            } else {
                state
            }
        }
    }

    fun setPaused(paused: Boolean) {
        _sessionState.update { state ->
            if (state is MockSessionState.Running) {
                state.copy(isPaused = paused, speedMps = if (paused) 0f else state.speedMps)
            } else {
                state
            }
        }
    }

    fun setMotionMode(mode: MotionMode) {
        _motionMode.value = mode
        _sessionState.update { state ->
            if (state is MockSessionState.Running) state.copy(motionMode = mode) else state
        }
    }

    fun updateJoystickVector(vector: JoystickVector) {
        _joystickVector.value = vector
    }

    fun updateConfig(newConfig: MockConfig) {
        _config.value = newConfig
    }

    fun setJoystickVisible(visible: Boolean) {
        _joystickVisible.value = visible
    }

    fun clearError() {
        if (_sessionState.value is MockSessionState.Error) {
            _sessionState.value = MockSessionState.Idle
        }
    }

    internal fun publishState(state: MockSessionState) {
        _sessionState.value = state
    }

    internal fun updateRoutePlayback(playback: RoutePlaybackState?) {
        _routePlayback.value = playback
    }

    internal fun updateRunningPoint(
        anchor: GeoPoint,
        emitted: GeoPoint,
        bearingDegrees: Float,
        speedMps: Float,
    ) {
        _sessionState.update { state ->
            if (state is MockSessionState.Running) {
                state.copy(
                    anchorPoint = anchor,
                    currentPoint = emitted,
                    bearingDegrees = bearingDegrees,
                    speedMps = speedMps,
                )
            } else {
                state
            }
        }
    }
}
