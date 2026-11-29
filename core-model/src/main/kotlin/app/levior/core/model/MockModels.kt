package app.levior.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MotionMode(val label: String, val defaultSpeedMps: Double) {
    WALK("步行", 1.4),
    RUN("跑步", 3.5),
    CYCLE("骑行", 6.0),
    DRIVE("驾车", 15.0),
}

@Serializable
enum class JoystickStyle(val label: String) {
    WHEEL("极简方向盘"),
    DPAD("八向微调"),
}

@Serializable
enum class MapStylePreset(
    val label: String,
    val shortLabel: String,
    val tileSystem: CoordinateSystem,
) {
    STANDARD("标准中文", "标准", CoordinateSystem.GCJ02),
    SATELLITE("卫星影像", "卫星", CoordinateSystem.GCJ02),
    MINIMAL_LIGHT("极简浅色", "浅色", CoordinateSystem.WGS84),
    MINIMAL_DARK("暗夜深炭", "暗夜", CoordinateSystem.WGS84),
    TIANDITU("天地图", "天地图", CoordinateSystem.WGS84),
    CUSTOM("自定义源", "自定义", CoordinateSystem.WGS84),
}

@Serializable
data class MockConfig(
    val altitudeMeters: Double = 45.0,
    val autoAltitudeEnabled: Boolean = true,
    val accuracyMeters: Float = 5.0f,
    val updateIntervalMs: Long = 500L,
    val driftEnabled: Boolean = true,
    val driftRadiusMeters: Double = 2.5,
    val walkSpeedMps: Double = MotionMode.WALK.defaultSpeedMps,
    val runSpeedMps: Double = MotionMode.RUN.defaultSpeedMps,
    val cycleSpeedMps: Double = MotionMode.CYCLE.defaultSpeedMps,
    val driveSpeedMps: Double = MotionMode.DRIVE.defaultSpeedMps,
    val displaySystem: CoordinateSystem = CoordinateSystem.WGS84,
    val glassEffectEnabled: Boolean = true,
    val clipboardLinkAutoDetectEnabled: Boolean = true,
    val automationApiEnabled: Boolean = false,
    val lastAnchorLat: Double = GeoPoint.DEFAULT_BEIJING.latitude,
    val lastAnchorLon: Double = GeoPoint.DEFAULT_BEIJING.longitude,
    val lastAnchorName: String = "北京市中心",
    val joystickStyle: JoystickStyle = JoystickStyle.WHEEL,
    val joystickAutoFadeSeconds: Int = 3,
    val mapStylePreset: MapStylePreset = MapStylePreset.STANDARD,
    val customMapStyleUrl: String = "",
    val amapWebKey: String = "",
    val tiandituToken: String = "",
    val historyRetentionDays: Int = 30,
) {
    fun speedFor(mode: MotionMode): Double = when (mode) {
        MotionMode.WALK -> walkSpeedMps
        MotionMode.RUN -> runSpeedMps
        MotionMode.CYCLE -> cycleSpeedMps
        MotionMode.DRIVE -> driveSpeedMps
    }

    val hasEnhancedSearchKey: Boolean
        get() = amapWebKey.isNotBlank() || tiandituToken.isNotBlank()

    val activeSearchProviderLabel: String
        get() = when {
            amapWebKey.isNotBlank() -> "高德高精度搜索"
            tiandituToken.isNotBlank() -> "天地图搜索"
            else -> "免密基础搜索"
        }
}

data class JoystickVector(
    val angleDegrees: Float = 0f,
    val magnitude: Float = 0f,
) {
    val isActive: Boolean get() = magnitude > 0.05f

    companion object {
        val ZERO = JoystickVector(0f, 0f)
    }
}

enum class MockErrorReason {
    MISSING_LOCATION_PERMISSION,
    MISSING_NOTIFICATION_PERMISSION,
    MOCK_APP_NOT_SELECTED,
    FOREGROUND_START_BLOCKED,
    PROVIDER_INJECTION_FAILED,
}

sealed interface MockSessionState {
    data object Idle : MockSessionState

    data class Running(
        val anchorPoint: GeoPoint,
        val currentPoint: GeoPoint,
        val anchorName: String?,
        val bearingDegrees: Float,
        val speedMps: Float,
        val motionMode: MotionMode,
        val isPaused: Boolean,
        val startedAtEpochMs: Long,
        val activeProviders: Set<String>,
    ) : MockSessionState

    data class Error(
        val reason: MockErrorReason,
        val detail: String? = null,
    ) : MockSessionState
}

data class PermissionHealth(
    val fineLocationGranted: Boolean = false,
    val coarseLocationGranted: Boolean = false,
    val notificationGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val mockAppSelected: Boolean = false,
) {
    val canStartMockLocation: Boolean
        get() = (fineLocationGranted || coarseLocationGranted) && notificationGranted && mockAppSelected

    val canShowJoystick: Boolean
        get() = overlayGranted

    val allHealthy: Boolean
        get() = fineLocationGranted && notificationGranted && overlayGranted && mockAppSelected
}

data class SavedPlace(
    val id: Long = 0,
    val name: String,
    val address: String = "",
    val point: GeoPoint,
    val groupName: String = "",
    val pinned: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

data class HistoryEntry(
    val id: Long = 0,
    val name: String,
    val address: String = "",
    val point: GeoPoint,
    val usedAtEpochMs: Long,
)

data class GeocodedPlace(
    val name: String,
    val address: String,
    val point: GeoPoint,
    val category: String = "",
    val district: String = "",
    val distanceMeters: Double? = null,
    val source: String = "",
)

data class AppReleaseInfo(
    val latestTag: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val downloadUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val releasePageUrl: String,
    val notes: String,
)
