package app.levior.feature.settings

import android.content.Intent
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.levior.core.data.prefs.LeviorPreferencesRepository
import app.levior.core.location.LocationEngineController
import app.levior.core.location.PermissionPreflightChecker
import app.levior.core.map.GeocodingService
import app.levior.core.map.KeyValidationResult
import app.levior.core.model.AppReleaseInfo
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.JoystickStyle
import app.levior.core.model.MapStylePreset
import app.levior.core.model.MockConfig
import app.levior.core.model.MotionMode
import app.levior.core.model.PermissionHealth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UpdateCheckUiState {
    data object Idle : UpdateCheckUiState
    data object Checking : UpdateCheckUiState
    data class Success(val info: AppReleaseInfo) : UpdateCheckUiState
    data class Error(val message: String) : UpdateCheckUiState
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: LeviorPreferencesRepository,
    private val locationController: LocationEngineController,
    private val permissionChecker: PermissionPreflightChecker,
    private val geocodingService: GeocodingService,
) : ViewModel() {

    val config: StateFlow<MockConfig> = preferences.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MockConfig(),
    )

    private val _permissionHealth = MutableStateFlow(permissionChecker.inspect())
    val permissionHealth: StateFlow<PermissionHealth> = _permissionHealth.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckUiState>(UpdateCheckUiState.Idle)
    val updateState: StateFlow<UpdateCheckUiState> = _updateState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.configFlow.collect { cfg ->
                locationController.updateConfig(cfg)
            }
        }
    }

    fun refreshPermissions() {
        _permissionHealth.value = permissionChecker.inspect()
    }

    fun setGlassEffectEnabled(enabled: Boolean) = viewModelScope.launch {
        preferences.setGlassEffectEnabled(enabled)
    }

    fun setClipboardLinkAutoDetectEnabled(enabled: Boolean) = viewModelScope.launch {
        preferences.setClipboardLinkAutoDetectEnabled(enabled)
    }

    fun setAutomationApiEnabled(enabled: Boolean) = viewModelScope.launch {
        preferences.setAutomationApiEnabled(enabled)
    }

    fun setAutoAltitudeEnabled(enabled: Boolean) = viewModelScope.launch {
        preferences.setAutoAltitudeEnabled(enabled)
    }

    fun setDriftEnabled(enabled: Boolean) = viewModelScope.launch {
        preferences.setDriftEnabled(enabled)
    }

    fun setDriftRadius(meters: Double) = viewModelScope.launch {
        preferences.setDriftRadius(meters)
    }

    fun setDisplaySystem(system: CoordinateSystem) = viewModelScope.launch {
        preferences.setDisplaySystem(system)
    }

    fun setJoystickStyle(style: JoystickStyle) = viewModelScope.launch {
        preferences.setJoystickStyle(style)
    }

    fun setMapStylePreset(preset: MapStylePreset) = viewModelScope.launch {
        preferences.setMapStylePreset(preset)
    }

    fun setCustomMapStyleUrl(url: String) = viewModelScope.launch {
        preferences.setCustomMapStyleUrl(url)
    }

    fun setAmapWebKey(key: String) = viewModelScope.launch {
        preferences.setAmapWebKey(key)
    }

    suspend fun verifyAndSaveAmapKey(key: String): KeyValidationResult {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            preferences.setAmapWebKey("")
            return KeyValidationResult(true, "已清空高德 Key，切回免密基础搜索")
        }
        val result = geocodingService.validateAmapWebKey(trimmed)
        if (result.valid) {
            preferences.setAmapWebKey(trimmed)
        }
        return result
    }

    fun setTiandituToken(token: String) = viewModelScope.launch {
        preferences.setTiandituToken(token)
    }

    fun setAltitude(meters: Double) = viewModelScope.launch {
        preferences.setAltitude(meters)
    }

    fun setAccuracy(meters: Float) = viewModelScope.launch {
        preferences.setAccuracy(meters)
    }

    fun setUpdateIntervalMs(ms: Long) = viewModelScope.launch {
        preferences.setUpdateIntervalMs(ms)
    }

    fun setSpeed(mode: MotionMode, speedMps: Double) = viewModelScope.launch {
        preferences.setSpeed(mode, speedMps)
    }

    fun checkForUpdates(currentVersion: String) {
        if (_updateState.value is UpdateCheckUiState.Checking) return
        _updateState.value = UpdateCheckUiState.Checking
        val preferredAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }
        viewModelScope.launch {
            val res = geocodingService.checkLatestRelease(currentVersion, preferredAbi)
            _updateState.value = res.fold(
                onSuccess = { UpdateCheckUiState.Success(it) },
                onFailure = { UpdateCheckUiState.Error("无法连接 GitHub Releases，请检查网络后重试") },
            )
        }
    }

    fun developerOptionsIntent(): Intent = permissionChecker.createDeveloperOptionsIntent()
    fun locationSettingsIntent(): Intent = permissionChecker.createLocationSettingsIntent()
    fun overlaySettingsIntent(): Intent = permissionChecker.createOverlaySettingsIntent()
    fun appDetailsIntent(): Intent = permissionChecker.createAppDetailsIntent()
}
