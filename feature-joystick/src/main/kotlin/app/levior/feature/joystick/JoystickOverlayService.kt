package app.levior.feature.joystick

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.levior.core.designsystem.LeviorPalette
import app.levior.core.designsystem.LeviorTheme
import app.levior.core.designsystem.LocalLeviorColors
import app.levior.core.location.LocationEngineController
import app.levior.core.model.JoystickStyle
import app.levior.core.model.JoystickVector
import app.levior.core.model.MockSessionState
import app.levior.core.model.MotionMode
import app.levior.core.model.RouteLoopMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import javax.inject.Inject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Decoupled cross-app floating joystick using hardware MotionEvent.rawX/rawY dragging
 * in an intercepting FrameLayout wrapper so WindowManager movement is 100% jitter-free
 * at 120Hz while keeping the inner steering wheel & buttons completely responsive.
 */
@AndroidEntryPoint
class JoystickOverlayService : LifecycleService(), SavedStateRegistryOwner {

    @Inject
    lateinit var engineController: LocationEngineController

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var overlayContainer: DraggableOverlayFrame? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        savedStateRegistryController.performRestore(null)
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_HIDE -> {
                removeOverlay()
                engineController.setJoystickVisible(false)
                stopSelf()
            }
            ACTION_SHOW, null -> {
                if (!Settings.canDrawOverlays(this)) {
                    engineController.setJoystickVisible(false)
                    stopSelf()
                } else {
                    showOverlay()
                    engineController.setJoystickVisible(true)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampOverlayWithinBounds()
    }

    override fun onDestroy() {
        removeOverlay()
        engineController.updateJoystickVector(JoystickVector.ZERO)
        engineController.setJoystickVisible(false)
        super.onDestroy()
    }

    private fun showOverlay() {
        if (overlayContainer != null) return
        val wm = windowManager ?: return
        val density = resources.displayMetrics.density
        val (screenW, screenH) = currentWindowSizePx()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Spawn cleanly on middle-left so it never overlaps the right tool rail or bottom anchor card
            x = (16 * density).toInt()
            y = (screenH * 0.44f).toInt()
        }

        val lastTouchState = mutableLongStateOf(System.currentTimeMillis())

        val container = DraggableOverlayFrame(
            context = this,
            onTouchInteraction = { lastTouchState.longValue = System.currentTimeMillis() },
            onMoveWindow = { newX, newY ->
                params.x = newX
                params.y = newY
                clampParams(params)
                overlayContainer?.let { host ->
                    runCatching { wm.updateViewLayout(host, params) }
                }
            },
            readWindowOrigin = { params.x to params.y },
        ).apply {
            // Compose's WindowRecomposer looks up Lifecycle/SavedState owners on the WindowManager ROOT view!
            setViewTreeLifecycleOwner(this@JoystickOverlayService)
            setViewTreeSavedStateRegistryOwner(this@JoystickOverlayService)
        }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@JoystickOverlayService)
            setViewTreeSavedStateRegistryOwner(this@JoystickOverlayService)
            setContent {
                LeviorTheme {
                    FloatingJoystickSurface(
                        controller = engineController,
                        lastTouchAt = lastTouchState.longValue,
                        onNotifyTouch = { lastTouchState.longValue = System.currentTimeMillis() },
                        onWheelBoundsChanged = { bounds ->
                            container.wheelExclusionBounds = bounds
                        },
                        onSliderBoundsChanged = { bounds ->
                            container.sliderExclusionBounds = bounds
                        },
                        onSnapToEdge = { collapsed ->
                            container.isCollapsed = collapsed
                            if (collapsed) {
                                container.wheelExclusionBounds = Rect.Zero
                                container.sliderExclusionBounds = Rect.Zero
                            }
                            val (w, _) = currentWindowSizePx()
                            val currentW = container.width.takeIf { it > 0 } ?: (164 * density).toInt()
                            if (collapsed) {
                                params.x = if (params.x + currentW / 2 < w / 2) 0 else (w - (28 * density).toInt())
                            } else {
                                clampParams(params)
                            }
                            runCatching { wm.updateViewLayout(container, params) }
                        },
                        onClose = {
                            hide(this@JoystickOverlayService)
                        },
                    )
                }
            }
        }

        container.addView(composeView)
        layoutParams = params
        overlayContainer = container
        runCatching { wm.addView(container, params) }
    }

    private fun removeOverlay() {
        val wm = windowManager
        val view = overlayContainer
        overlayContainer = null
        layoutParams = null
        if (wm != null && view != null) {
            runCatching { wm.removeView(view) }
        }
    }

    private fun clampOverlayWithinBounds() {
        val wm = windowManager ?: return
        val view = overlayContainer ?: return
        val params = layoutParams ?: return
        clampParams(params)
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun clampParams(params: WindowManager.LayoutParams) {
        val (w, h) = currentWindowSizePx()
        val margin = (8 * resources.displayMetrics.density).toInt()
        val viewW = overlayContainer?.width?.takeIf { it > 0 } ?: (164 * resources.displayMetrics.density).toInt()
        val viewH = overlayContainer?.height?.takeIf { it > 0 } ?: (214 * resources.displayMetrics.density).toInt()
        params.x = params.x.coerceIn(0, (w - viewW).coerceAtLeast(0))
        params.y = params.y.coerceIn(margin, (h - viewH - margin).coerceAtLeast(margin))
    }

    private fun currentWindowSizePx(): Pair<Int, Int> {
        val wm = windowManager
        return if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        }
    }

    /**
     * Intercepts drag gestures outside the inner circular wheel using pure hardware rawX/rawY screen coordinates.
     * Zero local-coordinate feedback loop -> 100% rock-solid, zero-oscillation window dragging.
     */
    private class DraggableOverlayFrame(
        context: Context,
        private val onTouchInteraction: () -> Unit,
        private val onMoveWindow: (Int, Int) -> Unit,
        private val readWindowOrigin: () -> Pair<Int, Int>,
    ) : FrameLayout(context) {

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        var wheelExclusionBounds: Rect = Rect.Zero
        var sliderExclusionBounds: Rect = Rect.Zero
        var isCollapsed: Boolean = false

        private var downRawX = 0f
        private var downRawY = 0f
        private var startWinX = 0
        private var startWinY = 0
        private var ignoreGesture = false
        private var isDragging = false

        private fun isInsideWheelCircle(localX: Float, localY: Float): Boolean {
            if (isCollapsed) return false
            if (!sliderExclusionBounds.isEmpty &&
                localX in sliderExclusionBounds.left..sliderExclusionBounds.right &&
                localY in sliderExclusionBounds.top..sliderExclusionBounds.bottom
            ) {
                return true
            }
            if (wheelExclusionBounds.isEmpty) return false
            val cx = (wheelExclusionBounds.left + wheelExclusionBounds.right) / 2f
            val cy = (wheelExclusionBounds.top + wheelExclusionBounds.bottom) / 2f
            val r = minOf(wheelExclusionBounds.width, wheelExclusionBounds.height) * 0.48f
            return hypot(localX - cx, localY - cy) <= r
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    onTouchInteraction()
                    ignoreGesture = isInsideWheelCircle(ev.x, ev.y)
                    isDragging = false
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    val (wx, wy) = readWindowOrigin()
                    startWinX = wx
                    startWinY = wy
                    return false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (ignoreGesture) return false
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (hypot(dx, dy) > touchSlop) {
                        isDragging = true
                        return true
                    }
                    return false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    ignoreGesture = false
                    isDragging = false
                    return false
                }
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // Claim unhandled ACTION_DOWN on empty shell / grab handle so subsequent ACTION_MOVE events arrive!
                    if (!ignoreGesture) {
                        return true
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!ignoreGesture) {
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        if (!isDragging && hypot(dx, dy) > touchSlop) {
                            isDragging = true
                        }
                        if (isDragging) {
                            onTouchInteraction()
                            val newX = startWinX + dx.roundToInt()
                            val newY = startWinY + dy.roundToInt()
                            onMoveWindow(newX, newY)
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = isDragging
                    isDragging = false
                    ignoreGesture = false
                    if (wasDragging) return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    companion object {
        private const val ACTION_SHOW = "app.levior.geo.joystick.SHOW"
        private const val ACTION_HIDE = "app.levior.geo.joystick.HIDE"

        fun show(context: Context) {
            context.startService(
                Intent(context, JoystickOverlayService::class.java).apply { action = ACTION_SHOW }
            )
        }

        fun hide(context: Context) {
            context.startService(
                Intent(context, JoystickOverlayService::class.java).apply { action = ACTION_HIDE }
            )
        }
    }
}

@Composable
private fun FloatingJoystickSurface(
    controller: LocationEngineController,
    lastTouchAt: Long,
    onNotifyTouch: () -> Unit,
    onWheelBoundsChanged: (Rect) -> Unit,
    onSliderBoundsChanged: (Rect) -> Unit,
    onSnapToEdge: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val session by controller.sessionState.collectAsState()
    val config by controller.config.collectAsState()
    val motionMode by controller.motionMode.collectAsState()
    val routePlayback by controller.routePlayback.collectAsState()
    val leviorColors = LocalLeviorColors.current
    val view = LocalView.current

    var collapsed by remember { mutableStateOf(false) }
    var isDimmed by remember { mutableStateOf(false) }

    LaunchedEffect(lastTouchAt, config.joystickAutoFadeSeconds, collapsed) {
        isDimmed = false
        val waitSec = config.joystickAutoFadeSeconds.coerceIn(2, 15)
        delay(waitSec * 1_000L)
        isDimmed = true
    }

    val containerAlpha by animateFloatAsState(
        targetValue = if (isDimmed) 0.32f else 1.0f,
        animationSpec = tween(durationMillis = 360),
        label = "joystick_idle_fade",
    )

    val glassBrush = if (leviorColors.isDark) {
        Brush.verticalGradient(
            listOf(
                Color(0x52181C24),
                Color(0x3D10131A),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color(0x54FFFFFF),
                Color(0x3CF4F7FB),
            )
        )
    }

    val borderColor = if (leviorColors.isDark) {
        Color.White.copy(alpha = 0.28f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }

    if (collapsed) {
        Box(
            modifier = Modifier
                .alpha(containerAlpha)
                .width(28.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(glassBrush)
                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                .clickable {
                    onNotifyTouch()
                    collapsed = false
                    onSnapToEdge(false)
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(leviorColors.accent),
            )
        }
        return
    }

    val running = session as? MockSessionState.Running
    val isPaused = running?.isPaused == true

    Column(
        modifier = Modifier
            .alpha(containerAlpha)
            .width(168.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(glassBrush)
            .border(1.dp, borderColor, RoundedCornerShape(26.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Symmetric Box header so the top grab pill bar sits mathematically dead-center!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
        ) {
            Text(
                text = "收边",
                style = MaterialTheme.typography.labelMedium,
                color = leviorColors.secondaryText,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clip(CircleShape)
                    .clickable {
                        onNotifyTouch()
                        collapsed = true
                        onSnapToEdge(true)
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(leviorColors.secondaryText.copy(alpha = 0.45f)),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭摇杆",
                    tint = leviorColors.secondaryText,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Main control: Wheel or D-Pad (wheel reports its bounds so outer rawX/rawY drag never conflicts!)
        when (config.joystickStyle) {
            JoystickStyle.WHEEL -> MinimalWheelControl(
                accent = leviorColors.accent,
                ringColor = leviorColors.secondaryText.copy(alpha = 0.25f),
                knobColor = if (leviorColors.isDark) LeviorPalette.DarkOnSurface else LeviorPalette.Graphite,
                onBoundsChanged = onWheelBoundsChanged,
                onVectorChange = { vec ->
                    onNotifyTouch()
                    if (vec.isActive) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    controller.updateJoystickVector(vec)
                },
            )

            JoystickStyle.DPAD -> {
                LaunchedEffect(Unit) { onWheelBoundsChanged(Rect.Zero) }
                MinimalDpadControl(
                    accent = leviorColors.accent,
                    onVectorChange = { vec ->
                        onNotifyTouch()
                        controller.updateJoystickVector(vec)
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Bottom pill: cycle motion speed + pause/resume
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                    .border(1.dp, leviorColors.hairline, CircleShape)
                    .clickable {
                        onNotifyTouch()
                        val modes = MotionMode.entries
                        val next = modes[(modes.indexOf(motionMode) + 1) % modes.size]
                        controller.setMotionMode(next)
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "${motionMode.label} ${"%.1f".format(config.speedFor(motionMode))}m/s",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isPaused) Color(0xFFF59E0B) else leviorColors.accent)
                    .clickable {
                        onNotifyTouch()
                        controller.togglePause()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (isPaused) "继续" else "暂停",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        val activeRoute = routePlayback
        if (activeRoute != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onSliderBoundsChanged(it.boundsInRoot()) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${(activeRoute.progress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = leviorColors.secondaryText,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                .border(1.dp, leviorColors.hairline, CircleShape)
                                .clickable {
                                    onNotifyTouch()
                                    val steps = listOf(0.5f, 1.0f, 2.0f, 5.0f)
                                    val idx = steps.indexOfFirst { kotlin.math.abs(it - activeRoute.speedMultiplier) < 0.1f }
                                    controller.setRouteSpeedMultiplier(steps[(idx + 1) % steps.size])
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            val mult = activeRoute.speedMultiplier
                            Text(
                                text = if (mult == mult.toInt().toFloat()) "${mult.toInt()}x" else "${mult}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = leviorColors.accent,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                .border(1.dp, leviorColors.hairline, CircleShape)
                                .clickable {
                                    onNotifyTouch()
                                    val modes = RouteLoopMode.entries
                                    val next = modes[(modes.indexOf(activeRoute.loopMode) + 1) % modes.size]
                                    controller.setRouteLoopMode(next)
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = when (activeRoute.loopMode) {
                                    RouteLoopMode.ONCE -> "单次"
                                    RouteLoopMode.LOOP -> "循环"
                                    RouteLoopMode.PING_PONG -> "折返"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Slider(
                    value = activeRoute.progress,
                    onValueChange = {
                        onNotifyTouch()
                        controller.seekRouteProgress(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = leviorColors.accent,
                        activeTrackColor = leviorColors.accent,
                        inactiveTrackColor = leviorColors.secondaryText.copy(alpha = 0.25f),
                    ),
                )
            }
        } else {
            LaunchedEffect(Unit) { onSliderBoundsChanged(Rect.Zero) }
        }
    }
}

@Composable
private fun MinimalWheelControl(
    accent: Color,
    ringColor: Color,
    knobColor: Color,
    onBoundsChanged: (Rect) -> Unit,
    onVectorChange: (JoystickVector) -> Unit,
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Canvas(
        modifier = Modifier
            .size(116.dp)
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInRoot())
            }
            .pointerInput(Unit) {
                val maxRadius = size.width * 0.36f
                detectDragGestures(
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onVectorChange(JoystickVector.ZERO)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onVectorChange(JoystickVector.ZERO)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val raw = knobOffset + dragAmount
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > maxRadius && dist > 0f) {
                            Offset(raw.x / dist * maxRadius, raw.y / dist * maxRadius)
                        } else {
                            raw
                        }
                        knobOffset = clamped
                        val mag = (hypot(clamped.x, clamped.y) / maxRadius).coerceIn(0f, 1f)
                        val rad = atan2(clamped.x.toDouble(), -clamped.y.toDouble())
                        val deg = ((Math.toDegrees(rad) + 360.0) % 360.0).toFloat()
                        onVectorChange(JoystickVector(deg, mag))
                    },
                )
            },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension * 0.46f
        drawCircle(color = ringColor, radius = outerR, center = center, style = Stroke(width = 2.dp.toPx()))

        for (deg in listOf(0.0, 90.0, 180.0, 270.0)) {
            val rad = Math.toRadians(deg)
            val start = Offset(
                center.x + (outerR - 6.dp.toPx()) * sin(rad).toFloat(),
                center.y - (outerR - 6.dp.toPx()) * cos(rad).toFloat(),
            )
            val end = Offset(
                center.x + outerR * sin(rad).toFloat(),
                center.y - outerR * cos(rad).toFloat(),
            )
            drawLine(color = ringColor, start = start, end = end, strokeWidth = 1.5.dp.toPx())
        }

        drawCircle(color = accent, radius = 3.5.dp.toPx(), center = center)

        val knobCenter = center + knobOffset
        drawCircle(color = knobColor, radius = 15.dp.toPx(), center = knobCenter)
        drawCircle(color = accent, radius = 3.5.dp.toPx(), center = knobCenter)
    }
}

@Composable
private fun MinimalDpadControl(
    accent: Color,
    onVectorChange: (JoystickVector) -> Unit,
) {
    var activeAngle by remember { mutableStateOf<Float?>(null) }

    fun toggleDirection(angle: Float) {
        if (activeAngle == angle) {
            activeAngle = null
            onVectorChange(JoystickVector.ZERO)
        } else {
            activeAngle = angle
            onVectorChange(JoystickVector(angle, 1.0f))
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DpadKey(Icons.Rounded.KeyboardArrowUp, active = activeAngle == 0f, accent = accent) { toggleDirection(0f) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DpadKey(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, active = activeAngle == 270f, accent = accent) { toggleDirection(270f) }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (activeAngle == null) accent.copy(alpha = 0.2f) else accent)
                    .clickable {
                        activeAngle = null
                        onVectorChange(JoystickVector.ZERO)
                    },
            )
            DpadKey(Icons.AutoMirrored.Rounded.KeyboardArrowRight, active = activeAngle == 90f, accent = accent) { toggleDirection(90f) }
        }
        DpadKey(Icons.Rounded.KeyboardArrowDown, active = activeAngle == 180f, accent = accent) { toggleDirection(180f) }
    }
}

@Composable
private fun DpadKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (active) accent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
    }
}
