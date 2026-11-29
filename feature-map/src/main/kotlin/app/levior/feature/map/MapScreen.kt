package app.levior.feature.map

import android.content.ClipDescription
import android.content.ClipboardManager
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import app.levior.core.designsystem.LeviorConsoleProvider
import app.levior.core.designsystem.LeviorConsoleWebDialog
import app.levior.core.designsystem.LeviorGlassSurface
import app.levior.core.designsystem.LeviorGlassTier
import app.levior.core.designsystem.LeviorPalette
import app.levior.core.designsystem.LeviorPillButton
import app.levior.core.designsystem.LeviorStatusDot
import app.levior.core.designsystem.LeviorTheme
import app.levior.core.designsystem.LeviorTypography
import app.levior.core.designsystem.LocalLeviorColors
import app.levior.core.designsystem.leviorGlassSource
import app.levior.core.designsystem.rememberLeviorHazeState
import app.levior.core.map.MapStyleConfig
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.GeocodedPlace
import app.levior.core.model.MapStylePreset
import app.levior.core.model.MockSessionState
import app.levior.core.model.RouteInterpolator
import app.levior.core.model.RouteLoopMode
import app.levior.core.model.RoutePlaybackState
import app.levior.core.model.RouteProfile
import app.levior.core.model.RouteStop
import app.levior.core.model.SavedPlace
import app.levior.core.model.SavedRoute
import app.levior.core.model.SimulatedRoute
import app.levior.core.model.PermissionHealth
import app.levior.feature.library.LibraryPanelContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val QUICK_SEARCH_CATEGORIES = listOf("地铁站", "商场", "火车站", "公园", "写字楼", "医院")

private fun stopRoleLabel(index: Int, totalCount: Int): String = when {
    index <= 0 -> "起点"
    index >= totalCount - 1 -> "终点"
    else -> "途经点 $index"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    onOpenSettings: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onMapBackdropDarkChanged: (Boolean) -> Unit = {},
    viewModel: MapViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val leviorColors = LocalLeviorColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = rememberLeviorHazeState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var pendingExportGpxContent by remember { mutableStateOf<String?>(null) }
    var pendingExportFavJson by remember { mutableStateOf<String?>(null) }

    val importGpxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val xml = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val fileName = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull().orEmpty()
                if (!xml.isNullOrBlank()) {
                    viewModel.onImportGpxXml(xml, fileName)
                }
            }
        }
    }

    val exportGpxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        val content = pendingExportGpxContent
        pendingExportGpxContent = null
        if (uri != null && !content.isNullOrBlank()) {
            scope.launch {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                }.isSuccess
                snackbarHostState.showSnackbar(if (ok) "已导出 GPX 轨迹文件" else "GPX 导出失败")
            }
        }
    }

    val importFavoritesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!raw.isNullOrBlank()) {
                    viewModel.onImportFavoritesJson(raw)
                }
            }
        }
    }

    val exportFavoritesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val content = pendingExportFavJson
        pendingExportFavJson = null
        if (uri != null && !content.isNullOrBlank()) {
            scope.launch {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                }.isSuccess
                snackbarHostState.showSnackbar(if (ok) "已导出收藏 JSON 备份" else "收藏导出失败")
            }
        }
    }

    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isExpandedWidth = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)

    // System Back: Drawer -> Preview (returns to Search list!) -> Search Panel -> Crosshair / Multi-Draw -> Layer Picker
    BackHandler(
        enabled = drawerState.isOpen ||
            state.previewPlace != null ||
            state.isSearchPanelOpen ||
            state.isCrosshairPickMode ||
            state.isMultiPointDrawMode ||
            state.showLayerPicker
    ) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            state.previewPlace != null -> viewModel.onReturnToSearchResults()
            state.isSearchPanelOpen -> {
                focusManager.clearFocus()
                viewModel.onCloseSearchPanel()
            }
            state.isCrosshairPickMode || state.isMultiPointDrawMode -> viewModel.onCancelCrosshairPick()
            state.showLayerPicker -> viewModel.onToggleLayerPicker()
        }
    }

    val clipboardAutoDetectEnabled by rememberUpdatedState(state.config.clipboardLinkAutoDetectEnabled)
    var lastObservedClipTimestamp by remember { mutableLongStateOf(-1L) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                if (clipboardAutoDetectEnabled) {
                    scope.launch {
                        // Android 10+ requires focused window before primaryClip is readable
                        kotlinx.coroutines.delay(350)
                        val cm = context.getSystemService(ClipboardManager::class.java) ?: return@launch
                        val desc = cm.primaryClipDescription ?: return@launch
                        if (!desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) &&
                            !desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
                        ) {
                            return@launch
                        }
                        val clipTs = desc.timestamp
                        if (clipTs > 0L && clipTs == lastObservedClipTimestamp) return@launch
                        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (clipTs > 0L) lastObservedClipTimestamp = clipTs
                        if (text.isNotBlank()) {
                            viewModel.onClipboardTextObserved(text)
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val running = state.sessionState as? MockSessionState.Running
    val activePoint = running?.currentPoint ?: state.selectedPoint
    val currentAltitude = state.routePlayback
        ?.takeIf { it.route.isPlayable }
        ?.let { pb ->
            RouteInterpolator.sampleAt(pb.route, pb.distanceTraveledMeters, pb.isReversing).elevationMeters
        } ?: state.config.altitudeMeters
    val mapRoutePoints = if (state.isMultiPointDrawMode) {
        state.drawnRoutePoints
    } else {
        state.routePlayback?.route?.waypoints ?: state.plannedRoute?.waypoints ?: emptyList()
    }
    val mapRouteStopPoints = if (state.isMultiPointDrawMode) {
        state.drawnRoutePoints
    } else if (state.routeStops.size > 2) {
        state.routeStops.subList(1, state.routeStops.lastIndex).mapNotNull { it.point }
    } else {
        emptyList()
    }
    val glassEnabled = state.config.glassEffectEnabled
    val isDarkBackdropMap = state.config.mapStylePreset == MapStylePreset.SATELLITE ||
        state.config.mapStylePreset == MapStylePreset.MINIMAL_DARK

    LaunchedEffect(isDarkBackdropMap) {
        onMapBackdropDarkChanged(isDarkBackdropMap)
    }

    // 95% glass HUD MUST follow the actual map brightness underneath (never draw white text over a white map
    // when the phone is in System Dark Mode!); solid opaque cards follow System Dark/Light Mode cleanly.
    val useDarkHud = if (glassEnabled) isDarkBackdropMap else leviorColors.isDark

    val styleConfig = remember(
        state.config.mapStylePreset,
        state.config.customMapStyleUrl,
        state.config.tiandituToken,
    ) {
        MapStyleConfig(
            preset = state.config.mapStylePreset,
            customStyleUrl = state.config.customMapStyleUrl,
            tiandituToken = state.config.tiandituToken,
        )
    }

    val mainContent: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Edge-to-Edge Full-Bleed Map Canvas (always keeps TextureView so toggling glass NEVER causes white screen)
            viewModel.mapRenderer.RenderMap(
                modifier = Modifier
                    .fillMaxSize()
                    .leviorGlassSource(hazeState),
                styleConfig = styleConfig,
                useTextureMode = true,
                cameraTarget = state.cameraTarget,
                selectedPoint = state.selectedPoint,
                previewPoint = state.previewPlace?.point,
                activeMockPoint = running?.currentPoint,
                routePoints = mapRoutePoints,
                routeStopPoints = mapRouteStopPoints,
                isMockRunning = running != null,
                onMapTap = {
                    focusManager.clearFocus()
                    viewModel.onMapBlankTap()
                },
                onMapLongPress = {
                    focusManager.clearFocus()
                    viewModel.onMapLongPress(it)
                },
                onCameraIdle = viewModel::onCameraIdle,
            )

            LeviorTheme(darkTheme = useDarkHud, glassHud = glassEnabled) {
                val hudColors = LocalLeviorColors.current
                Box(modifier = Modifier.fillMaxSize()) {
                    if (state.isCrosshairPickMode || state.isMultiPointDrawMode) {
                        CrosshairReticleOverlay(
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    if (isExpandedWidth) {
                        // Large-Screen / Foldable / Desktop Adaptive Floating Side Panel
                        LeviorGlassSurface(
                            hazeState = hazeState,
                            shape = RoundedCornerShape(24.dp),
                            tier = LeviorGlassTier.SHEET,
                            glassEnabled = glassEnabled,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(16.dp)
                                .width(340.dp)
                                .fillMaxHeight(),
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                FloatingSearchContent(
                                    query = state.searchQuery,
                                    isSearching = state.isSearching,
                                    showMenuButton = false,
                                    hasPermissionWarning = false,
                                    onOpenMenu = {},
                                    onQueryChange = viewModel::onSearchQueryChanged,
                                    onFocusChanged = viewModel::onSearchFocusChanged,
                                    onSubmit = {
                                        focusManager.clearFocus()
                                        viewModel.onSearchSubmit()
                                    },
                                    onClear = { viewModel.onSearchQueryChanged("") },
                                    modifier = Modifier.padding(12.dp),
                                )
                                if (state.isSearchPanelOpen) {
                                    MainstreamSearchDropdownContent(
                                        query = state.searchQuery,
                                        results = state.searchResults,
                                        recentSearches = state.recentSearches,
                                        isEmptyResult = state.searchEmptyHint,
                                        hasEnhancedKey = state.config.hasEnhancedSearchKey,
                                        displaySystem = state.config.displaySystem,
                                        onQuickQuery = { q ->
                                            focusManager.clearFocus()
                                            viewModel.onSearchSubmit(q)
                                        },
                                        onClearRecent = viewModel::onClearRecentSearches,
                                        onSelectPlace = {
                                            focusManager.clearFocus()
                                            viewModel.onPreviewGeocodedPlace(it)
                                        },
                                        onOpenKeyConfig = {
                                            focusManager.clearFocus()
                                            viewModel.onShowSearchKeySheet(true)
                                        },
                                        modifier = Modifier.heightIn(max = 300.dp),
                                    )
                                }
                                AnimatedVisibility(
                                    visible = state.clipboardDetectedPlace != null && !state.isSearchPanelOpen,
                                    enter = fadeIn(),
                                    exit = fadeOut(),
                                ) {
                                    state.clipboardDetectedPlace?.let { detected ->
                                        ClipboardShareBannerContent(
                                            place = detected,
                                            displaySystem = state.config.displaySystem,
                                            onPreview = viewModel::onPreviewClipboardPlace,
                                            onDismiss = viewModel::onDismissClipboardBanner,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(color = hudColors.hairline)
                                state.previewPlace?.let { preview ->
                                    SearchPreviewAnchorCard(
                                        place = preview,
                                        displaySystem = state.config.displaySystem,
                                        onBackToSearch = viewModel::onReturnToSearchResults,
                                        onDismiss = viewModel::onDismissPreview,
                                        onRouteHere = viewModel::onRouteToPreviewPlace,
                                        onConfirm = viewModel::onConfirmPreviewPlace,
                                    )
                                } ?: ActiveAnchorSummaryCard(
                                    anchorName = state.selectedName,
                                    address = state.selectedAddress,
                                    point = activePoint,
                                    altitudeMeters = currentAltitude,
                                    displaySystem = state.config.displaySystem,
                                    running = running,
                                    onBookmark = viewModel::onToggleFavoriteCurrent,
                                    onStartOrStop = viewModel::onStartOrStopSimulation,
                                    onTogglePause = viewModel::onTogglePause,
                                )
                                HorizontalDivider(color = hudColors.hairline)
                                LibraryPanelContent(
                                    selectedTab = state.selectedLibraryTab,
                                    onSelectTab = viewModel::onSelectLibraryTab,
                                    savedPlaces = state.savedPlaces,
                                    savedRoutes = state.savedRoutes,
                                    historyEntries = state.historyEntries,
                                    displaySystem = state.config.displaySystem,
                                    onPickPoint = viewModel::onPickLibraryPoint,
                                    onTogglePin = viewModel::onTogglePin,
                                    onRenamePlace = viewModel::onRenamePlace,
                                    onDeletePlace = viewModel::onDeletePlace,
                                    onPickRoute = viewModel::onPickSavedRoute,
                                    onStartSavedRoute = viewModel::onStartSavedRoute,
                                    onToggleRoutePin = viewModel::onToggleRoutePin,
                                    onRenameRoute = viewModel::onRenameRoute,
                                    onExportSavedRouteGpx = { saved ->
                                        viewModel.buildExportRouteGpx(saved.route)?.let { (fileName, xml) ->
                                            pendingExportGpxContent = xml
                                            exportGpxLauncher.launch(fileName)
                                        }
                                    },
                                    onDeleteRoute = viewModel::onDeleteRoute,
                                    onDeleteHistory = viewModel::onDeleteHistory,
                                    onClearHistory = viewModel::onClearHistory,
                                    onImportFavoritesJson = {
                                        importFavoritesLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onExportFavoritesJson = {
                                        pendingExportFavJson = viewModel.buildExportFavoritesJson()
                                        exportFavoritesLauncher.launch("levior_favorites.json")
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                HorizontalDivider(color = hudColors.hairline)
                                SidebarSettingsFooter(
                                    hasPermissionWarning = !state.permissionHealth.canStartMockLocation,
                                    onOpenSettings = onOpenSettings,
                                )
                            }
                        }

                        // Expanded-width bottom HUD over map canvas for route playback / crosshair / multi-point draw
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(start = 368.dp, end = 88.dp, bottom = 20.dp)
                                .widthIn(max = 460.dp),
                        ) {
                            AnimatedVisibility(
                                visible = state.routePlayback != null && !state.isCrosshairPickMode && !state.isMultiPointDrawMode,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                state.routePlayback?.let { playback ->
                                    RoutePlaybackControlBar(
                                        hazeState = hazeState,
                                        glassEnabled = glassEnabled,
                                        playback = playback,
                                        onSeek = viewModel::onSeekRouteProgress,
                                        onCycleSpeed = viewModel::onCycleRouteSpeedMultiplier,
                                        onCycleLoop = viewModel::onCycleRouteLoopMode,
                                        onStopRoute = viewModel::onStopRoutePlayback,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            AnimatedVisibility(
                                visible = state.isMultiPointDrawMode,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                MultiStopDrawBanner(
                                    hazeState = hazeState,
                                    glassEnabled = glassEnabled,
                                    pointCount = state.drawnRoutePoints.size,
                                    centerPoint = state.viewportCenter,
                                    displaySystem = state.config.displaySystem,
                                    onCancel = viewModel::onCancelCrosshairPick,
                                    onUndo = viewModel::onUndoDrawnRoutePoint,
                                    onAddPoint = viewModel::onAddDrawnRoutePoint,
                                    onFinish = viewModel::onFinishMultiPointDraw,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            AnimatedVisibility(
                                visible = state.isCrosshairPickMode,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                val pickRole = state.routeMapPickStopIndex?.let { idx ->
                                    stopRoleLabel(idx, state.routeStops.size.coerceAtLeast(2))
                                }
                                CrosshairConfirmBanner(
                                    hazeState = hazeState,
                                    glassEnabled = glassEnabled,
                                    title = pickRole?.let { "选定路线$it" } ?: "中心准星",
                                    confirmText = pickRole?.let { "确认$it" } ?: "确认落点",
                                    centerPoint = state.viewportCenter,
                                    displaySystem = state.config.displaySystem,
                                    onCancel = viewModel::onCancelCrosshairPick,
                                    onConfirm = viewModel::onConfirmCrosshairPick,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        // Right-bottom glass tool rail + inline layer switcher
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(20.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AnimatedVisibility(visible = state.showLayerPicker, enter = fadeIn(), exit = fadeOut()) {
                                LayerQuickPickerCard(
                                    hazeState = hazeState,
                                    glassEnabled = glassEnabled,
                                    selected = state.config.mapStylePreset,
                                    onSelect = viewModel::onSelectMapStylePreset,
                                )
                            }
                            FloatingMapToolsRail(
                                hazeState = hazeState,
                                glassEnabled = glassEnabled,
                                layerPickerOpen = state.showLayerPicker,
                                crosshairPickActive = state.isCrosshairPickMode || state.isMultiPointDrawMode,
                                routeActive = state.routePlayback != null || state.plannedRoute != null,
                                joystickActive = state.joystickVisible,
                                onToggleLayers = viewModel::onToggleLayerPicker,
                                onToggleCrosshair = viewModel::onToggleCrosshairPickMode,
                                onOpenRoutePlanner = { viewModel.onShowRouteSheet(true) },
                                onRecenter = viewModel::onRecenterClick,
                                onInputCoordinate = { viewModel.onShowCoordinateDialog(true) },
                                onToggleJoystick = viewModel::onToggleJoystick,
                            )
                        }
                    } else {
                        // Compact Phone Layout: Bottom Floating Tools & Anchor Card drawn FIRST (lower Z-order)
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            // Hide right tool rail smoothly when search panel is open so nothing ever overlaps search results
                            AnimatedVisibility(
                                visible = !state.isSearchPanelOpen,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    AnimatedVisibility(visible = state.showLayerPicker, enter = fadeIn(), exit = fadeOut()) {
                                        LayerQuickPickerCard(
                                            hazeState = hazeState,
                                            glassEnabled = glassEnabled,
                                            selected = state.config.mapStylePreset,
                                            onSelect = viewModel::onSelectMapStylePreset,
                                            modifier = Modifier.padding(end = 10.dp),
                                        )
                                    }
                                    FloatingMapToolsRail(
                                        hazeState = hazeState,
                                        glassEnabled = glassEnabled,
                                        layerPickerOpen = state.showLayerPicker,
                                        crosshairPickActive = state.isCrosshairPickMode || state.isMultiPointDrawMode,
                                        routeActive = state.routePlayback != null || state.plannedRoute != null,
                                        joystickActive = state.joystickVisible,
                                        onToggleLayers = viewModel::onToggleLayerPicker,
                                        onToggleCrosshair = viewModel::onToggleCrosshairPickMode,
                                        onOpenRoutePlanner = { viewModel.onShowRouteSheet(true) },
                                        onRecenter = viewModel::onRecenterClick,
                                        onInputCoordinate = { viewModel.onShowCoordinateDialog(true) },
                                        onToggleJoystick = viewModel::onToggleJoystick,
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = state.routePlayback != null && !state.isCrosshairPickMode && !state.isMultiPointDrawMode,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                state.routePlayback?.let { playback ->
                                    RoutePlaybackControlBar(
                                        hazeState = hazeState,
                                        glassEnabled = glassEnabled,
                                        playback = playback,
                                        onSeek = viewModel::onSeekRouteProgress,
                                        onCycleSpeed = viewModel::onCycleRouteSpeedMultiplier,
                                        onCycleLoop = viewModel::onCycleRouteLoopMode,
                                        onStopRoute = viewModel::onStopRoutePlayback,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp),
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = state.isMultiPointDrawMode,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                MultiStopDrawBanner(
                                    hazeState = hazeState,
                                    glassEnabled = glassEnabled,
                                    pointCount = state.drawnRoutePoints.size,
                                    centerPoint = state.viewportCenter,
                                    displaySystem = state.config.displaySystem,
                                    onCancel = viewModel::onCancelCrosshairPick,
                                    onUndo = viewModel::onUndoDrawnRoutePoint,
                                    onAddPoint = viewModel::onAddDrawnRoutePoint,
                                    onFinish = viewModel::onFinishMultiPointDraw,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                )
                            }

                            AnimatedVisibility(
                                visible = state.isCrosshairPickMode,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                val pickRole = state.routeMapPickStopIndex?.let { idx ->
                                    stopRoleLabel(idx, state.routeStops.size.coerceAtLeast(2))
                                }
                                CrosshairConfirmBanner(
                                    hazeState = hazeState,
                                    glassEnabled = glassEnabled,
                                    title = pickRole?.let { "选定路线$it" } ?: "中心准星",
                                    confirmText = pickRole?.let { "确认$it" } ?: "确认落点",
                                    centerPoint = state.viewportCenter,
                                    displaySystem = state.config.displaySystem,
                                    onCancel = viewModel::onCancelCrosshairPick,
                                    onConfirm = viewModel::onConfirmCrosshairPick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                )
                            }

                            LeviorGlassSurface(
                                hazeState = hazeState,
                                shape = RoundedCornerShape(22.dp),
                                tier = LeviorGlassTier.SHEET,
                                glassEnabled = glassEnabled,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                state.previewPlace?.let { preview ->
                                    SearchPreviewAnchorCard(
                                        place = preview,
                                        displaySystem = state.config.displaySystem,
                                        onBackToSearch = viewModel::onReturnToSearchResults,
                                        onDismiss = viewModel::onDismissPreview,
                                        onRouteHere = viewModel::onRouteToPreviewPlace,
                                        onConfirm = viewModel::onConfirmPreviewPlace,
                                    )
                                } ?: ActiveAnchorSummaryCard(
                                    anchorName = state.selectedName,
                                    address = state.selectedAddress,
                                    point = activePoint,
                                    altitudeMeters = currentAltitude,
                                    displaySystem = state.config.displaySystem,
                                    running = running,
                                    onBookmark = viewModel::onToggleFavoriteCurrent,
                                    onStartOrStop = viewModel::onStartOrStopSimulation,
                                    onTogglePause = viewModel::onTogglePause,
                                )
                            }
                        }

                        // Top Search Pill + Search Dropdown drawn LAST (highest Z-order, guaranteed zero overlap!)
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            LeviorGlassSurface(
                                hazeState = hazeState,
                                shape = CircleShape,
                                tier = LeviorGlassTier.CHROME,
                                glassEnabled = glassEnabled,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                FloatingSearchContent(
                                    query = state.searchQuery,
                                    isSearching = state.isSearching,
                                    showMenuButton = true,
                                    hasPermissionWarning = !state.permissionHealth.canStartMockLocation,
                                    onOpenMenu = {
                                        focusManager.clearFocus()
                                        viewModel.onCloseSearchPanel()
                                        scope.launch { drawerState.open() }
                                    },
                                    onQueryChange = viewModel::onSearchQueryChanged,
                                    onFocusChanged = viewModel::onSearchFocusChanged,
                                    onSubmit = {
                                        focusManager.clearFocus()
                                        viewModel.onSearchSubmit()
                                    },
                                    onClear = {
                                        viewModel.onSearchQueryChanged("")
                                        focusManager.clearFocus()
                                        viewModel.onCloseSearchPanel()
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                )
                            }

                            AnimatedVisibility(
                                visible = state.clipboardDetectedPlace != null && !state.isSearchPanelOpen,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                state.clipboardDetectedPlace?.let { detected ->
                                    LeviorGlassSurface(
                                        hazeState = hazeState,
                                        shape = RoundedCornerShape(18.dp),
                                        tier = LeviorGlassTier.CHROME,
                                        glassEnabled = glassEnabled,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                    ) {
                                        ClipboardShareBannerContent(
                                            place = detected,
                                            displaySystem = state.config.displaySystem,
                                            onPreview = viewModel::onPreviewClipboardPlace,
                                            onDismiss = viewModel::onDismissClipboardBanner,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = state.isSearchPanelOpen,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                LeviorGlassSurface(
                                    hazeState = hazeState,
                                    shape = RoundedCornerShape(20.dp),
                                    tier = LeviorGlassTier.SHEET,
                                    glassEnabled = glassEnabled,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                        .heightIn(max = 380.dp),
                                ) {
                                    MainstreamSearchDropdownContent(
                                        query = state.searchQuery,
                                        results = state.searchResults,
                                        recentSearches = state.recentSearches,
                                        isEmptyResult = state.searchEmptyHint,
                                        hasEnhancedKey = state.config.hasEnhancedSearchKey,
                                        displaySystem = state.config.displaySystem,
                                        onQuickQuery = { q ->
                                            focusManager.clearFocus()
                                            viewModel.onSearchSubmit(q)
                                        },
                                        onClearRecent = viewModel::onClearRecentSearches,
                                        onSelectPlace = {
                                            focusManager.clearFocus()
                                            viewModel.onPreviewGeocodedPlace(it)
                                        },
                                        onOpenKeyConfig = {
                                            focusManager.clearFocus()
                                            viewModel.onShowSearchKeySheet(true)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    MaterialTheme(
                        colorScheme = MaterialTheme.colorScheme,
                        typography = LeviorTypography.Default,
                    ) {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 68.dp),
                        )
                    }
                }
            }
        }
    }

    if (isExpandedWidth) {
        mainContent()
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerState.isOpen,
            scrimColor = Color.Black.copy(alpha = 0.16f),
            drawerContent = {
                LeviorTheme(darkTheme = useDarkHud, glassHud = glassEnabled) {
                    val drawerColors = LocalLeviorColors.current
                    // 2/3-width translucent frosted glass sidebar
                    ModalDrawerSheet(
                        drawerContainerColor = Color.Transparent,
                        drawerShape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier
                            .fillMaxWidth(0.67f)
                            .widthIn(min = 214.dp, max = 320.dp)
                            .fillMaxHeight(),
                    ) {
                        LeviorGlassSurface(
                            hazeState = hazeState,
                            shape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
                            tier = LeviorGlassTier.SHEET,
                            glassEnabled = glassEnabled,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .navigationBarsPadding(),
                            ) {
                                SidebarBrandHeader(
                                    running = running,
                                    onClose = { scope.launch { drawerState.close() } },
                                )
                                HorizontalDivider(color = drawerColors.hairline)
                                LibraryPanelContent(
                                    selectedTab = state.selectedLibraryTab,
                                    onSelectTab = viewModel::onSelectLibraryTab,
                                    savedPlaces = state.savedPlaces,
                                    savedRoutes = state.savedRoutes,
                                    historyEntries = state.historyEntries,
                                    displaySystem = state.config.displaySystem,
                                    onPickPoint = { pt, name ->
                                        viewModel.onPickLibraryPoint(pt, name)
                                        scope.launch { drawerState.close() }
                                    },
                                    onTogglePin = viewModel::onTogglePin,
                                    onRenamePlace = viewModel::onRenamePlace,
                                    onDeletePlace = viewModel::onDeletePlace,
                                    onPickRoute = { saved ->
                                        viewModel.onPickSavedRoute(saved)
                                        scope.launch { drawerState.close() }
                                    },
                                    onStartSavedRoute = { saved ->
                                        viewModel.onStartSavedRoute(saved)
                                        scope.launch { drawerState.close() }
                                    },
                                    onToggleRoutePin = viewModel::onToggleRoutePin,
                                    onRenameRoute = viewModel::onRenameRoute,
                                    onExportSavedRouteGpx = { saved ->
                                        viewModel.buildExportRouteGpx(saved.route)?.let { (fileName, xml) ->
                                            pendingExportGpxContent = xml
                                            exportGpxLauncher.launch(fileName)
                                        }
                                    },
                                    onDeleteRoute = viewModel::onDeleteRoute,
                                    onDeleteHistory = viewModel::onDeleteHistory,
                                    onClearHistory = viewModel::onClearHistory,
                                    onImportFavoritesJson = {
                                        importFavoritesLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onExportFavoritesJson = {
                                        pendingExportFavJson = viewModel.buildExportFavoritesJson()
                                        exportFavoritesLauncher.launch("levior_favorites.json")
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                HorizontalDivider(color = drawerColors.hairline)
                                SidebarSettingsFooter(
                                    hasPermissionWarning = !state.permissionHealth.canStartMockLocation,
                                    onOpenSettings = {
                                        onOpenSettings()
                                        scope.launch {
                                            delay(220)
                                            drawerState.snapTo(DrawerValue.Closed)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            },
            content = mainContent,
        )
    }

    if (state.showRouteSheet) {
        val displayStops = state.routeStops.ifEmpty {
            listOf(
                RouteStop(id = 1L, point = state.selectedPoint, name = state.selectedName),
                RouteStop(id = 2L, point = null, name = ""),
            )
        }
        RoutePlannerBottomSheet(
            stops = displayStops,
            activeStopIndex = state.activeRouteStopIndex,
            searchQuery = state.routeSearchQuery,
            searchResults = state.routeSearchResults,
            isSearching = state.isRouteSearching,
            profile = state.routeProfile,
            loopMode = state.routeLoopMode,
            plannedRoute = state.plannedRoute ?: state.routePlayback?.route,
            isPlanning = state.isPlanningRoute,
            savedPlaces = state.savedPlaces,
            displaySystem = state.config.displaySystem,
            onDismiss = { viewModel.onShowRouteSheet(false) },
            onSelectStop = viewModel::onSelectRouteStopIndex,
            onAddStop = viewModel::onAddIntermediateStop,
            onRemoveStop = viewModel::onRemoveRouteStop,
            onReverseStops = viewModel::onReverseRouteStops,
            onStartMultiDraw = viewModel::onStartMultiPointDrawMode,
            onSearchQueryChange = viewModel::onRouteSearchQueryChanged,
            onSearchSubmit = viewModel::onRouteSearchSubmit,
            onPickSearchPlace = viewModel::onPickRouteSearchPlace,
            onPickSavedPlace = viewModel::onPickRouteSavedPlace,
            onUseCurrentAnchor = viewModel::onUseCurrentAnchorForRouteSlot,
            onPickOnMap = viewModel::onStartRouteMapPick,
            onSelectProfile = viewModel::onSelectRouteProfile,
            onSelectLoopMode = viewModel::onSelectRouteLoopMode,
            onPlanRoute = viewModel::onPlanRoute,
            onSaveRoute = viewModel::onSaveCurrentRoute,
            onStartRoute = viewModel::onStartRouteSimulation,
            onClearRoute = viewModel::onStopRoutePlayback,
            onImportGpx = {
                importGpxLauncher.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*"))
            },
            onExportGpx = {
                val exported = viewModel.buildExportRouteGpx()
                if (exported != null) {
                    pendingExportGpxContent = exported.second
                    exportGpxLauncher.launch(exported.first)
                }
            },
        )
    }

    if (state.showCoordinateDialog) {
        CoordinateInputDialog(
            initialPoint = state.selectedPoint,
            initialSystem = state.config.displaySystem,
            onDismiss = { viewModel.onShowCoordinateDialog(false) },
            onConfirm = viewModel::onCoordinateInputSubmitted,
        )
    }

    if (state.showPermissionSheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.onShowPermissionSheet(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) {
            PermissionPreflightSheetContent(
                health = state.permissionHealth,
                onRequestRuntime = onRequestRuntimePermissions,
                onOpenDevOptions = { runCatching { context.startActivity(viewModel.developerOptionsIntent()) } },
                onOpenOverlaySettings = { runCatching { context.startActivity(viewModel.overlaySettingsIntent()) } },
                onDone = {
                    viewModel.refreshPermissions()
                    viewModel.onShowPermissionSheet(false)
                },
            )
        }
    }

    if (state.showSearchKeySheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.onShowSearchKeySheet(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) {
            SearchKeyGuideSheetContent(
                initialAmapKey = state.config.amapWebKey,
                initialTiandituToken = state.config.tiandituToken,
                isValidating = state.isValidatingKey,
                validationMessage = state.keyValidationMessage,
                validationSuccess = state.keyValidationSuccess,
                onReadClipboard = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                },
                onSaveAndVerify = viewModel::onVerifyAndSaveSearchKeys,
            )
        }
    }
}

@Composable
private fun SearchKeyGuideSheetContent(
    initialAmapKey: String,
    initialTiandituToken: String,
    isValidating: Boolean,
    validationMessage: String?,
    validationSuccess: Boolean,
    onReadClipboard: () -> String,
    onSaveAndVerify: (String, String) -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    var amapKey by remember { mutableStateOf(initialAmapKey) }
    var tiandituToken by remember { mutableStateOf(initialTiandituToken) }
    var showTiandituField by remember { mutableStateOf(initialTiandituToken.isNotBlank()) }
    var activeConsole by remember { mutableStateOf<LeviorConsoleProvider?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("配置国内高精度搜索", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "内置桌面版控制台入口，免受手机浏览器白屏困扰；也可一键复制链接到电脑操作。",
            style = MaterialTheme.typography.bodySmall,
            color = leviorColors.secondaryText,
        )

        // Concise 3-step visual guide
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, leviorColors.hairline, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GuideStepRow("1", "点击下方以桌面模式直达高德控制台并登录（个人免费）")
            GuideStepRow("2", "「创建新应用」→「添加 Key」→ 平台务必选「Web服务」")
            GuideStepRow("3", "复制生成的 Key 后点底部「返回填入」，再点「验证并启用」")
        }

        // One-tap in-app desktop console launchers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(leviorColors.accentSoft)
                    .border(1.dp, leviorColors.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { activeConsole = LeviorConsoleProvider.AMAP }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = leviorColors.accent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "打开高德控制台",
                    style = MaterialTheme.typography.labelMedium,
                    color = leviorColors.accent,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, leviorColors.hairline, RoundedCornerShape(12.dp))
                    .clickable {
                        showTiandituField = true
                        activeConsole = LeviorConsoleProvider.TIANDITU
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "天地图",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        OutlinedTextField(
            value = amapKey,
            onValueChange = { amapKey = it },
            label = { Text("高德 Web 服务 Key") },
            placeholder = { Text("粘贴 32 位 Key") },
            singleLine = true,
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (amapKey.isNotEmpty()) {
                        IconButton(
                            onClick = { amapKey = "" },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "删除高德 Key",
                                tint = leviorColors.secondaryText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            val pasted = onReadClipboard()
                            if (pasted.isNotBlank()) amapKey = pasted
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "粘贴剪贴板",
                            tint = leviorColors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (showTiandituField) {
            OutlinedTextField(
                value = tiandituToken,
                onValueChange = { tiandituToken = it },
                label = { Text("天地图 Token（可选）") },
                singleLine = true,
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (tiandituToken.isNotEmpty()) {
                            IconButton(
                                onClick = { tiandituToken = "" },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "删除天地图 Token",
                                    tint = leviorColors.secondaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val pasted = onReadClipboard()
                                if (pasted.isNotBlank()) tiandituToken = pasted
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "粘贴剪贴板",
                                tint = leviorColors.secondaryText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (!validationMessage.isNullOrBlank()) {
            Text(
                text = validationMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (validationSuccess) leviorColors.accent else MaterialTheme.colorScheme.error,
            )
        }

        LeviorPillButton(
            onClick = { onSaveAndVerify(amapKey, tiandituToken) },
            enabled = !isValidating,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 14.dp),
        ) {
            if (isValidating) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("正在校验 Key...")
            } else {
                Text("验证并启用")
            }
        }
    }

    activeConsole?.let { provider ->
        LeviorConsoleWebDialog(
            provider = provider,
            onDismiss = { activeConsole = null },
            onKeyCopiedAndReturn = { copied ->
                when (provider) {
                    LeviorConsoleProvider.AMAP -> amapKey = copied
                    LeviorConsoleProvider.TIANDITU -> {
                        showTiandituField = true
                        tiandituToken = copied
                    }
                }
                activeConsole = null
            },
        )
    }
}

@Composable
private fun GuideStepRow(step: String, text: String) {
    val leviorColors = LocalLeviorColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(leviorColors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelMedium,
                color = leviorColors.accent,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SidebarBrandHeader(
    running: MockSessionState.Running?,
    onClose: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LeviorMiniEmblem(modifier = Modifier.size(28.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "悬锚",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeviorStatusDot(
                    active = running != null,
                    paused = running?.isPaused == true,
                    size = 5.dp,
                )
                Text(
                    text = when {
                        running == null -> "待命中"
                        running.isPaused -> "已暂停"
                        else -> "运行中"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (running != null) leviorColors.accent else leviorColors.secondaryText,
                    maxLines = 1,
                )
            }
        }
        IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "关闭侧栏",
                tint = leviorColors.secondaryText,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun LeviorMiniEmblem(modifier: Modifier = Modifier) {
    val leviorColors = LocalLeviorColors.current
    val sphereColor = if (leviorColors.isDark) LeviorPalette.DarkOnSurface else LeviorPalette.Graphite
    val ringColor = if (leviorColors.isDark) Color(0xFF5A6475) else LeviorPalette.RingGray
    val bgColor = if (leviorColors.isDark) LeviorPalette.DarkContainer else LeviorPalette.PureWhite

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bgColor.copy(alpha = 0.85f))
            .border(1.dp, leviorColors.hairline, RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val cx = size.width / 2f
            drawCircle(
                color = sphereColor,
                radius = size.width * 0.17f,
                center = Offset(cx, size.height * 0.35f),
            )
            drawOval(
                color = ringColor,
                topLeft = Offset(size.width * 0.14f, size.height * 0.57f),
                size = Size(size.width * 0.72f, size.height * 0.24f),
                style = Stroke(width = 1.3.dp.toPx()),
            )
            drawCircle(
                color = leviorColors.accent,
                radius = size.width * 0.055f,
                center = Offset(cx, size.height * 0.69f),
            )
        }
    }
}

@Composable
private fun SidebarSettingsFooter(
    hasPermissionWarning: Boolean,
    onOpenSettings: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSettings)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "设置",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        if (hasPermissionWarning) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error),
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = leviorColors.secondaryText,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun FloatingSearchContent(
    query: String,
    isSearching: Boolean,
    showMenuButton: Boolean,
    hasPermissionWarning: Boolean,
    onOpenMenu: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showMenuButton) {
            Box(contentAlignment = Alignment.TopEnd) {
                IconButton(onClick = onOpenMenu, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "打开收藏与设置侧栏",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp),
                    )
                }
                if (hasPermissionWarning) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = 5.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error),
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
        } else {
            Spacer(modifier = Modifier.width(4.dp))
        }

        if (isSearching) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = leviorColors.accent,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = leviorColors.secondaryText,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "搜索地点、地标或粘贴坐标",
                    style = MaterialTheme.typography.bodyMedium,
                    color = leviorColors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(leviorColors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChanged(it.isFocused) },
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "清除",
                    tint = leviorColors.secondaryText,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }
    }
}

@Composable
private fun MainstreamSearchDropdownContent(
    query: String,
    results: List<GeocodedPlace>,
    recentSearches: List<String>,
    isEmptyResult: Boolean,
    hasEnhancedKey: Boolean,
    displaySystem: CoordinateSystem,
    onQuickQuery: (String) -> Unit,
    onClearRecent: () -> Unit,
    onSelectPlace: (GeocodedPlace) -> Unit,
    onOpenKeyConfig: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (query.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QUICK_SEARCH_CATEGORIES.forEach { cat ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(
                                    alpha = if (leviorColors.isGlassHud) 0.26f else 0.72f
                                )
                            )
                            .border(1.dp, leviorColors.hairline, CircleShape)
                            .clickable { onQuickQuery(cat) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = cat,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            if (recentSearches.isNotEmpty()) {
                HorizontalDivider(color = leviorColors.hairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "最近搜索",
                        style = MaterialTheme.typography.labelMedium,
                        color = leviorColors.secondaryText,
                    )
                    Text(
                        text = "清空",
                        style = MaterialTheme.typography.labelMedium,
                        color = leviorColors.secondaryText,
                        modifier = Modifier
                            .clickable(onClick = onClearRecent)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                LazyColumn(modifier = Modifier.heightIn(max = 170.dp)) {
                    items(recentSearches) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onQuickQuery(item) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = leviorColors.secondaryText,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else if (results.isNotEmpty()) {
            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(results) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPlace(item) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(leviorColors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = leviorColors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (item.category.isNotBlank()) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = item.category,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = leviorColors.accent,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(leviorColors.accentSoft)
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.address.ifBlank { item.point.toSystem(displaySystem).formatTabular(5) },
                                style = MaterialTheme.typography.bodySmall,
                                color = leviorColors.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        item.distanceMeters?.let { dist ->
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatDistance(dist),
                                style = LeviorTypography.CoordinateMono,
                                color = leviorColors.secondaryText,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    HorizontalDivider(color = leviorColors.hairline)
                }
            }
        } else if (isEmptyResult) {
            Text(
                text = "未找到匹配地点，试试更完整的地名或直接粘贴坐标",
                style = MaterialTheme.typography.bodySmall,
                color = leviorColors.secondaryText,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            )
        }

        if (!hasEnhancedKey) {
            HorizontalDivider(color = leviorColors.hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenKeyConfig)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "配置免费高德 / 天地图 Key 增强国内搜索",
                    style = MaterialTheme.typography.bodySmall,
                    color = leviorColors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "去配置",
                    style = MaterialTheme.typography.labelMedium,
                    color = leviorColors.accent,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun LayerQuickPickerCard(
    hazeState: dev.chrisbanes.haze.HazeState,
    glassEnabled: Boolean,
    selected: MapStylePreset,
    onSelect: (MapStylePreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    val presets = listOf(
        MapStylePreset.STANDARD,
        MapStylePreset.SATELLITE,
        MapStylePreset.MINIMAL_LIGHT,
        MapStylePreset.MINIMAL_DARK,
    )
    LeviorGlassSurface(
        hazeState = hazeState,
        shape = RoundedCornerShape(18.dp),
        tier = LeviorGlassTier.CHROME,
        glassEnabled = glassEnabled,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            presets.forEach { preset ->
                val active = preset == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (active) leviorColors.ctaContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (leviorColors.isGlassHud) 0.24f else 0.72f)
                        )
                        .clickable { onSelect(preset) }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = preset.shortLabel,
                        style = if (active) {
                            MaterialTheme.typography.labelMedium.copy(shadow = androidx.compose.ui.graphics.Shadow.None)
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        color = if (active) leviorColors.ctaContent else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingMapToolsRail(
    hazeState: dev.chrisbanes.haze.HazeState,
    glassEnabled: Boolean,
    layerPickerOpen: Boolean,
    crosshairPickActive: Boolean,
    routeActive: Boolean,
    joystickActive: Boolean,
    onToggleLayers: () -> Unit,
    onToggleCrosshair: () -> Unit,
    onOpenRoutePlanner: () -> Unit,
    onRecenter: () -> Unit,
    onInputCoordinate: () -> Unit,
    onToggleJoystick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    LeviorGlassSurface(
        hazeState = hazeState,
        shape = RoundedCornerShape(22.dp),
        tier = LeviorGlassTier.CHROME,
        glassEnabled = glassEnabled,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ToolRailButton(Icons.Rounded.Layers, "切换地图图层", layerPickerOpen, onToggleLayers)
            HorizontalDivider(color = leviorColors.hairline, modifier = Modifier.width(22.dp))
            ToolRailButton(Icons.Rounded.CenterFocusStrong, "准星精准选点", crosshairPickActive, onToggleCrosshair)
            HorizontalDivider(color = leviorColors.hairline, modifier = Modifier.width(22.dp))
            ToolRailButton(Icons.Rounded.AltRoute, "路线模拟与 GPX", routeActive, onOpenRoutePlanner)
            HorizontalDivider(color = leviorColors.hairline, modifier = Modifier.width(22.dp))
            ToolRailButton(Icons.Rounded.MyLocation, "定位到当前位置", false, onRecenter)
            HorizontalDivider(color = leviorColors.hairline, modifier = Modifier.width(22.dp))
            ToolRailButton(Icons.Rounded.PinDrop, "输入经纬度", false, onInputCoordinate)
            HorizontalDivider(color = leviorColors.hairline, modifier = Modifier.width(22.dp))
            ToolRailButton(Icons.Rounded.Gamepad, "悬浮摇杆", joystickActive, onToggleJoystick)
        }
    }
}

@Composable
private fun RoutePlaybackControlBar(
    hazeState: dev.chrisbanes.haze.HazeState,
    glassEnabled: Boolean,
    playback: RoutePlaybackState,
    onSeek: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onCycleLoop: () -> Unit,
    onStopRoute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    val distKm = playback.route.totalDistanceMeters / 1000.0
    val mult = playback.speedMultiplier
    val multLabel = if (mult == mult.toInt().toFloat()) "${mult.toInt()}x" else "${mult}x"

    LeviorGlassSurface(
        hazeState = hazeState,
        shape = RoundedCornerShape(18.dp),
        tier = LeviorGlassTier.CHROME,
        glassEnabled = glassEnabled,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AltRoute,
                    contentDescription = null,
                    tint = leviorColors.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "${playback.route.name} (${"%.1f".format(distKm)} km)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(leviorColors.accentSoft)
                        .clickable(onClick = onCycleSpeed)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = multLabel,
                        style = MaterialTheme.typography.labelSmall.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
                        color = leviorColors.accent,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (leviorColors.isGlassHud) 0.28f else 0.85f))
                        .clickable(onClick = onCycleLoop)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = playback.loopMode.label,
                        style = MaterialTheme.typography.labelSmall.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = onStopRoute, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "结束路线巡航",
                        tint = leviorColors.secondaryText,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Slider(
                    value = playback.progress,
                    onValueChange = onSeek,
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = leviorColors.accent,
                        activeTrackColor = leviorColors.accent,
                        inactiveTrackColor = leviorColors.hairline,
                    ),
                )
                Text(
                    text = if (playback.isFinished) "已到达" else "${(playback.progress * 100).toInt()}%",
                    style = LeviorTypography.CoordinateMono.copy(shadow = leviorColors.glassTextShadow),
                    color = leviorColors.secondaryText,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutePlannerBottomSheet(
    stops: List<RouteStop>,
    activeStopIndex: Int?,
    searchQuery: String,
    searchResults: List<GeocodedPlace>,
    isSearching: Boolean,
    profile: RouteProfile,
    loopMode: RouteLoopMode,
    plannedRoute: SimulatedRoute?,
    isPlanning: Boolean,
    savedPlaces: List<SavedPlace>,
    displaySystem: CoordinateSystem,
    onDismiss: () -> Unit,
    onSelectStop: (Int?) -> Unit,
    onAddStop: () -> Unit,
    onRemoveStop: (Int) -> Unit,
    onReverseStops: () -> Unit,
    onStartMultiDraw: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onPickSearchPlace: (GeocodedPlace) -> Unit,
    onPickSavedPlace: (SavedPlace) -> Unit,
    onUseCurrentAnchor: () -> Unit,
    onPickOnMap: (Int) -> Unit,
    onSelectProfile: (RouteProfile) -> Unit,
    onSelectLoopMode: (RouteLoopMode) -> Unit,
    onPlanRoute: () -> Unit,
    onSaveRoute: () -> Unit,
    onStartRoute: () -> Unit,
    onClearRoute: () -> Unit,
    onImportGpx: () -> Unit,
    onExportGpx: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canReverse = stops.count { it.point != null } >= 2
    val allStopsFilled = stops.size >= 2 && stops.all { it.point != null }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("路线模拟与 GPX", style = MaterialTheme.typography.titleLarge)
                if (plannedRoute != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onSaveRoute) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                tint = leviorColors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("收藏路线", color = leviorColors.accent)
                        }
                        TextButton(onClick = onClearRoute) {
                            Text("清除", color = leviorColors.secondaryText)
                        }
                    }
                }
            }

            // Multi-stop interactive card (Start -> Stop 1..k -> End) with 1-tap reverse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .border(1.dp, leviorColors.hairline, RoundedCornerShape(16.dp))
                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    stops.forEachIndexed { idx, stop ->
                        val focused = activeStopIndex == idx
                        val roleLabel = stopRoleLabel(idx, stops.size)
                        val dotColor = when (idx) {
                            0 -> Color(0xFF16A34A)
                            stops.lastIndex -> Color(0xFFDC2626)
                            else -> leviorColors.accent
                        }
                        if (idx > 0) {
                            HorizontalDivider(
                                color = leviorColors.hairline,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (focused) leviorColors.accentSoft else Color.Transparent)
                                .clickable { onSelectStop(if (focused) null else idx) }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (stop.point != null) {
                                        stop.name.ifBlank { roleLabel }
                                    } else {
                                        "点击搜索或选定$roleLabel"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (stop.point != null) MaterialTheme.colorScheme.onSurface else leviorColors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (stop.point != null) {
                                    Text(
                                        text = "$roleLabel · ${stop.point!!.toSystem(displaySystem).formatTabular(4)}",
                                        style = LeviorTypography.CoordinateMono,
                                        color = leviorColors.secondaryText,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Text(
                                text = if (focused) "搜索中" else if (stop.point != null) "修改" else "搜索",
                                style = MaterialTheme.typography.labelSmall,
                                color = leviorColors.accent,
                            )
                            if (stops.size > 2) {
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { onRemoveStop(idx) },
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "删除$roleLabel",
                                        tint = leviorColors.secondaryText,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onReverseStops,
                    enabled = canReverse,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = "反转全部途经点顺序",
                        tint = if (canReverse) leviorColors.accent else leviorColors.secondaryText.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Multi-stop quick tools: + Add Waypoint / Map Continuous Multi-Point Drawing
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.dp, leviorColors.hairline, RoundedCornerShape(11.dp))
                        .clickable(onClick = onAddStop)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = leviorColors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "添加途经点",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(leviorColors.accentSoft)
                        .border(1.dp, leviorColors.accent.copy(alpha = 0.4f), RoundedCornerShape(11.dp))
                        .clickable(onClick = onStartMultiDraw)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = null,
                        tint = leviorColors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "地图连续打点",
                        style = MaterialTheme.typography.labelMedium,
                        color = leviorColors.accent,
                        maxLines = 1,
                    )
                }
            }

            // Inline Search & Quick Picker when any stop slot is active
            if (activeStopIndex != null && activeStopIndex in stops.indices) {
                val activeRoleLabel = stopRoleLabel(activeStopIndex, stops.size)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                        .border(1.dp, leviorColors.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        placeholder = { Text("搜索${activeRoleLabel}地名、地址或粘贴坐标") },
                        leadingIcon = {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = leviorColors.accent,
                                )
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清除", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Quick actions: Pick on Map / Use Current Anchor / Favorites
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(leviorColors.accentSoft)
                                .clickable { onPickOnMap(activeStopIndex) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "地图准星选$activeRoleLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = leviorColors.accent,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, leviorColors.hairline, CircleShape)
                                .clickable(onClick = onUseCurrentAnchor)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text("当前落点", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        savedPlaces.take(6).forEach { fav ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, leviorColors.hairline, CircleShape)
                                    .clickable { onPickSavedPlace(fav) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = fav.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Live search results
                    if (searchResults.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            searchResults.take(5).forEach { place ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .clickable { onPickSearchPlace(place) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = leviorColors.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = place.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (place.address.isNotBlank() && place.address != place.name) {
                                            Text(
                                                text = place.address,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = leviorColors.secondaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "设为$activeRoleLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = leviorColors.accent,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Profile selector (Walk / Cycle / Drive / Direct Polyline)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RouteProfile.entries.forEach { p ->
                    val active = p == profile
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) leviorColors.accentSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .border(1.dp, if (active) leviorColors.accent else leviorColors.hairline, RoundedCornerShape(10.dp))
                            .clickable { onSelectProfile(p) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = p.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) leviorColors.accent else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Loop mode selector
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RouteLoopMode.entries.forEach { m ->
                    val active = m == loopMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) leviorColors.accentSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .border(1.dp, if (active) leviorColors.accent else leviorColors.hairline, RoundedCornerShape(10.dp))
                            .clickable { onSelectLoopMode(m) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(m.label, style = MaterialTheme.typography.labelMedium, color = if (active) leviorColors.accent else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            if (isPlanning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = leviorColors.accent)
                    Text("正在规划路线并匹配地形海拔...", style = MaterialTheme.typography.bodySmall, color = leviorColors.secondaryText)
                }
            } else if (plannedRoute != null) {
                val km = plannedRoute.totalDistanceMeters / 1000.0
                val eleSummary = plannedRoute.waypointElevations.takeIf { it.isNotEmpty() }?.let { eles ->
                    val minE = eles.minOrNull()?.roundToInt() ?: 0
                    val maxE = eles.maxOrNull()?.roundToInt() ?: 0
                    if (minE == maxE) " · 海拔 ${minE}m" else " · 海拔 ${minE}–${maxE}m"
                }.orEmpty()
                Text(
                    text = "已就绪：${plannedRoute.source} · ${plannedRoute.waypoints.size} 航点 · ${"%.2f".format(km)} km$eleSummary",
                    style = MaterialTheme.typography.bodySmall,
                    color = leviorColors.accent,
                )
            }

            // Primary action: Auto-planned Start button (with manual re-plan fallback if needed)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (allStopsFilled && plannedRoute == null && !isPlanning) {
                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, leviorColors.hairline, CircleShape)
                            .clickable(onClick = onPlanRoute),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("重新规划", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                LeviorPillButton(
                    onClick = onStartRoute,
                    enabled = plannedRoute != null && !isPlanning,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (isPlanning) "规划中..." else "开始沿线模拟",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }

            HorizontalDivider(color = leviorColors.hairline)

            // GPX import/export row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = onImportGpx, modifier = Modifier.weight(1f)) {
                    Text("导入 GPX 轨迹", color = leviorColors.accent)
                }
                TextButton(
                    onClick = onExportGpx,
                    enabled = plannedRoute != null,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "导出当前 GPX",
                        color = if (plannedRoute != null) leviorColors.accent else leviorColors.secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipboardShareBannerContent(
    place: GeocodedPlace,
    displaySystem: CoordinateSystem,
    onPreview: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    val shown = place.point.toSystem(displaySystem)
    Row(
        modifier = modifier
            .clickable(onClick = onPreview)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Link,
            contentDescription = null,
            tint = leviorColors.accent,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "剪贴板位置 · ${place.name}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${place.source.ifBlank { "分享链接" }} · ${shown.formatTabular(4)}",
                style = LeviorTypography.CoordinateMono.copy(shadow = leviorColors.glassTextShadow),
                color = leviorColors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(leviorColors.ctaContainer)
                .clickable(onClick = onPreview)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = "预览",
                style = MaterialTheme.typography.labelMedium.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
                color = leviorColors.ctaContent,
                maxLines = 1,
                softWrap = false,
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "忽略剪贴板位置",
                tint = leviorColors.secondaryText,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun CrosshairReticleOverlay(modifier: Modifier = Modifier) {
    val leviorColors = LocalLeviorColors.current
    val ringColor = leviorColors.accent
    Canvas(modifier = modifier.size(44.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val arm = 10.dp.toPx()
        val gap = 6.dp.toPx()
        // Subtle halo behind crosshair for readability over any map color
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = 15.dp.toPx(),
            style = Stroke(width = 3.2.dp.toPx()),
        )
        drawCircle(
            color = ringColor,
            radius = 15.dp.toPx(),
            style = Stroke(width = 1.6.dp.toPx()),
        )
        // Four precision crosshair ticks
        drawLine(ringColor, Offset(cx - gap - arm, cy), Offset(cx - gap, cy), strokeWidth = 1.8.dp.toPx())
        drawLine(ringColor, Offset(cx + gap, cy), Offset(cx + gap + arm, cy), strokeWidth = 1.8.dp.toPx())
        drawLine(ringColor, Offset(cx, cy - gap - arm), Offset(cx, cy - gap), strokeWidth = 1.8.dp.toPx())
        drawLine(ringColor, Offset(cx, cy + gap), Offset(cx, cy + gap + arm), strokeWidth = 1.8.dp.toPx())
        drawCircle(color = Color.White, radius = 3.8.dp.toPx())
        drawCircle(color = ringColor, radius = 2.4.dp.toPx())
    }
}

@Composable
private fun CrosshairConfirmBanner(
    hazeState: dev.chrisbanes.haze.HazeState,
    glassEnabled: Boolean,
    centerPoint: GeoPoint,
    displaySystem: CoordinateSystem,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "中心准星",
    confirmText: String = "确认落点",
) {
    val leviorColors = LocalLeviorColors.current
    val shown = centerPoint.toSystem(displaySystem)
    LeviorGlassSurface(
        hazeState = hazeState,
        shape = RoundedCornerShape(18.dp),
        tier = LeviorGlassTier.CHROME,
        glassEnabled = glassEnabled,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = shown.formatTabular(4),
                    style = LeviorTypography.CoordinateMono.copy(shadow = leviorColors.glassTextShadow),
                    color = leviorColors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (leviorColors.isGlassHud) 0.35f else 0.9f))
                    .border(1.dp, leviorColors.hairline, CircleShape)
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Text(
                    text = "取消",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(leviorColors.ctaContainer)
                    .clickable(onClick = onConfirm)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = leviorColors.ctaContent,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = confirmText,
                    style = MaterialTheme.typography.labelMedium.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
                    color = leviorColors.ctaContent,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun MultiStopDrawBanner(
    hazeState: dev.chrisbanes.haze.HazeState,
    glassEnabled: Boolean,
    pointCount: Int,
    centerPoint: GeoPoint,
    displaySystem: CoordinateSystem,
    onCancel: () -> Unit,
    onUndo: () -> Unit,
    onAddPoint: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    val shown = centerPoint.toSystem(displaySystem)
    val canFinish = pointCount >= 2

    LeviorGlassSurface(
        hazeState = hazeState,
        shape = RoundedCornerShape(18.dp),
        tier = LeviorGlassTier.CHROME,
        glassEnabled = glassEnabled,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "连续打点 · 已选 $pointCount 点",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = shown.formatTabular(4),
                    style = LeviorTypography.CoordinateMono.copy(shadow = leviorColors.glassTextShadow),
                    color = leviorColors.secondaryText,
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (leviorColors.isGlassHud) 0.35f else 0.9f))
                        .border(1.dp, leviorColors.hairline, CircleShape)
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text("取消", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (leviorColors.isGlassHud) 0.35f else 0.9f))
                        .border(1.dp, leviorColors.hairline, CircleShape)
                        .clickable(enabled = pointCount > 0, onClick = onUndo)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "撤销",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (pointCount > 0) MaterialTheme.colorScheme.onSurface else leviorColors.secondaryText.copy(alpha = 0.45f),
                        maxLines = 1,
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(leviorColors.accentSoft)
                        .border(1.dp, leviorColors.accent.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClick = onAddPoint)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = leviorColors.accent, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("加点", style = MaterialTheme.typography.labelMedium, color = leviorColors.accent, maxLines = 1)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (canFinish) leviorColors.ctaContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .clickable(enabled = canFinish, onClick = onFinish)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (canFinish) leviorColors.ctaContent else leviorColors.secondaryText.copy(alpha = 0.5f),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "完成",
                        style = MaterialTheme.typography.labelMedium.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
                        color = if (canFinish) leviorColors.ctaContent else leviorColors.secondaryText.copy(alpha = 0.5f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolRailButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) leviorColors.accent else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun SearchPreviewAnchorCard(
    place: GeocodedPlace,
    displaySystem: CoordinateSystem,
    onBackToSearch: () -> Unit,
    onDismiss: () -> Unit,
    onRouteHere: () -> Unit,
    onConfirm: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    val shown = place.point.toSystem(displaySystem)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(leviorColors.accent),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (place.category.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = place.category,
                            style = MaterialTheme.typography.labelMedium.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
                            color = leviorColors.accent,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(leviorColors.accentSoft)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                if (place.address.isNotBlank() && place.address != place.name) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = place.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = leviorColors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "预览中 · ${shown.formatTabular(5)}",
                    style = LeviorTypography.CoordinateMono.copy(shadow = leviorColors.glassTextShadow),
                    color = leviorColors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "退出预览",
                    tint = leviorColors.secondaryText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = if (leviorColors.isGlassHud) 0.34f else 0.92f
                        )
                    )
                    .border(1.dp, leviorColors.hairline, CircleShape)
                    .clickable(onClick = onBackToSearch)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "返回",
                    style = MaterialTheme.typography.titleSmall.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(leviorColors.accentSoft)
                    .border(1.dp, leviorColors.accent.copy(alpha = 0.45f), CircleShape)
                    .clickable(onClick = onRouteHere)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AltRoute,
                    contentDescription = null,
                    tint = leviorColors.accent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "路线",
                    style = MaterialTheme.typography.titleSmall.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
                    color = leviorColors.accent,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            LeviorPillButton(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "设为落点",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun ActiveAnchorSummaryCard(
    anchorName: String,
    address: String,
    point: GeoPoint,
    altitudeMeters: Double = 45.0,
    displaySystem: CoordinateSystem,
    running: MockSessionState.Running?,
    onBookmark: () -> Unit,
    onStartOrStop: () -> Unit,
    onTogglePause: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    val displayPoint = point.toSystem(displaySystem)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeviorStatusDot(
                active = running != null,
                paused = running?.isPaused == true,
                size = 8.dp,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = anchorName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (address.isNotBlank() && address != anchorName) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = address,
                        style = MaterialTheme.typography.bodySmall,
                        color = leviorColors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${displayPoint.formatTabular(5)} · 海拔 ${altitudeMeters.roundToInt()}m",
                    style = LeviorTypography.CoordinateMono.copy(shadow = leviorColors.glassTextShadow),
                    color = leviorColors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onBookmark, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.BookmarkAdd,
                    contentDescription = "收藏当前落点",
                    tint = leviorColors.secondaryText,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeviorPillButton(
                onClick = onStartOrStop,
                isActiveDestructive = running != null,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = if (running != null) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (running != null) "停止模拟" else "开始模拟",
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            if (running != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f))
                        .border(1.dp, leviorColors.hairline, CircleShape)
                        .clickable(onClick = onTogglePause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (running.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (running.isPaused) "继续" else "暂停",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

private fun formatDistance(meters: Double): String {
    return when {
        meters < 1000.0 -> "${meters.roundToInt()} m"
        meters < 100_000.0 -> "${"%.1f".format(meters / 1000.0)} km"
        else -> "${(meters / 1000.0).roundToInt()} km"
    }
}

@Composable
private fun CoordinateInputDialog(
    initialPoint: GeoPoint,
    initialSystem: CoordinateSystem,
    onDismiss: () -> Unit,
    onConfirm: (String, String, CoordinateSystem) -> Unit,
) {
    val converted = remember(initialPoint, initialSystem) { initialPoint.toSystem(initialSystem) }
    var latText by remember { mutableStateOf("%.6f".format(converted.latitude)) }
    var lonText by remember { mutableStateOf("%.6f".format(converted.longitude)) }
    var system by remember { mutableStateOf(initialSystem) }
    val leviorColors = LocalLeviorColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("输入坐标落点") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoordinateSystem.entries.forEach { cs ->
                        val active = cs == system
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) leviorColors.accentSoft else MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, if (active) leviorColors.accent else leviorColors.hairline, RoundedCornerShape(8.dp))
                                .clickable { system = cs }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = cs.code,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) leviorColors.accent else leviorColors.secondaryText,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it },
                    label = { Text("纬度 Latitude (-90 ~ 90)") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it },
                    label = { Text("经度 Longitude (-180 ~ 180)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(latText, lonText, system) }) {
                Text("落点")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun PermissionPreflightSheetContent(
    health: PermissionHealth,
    onRequestRuntime: () -> Unit,
    onOpenDevOptions: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onDone: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("启动前准备", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "开启位置模拟前，请先确认以下系统授权：",
            style = MaterialTheme.typography.bodySmall,
            color = leviorColors.secondaryText,
        )

        PreflightRow(
            title = "定位与通知权限",
            subtitle = "用于保持模拟定位稳定运行并显示状态栏快捷控制",
            ok = (health.fineLocationGranted || health.coarseLocationGranted) && health.notificationGranted,
            actionText = "立即授权",
            onAction = onRequestRuntime,
        )
        PreflightRow(
            title = "选择「模拟位置信息应用」",
            subtitle = "系统设置 → 开发者选项 → 选择 悬锚 (Levior)",
            ok = health.mockAppSelected,
            actionText = "打开开发者选项",
            onAction = onOpenDevOptions,
        )
        PreflightRow(
            title = "悬浮窗权限（摇杆可选）",
            subtitle = "允许悬锚在其他应用上方显示悬浮摇杆",
            ok = health.overlayGranted,
            actionText = "前往授权",
            onAction = onOpenOverlaySettings,
        )

        LeviorPillButton(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 14.dp),
        ) {
            Text(if (health.canStartMockLocation) "配置完成，返回地图" else "我已设置，重新检测")
        }
    }
}

@Composable
private fun PreflightRow(
    title: String,
    subtitle: String,
    ok: Boolean,
    actionText: String,
    onAction: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, leviorColors.hairline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (ok) leviorColors.accent else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = leviorColors.secondaryText)
        }
        if (!ok) {
            TextButton(onClick = onAction) {
                Text(actionText, color = leviorColors.accent)
            }
        }
    }
}
