package app.levior.core.location

import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import app.levior.core.model.GeoPoint
import app.levior.core.model.MockConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages modern Android LocationManager test providers across API 29-37,
 * preferring ProviderProperties on Android 12+ and cleanly tearing down on stop.
 */
@Singleton
class TestProviderInjector @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val locationManager: LocationManager? by lazy {
        context.getSystemService(LocationManager::class.java)
    }

    private val registeredProviders = linkedSetOf<String>()

    fun prepareProviders(): Result<Set<String>> = runCatching {
        val lm = locationManager ?: error("LocationManager unavailable")
        registeredProviders.clear()

        val targets = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
        }

        var lastSecurityError: SecurityException? = null
        for (provider in targets) {
            try {
                registerSingleProvider(lm, provider)
                lm.setTestProviderEnabled(provider, true)
                registeredProviders += provider
            } catch (sec: SecurityException) {
                lastSecurityError = sec
            } catch (_: IllegalArgumentException) {
                // Provider unavailable on this device image; continue with remaining providers.
            }
        }

        if (registeredProviders.isEmpty()) {
            throw lastSecurityError ?: IllegalStateException("No mock location providers could be registered")
        }
        registeredProviders.toSet()
    }

    fun pushLocation(
        point: GeoPoint,
        config: MockConfig,
        bearingDegrees: Float,
        speedMps: Float,
        overrideAltitudeMeters: Double? = null,
    ): Result<Unit> = runCatching {
        val lm = locationManager ?: error("LocationManager unavailable")
        val wgs = point.toWgs84()
        val nowMillis = System.currentTimeMillis()
        val elapsedNanos = SystemClock.elapsedRealtimeNanos()
        val effectiveAltitude = overrideAltitudeMeters?.takeIf { it.isFinite() } ?: config.altitudeMeters

        for (provider in registeredProviders) {
            val loc = Location(provider).apply {
                latitude = wgs.latitude
                longitude = wgs.longitude
                altitude = effectiveAltitude
                accuracy = config.accuracyMeters.coerceAtLeast(1.0f)
                bearing = ((bearingDegrees % 360f) + 360f) % 360f
                speed = speedMps.coerceAtLeast(0f)
                time = nowMillis
                elapsedRealtimeNanos = elapsedNanos
                verticalAccuracyMeters = (config.accuracyMeters * 1.4f).coerceAtLeast(1.5f)
                bearingAccuracyDegrees = 5.0f
                speedAccuracyMetersPerSecond = 0.5f
                extras = Bundle().apply {
                    putInt("satellites", 12)
                }
            }
            lm.setTestProviderLocation(provider, loc)
        }
    }

    fun teardown() {
        val lm = locationManager ?: return
        val snapshot = registeredProviders.toList()
        registeredProviders.clear()
        for (provider in snapshot) {
            runCatching { lm.setTestProviderEnabled(provider, false) }
            runCatching { lm.removeTestProvider(provider) }
        }
    }

    private fun registerSingleProvider(lm: LocationManager, provider: String) {
        runCatching { lm.removeTestProvider(provider) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val properties = ProviderProperties.Builder()
                .setHasNetworkRequirement(provider == LocationManager.NETWORK_PROVIDER)
                .setHasSatelliteRequirement(provider == LocationManager.GPS_PROVIDER)
                .setHasCellRequirement(false)
                .setHasMonetaryCost(false)
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE)
                .build()
            lm.addTestProvider(provider, properties)
        } else {
            @Suppress("DEPRECATION")
            lm.addTestProvider(
                provider,
                provider == LocationManager.NETWORK_PROVIDER,
                provider == LocationManager.GPS_PROVIDER,
                false,
                false,
                true,
                true,
                true,
                Criteria.POWER_LOW,
                Criteria.ACCURACY_FINE,
            )
        }
    }
}
