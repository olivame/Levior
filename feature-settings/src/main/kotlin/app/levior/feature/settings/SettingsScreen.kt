package app.levior.feature.settings

import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.levior.core.designsystem.LeviorConsoleProvider
import app.levior.core.designsystem.LeviorConsoleWebDialog
import app.levior.core.designsystem.LeviorHairlineCard
import app.levior.core.designsystem.LeviorTypography
import app.levior.core.designsystem.LocalLeviorColors
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.JoystickStyle
import app.levior.core.model.MapStylePreset
import app.levior.core.model.MotionMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val health by viewModel.permissionHealth.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val leviorColors = LocalLeviorColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var customStyleDraft by remember(config.customMapStyleUrl) { mutableStateOf(config.customMapStyleUrl) }
    var amapKeyDraft by remember(config.amapWebKey) { mutableStateOf(config.amapWebKey) }
    var tiandituDraft by remember(config.tiandituToken) { mutableStateOf(config.tiandituToken) }
    var activeConsole by remember { mutableStateOf<LeviorConsoleProvider?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                    )
                }
                Text(
                    text = "设置与偏好",
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                SettingsSectionHeader("权限状态")
                Spacer(modifier = Modifier.height(8.dp))
                LeviorHairlineCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        PermissionCheckRow(
                            title = "定位与通知权限",
                            subtitle = "用于维持前台位置模拟与状态栏快捷控制",
                            granted = (health.fineLocationGranted || health.coarseLocationGranted) && health.notificationGranted,
                            actionLabel = "授权",
                            onAction = onRequestRuntimePermissions,
                        )
                        HorizontalDivider(color = leviorColors.hairline, modifier = Modifier.padding(vertical = 10.dp))
                        PermissionCheckRow(
                            title = "模拟位置信息应用",
                            subtitle = "在系统开发者选项中选择 悬锚 (Levior)",
                            granted = health.mockAppSelected,
                            actionLabel = "前往设置",
                            onAction = { runCatching { context.startActivity(viewModel.developerOptionsIntent()) } },
                        )
                        HorizontalDivider(color = leviorColors.hairline, modifier = Modifier.padding(vertical = 10.dp))
                        PermissionCheckRow(
                            title = "悬浮窗权限（可选）",
                            subtitle = "用于在其他应用上方操控悬浮摇杆",
                            granted = health.overlayGranted,
                            actionLabel = "前往开启",
                            onAction = { runCatching { context.startActivity(viewModel.overlaySettingsIntent()) } },
                        )
                        HorizontalDivider(color = leviorColors.hairline, modifier = Modifier.padding(vertical = 10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("防闪现真实位置（推荐）", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "在系统位置服务中关闭 WLAN/蓝牙扫描与精确度增强，开启模拟后划掉微信后台重开",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = leviorColors.secondaryText,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "位置设置",
                                style = MaterialTheme.typography.labelMedium,
                                color = leviorColors.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(leviorColors.accentSoft)
                                    .clickable { runCatching { context.startActivity(viewModel.locationSettingsIntent()) } }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader("地图与搜索服务")
                Spacer(modifier = Modifier.height(8.dp))
                LeviorHairlineCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("默认底图图层", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = config.activeSearchProviderLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = leviorColors.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(leviorColors.accentSoft)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }

                        // Two clean 3-column rows for map presets
                        val topRow = listOf(
                            MapStylePreset.STANDARD,
                            MapStylePreset.SATELLITE,
                            MapStylePreset.MINIMAL_LIGHT,
                        )
                        val bottomRow = listOf(
                            MapStylePreset.MINIMAL_DARK,
                            MapStylePreset.TIANDITU,
                            MapStylePreset.CUSTOM,
                        )
                        ChipChoiceRow(
                            options = topRow,
                            selected = config.mapStylePreset,
                            labelOf = { it.label },
                            onSelect = viewModel::setMapStylePreset,
                        )
                        ChipChoiceRow(
                            options = bottomRow,
                            selected = config.mapStylePreset,
                            labelOf = { it.label },
                            onSelect = viewModel::setMapStylePreset,
                        )

                        if (config.mapStylePreset == MapStylePreset.CUSTOM) {
                            OutlinedTextField(
                                value = customStyleDraft,
                                onValueChange = { customStyleDraft = it },
                                label = { Text("自定义底图瓦片或样式 URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = {
                                        viewModel.setCustomMapStyleUrl(customStyleDraft)
                                        scope.launch { snackbarHostState.showSnackbar("已应用自定义底图") }
                                    }
                                ) {
                                    Text("应用")
                                }
                            }
                        }

                        HorizontalDivider(color = leviorColors.hairline)

                        Text("国内高精度搜索增强（推荐）", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "点击下方将以内置桌面模式直达控制台（避免手机浏览器白屏），添加「Web服务」类型 Key 复制后即可一键返回填入。",
                            style = MaterialTheme.typography.bodySmall,
                            color = leviorColors.secondaryText,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(leviorColors.accentSoft)
                                    .border(1.dp, leviorColors.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .clickable { activeConsole = LeviorConsoleProvider.AMAP }
                                    .padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = leviorColors.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "申请高德 Key",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = leviorColors.accent,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .border(1.dp, leviorColors.hairline, RoundedCornerShape(10.dp))
                                    .clickable { activeConsole = LeviorConsoleProvider.TIANDITU }
                                    .padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = leviorColors.secondaryText,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "申请天地图",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        OutlinedTextField(
                            value = amapKeyDraft,
                            onValueChange = { amapKeyDraft = it },
                            label = { Text("高德 Web 服务 Key") },
                            placeholder = { Text("粘贴 32 位 Web 服务 Key") },
                            singleLine = true,
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (amapKeyDraft.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                amapKeyDraft = ""
                                                if (config.amapWebKey.isNotEmpty()) {
                                                    viewModel.setAmapWebKey("")
                                                    scope.launch { snackbarHostState.showSnackbar("已删除高德 Key，切回免密基础搜索") }
                                                }
                                            },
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
                                            val cm = context.getSystemService(ClipboardManager::class.java)
                                            val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                            if (pasted.isNotBlank()) amapKeyDraft = pasted
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentPaste,
                                            contentDescription = "粘贴",
                                            tint = leviorColors.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = tiandituDraft,
                            onValueChange = { tiandituDraft = it },
                            label = { Text("天地图 Token（可选，同步解锁天地图底图）") },
                            placeholder = { Text("可选填入天地图 Token") },
                            singleLine = true,
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (tiandituDraft.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                tiandituDraft = ""
                                                if (config.tiandituToken.isNotEmpty()) {
                                                    viewModel.setTiandituToken("")
                                                    scope.launch { snackbarHostState.showSnackbar("已删除天地图 Token") }
                                                }
                                            },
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
                                            val cm = context.getSystemService(ClipboardManager::class.java)
                                            val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                            if (pasted.isNotBlank()) tiandituDraft = pasted
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentPaste,
                                            contentDescription = "粘贴",
                                            tint = leviorColors.secondaryText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        viewModel.setTiandituToken(tiandituDraft)
                                        val res = viewModel.verifyAndSaveAmapKey(amapKeyDraft)
                                        snackbarHostState.showSnackbar(res.message)
                                    }
                                }
                            ) {
                                Text("验证并保存", color = leviorColors.accent)
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader("外观与交互")
                Spacer(modifier = Modifier.height(8.dp))
                LeviorHairlineCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("实时毛玻璃浮层", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "地图浮层呈现通透磨砂玻璃质感；关闭可切换为省电模式",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = leviorColors.secondaryText,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = config.glassEffectEnabled,
                                onCheckedChange = viewModel::setGlassEffectEnabled,
                                colors = SwitchDefaults.colors(checkedTrackColor = leviorColors.accent),
                            )
                        }

                        HorizontalDivider(color = leviorColors.hairline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("剪贴板地图短链自动识别", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "切回应用时自动解析高德、百度、腾讯等分享链接并提示预览",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = leviorColors.secondaryText,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = config.clipboardLinkAutoDetectEnabled,
                                onCheckedChange = viewModel::setClipboardLinkAutoDetectEnabled,
                                colors = SwitchDefaults.colors(checkedTrackColor = leviorColors.accent),
                            )
                        }

                        HorizontalDivider(color = leviorColors.hairline)

                        Text("悬浮摇杆形态", style = MaterialTheme.typography.titleSmall)
                        ChipChoiceRow(
                            options = JoystickStyle.entries,
                            selected = config.joystickStyle,
                            labelOf = { it.label },
                            onSelect = viewModel::setJoystickStyle,
                        )
                    }
                }
            }

            item {
                SettingsSectionHeader("坐标与运动参数")
                Spacer(modifier = Modifier.height(8.dp))
                LeviorHairlineCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("默认显示坐标系", style = MaterialTheme.typography.titleSmall)
                        ChipChoiceRow(
                            options = CoordinateSystem.entries,
                            selected = config.displaySystem,
                            labelOf = { it.code },
                            onSelect = viewModel::setDisplaySystem,
                        )

                        HorizontalDivider(color = leviorColors.hairline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("静止自然微漂移", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "定点静止时施加轻微随机偏移，更贴近真实卫星定位波动",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = leviorColors.secondaryText,
                                )
                            }
                            Switch(
                                checked = config.driftEnabled,
                                onCheckedChange = viewModel::setDriftEnabled,
                                colors = SwitchDefaults.colors(checkedTrackColor = leviorColors.accent),
                            )
                        }

                        if (config.driftEnabled) {
                            NumericSliderRow(
                                label = "漂移半径",
                                valueText = "${"%.1f".format(config.driftRadiusMeters)} m",
                                value = config.driftRadiusMeters.toFloat(),
                                range = 0.5f..20f,
                                onValueChange = { viewModel.setDriftRadius(it.toDouble()) },
                            )
                        }

                        NumericSliderRow(
                            label = "定位精度",
                            valueText = "${"%.1f".format(config.accuracyMeters)} m",
                            value = config.accuracyMeters,
                            range = 1f..50f,
                            onValueChange = viewModel::setAccuracy,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动匹配当地真实海拔", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "选点与路线规划时自动查询真实地形高程（当前 ${config.altitudeMeters.roundToInt()} m）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = leviorColors.secondaryText,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = config.autoAltitudeEnabled,
                                onCheckedChange = viewModel::setAutoAltitudeEnabled,
                                colors = SwitchDefaults.colors(checkedTrackColor = leviorColors.accent),
                            )
                        }

                        if (!config.autoAltitudeEnabled) {
                            NumericSliderRow(
                                label = "手动海拔高度",
                                valueText = "${config.altitudeMeters.roundToInt()} m",
                                value = config.altitudeMeters.toFloat(),
                                range = 0f..4500f,
                                onValueChange = { viewModel.setAltitude(it.toDouble()) },
                            )
                        }

                        NumericSliderRow(
                            label = "刷新间隔",
                            valueText = "${config.updateIntervalMs} ms",
                            value = config.updateIntervalMs.toFloat(),
                            range = 200f..2000f,
                            onValueChange = { viewModel.setUpdateIntervalMs((it / 100f).roundToInt() * 100L) },
                        )

                        HorizontalDivider(color = leviorColors.hairline)

                        Text("摇杆移动速度", style = MaterialTheme.typography.titleSmall)
                        MotionMode.entries.forEach { mode ->
                            val currentSpeed = config.speedFor(mode)
                            val maxRange = when (mode) {
                                MotionMode.WALK -> 5f
                                MotionMode.RUN -> 10f
                                MotionMode.CYCLE -> 20f
                                MotionMode.DRIVE -> 45f
                            }
                            NumericSliderRow(
                                label = mode.label,
                                valueText = "${"%.1f".format(currentSpeed)} m/s",
                                value = currentSpeed.toFloat(),
                                range = 0.5f..maxRange,
                                onValueChange = { viewModel.setSpeed(mode, it.toDouble()) },
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader("开发者与自动化")
                Spacer(modifier = Modifier.height(8.dp))
                LeviorHairlineCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ADB / Tasker 自动化接口", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "默认关闭；开启后允许通过系统 Broadcast 控制启停、切点、调速与悬浮摇杆",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = leviorColors.secondaryText,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = config.automationApiEnabled,
                                onCheckedChange = viewModel::setAutomationApiEnabled,
                                colors = SwitchDefaults.colors(checkedTrackColor = leviorColors.accent),
                            )
                        }
                        if (config.automationApiEnabled) {
                            val adbExample = "adb shell am broadcast -a app.levior.geo.action.START -n app.levior.geo/.LeviorAutomationReceiver --ed lat 39.90872 --ed lon 116.39748 --es name \"Tiananmen\""
                            HorizontalDivider(color = leviorColors.hairline)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .border(1.dp, leviorColors.hairline, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                            ) {
                                Text(
                                    text = adbExample,
                                    style = LeviorTypography.CoordinateMono,
                                    color = leviorColors.secondaryText,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("Levior ADB", adbExample))
                                        scope.launch { snackbarHostState.showSnackbar("已复制 ADB 自动化示例命令") }
                                    },
                                ) {
                                    Text("复制示例命令", color = leviorColors.accent)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader("关于")
                Spacer(modifier = Modifier.height(8.dp))
                LeviorHairlineCard {
                    val appVersion = remember(context) {
                        runCatching {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                        }.getOrNull().orEmpty().ifBlank { "1.2.0" }
                    }
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("悬锚 · Levior", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "v$appVersion",
                                    style = LeviorTypography.CoordinateMono,
                                    color = leviorColors.secondaryText,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(leviorColors.accentSoft)
                                    .border(1.dp, leviorColors.accent.copy(alpha = 0.4f), CircleShape)
                                    .clickable(enabled = updateState !is UpdateCheckUiState.Checking) {
                                        viewModel.checkForUpdates(appVersion)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (updateState is UpdateCheckUiState.Checking) "检查中..." else "检查更新",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = leviorColors.accent,
                                )
                            }
                        }

                        when (val st = updateState) {
                            UpdateCheckUiState.Idle, UpdateCheckUiState.Checking -> Unit
                            is UpdateCheckUiState.Error -> {
                                Text(
                                    text = st.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            is UpdateCheckUiState.Success -> {
                                val info = st.info
                                if (info.hasUpdate) {
                                    val sizeText = if (info.assetSizeBytes > 0) {
                                        " · ${"%.1f".format(info.assetSizeBytes / 1_048_576.0)} MB"
                                    } else ""
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(leviorColors.accentSoft.copy(alpha = 0.65f))
                                            .border(1.dp, leviorColors.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "发现新版本 ${info.latestTag}$sizeText",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = leviorColors.accent,
                                        )
                                        if (info.assetName.isNotBlank()) {
                                            Text(
                                                text = "已自动匹配当前设备架构包：${info.assetName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = leviorColors.secondaryText,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            android.content.Intent(
                                                                android.content.Intent.ACTION_VIEW,
                                                                android.net.Uri.parse(info.downloadUrl),
                                                            )
                                                        )
                                                    }
                                                },
                                            ) {
                                                Text("下载安装包", color = leviorColors.accent)
                                            }
                                            TextButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            android.content.Intent(
                                                                android.content.Intent.ACTION_VIEW,
                                                                android.net.Uri.parse(info.releasePageUrl),
                                                            )
                                                        )
                                                    }
                                                },
                                            ) {
                                                Text("查看更新日志", color = leviorColors.secondaryText)
                                            }
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "当前已是最新版本（${info.latestTag}）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = leviorColors.accent,
                                    )
                                }
                            }
                        }

                        Text(
                            text = "轻盈、精准的位置与路线模拟工具。支持通过 Obtainium 订阅仓库自动追更。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = leviorColors.secondaryText,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "开源许可：AGPL-3.0",
                                style = MaterialTheme.typography.bodySmall,
                                color = leviorColors.secondaryText.copy(alpha = 0.85f),
                            )
                            TextButton(
                                onClick = {
                                    val repoUrl = "https://github.com/olivame/Levior"
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Levior GitHub", repoUrl))
                                    scope.launch { snackbarHostState.showSnackbar("已复制仓库地址（可直接导入 Obtainium）") }
                                },
                            ) {
                                Text("复制仓库地址", color = leviorColors.accent)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    activeConsole?.let { provider ->
        LeviorConsoleWebDialog(
            provider = provider,
            onDismiss = { activeConsole = null },
            onKeyCopiedAndReturn = { copied ->
                when (provider) {
                    LeviorConsoleProvider.AMAP -> amapKeyDraft = copied
                    LeviorConsoleProvider.TIANDITU -> tiandituDraft = copied
                }
                activeConsole = null
                scope.launch { snackbarHostState.showSnackbar("已从剪贴板填入，点击「验证并保存」生效") }
            },
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = LocalLeviorColors.current.secondaryText,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun PermissionCheckRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (granted) leviorColors.accent else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = leviorColors.secondaryText)
        }
        if (!granted) {
            TextButton(onClick = onAction) {
                Text(actionLabel, color = leviorColors.accent)
            }
        } else {
            Text("已就绪", style = MaterialTheme.typography.labelMedium, color = leviorColors.accent)
        }
    }
}

@Composable
private fun <T> ChipChoiceRow(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) leviorColors.accentSoft else MaterialTheme.colorScheme.background)
                    .border(
                        width = 1.dp,
                        color = if (active) leviorColors.accent else leviorColors.hairline,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { onSelect(option) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelOf(option),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) leviorColors.accent else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun NumericSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(valueText, style = LeviorTypography.CoordinateMono, color = leviorColors.accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = leviorColors.accent,
                activeTrackColor = leviorColors.accent,
                inactiveTrackColor = leviorColors.hairline,
            ),
        )
    }
}
