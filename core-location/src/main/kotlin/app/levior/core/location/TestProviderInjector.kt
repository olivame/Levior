package app.levior.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Criteria
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.levior.core.model.GeoPoint
import app.levior.core.model.MockConfig
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages modern Android LocationManager test providers across API 29-37 AND optional GMS
 * FusedLocationProviderClient mock injection.
 *
 * Key anti-real-location-flash mechanisms:
 * 1. Registers gps + network + fused (API 31+) with zero hardware/network requirements and
 *    ACCURACY_FINE so Android's fusion layer always ranks our test providers highest.
 * 2. Keeps an active internal LocationListener attached while running so LocationManagerService
 *    immediately flushes mLastLocation for gps, network, fused, AND passive providers.
 * 3. Simultaneously enables GMS FusedLocationProviderClient mock mode (when GMS is installed)
 *    with an active LocationCallback so GMS getLastLocation() caches are overwritten too.
 * 4. Emits high-precision GPS fix metadata (tight accuracy, elapsedRealtimeUncertaintyNanos,
 *    satellites/Cn0 extras) so third-party SDKs (Tencent/WeChat, AMap, Baidu) immediately prefer
 *    our mock fix over Wi-Fi/Cell triangulation.
 */
@Singleton
class TestProviderInjector @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val lock = Any()

    private val locationManager: LocationManager? by lazy {
        context.getSystemService(LocationManager::class.java)
    }

    private val registeredProviders = linkedSetOf<String>()

    private var keepAliveAttached = false
    private val keepAliveListener = LocationListener { /* Keeps AOSP LocationManager cache actively flushed */ }

    private var gmsFusedClient: FusedLocationProviderClient? = null
    private var gmsMockEnabled = false
    private val gmsKeepAliveCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            // Keeps GMS FusedLocationProvider mLastLocation cache actively overwritten
        }
    }

    fun prepareProviders(): Result<Set<String>> = runCatching {
        synchronized(lock) {
            val lm = locationManager ?: error("LocationManager unavailable")
            detachKeepAliveLocked(lm)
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

            attachKeepAliveLocked(lm)
            enableGmsMockLocked()
            registeredProviders.toSet()
        }
    }

    fun pushLocation(
        point: GeoPoint,
        config: MockConfig,
        bearingDegrees: Float,
        speedMps: Float,
        overrideAltitudeMeters: Double? = null,
    ): Result<Unit> = runCatching {
        synchronized(lock) {
            val lm = locationManager ?: error("LocationManager unavailable")
            val wgs = point.toWgs84()
            val nowMillis = System.currentTimeMillis()
            val elapsedNanos = SystemClock.elapsedRealtimeNanos()
            val effectiveAltitude = overrideAltitudeMeters?.takeIf { it.isFinite() } ?: config.altitudeMeters
            val normalizedBearing = ((bearingDegrees % 360f) + 360f) % 360f
            val clampedSpeed = speedMps.coerceAtLeast(0f)

            val providers = registeredProviders.toList()
            var pushedCount = 0
            var lastSecurityError: SecurityException? = null
            var lastFailure: Throwable? = null

            for (provider in providers) {
                val loc = buildMockLocation(
                    provider = provider,
                    lat = wgs.latitude,
                    lon = wgs.longitude,
                    altitudeMeters = effectiveAltitude,
                    accuracyMeters = effectiveAccuracyFor(provider, config.accuracyMeters),
                    bearingDegrees = normalizedBearing,
                    speedMps = clampedSpeed,
                    nowMillis = nowMillis,
                    elapsedNanos = elapsedNanos,
                )
                try {
                    lm.setTestProviderLocation(provider, loc)
                    pushedCount++
                } catch (sec: SecurityException) {
                    lastSecurityError = sec
                } catch (iae: IllegalArgumentException) {
                    // OEM ROM may drop a test provider in background; auto-recover it once.
                    val recovered = runCatching {
                        registerSingleProvider(lm, provider)
                        lm.setTestProviderEnabled(provider, true)
                        lm.setTestProviderLocation(provider, loc)
                    }.isSuccess
                    if (recovered) {
                        pushedCount++
                    } else {
                        lastFailure = iae
                    }
                } catch (t: Throwable) {
                    lastFailure = t
                }
            }

            // Mirror high-precision GPS fix into GMS FusedLocationProviderClient when present
            if (gmsMockEnabled) {
                val gmsLoc = buildMockLocation(
                    provider = LocationManager.GPS_PROVIDER,
                    lat = wgs.latitude,
                    lon = wgs.longitude,
                    altitudeMeters = effectiveAltitude,
                    accuracyMeters = effectiveAccuracyFor(LocationManager.GPS_PROVIDER, config.accuracyMeters),
                    bearingDegrees = normalizedBearing,
                    speedMps = clampedSpeed,
                    nowMillis = nowMillis,
                    elapsedNanos = elapsedNanos,
                )
                runCatching { gmsFusedClient?.setMockLocation(gmsLoc) }
            }

            if (pushedCount == 0) {
                throw lastSecurityError ?: lastFailure ?: IllegalStateException("No mock provider accepted location")
            }
        }
    }

    fun teardown() {
        synchronized(lock) {
            val lm = locationManager
            if (lm != null) {
                detachKeepAliveLocked(lm)
            }
            disableGmsMockLocked()

            val snapshot = registeredProviders.toList()
            registeredProviders.clear()
            if (lm != null) {
                for (provider in snapshot) {
                    runCatching { lm.setTestProviderEnabled(provider, false) }
                    runCatching { lm.removeTestProvider(provider) }
                }
            }
        }
    }

    private fun effectiveAccuracyFor(provider: String, configuredAccuracy: Float): Float {
        val base = configuredAccuracy.coerceAtLeast(1.0f)
        return when (provider) {
            // Keep GPS fix crisp (<= 3m) so third-party fusion SDKs (WeChat/Tencent, AMap, Baidu)
            // immediately rank mock GPS above 30-100m Wi-Fi/Cell tower triangulation.
            LocationManager.GPS_PROVIDER -> base.coerceAtMost(3.0f)
            else -> base.coerceAtMost(5.0f)
        }
    }

    private fun buildMockLocation(
        provider: String,
        lat: Double,
        lon: Double,
        altitudeMeters: Double,
        accuracyMeters: Float,
        bearingDegrees: Float,
        speedMps: Float,
        nowMillis: Long,
        elapsedNanos: Long,
    ): Location = Location(provider).apply {
        latitude = lat
        longitude = lon
        altitude = altitudeMeters
        accuracy = accuracyMeters
        bearing = bearingDegrees
        speed = speedMps
        time = nowMillis
        elapsedRealtimeNanos = elapsedNanos
        elapsedRealtimeUncertaintyNanos = 1_000_000.0
        verticalAccuracyMeters = (accuracyMeters * 1.4f).coerceAtLeast(1.5f)
        bearingAccuracyDegrees = 5.0f
        speedAccuracyMetersPerSecond = 0.5f
        extras = Bundle().apply {
            putInt("satellites", 14)
            putFloat("meanCn0", 36.0f)
            putFloat("maxCn0", 42.0f)
        }
    }

    @SuppressLint("MissingPermission")
    private fun attachKeepAliveLocked(lm: LocationManager) {
        if (keepAliveAttached || !hasLocationPermission()) return
        for (provider in registeredProviders) {
            runCatching {
                lm.requestLocationUpdates(
                    provider,
                    0L,
                    0f,
                    keepAliveListener,
                    Looper.getMainLooper(),
                )
            }
        }
        // Also nudge passive provider so cached last-known listeners stay fresh
        runCatching {
            lm.requestLocationUpdates(
                LocationManager.PASSIVE_PROVIDER,
                0L,
                0f,
                keepAliveListener,
                Looper.getMainLooper(),
            )
        }
        keepAliveAttached = true
    }

    private fun detachKeepAliveLocked(lm: LocationManager) {
        if (!keepAliveAttached) return
        runCatching { lm.removeUpdates(keepAliveListener) }
        keepAliveAttached = false
    }

    @SuppressLint("MissingPermission")
    private fun enableGmsMockLocked() {
        if (!isGmsAvailable() || !hasLocationPermission()) return
        runCatching {
            val client = gmsFusedClient ?: LocationServices.getFusedLocationProviderClient(context).also {
                gmsFusedClient = it
            }
            client.setMockMode(true)
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_500L)
                .setMinUpdateIntervalMillis(500L)
                .build()
            client.requestLocationUpdates(request, gmsKeepAliveCallback, Looper.getMainLooper())
            gmsMockEnabled = true
        }
    }

    @SuppressLint("MissingPermission")
    private fun disableGmsMockLocked() {
        val client = gmsFusedClient ?: return
        runCatching { client.removeLocationUpdates(gmsKeepAliveCallback) }
        if (gmsMockEnabled) {
            runCatching { client.setMockMode(false) }
        }
        gmsMockEnabled = false
    }

    private fun isGmsAvailable(): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    private fun registerSingleProvider(lm: LocationManager, provider: String) {
        runCatching { lm.removeTestProvider(provider) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val properties = ProviderProperties.Builder()
                .setHasNetworkRequirement(false)
                .setHasSatelliteRequirement(false)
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
                false,
                false,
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
