package app.levior.core.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.JoystickStyle
import app.levior.core.model.MapStylePreset
import app.levior.core.model.MockConfig
import app.levior.core.model.MotionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LeviorPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val configFlow: Flow<MockConfig> = dataStore.data.map { prefs ->
        MockConfig(
            altitudeMeters = prefs[KEY_ALTITUDE] ?: 45.0,
            autoAltitudeEnabled = prefs[KEY_AUTO_ALTITUDE] ?: true,
            accuracyMeters = prefs[KEY_ACCURACY] ?: 5.0f,
            updateIntervalMs = prefs[KEY_INTERVAL_MS] ?: 500L,
            driftEnabled = prefs[KEY_DRIFT_ENABLED] ?: true,
            driftRadiusMeters = prefs[KEY_DRIFT_RADIUS] ?: 2.5,
            walkSpeedMps = prefs[KEY_WALK_SPEED] ?: MotionMode.WALK.defaultSpeedMps,
            runSpeedMps = prefs[KEY_RUN_SPEED] ?: MotionMode.RUN.defaultSpeedMps,
            cycleSpeedMps = prefs[KEY_CYCLE_SPEED] ?: MotionMode.CYCLE.defaultSpeedMps,
            driveSpeedMps = prefs[KEY_DRIVE_SPEED] ?: MotionMode.DRIVE.defaultSpeedMps,
            displaySystem = prefs[KEY_DISPLAY_SYSTEM]?.let { name ->
                CoordinateSystem.entries.firstOrNull { it.name == name }
            } ?: CoordinateSystem.WGS84,
            glassEffectEnabled = prefs[KEY_GLASS_ENABLED] ?: true,
            clipboardLinkAutoDetectEnabled = prefs[KEY_CLIPBOARD_AUTO_DETECT] ?: true,
            automationApiEnabled = prefs[KEY_AUTOMATION_API_ENABLED] ?: false,
            lastAnchorLat = prefs[KEY_LAST_ANCHOR_LAT] ?: app.levior.core.model.GeoPoint.DEFAULT_BEIJING.latitude,
            lastAnchorLon = prefs[KEY_LAST_ANCHOR_LON] ?: app.levior.core.model.GeoPoint.DEFAULT_BEIJING.longitude,
            lastAnchorName = prefs[KEY_LAST_ANCHOR_NAME] ?: "北京市中心",
            joystickStyle = prefs[KEY_JOYSTICK_STYLE]?.let { name ->
                JoystickStyle.entries.firstOrNull { it.name == name }
            } ?: JoystickStyle.WHEEL,
            joystickAutoFadeSeconds = prefs[KEY_JOYSTICK_FADE_SEC] ?: 3,
            mapStylePreset = prefs[KEY_MAP_STYLE_PRESET]?.let { name ->
                MapStylePreset.entries.firstOrNull { it.name == name }
            } ?: MapStylePreset.STANDARD,
            customMapStyleUrl = prefs[KEY_CUSTOM_STYLE_URL] ?: "",
            amapWebKey = prefs[KEY_AMAP_WEB_KEY] ?: "",
            tiandituToken = prefs[KEY_TIANDITU_TOKEN] ?: "",
            historyRetentionDays = prefs[KEY_HISTORY_DAYS] ?: 30,
        )
    }

    val recentSearchesFlow: Flow<List<String>> = dataStore.data.map { prefs ->
        prefs[KEY_RECENT_SEARCHES]
            ?.split("\n")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
    }

    suspend fun recordRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        dataStore.edit { prefs ->
            val current = prefs[KEY_RECENT_SEARCHES]
                ?.split("\n")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && !it.equals(clean, ignoreCase = true) }
                ?: emptyList()
            val updated = (listOf(clean) + current).take(12)
            prefs[KEY_RECENT_SEARCHES] = updated.joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        dataStore.edit { it.remove(KEY_RECENT_SEARCHES) }
    }

    suspend fun setGlassEffectEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GLASS_ENABLED] = enabled }
    }

    suspend fun setClipboardLinkAutoDetectEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_CLIPBOARD_AUTO_DETECT] = enabled }
    }

    suspend fun setAutomationApiEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTOMATION_API_ENABLED] = enabled }
    }

    suspend fun setLastAnchor(point: app.levior.core.model.GeoPoint, name: String) {
        val wgs = point.toWgs84()
        dataStore.edit {
            it[KEY_LAST_ANCHOR_LAT] = wgs.latitude
            it[KEY_LAST_ANCHOR_LON] = wgs.longitude
            it[KEY_LAST_ANCHOR_NAME] = name.trim().ifBlank { "上次落点" }
        }
    }

    suspend fun setDriftEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_DRIFT_ENABLED] = enabled }
    }

    suspend fun setDriftRadius(meters: Double) {
        dataStore.edit { it[KEY_DRIFT_RADIUS] = meters.coerceIn(0.0, 50.0) }
    }

    suspend fun setDisplaySystem(system: CoordinateSystem) {
        dataStore.edit { it[KEY_DISPLAY_SYSTEM] = system.name }
    }

    suspend fun setJoystickStyle(style: JoystickStyle) {
        dataStore.edit { it[KEY_JOYSTICK_STYLE] = style.name }
    }

    suspend fun setMapStylePreset(preset: MapStylePreset) {
        dataStore.edit { it[KEY_MAP_STYLE_PRESET] = preset.name }
    }

    suspend fun setCustomMapStyleUrl(url: String) {
        dataStore.edit { it[KEY_CUSTOM_STYLE_URL] = url.trim() }
    }

    suspend fun setAmapWebKey(key: String) {
        dataStore.edit { it[KEY_AMAP_WEB_KEY] = key.trim() }
    }

    suspend fun setTiandituToken(token: String) {
        dataStore.edit { it[KEY_TIANDITU_TOKEN] = token.trim() }
    }

    suspend fun setAltitude(meters: Double) {
        dataStore.edit { it[KEY_ALTITUDE] = meters.coerceIn(-500.0, 12000.0) }
    }

    suspend fun setAutoAltitudeEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_ALTITUDE] = enabled }
    }

    suspend fun setAccuracy(meters: Float) {
        dataStore.edit { it[KEY_ACCURACY] = meters.coerceIn(1.0f, 100.0f) }
    }

    suspend fun setUpdateIntervalMs(ms: Long) {
        dataStore.edit { it[KEY_INTERVAL_MS] = ms.coerceIn(200L, 2000L) }
    }

    suspend fun setSpeed(mode: MotionMode, speedMps: Double) {
        val clamped = speedMps.coerceIn(0.3, 120.0)
        dataStore.edit {
            when (mode) {
                MotionMode.WALK -> it[KEY_WALK_SPEED] = clamped
                MotionMode.RUN -> it[KEY_RUN_SPEED] = clamped
                MotionMode.CYCLE -> it[KEY_CYCLE_SPEED] = clamped
                MotionMode.DRIVE -> it[KEY_DRIVE_SPEED] = clamped
            }
        }
    }

    companion object {
        private val KEY_ALTITUDE = doublePreferencesKey("altitude_meters")
        private val KEY_AUTO_ALTITUDE = booleanPreferencesKey("auto_altitude_enabled")
        private val KEY_ACCURACY = floatPreferencesKey("accuracy_meters")
        private val KEY_INTERVAL_MS = longPreferencesKey("update_interval_ms")
        private val KEY_DRIFT_ENABLED = booleanPreferencesKey("drift_enabled")
        private val KEY_DRIFT_RADIUS = doublePreferencesKey("drift_radius_meters")
        private val KEY_WALK_SPEED = doublePreferencesKey("walk_speed_mps")
        private val KEY_RUN_SPEED = doublePreferencesKey("run_speed_mps")
        private val KEY_CYCLE_SPEED = doublePreferencesKey("cycle_speed_mps")
        private val KEY_DRIVE_SPEED = doublePreferencesKey("drive_speed_mps")
        private val KEY_DISPLAY_SYSTEM = stringPreferencesKey("display_system")
        private val KEY_GLASS_ENABLED = booleanPreferencesKey("glass_effect_enabled")
        private val KEY_CLIPBOARD_AUTO_DETECT = booleanPreferencesKey("clipboard_link_auto_detect")
        private val KEY_AUTOMATION_API_ENABLED = booleanPreferencesKey("automation_api_enabled")
        private val KEY_LAST_ANCHOR_LAT = doublePreferencesKey("last_anchor_lat")
        private val KEY_LAST_ANCHOR_LON = doublePreferencesKey("last_anchor_lon")
        private val KEY_LAST_ANCHOR_NAME = stringPreferencesKey("last_anchor_name")
        private val KEY_JOYSTICK_STYLE = stringPreferencesKey("joystick_style")
        private val KEY_JOYSTICK_FADE_SEC = intPreferencesKey("joystick_auto_fade_sec")
        private val KEY_MAP_STYLE_PRESET = stringPreferencesKey("map_style_preset")
        private val KEY_CUSTOM_STYLE_URL = stringPreferencesKey("custom_map_style_url")
        private val KEY_AMAP_WEB_KEY = stringPreferencesKey("amap_web_key")
        private val KEY_TIANDITU_TOKEN = stringPreferencesKey("tianditu_token")
        private val KEY_HISTORY_DAYS = intPreferencesKey("history_retention_days")
        private val KEY_RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    }
}
