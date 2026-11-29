package app.levior.feature.map

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.levior.core.data.prefs.LeviorPreferencesRepository
import app.levior.core.data.repo.PlaceRepository
import app.levior.core.location.LocationEngineController
import app.levior.core.location.PermissionPreflightChecker
import app.levior.core.map.GeocodingService
import app.levior.core.map.MapCameraTarget
import app.levior.core.map.MapCanvasRenderer
import app.levior.core.map.SearchAuthConfig
import app.levior.core.model.CoordinateParser
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.GeocodedPlace
import app.levior.core.model.GpxCodec
import app.levior.core.model.HistoryEntry
import app.levior.core.model.MapStylePreset
import app.levior.core.model.MockConfig
import app.levior.core.model.MockSessionState
import app.levior.core.model.PermissionHealth
import app.levior.core.model.PlaceBackupCodec
import app.levior.core.model.RouteInterpolator
import app.levior.core.model.RouteLoopMode
import app.levior.core.model.RoutePlaybackState
import app.levior.core.model.RouteProfile
import app.levior.core.model.RouteStop
import app.levior.core.model.SavedPlace
import app.levior.core.model.SavedRoute
import app.levior.core.model.SimulatedRoute
import app.levior.feature.joystick.JoystickOverlayService
import app.levior.feature.library.LibraryTab
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MapUiState(
    val selectedPoint: GeoPoint = GeoPoint.DEFAULT_BEIJING,
    val selectedName: String = "北京市中心",
    val selectedAddress: String = "",
    val viewportCenter: GeoPoint = GeoPoint.DEFAULT_BEIJING,
    val cameraTarget: MapCameraTarget = MapCameraTarget(GeoPoint.DEFAULT_BEIJING, zoom = 14.5, animate = false, requestId = 1L),
    val searchQuery: String = "",
    val searchResults: List<GeocodedPlace> = emptyList(),
    val previewPlace: GeocodedPlace? = null,
    val clipboardDetectedPlace: GeocodedPlace? = null,
    val recentSearches: List<String> = emptyList(),
    val isSearchPanelOpen: Boolean = false,
    val isSearching: Boolean = false,
    val searchEmptyHint: Boolean = false,
    val showLayerPicker: Boolean = false,
    val isCrosshairPickMode: Boolean = false,
    val showCoordinateDialog: Boolean = false,
    val showRouteSheet: Boolean = false,
    val isPlanningRoute: Boolean = false,
    val plannedRoute: SimulatedRoute? = null,
    val routeProfile: RouteProfile = RouteProfile.WALK,
    val routeLoopMode: RouteLoopMode = RouteLoopMode.ONCE,
    val routeStops: List<RouteStop> = emptyList(),
    val activeRouteStopIndex: Int? = null,
    val routeSearchQuery: String = "",
    val routeSearchResults: List<GeocodedPlace> = emptyList(),
    val isRouteSearching: Boolean = false,
    val routeMapPickStopIndex: Int? = null,
    val isMultiPointDrawMode: Boolean = false,
    val drawnRoutePoints: List<GeoPoint> = emptyList(),
    val routePlayback: RoutePlaybackState? = null,
    val showPermissionSheet: Boolean = false,
    val showSearchKeySheet: Boolean = false,
    val isValidatingKey: Boolean = false,
    val keyValidationMessage: String? = null,
    val keyValidationSuccess: Boolean = false,
    val selectedLibraryTab: LibraryTab = LibraryTab.FAVORITES,
    val sessionState: MockSessionState = MockSessionState.Idle,
    val config: MockConfig = MockConfig(),
    val permissionHealth: PermissionHealth = PermissionHealth(),
    val joystickVisible: Boolean = false,
    val savedPlaces: List<SavedPlace> = emptyList(),
    val savedRoutes: List<SavedRoute> = emptyList(),
    val historyEntries: List<HistoryEntry> = emptyList(),
    val snackbarMessage: String? = null,
)

@HiltViewModel
class MapViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    val mapRenderer: MapCanvasRenderer,
    private val geocodingService: GeocodingService,
    private val locationController: LocationEngineController,
    private val permissionChecker: PermissionPreflightChecker,
    private val preferences: LeviorPreferencesRepository,
    private val placeRepository: PlaceRepository,
) : ViewModel() {

    private val localState = MutableStateFlow(MapUiState())
    private val permissionHealth = MutableStateFlow(permissionChecker.inspect())
    private var searchJob: Job? = null
    private var routeSearchJob: Job? = null
    private var reverseJob: Job? = null
    private var clipboardJob: Job? = null
    private var lastCheckedClipboardText: String? = null
    private var cameraRequestCounter = 1L
    private var stopIdCounter = 100L
    private var showedLongPressTip = false

    private val engineFlow = combine(
        locationController.sessionState,
        preferences.configFlow,
        locationController.joystickVisible,
        preferences.recentSearchesFlow,
        locationController.routePlayback,
    ) { session, config, joyVisible, recent, routePlay ->
        EngineSnapshot(session, config, joyVisible, recent, routePlay)
    }

    private val libraryFlow = combine(
        placeRepository.observeSavedPlaces(),
        placeRepository.observeSavedRoutes(),
        placeRepository.observeHistory(),
    ) { saved, routes, history ->
        Triple(saved, routes, history)
    }

    val uiState: StateFlow<MapUiState> = combine(
        localState,
        permissionHealth,
        engineFlow,
        libraryFlow,
    ) { local, health, engine, (saved, routes, history) ->
        local.copy(
            sessionState = engine.session,
            config = engine.config,
            joystickVisible = engine.joystickVisible,
            recentSearches = engine.recentSearches,
            routePlayback = engine.routePlayback,
            savedPlaces = saved,
            savedRoutes = routes,
            historyEntries = history,
            permissionHealth = health,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MapUiState(),
    )

    init {
        viewModelScope.launch {
            preferences.configFlow.collect { cfg ->
                locationController.updateConfig(cfg)
            }
        }
        // Center on real device location on cold launch when permission is already granted and idle
        if (locationController.sessionState.value !is MockSessionState.Running) {
            readBestRealLocation()?.let { realPoint ->
                moveToPoint(realPoint, "当前位置", "", animate = false)
                resolveAddressAsync(realPoint)
            }
        }
    }

    fun refreshPermissions() {
        permissionHealth.value = permissionChecker.inspect()
    }

    fun onCameraIdle(center: GeoPoint, zoom: Double) {
        localState.update { it.copy(viewportCenter = center.toWgs84()) }
    }

    fun onMapBlankTap() {
        val current = localState.value
        val hadOverlayOpen = current.isSearchPanelOpen || current.showLayerPicker
        localState.update {
            it.copy(
                isSearchPanelOpen = false,
                showLayerPicker = false,
                snackbarMessage = if (!hadOverlayOpen && !current.isCrosshairPickMode && !showedLongPressTip) {
                    showedLongPressTip = true
                    "长按地图落锚，或点右侧准星精准选点"
                } else {
                    it.snackbarMessage
                },
            )
        }
    }

    fun onMapLongPress(point: GeoPoint) {
        val wgs = point.toWgs84()
        localState.update {
            it.copy(
                selectedPoint = wgs,
                selectedName = "地图落点",
                selectedAddress = "",
                previewPlace = null,
                isSearchPanelOpen = false,
                showLayerPicker = false,
                isCrosshairPickMode = false,
            )
        }
        if (locationController.sessionState.value is MockSessionState.Running) {
            locationController.teleport(wgs, "地图落点")
        }
        resolveAddressAsync(wgs)
    }

    fun onToggleCrosshairPickMode() {
        localState.update {
            it.copy(
                isCrosshairPickMode = !it.isCrosshairPickMode,
                isSearchPanelOpen = false,
                showLayerPicker = false,
            )
        }
    }

    fun onConfirmCrosshairPick() {
        val target = localState.value.viewportCenter.toWgs84()
        val stopIdx = localState.value.routeMapPickStopIndex
        if (stopIdx != null) {
            onConfirmRouteMapPick(target, stopIdx)
            return
        }
        localState.update {
            it.copy(
                selectedPoint = target,
                selectedName = "精准落点",
                selectedAddress = "",
                isCrosshairPickMode = false,
            )
        }
        if (locationController.sessionState.value is MockSessionState.Running) {
            locationController.teleport(target, "精准落点")
        }
        resolveAddressAsync(target)
    }

    fun onCancelCrosshairPick() {
        val wasRoutePick = localState.value.routeMapPickStopIndex != null
        val wasMultiDraw = localState.value.isMultiPointDrawMode
        localState.update {
            it.copy(
                isCrosshairPickMode = false,
                routeMapPickStopIndex = null,
                isMultiPointDrawMode = false,
                drawnRoutePoints = emptyList(),
                showRouteSheet = if (wasRoutePick || wasMultiDraw) true else it.showRouteSheet,
            )
        }
    }

    fun onSearchFocusChanged(focused: Boolean) {
        if (focused) {
            localState.update {
                it.copy(
                    isSearchPanelOpen = true,
                    previewPlace = null,
                    showLayerPicker = false,
                )
            }
        }
    }

    fun onCloseSearchPanel() {
        localState.update {
            it.copy(
                isSearchPanelOpen = false,
                previewPlace = null,
                searchResults = emptyList(),
                searchEmptyHint = false,
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        localState.update {
            it.copy(
                searchQuery = query,
                isSearchPanelOpen = true,
                previewPlace = null,
                searchEmptyHint = false,
            )
        }
        searchJob?.cancel()
        if (query.isBlank()) {
            localState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(260)
            executeSearch(query = query, isFullSearch = false)
        }
    }

    fun onSearchSubmit(overrideQuery: String? = null) {
        val q = (overrideQuery ?: localState.value.searchQuery).trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        localState.update { it.copy(searchQuery = q, isSearchPanelOpen = true) }
        searchJob = viewModelScope.launch {
            preferences.recordRecentSearch(q)
            executeSearch(query = q, isFullSearch = true)
        }
    }

    fun onClearRecentSearches() = viewModelScope.launch {
        preferences.clearRecentSearches()
    }

    private suspend fun executeSearch(query: String, isFullSearch: Boolean) {
        localState.update { it.copy(isSearching = true, searchEmptyHint = false) }
        val current = uiState.value
        val auth = SearchAuthConfig(
            amapWebKey = current.config.amapWebKey,
            tiandituToken = current.config.tiandituToken,
        )
        val result = if (isFullSearch) {
            geocodingService.search(query, current.viewportCenter, auth)
        } else {
            geocodingService.suggest(query, current.viewportCenter, auth)
        }
        val list = result.getOrDefault(emptyList())
        localState.update { state ->
            state.copy(
                isSearching = false,
                searchResults = list,
                searchEmptyHint = list.isEmpty() && result.isSuccess,
                snackbarMessage = result.exceptionOrNull()?.let { "网络搜索暂不可用，可直接粘贴坐标或配置高德 Key" },
            )
        }
    }

    /**
     * Tapping a search result previews it on the map first without committing or teleporting.
     * Preserves searchQuery & searchResults so the user can return to the search list in 1 tap or Back gesture.
     */
    fun onPreviewGeocodedPlace(place: GeocodedPlace) {
        val wgs = place.point.toWgs84()
        cameraRequestCounter++
        localState.update {
            it.copy(
                previewPlace = place,
                isSearchPanelOpen = false,
                showLayerPicker = false,
                isCrosshairPickMode = false,
                cameraTarget = MapCameraTarget(
                    center = wgs,
                    zoom = 16.0,
                    animate = true,
                    requestId = cameraRequestCounter,
                ),
            )
        }
    }

    fun onReturnToSearchResults() {
        localState.update {
            it.copy(
                previewPlace = null,
                isSearchPanelOpen = true,
            )
        }
    }

    fun onDismissPreview() {
        localState.update {
            it.copy(
                previewPlace = null,
                isSearchPanelOpen = false,
            )
        }
    }

    fun onClipboardTextObserved(rawText: String) {
        if (!uiState.value.config.clipboardLinkAutoDetectEnabled) return
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || trimmed == lastCheckedClipboardText) return
        lastCheckedClipboardText = trimmed

        if (!geocodingService.looksLikeShareText(trimmed)) return

        clipboardJob?.cancel()
        clipboardJob = viewModelScope.launch {
            val resolved = geocodingService.resolveShareText(trimmed, uiState.value.viewportCenter)
            if (resolved != null) {
                localState.update { it.copy(clipboardDetectedPlace = resolved) }
            }
        }
    }

    fun onPreviewClipboardPlace() {
        val place = localState.value.clipboardDetectedPlace ?: return
        localState.update { it.copy(clipboardDetectedPlace = null) }
        onPreviewGeocodedPlace(place)
    }

    fun onDismissClipboardBanner() {
        localState.update { it.copy(clipboardDetectedPlace = null) }
    }

    fun onConfirmPreviewPlace() {
        val place = localState.value.previewPlace ?: return
        viewModelScope.launch {
            preferences.recordRecentSearch(place.name)
        }
        moveToPoint(place.point, place.name, place.address)
        localState.update {
            it.copy(
                previewPlace = null,
                searchQuery = "",
                searchResults = emptyList(),
                isSearchPanelOpen = false,
                searchEmptyHint = false,
            )
        }
    }

    /**
     * Jumps directly from a searched/previewed place on the main map into Route Planning
     * with Start = current anchor and End = previewed place, then plans the road route immediately.
     */
    fun onRouteToPreviewPlace() {
        val place = localState.value.previewPlace ?: return
        val cur = localState.value
        val stops = listOf(
            RouteStop(id = nextStopId(), point = cur.selectedPoint.toWgs84(), name = cur.selectedName),
            RouteStop(id = nextStopId(), point = place.point.toWgs84(), name = place.name),
        )
        localState.update {
            it.copy(
                previewPlace = null,
                searchQuery = "",
                searchResults = emptyList(),
                isSearchPanelOpen = false,
                searchEmptyHint = false,
                routeStops = stops,
                activeRouteStopIndex = null,
                routeSearchQuery = "",
                routeSearchResults = emptyList(),
                plannedRoute = null,
                showRouteSheet = true,
            )
        }
        onPlanRoute()
    }

    fun onPickLibraryPoint(point: GeoPoint, name: String) {
        moveToPoint(point, name, "")
        resolveAddressAsync(point.toWgs84())
    }

    fun onCoordinateInputSubmitted(latText: String, lonText: String, system: CoordinateSystem) {
        val parsed = CoordinateParser.parse("$latText, $lonText", system)
        if (parsed == null) {
            localState.update { it.copy(snackbarMessage = "坐标格式无效，请检查经纬度范围") }
            return
        }
        val wgs = parsed.toWgs84()
        localState.update { it.copy(showCoordinateDialog = false) }
        moveToPoint(wgs, "坐标落点", parsed.formatTabular(6))
        resolveAddressAsync(wgs)
    }

    fun onStartOrStopSimulation() {
        val current = locationController.sessionState.value
        if (current is MockSessionState.Running) {
            locationController.stopSimulation()
            if (locationController.joystickVisible.value) {
                JoystickOverlayService.hide(appContext)
            }
            return
        }

        val health = permissionChecker.inspect()
        permissionHealth.value = health
        if (!health.canStartMockLocation) {
            localState.update { it.copy(showPermissionSheet = true) }
            return
        }

        val state = uiState.value
        val started = locationController.startSimulation(state.selectedPoint, state.selectedName)
        if (started) {
            viewModelScope.launch {
                preferences.setLastAnchor(state.selectedPoint, state.selectedName)
                placeRepository.recordHistory(
                    name = state.selectedName,
                    address = state.selectedAddress,
                    point = state.selectedPoint,
                    retentionDays = state.config.historyRetentionDays,
                )
            }
        } else {
            localState.update { it.copy(showPermissionSheet = true) }
        }
    }

    fun onTogglePause() {
        locationController.togglePause()
    }

    fun onToggleJoystick() {
        val health = permissionChecker.inspect()
        permissionHealth.value = health
        if (!health.canShowJoystick) {
            localState.update { it.copy(showPermissionSheet = true) }
            return
        }
        if (locationController.joystickVisible.value) {
            JoystickOverlayService.hide(appContext)
        } else {
            JoystickOverlayService.show(appContext)
        }
    }

    fun onToggleLayerPicker() {
        localState.update { it.copy(showLayerPicker = !it.showLayerPicker, isSearchPanelOpen = false) }
    }

    fun onSelectMapStylePreset(preset: MapStylePreset) = viewModelScope.launch {
        preferences.setMapStylePreset(preset)
        localState.update { it.copy(showLayerPicker = false) }
    }

    fun onToggleFavoriteCurrent() {
        val state = uiState.value
        viewModelScope.launch {
            placeRepository.savePlace(
                name = state.selectedName,
                address = state.selectedAddress,
                point = state.selectedPoint,
            )
            localState.update { it.copy(snackbarMessage = "已收藏「${state.selectedName}」") }
        }
    }

    fun onTogglePin(place: SavedPlace) = viewModelScope.launch {
        placeRepository.togglePin(place)
    }

    fun onRenamePlace(id: Long, newName: String, groupName: String) = viewModelScope.launch {
        placeRepository.renamePlace(id, newName, groupName)
    }

    fun onDeletePlace(id: Long) = viewModelScope.launch {
        placeRepository.deleteSavedPlace(id)
    }

    fun onDeleteHistory(id: Long) = viewModelScope.launch {
        placeRepository.deleteHistoryEntry(id)
    }

    fun onClearHistory() = viewModelScope.launch {
        placeRepository.clearHistory()
    }

    fun onSelectLibraryTab(tab: LibraryTab) {
        localState.update { it.copy(selectedLibraryTab = tab) }
    }

    fun onShowCoordinateDialog(show: Boolean) {
        localState.update { it.copy(showCoordinateDialog = show, showLayerPicker = false) }
    }

    private fun nextStopId(): Long = ++stopIdCounter

    private fun ensureInitialStops(cur: MapUiState): List<RouteStop> {
        if (cur.routeStops.size >= 2) return cur.routeStops
        return listOf(
            RouteStop(id = nextStopId(), point = cur.selectedPoint.toWgs84(), name = cur.selectedName),
            RouteStop(id = nextStopId(), point = null, name = ""),
        )
    }

    fun onShowRouteSheet(show: Boolean) {
        val cur = localState.value
        if (show) {
            val stops = ensureInitialStops(cur)
            val firstEmptyIdx = stops.indexOfFirst { it.point == null }.takeIf { it >= 0 }
            localState.update {
                it.copy(
                    showRouteSheet = true,
                    showLayerPicker = false,
                    isSearchPanelOpen = false,
                    routeStops = stops,
                    activeRouteStopIndex = if (cur.plannedRoute == null) firstEmptyIdx else null,
                    routeSearchQuery = "",
                    routeSearchResults = emptyList(),
                    isRouteSearching = false,
                )
            }
        } else {
            routeSearchJob?.cancel()
            localState.update {
                it.copy(
                    showRouteSheet = false,
                    activeRouteStopIndex = null,
                    routeSearchQuery = "",
                    routeSearchResults = emptyList(),
                    isRouteSearching = false,
                )
            }
        }
    }

    fun onSelectRouteStopIndex(index: Int?) {
        routeSearchJob?.cancel()
        localState.update {
            it.copy(
                activeRouteStopIndex = index,
                routeSearchQuery = "",
                routeSearchResults = emptyList(),
                isRouteSearching = false,
            )
        }
    }

    fun onAddIntermediateStop() {
        val cur = localState.value
        val base = ensureInitialStops(cur).toMutableList()
        if (base.size >= 15) {
            localState.update { it.copy(snackbarMessage = "最多支持 15 个途经节点") }
            return
        }
        val insertIdx = (base.size - 1).coerceAtLeast(1)
        base.add(insertIdx, RouteStop(id = nextStopId(), point = null, name = ""))
        localState.update {
            it.copy(
                routeStops = base,
                activeRouteStopIndex = insertIdx,
                routeSearchQuery = "",
                routeSearchResults = emptyList(),
                plannedRoute = null,
            )
        }
    }

    fun onRemoveRouteStop(index: Int) {
        val cur = localState.value
        if (cur.routeStops.size <= 2 || index !in cur.routeStops.indices) return
        val updated = cur.routeStops.toMutableList().also { it.removeAt(index) }
        localState.update {
            it.copy(
                routeStops = updated,
                activeRouteStopIndex = null,
                plannedRoute = null,
            )
        }
        if (updated.count { it.point != null } >= 2 && updated.all { it.point != null }) {
            onPlanRoute()
        }
    }

    fun onReverseRouteStops() {
        val cur = localState.value
        val validCount = cur.routeStops.count { it.point != null }
        if (validCount < 2) return
        val reversed = cur.routeStops.reversed()
        localState.update {
            it.copy(
                routeStops = reversed,
                activeRouteStopIndex = null,
                plannedRoute = null,
            )
        }
        if (reversed.all { it.point != null }) {
            onPlanRoute()
        }
    }

    fun onStartMultiPointDrawMode() {
        routeSearchJob?.cancel()
        localState.update {
            it.copy(
                showRouteSheet = false,
                activeRouteStopIndex = null,
                isMultiPointDrawMode = true,
                isCrosshairPickMode = false,
                drawnRoutePoints = emptyList(),
                isSearchPanelOpen = false,
                showLayerPicker = false,
            )
        }
    }

    fun onAddDrawnRoutePoint() {
        val pt = localState.value.viewportCenter.toWgs84()
        localState.update { st ->
            if (st.drawnRoutePoints.size >= 20) {
                st.copy(snackbarMessage = "单次打点最多 20 个节点")
            } else {
                st.copy(drawnRoutePoints = st.drawnRoutePoints + pt)
            }
        }
    }

    fun onUndoDrawnRoutePoint() {
        localState.update { st ->
            if (st.drawnRoutePoints.isNotEmpty()) {
                st.copy(drawnRoutePoints = st.drawnRoutePoints.dropLast(1))
            } else {
                st
            }
        }
    }

    fun onFinishMultiPointDraw() {
        val pts = localState.value.drawnRoutePoints
        if (pts.size < 2) {
            localState.update { it.copy(snackbarMessage = "请至少添加 2 个点") }
            return
        }
        val stops = pts.mapIndexed { idx, p ->
            val label = when (idx) {
                0 -> "打点起点"
                pts.lastIndex -> "打点终点"
                else -> "途经点 $idx"
            }
            RouteStop(id = nextStopId(), point = p, name = label)
        }
        localState.update {
            it.copy(
                isMultiPointDrawMode = false,
                drawnRoutePoints = emptyList(),
                routeStops = stops,
                activeRouteStopIndex = null,
                plannedRoute = null,
                showRouteSheet = true,
            )
        }
        onPlanRoute()
    }

    fun onRouteSearchQueryChanged(query: String) {
        localState.update { it.copy(routeSearchQuery = query) }
        routeSearchJob?.cancel()
        if (query.isBlank()) {
            localState.update { it.copy(routeSearchResults = emptyList(), isRouteSearching = false) }
            return
        }
        routeSearchJob = viewModelScope.launch {
            delay(260)
            executeRouteSearch(query, isFullSearch = false)
        }
    }

    fun onRouteSearchSubmit() {
        val q = localState.value.routeSearchQuery.trim()
        if (q.isEmpty()) return
        routeSearchJob?.cancel()
        routeSearchJob = viewModelScope.launch {
            executeRouteSearch(q, isFullSearch = true)
        }
    }

    private suspend fun executeRouteSearch(query: String, isFullSearch: Boolean) {
        localState.update { it.copy(isRouteSearching = true) }
        val current = uiState.value
        val auth = SearchAuthConfig(
            amapWebKey = current.config.amapWebKey,
            tiandituToken = current.config.tiandituToken,
        )
        val res = if (isFullSearch) {
            geocodingService.search(query, current.viewportCenter, auth)
        } else {
            geocodingService.suggest(query, current.viewportCenter, auth)
        }
        localState.update {
            it.copy(
                isRouteSearching = false,
                routeSearchResults = res.getOrDefault(emptyList()),
            )
        }
    }

    fun onPickRouteSearchPlace(place: GeocodedPlace) {
        val idx = localState.value.activeRouteStopIndex ?: (localState.value.routeStops.lastIndex.coerceAtLeast(0))
        applyRouteStop(idx, place.point.toWgs84(), place.name)
    }

    fun onPickRouteSavedPlace(place: SavedPlace) {
        val idx = localState.value.activeRouteStopIndex ?: (localState.value.routeStops.lastIndex.coerceAtLeast(0))
        applyRouteStop(idx, place.point.toWgs84(), place.name)
    }

    fun onUseCurrentAnchorForRouteSlot() {
        val cur = localState.value
        val idx = cur.activeRouteStopIndex ?: 0
        applyRouteStop(idx, cur.selectedPoint.toWgs84(), cur.selectedName)
    }

    fun onStartRouteMapPick(index: Int) {
        routeSearchJob?.cancel()
        localState.update {
            it.copy(
                showRouteSheet = false,
                activeRouteStopIndex = null,
                routeMapPickStopIndex = index,
                isCrosshairPickMode = true,
                isSearchPanelOpen = false,
                showLayerPicker = false,
            )
        }
    }

    private fun onConfirmRouteMapPick(target: GeoPoint, index: Int) {
        val fallbackLabel = "地图选点 (${target.formatTabular(4)})"
        localState.update {
            it.copy(
                isCrosshairPickMode = false,
                routeMapPickStopIndex = null,
                showRouteSheet = true,
            )
        }
        applyRouteStop(index, target, fallbackLabel)
        viewModelScope.launch {
            val cfg = uiState.value.config
            val auth = SearchAuthConfig(cfg.amapWebKey, cfg.tiandituToken)
            val resolved = geocodingService.reverseGeocode(target, auth).getOrNull() ?: return@launch
            if (resolved.name.isNotBlank()) {
                localState.update { st ->
                    if (index in st.routeStops.indices && st.routeStops[index].point == target) {
                        val list = st.routeStops.toMutableList()
                        list[index] = list[index].copy(name = resolved.name)
                        st.copy(routeStops = list)
                    } else {
                        st
                    }
                }
            }
        }
    }

    private fun applyRouteStop(index: Int, point: GeoPoint, name: String) {
        routeSearchJob?.cancel()
        localState.update { st ->
            val base = ensureInitialStops(st).toMutableList()
            val safeIdx = index.coerceIn(0, base.lastIndex)
            base[safeIdx] = base[safeIdx].copy(point = point, name = name)
            val nextEmpty = base.indexOfFirst { it.point == null }.takeIf { it >= 0 }
            st.copy(
                routeStops = base,
                activeRouteStopIndex = nextEmpty,
                routeSearchQuery = "",
                routeSearchResults = emptyList(),
                isRouteSearching = false,
                plannedRoute = null,
            )
        }
        val updated = localState.value
        if (updated.routeStops.size >= 2 && updated.routeStops.all { it.point != null }) {
            onPlanRoute()
        }
    }

    fun onSelectRouteProfile(profile: RouteProfile) {
        localState.update { it.copy(routeProfile = profile, plannedRoute = null) }
        val cur = localState.value
        if (cur.routeStops.size >= 2 && cur.routeStops.all { it.point != null }) {
            onPlanRoute()
        }
    }

    fun onSelectRouteLoopMode(mode: RouteLoopMode) {
        localState.update { it.copy(routeLoopMode = mode) }
        if (locationController.routePlayback.value != null) {
            locationController.setRouteLoopMode(mode)
        }
    }

    fun onPlanRoute() {
        val state = uiState.value
        val validStops = state.routeStops.filter { it.point != null }
        if (validStops.size < 2) {
            localState.update { it.copy(snackbarMessage = "请先选定起点和终点") }
            return
        }
        viewModelScope.launch {
            localState.update { it.copy(isPlanningRoute = true) }
            val auth = SearchAuthConfig(
                amapWebKey = state.config.amapWebKey,
                tiandituToken = state.config.tiandituToken,
            )
            val firstNm = validStops.first().name.substringBefore(" (").ifBlank { "起点" }
            val lastNm = validStops.last().name.substringBefore(" (").ifBlank { "终点" }
            val routeName = if (validStops.size == 2) {
                "$firstNm → $lastNm"
            } else {
                "$firstNm → 经${validStops.size - 2}点 → $lastNm"
            }
            val result = geocodingService.planMultiStopRoute(
                stops = validStops.mapNotNull { it.point },
                profile = state.routeProfile,
                auth = auth,
                routeName = routeName,
            )
            val planned = result.getOrNull()
            if (planned != null && planned.isPlayable) {
                planned.waypointElevations.firstOrNull()?.takeIf { state.config.autoAltitudeEnabled }?.let { startEle ->
                    preferences.setAltitude(startEle)
                }
                localState.update {
                    it.copy(
                        isPlanningRoute = false,
                        plannedRoute = planned,
                        snackbarMessage = "${planned.source} · ${formatDistanceText(planned.totalDistanceMeters)}",
                    )
                }
            } else {
                localState.update {
                    it.copy(
                        isPlanningRoute = false,
                        snackbarMessage = "路线规划失败，请确认各节点坐标不同",
                    )
                }
            }
        }
    }

    fun onSaveCurrentRoute() {
        val route = uiState.value.plannedRoute ?: uiState.value.routePlayback?.route ?: return
        viewModelScope.launch {
            placeRepository.saveRoute(route)
            localState.update { it.copy(snackbarMessage = "已收藏路线「${route.name}」") }
        }
    }

    fun onPickSavedRoute(saved: SavedRoute) {
        val r = saved.route
        if (!r.isPlayable) return
        val startPt = r.waypoints.first().toWgs84()
        val endPt = r.waypoints.last().toWgs84()
        val stops = listOf(
            RouteStop(id = nextStopId(), point = startPt, name = "${saved.name} 起点"),
            RouteStop(id = nextStopId(), point = endPt, name = "${saved.name} 终点"),
        )
        localState.update {
            it.copy(
                plannedRoute = r,
                routeStops = stops,
                activeRouteStopIndex = null,
                selectedPoint = startPt,
                selectedName = saved.name,
                showRouteSheet = true,
            )
        }
        flyCameraTo(startPt, zoom = 14.5)
    }

    fun onStartSavedRoute(saved: SavedRoute) {
        val r = saved.route
        if (!r.isPlayable) return
        localState.update { it.copy(plannedRoute = r) }
        onStartRouteSimulation()
    }

    fun onToggleRoutePin(saved: SavedRoute) = viewModelScope.launch {
        placeRepository.toggleRoutePin(saved)
    }

    fun onRenameRoute(id: Long, newName: String, groupName: String) = viewModelScope.launch {
        placeRepository.renameRoute(id, newName, groupName)
    }

    fun onDeleteRoute(id: Long) = viewModelScope.launch {
        placeRepository.deleteSavedRoute(id)
    }

    fun onStartRouteSimulation() {
        val state = uiState.value
        val route = state.plannedRoute ?: state.routePlayback?.route
        if (route == null || !route.isPlayable) {
            localState.update { it.copy(snackbarMessage = "请先规划路线或导入 GPX 轨迹") }
            return
        }
        val health = permissionChecker.inspect()
        permissionHealth.value = health
        if (!health.canStartMockLocation) {
            localState.update { it.copy(showRouteSheet = false, showPermissionSheet = true) }
            return
        }
        val started = locationController.startRouteSimulation(
            route = route,
            mode = state.routeProfile.defaultMode,
            loopMode = state.routeLoopMode,
            speedMultiplier = 1.0f,
        )
        if (started) {
            val startPt = route.waypoints.first().toWgs84()
            localState.update { it.copy(showRouteSheet = false, selectedPoint = startPt, selectedName = route.name) }
            flyCameraTo(startPt, zoom = 15.0)
            viewModelScope.launch {
                preferences.setLastAnchor(startPt, route.name)
            }
        } else {
            localState.update { it.copy(showRouteSheet = false, showPermissionSheet = true) }
        }
    }

    fun onStopRoutePlayback() {
        locationController.stopRoutePlayback()
        localState.update { it.copy(plannedRoute = null) }
    }

    fun onCycleRouteSpeedMultiplier() {
        val current = locationController.routePlayback.value?.speedMultiplier ?: return
        val steps = listOf(0.5f, 1.0f, 2.0f, 5.0f)
        val idx = steps.indexOfFirst { kotlin.math.abs(it - current) < 0.1f }
        val next = steps[(idx + 1) % steps.size]
        locationController.setRouteSpeedMultiplier(next)
    }

    fun onCycleRouteLoopMode() {
        val current = locationController.routePlayback.value?.loopMode ?: localState.value.routeLoopMode
        val modes = RouteLoopMode.entries
        val next = modes[(modes.indexOf(current) + 1) % modes.size]
        onSelectRouteLoopMode(next)
    }

    fun onSeekRouteProgress(progress: Float) {
        locationController.seekRouteProgress(progress)
    }

    fun onImportGpxXml(xml: String, fallbackName: String) {
        val parsed = GpxCodec.parse(xml, fallbackName = fallbackName.removeSuffix(".gpx").ifBlank { "GPX 轨迹" })
        if (parsed == null || !parsed.isPlayable) {
            localState.update { it.copy(snackbarMessage = "GPX 文件无效或航点不足 2 个") }
            return
        }
        val startPt = parsed.waypoints.first()
        val stops = listOf(
            RouteStop(id = nextStopId(), point = startPt, name = "${parsed.name} 起点"),
            RouteStop(id = nextStopId(), point = parsed.waypoints.last(), name = "${parsed.name} 终点"),
        )
        localState.update {
            it.copy(
                plannedRoute = parsed,
                routeStops = stops,
                activeRouteStopIndex = null,
                selectedPoint = startPt,
                selectedName = parsed.name,
                snackbarMessage = "已导入 GPX「${parsed.name}」（${parsed.waypoints.size} 点 · ${formatDistanceText(parsed.totalDistanceMeters)}）",
            )
        }
        flyCameraTo(startPt, zoom = 14.5)
    }

    fun buildExportRouteGpx(overrideRoute: SimulatedRoute? = null): Pair<String, String>? {
        val route = overrideRoute ?: uiState.value.routePlayback?.route ?: uiState.value.plannedRoute ?: return null
        val safeFile = route.name.replace(Regex("""[\\/:*?"<>|\s]+"""), "_").take(32).ifBlank { "levior_route" }
        return "$safeFile.gpx" to GpxCodec.encode(route)
    }

    fun buildExportFavoritesJson(): String = PlaceBackupCodec.encode(uiState.value.savedPlaces)

    fun onImportFavoritesJson(rawJson: String) = viewModelScope.launch {
        val decoded = PlaceBackupCodec.decode(rawJson).getOrNull()
        if (decoded == null) {
            localState.update { it.copy(snackbarMessage = "收藏备份 JSON 格式无效") }
            return@launch
        }
        val count = placeRepository.importSavedPlaces(decoded)
        localState.update {
            it.copy(
                snackbarMessage = if (count > 0) "已导入 $count 条收藏点位" else "无新增点位（重复项已自动跳过）",
            )
        }
    }

    private fun formatDistanceText(meters: Double): String =
        if (meters < 1000.0) "${meters.toInt()} m" else "${"%.2f".format(meters / 1000.0)} km"

    fun onShowPermissionSheet(show: Boolean) {
        localState.update { it.copy(showPermissionSheet = show) }
    }

    fun onShowSearchKeySheet(show: Boolean) {
        localState.update {
            it.copy(
                showSearchKeySheet = show,
                keyValidationMessage = if (show) null else it.keyValidationMessage,
                isValidatingKey = false,
            )
        }
    }

    fun onVerifyAndSaveSearchKeys(amapKey: String, tiandituToken: String) = viewModelScope.launch {
        val cleanAmap = amapKey.trim()
        val cleanTdt = tiandituToken.trim()
        val hadSavedKeys = uiState.value.config.hasEnhancedSearchKey

        if (cleanAmap.isNotEmpty()) {
            localState.update { it.copy(isValidatingKey = true, keyValidationMessage = "正在校验高德 Web 服务 Key...") }
            val result = geocodingService.validateAmapWebKey(cleanAmap)
            if (!result.valid) {
                localState.update {
                    it.copy(
                        isValidatingKey = false,
                        keyValidationSuccess = false,
                        keyValidationMessage = result.message,
                    )
                }
                return@launch
            }
            preferences.setAmapWebKey(cleanAmap)
            preferences.setTiandituToken(cleanTdt)
            localState.update {
                it.copy(
                    isValidatingKey = false,
                    keyValidationSuccess = true,
                    keyValidationMessage = result.message,
                    showSearchKeySheet = false,
                    snackbarMessage = "已启用高德高精度搜索",
                )
            }
            val pendingQuery = localState.value.searchQuery.trim()
            if (pendingQuery.isNotEmpty()) {
                executeSearch(pendingQuery, isFullSearch = true)
            }
        } else if (cleanTdt.isNotEmpty()) {
            preferences.setAmapWebKey("")
            preferences.setTiandituToken(cleanTdt)
            localState.update {
                it.copy(
                    isValidatingKey = false,
                    keyValidationSuccess = true,
                    showSearchKeySheet = false,
                    snackbarMessage = "已保存天地图 Token 并启用",
                )
            }
        } else if (hadSavedKeys) {
            preferences.setAmapWebKey("")
            preferences.setTiandituToken("")
            localState.update {
                it.copy(
                    isValidatingKey = false,
                    keyValidationSuccess = true,
                    showSearchKeySheet = false,
                    snackbarMessage = "已清空搜索 Key，切回免密基础搜索",
                )
            }
        } else {
            localState.update {
                it.copy(
                    isValidatingKey = false,
                    keyValidationSuccess = false,
                    keyValidationMessage = "请先粘贴高德 Web 服务 Key 或天地图 Token",
                )
            }
        }
    }

    fun onCycleDisplaySystem() = viewModelScope.launch {
        val systems = CoordinateSystem.entries
        val current = uiState.value.config.displaySystem
        val next = systems[(systems.indexOf(current) + 1) % systems.size]
        preferences.setDisplaySystem(next)
    }

    fun onRecenterClick() {
        val state = uiState.value
        val running = state.sessionState as? MockSessionState.Running
        if (running != null) {
            flyCameraTo(running.currentPoint, zoom = 15.5)
            return
        }
        val realLoc = readBestRealLocation()
        if (realLoc != null) {
            moveToPoint(realLoc, "当前位置", "")
            resolveAddressAsync(realLoc)
        } else {
            flyCameraTo(state.selectedPoint, zoom = 15.0)
        }
    }

    fun clearSnackbar() {
        localState.update { it.copy(snackbarMessage = null) }
    }

    fun developerOptionsIntent(): Intent = permissionChecker.createDeveloperOptionsIntent()
    fun overlaySettingsIntent(): Intent = permissionChecker.createOverlaySettingsIntent()

    private fun moveToPoint(
        point: GeoPoint,
        name: String,
        address: String,
        animate: Boolean = true,
    ) {
        val wgs = point.toWgs84()
        cameraRequestCounter++
        localState.update {
            it.copy(
                selectedPoint = wgs,
                selectedName = name,
                selectedAddress = address,
                cameraTarget = MapCameraTarget(
                    center = wgs,
                    zoom = 15.5,
                    animate = animate,
                    requestId = cameraRequestCounter,
                ),
            )
        }
        if (locationController.sessionState.value is MockSessionState.Running) {
            locationController.teleport(wgs, name)
        }
        viewModelScope.launch {
            preferences.setLastAnchor(wgs, name)
            if (uiState.value.config.autoAltitudeEnabled) {
                geocodingService.fetchElevationMeters(wgs)?.let { ele ->
                    preferences.setAltitude(ele)
                }
            }
        }
    }

    private fun flyCameraTo(point: GeoPoint, zoom: Double) {
        val wgs = point.toWgs84()
        cameraRequestCounter++
        localState.update {
            it.copy(
                cameraTarget = MapCameraTarget(
                    center = wgs,
                    zoom = zoom,
                    animate = true,
                    requestId = cameraRequestCounter,
                )
            )
        }
    }

    private fun resolveAddressAsync(wgs: GeoPoint) {
        reverseJob?.cancel()
        reverseJob = viewModelScope.launch {
            val cfg = uiState.value.config
            if (cfg.autoAltitudeEnabled) {
                launch {
                    geocodingService.fetchElevationMeters(wgs)?.let { ele ->
                        preferences.setAltitude(ele)
                    }
                }
            }
            val auth = SearchAuthConfig(
                amapWebKey = cfg.amapWebKey,
                tiandituToken = cfg.tiandituToken,
            )
            val resolved = geocodingService.reverseGeocode(wgs, auth).getOrNull() ?: return@launch
            localState.update { state ->
                if (state.selectedPoint == wgs) {
                    state.copy(
                        selectedName = resolved.name.ifBlank { state.selectedName },
                        selectedAddress = resolved.address,
                    )
                } else {
                    state
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun readBestRealLocation(): GeoPoint? {
        val health = permissionChecker.inspect()
        if (!health.fineLocationGranted && !health.coarseLocationGranted) return null
        val lm = appContext.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) {
                best = loc
            }
        }
        return best?.let { GeoPoint(it.latitude, it.longitude, CoordinateSystem.WGS84) }
            ?.takeIf { it.isValid }
    }

    private data class EngineSnapshot(
        val session: MockSessionState,
        val config: MockConfig,
        val joystickVisible: Boolean,
        val recentSearches: List<String>,
        val routePlayback: RoutePlaybackState?,
    )
}
