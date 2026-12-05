package app.levior.core.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.levior.core.model.CoordinateConverter
import app.levior.core.model.GeoPoint
import app.levior.core.model.MockErrorReason
import app.levior.core.model.MockSessionState
import app.levior.core.model.RouteInterpolator
import kotlin.random.Random
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android 17 (API 37) compliant location foreground service.
 * Declares FOREGROUND_SERVICE_TYPE_LOCATION and streams realistic coordinates to TestProviderInjector.
 */
@AndroidEntryPoint
class LeviorLocationService : LifecycleService() {

    @Inject
    lateinit var controller: LocationEngineController

    @Inject
    lateinit var injector: TestProviderInjector

    private val driftGenerator = DriftGenerator()
    private var injectionJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var notificationUpdateTick = 0

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                stopAndCleanup()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                controller.togglePause()
                refreshNotification()
                return START_STICKY
            }
            ACTION_TELEPORT -> {
                pushImmediateBurst()
                refreshNotification()
                return START_STICKY
            }
            ACTION_START, null -> {
                startSimulationLoop()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startSimulationLoop() {
        val startPoint = controller.pendingStartPoint ?: GeoPoint.DEFAULT_BEIJING
        val startName = controller.pendingStartName

        val foregroundOk = runCatching {
            val notification = buildNotification(startPoint, startName, paused = false)
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                } else {
                    0
                },
            )
        }.onFailure { err ->
            controller.publishState(
                MockSessionState.Error(
                    reason = MockErrorReason.FOREGROUND_START_BLOCKED,
                    detail = err.message,
                )
            )
        }.isSuccess

        if (!foregroundOk) {
            stopSelf()
            return
        }

        val providersResult = injector.prepareProviders()
        val activeProviders = providersResult.getOrElse { err ->
            val reason = if (err is SecurityException) {
                MockErrorReason.MOCK_APP_NOT_SELECTED
            } else {
                MockErrorReason.PROVIDER_INJECTION_FAILED
            }
            controller.publishState(MockSessionState.Error(reason, err.message))
            stopAndCleanup()
            return
        }

        controller.publishState(
            MockSessionState.Running(
                anchorPoint = startPoint,
                currentPoint = startPoint,
                anchorName = startName,
                bearingDegrees = 0f,
                speedMps = 0f,
                motionMode = controller.motionMode.value,
                isPaused = false,
                startedAtEpochMs = System.currentTimeMillis(),
                activeProviders = activeProviders,
            )
        )

        acquireWakeLock()

        // Synchronous immediate push BEFORE returning so mLastLocation & passive/GMS caches
        // are overwritten instantaneously before the user switches to WeChat or another app.
        val initialCfg = controller.config.value
        val firstPush = injector.pushLocation(
            point = startPoint,
            config = initialCfg,
            bearingDegrees = 0f,
            speedMps = 0f,
        )
        if (firstPush.isFailure) {
            val err = firstPush.exceptionOrNull()
            val reason = if (err is SecurityException) {
                MockErrorReason.MOCK_APP_NOT_SELECTED
            } else {
                MockErrorReason.PROVIDER_INJECTION_FAILED
            }
            controller.publishState(MockSessionState.Error(reason, err?.message))
            stopAndCleanup()
            return
        }

        injectionJob?.cancel()
        injectionJob = lifecycleScope.launch(Dispatchers.Default) {
            // Fast 3-pulse warm-up burst (< 320 ms) to flush AOSP + GMS + passive location caches
            for (warmDelay in longArrayOf(60L, 100L, 150L)) {
                delay(warmDelay)
                val s = controller.sessionState.value as? MockSessionState.Running ?: return@launch
                if (!s.isPaused) {
                    injector.pushLocation(
                        point = s.currentPoint,
                        config = controller.config.value,
                        bearingDegrees = s.bearingDegrees,
                        speedMps = s.speedMps,
                    )
                }
            }

            while (isActive) {
                val state = controller.sessionState.value
                if (state !is MockSessionState.Running) break

                val cfg = controller.config.value
                val intervalMs = cfg.updateIntervalMs.coerceIn(200L, 2_000L)

                if (!state.isPaused) {
                    val vector = controller.joystickVector.value
                    val activeRoute = controller.routePlayback.value
                    var anchor = state.anchorPoint
                    var bearing = state.bearingDegrees
                    var speed = 0f
                    var routeElevation: Double? = null

                    val emitted = when {
                        vector.isActive -> {
                            val maxSpeed = cfg.speedFor(state.motionMode)
                            val effectiveSpeed = maxSpeed * vector.magnitude.coerceIn(0f, 1f)
                            val stepMeters = effectiveSpeed * (intervalMs / 1000.0)
                            bearing = vector.angleDegrees
                            speed = effectiveSpeed.toFloat()
                            anchor = CoordinateConverter.stepByVector(anchor, bearing.toDouble(), stepMeters)
                            anchor
                        }
                        activeRoute != null && !activeRoute.isFinished -> {
                            val baseSpeed = cfg.speedFor(state.motionMode) * activeRoute.speedMultiplier
                            val jitterFactor = 1.0 + Random.nextDouble(-0.06, 0.06)
                            val effectiveSpeed = (baseSpeed * jitterFactor).coerceAtLeast(0.2)
                            val stepMeters = effectiveSpeed * (intervalMs / 1000.0)
                            val advanced = RouteInterpolator.advance(activeRoute, stepMeters)
                            val sample = RouteInterpolator.sampleAt(
                                route = advanced.route,
                                distanceMeters = advanced.distanceTraveledMeters,
                                reversing = advanced.isReversing,
                            )
                            controller.updateRoutePlayback(advanced)
                            anchor = sample.point
                            bearing = sample.bearingDegrees
                            if (cfg.autoAltitudeEnabled) {
                                routeElevation = sample.elevationMeters
                            }
                            speed = if (advanced.isFinished) 0f else effectiveSpeed.toFloat()
                            if (cfg.driftEnabled && !advanced.isFinished) {
                                driftGenerator.applyMicroDrift(anchor, (cfg.driftRadiusMeters * 0.45).coerceAtMost(1.8))
                            } else {
                                anchor
                            }
                        }
                        cfg.driftEnabled -> {
                            driftGenerator.applyMicroDrift(anchor, cfg.driftRadiusMeters)
                        }
                        else -> anchor
                    }

                    val pushResult = injector.pushLocation(
                        point = emitted,
                        config = cfg,
                        bearingDegrees = bearing,
                        speedMps = speed,
                        overrideAltitudeMeters = routeElevation,
                    )
                    if (pushResult.isFailure) {
                        val err = pushResult.exceptionOrNull()
                        val reason = if (err is SecurityException) {
                            MockErrorReason.MOCK_APP_NOT_SELECTED
                        } else {
                            MockErrorReason.PROVIDER_INJECTION_FAILED
                        }
                        controller.publishState(MockSessionState.Error(reason, err?.message))
                        stopAndCleanup()
                        break
                    }

                    controller.updateRunningPoint(
                        anchor = anchor,
                        emitted = emitted,
                        bearingDegrees = bearing,
                        speedMps = speed,
                    )

                    notificationUpdateTick++
                    if (notificationUpdateTick % 4 == 0) {
                        refreshNotification()
                    }
                }

                delay(intervalMs)
            }
        }
    }

    private fun refreshNotification() {
        val state = controller.sessionState.value as? MockSessionState.Running ?: return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(
            NOTIFICATION_ID,
            buildNotification(state.currentPoint, state.anchorName, state.isPaused),
        )
    }

    private fun buildNotification(
        point: GeoPoint,
        anchorName: String?,
        paused: Boolean,
    ): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                100,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val pauseIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, LeviorLocationService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, LeviorLocationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val smallIconRes = resources.getIdentifier("ic_stat_levior", "drawable", packageName)
            .takeIf { it != 0 } ?: android.R.drawable.ic_menu_mylocation

        val title = if (paused) "悬锚已暂停" else "悬锚正在运行"
        val displayPoint = point.toSystem(controller.config.value.displaySystem)
        val subtitle = buildString {
            if (!anchorName.isNullOrBlank()) {
                append(anchorName)
                append(" · ")
            }
            append(displayPoint.formatTabular(5))
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(smallIconRes)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (contentPendingIntent != null) setContentIntent(contentPendingIntent)
            }
            .addAction(0, if (paused) "继续" else "暂停", pauseIntent)
            .addAction(0, "停止", stopIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "位置模拟运行状态",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "显示悬锚（Levior）前台模拟定位服务的实时坐标与快捷控制"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun pushImmediateBurst() {
        val state = controller.sessionState.value as? MockSessionState.Running ?: return
        if (state.isPaused) return
        val cfg = controller.config.value
        injector.pushLocation(
            point = state.currentPoint,
            config = cfg,
            bearingDegrees = state.bearingDegrees,
            speedMps = state.speedMps,
        )
        lifecycleScope.launch(Dispatchers.Default) {
            delay(80L)
            val latest = controller.sessionState.value as? MockSessionState.Running ?: return@launch
            if (!latest.isPaused) {
                injector.pushLocation(
                    point = latest.currentPoint,
                    config = controller.config.value,
                    bearingDegrees = latest.bearingDegrees,
                    speedMps = latest.speedMps,
                )
            }
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Levior:MockLocationService")
            wl.setReferenceCounted(false)
            wl.acquire(6 * 60 * 60 * 1000L) // 6h safety ceiling; always released on stop/destroy
            wakeLock = wl
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
    }

    private fun stopAndCleanup() {
        injectionJob?.cancel()
        injectionJob = null
        releaseWakeLock()
        injector.teardown()
        if (controller.sessionState.value is MockSessionState.Running) {
            controller.publishState(MockSessionState.Idle)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        injectionJob?.cancel()
        releaseWakeLock()
        injector.teardown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "app.levior.geo.action.START_MOCK"
        const val ACTION_STOP = "app.levior.geo.action.STOP_MOCK"
        const val ACTION_TOGGLE_PAUSE = "app.levior.geo.action.TOGGLE_PAUSE"
        const val ACTION_TELEPORT = "app.levior.geo.action.TELEPORT_MOCK"
        private const val CHANNEL_ID = "levior_location_channel"
        private const val NOTIFICATION_ID = 7001
    }
}
