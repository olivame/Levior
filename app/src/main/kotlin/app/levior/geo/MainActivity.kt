package app.levior.geo

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import app.levior.core.designsystem.LeviorTheme
import app.levior.feature.map.MapScreen
import app.levior.feature.settings.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // Screens refresh permission health cleanly on ON_RESUME.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            LeviorTheme {
                LeviorRootContainer(
                    onUpdateLightStatusBars = { isLight, hostView ->
                        val barStyle = if (isLight) {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        }
                        enableEdgeToEdge(
                            statusBarStyle = barStyle,
                            navigationBarStyle = barStyle,
                        )
                        WindowInsetsControllerCompat(window, hostView).apply {
                            isAppearanceLightStatusBars = isLight
                            isAppearanceLightNavigationBars = isLight
                        }
                    },
                    onRequestRuntimePermissions = ::requestCoreRuntimePermissions,
                )
            }
        }
    }

    private fun requestCoreRuntimePermissions() {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}

/**
 * Keeps MapScreen (and its native MapLibre OpenGL context + loaded tiles + Haze state)
 * permanently warm underneath while Settings slides smoothly over it, achieving
 * zero-recreation, 120Hz butter-smooth return transitions with zero stutter or map reload.
 */
@Composable
private fun LeviorRootContainer(
    onUpdateLightStatusBars: (Boolean, android.view.View) -> Unit,
    onRequestRuntimePermissions: () -> Unit,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var isMapDarkBackdrop by rememberSaveable { mutableStateOf(false) }
    val isSystemDark = isSystemInDarkTheme()
    val view = LocalView.current

    // Keep system status bar icons readable: match system theme in Settings, match live map brightness on Map!
    val wantLightStatusBars = if (showSettings) !isSystemDark else !isMapDarkBackdrop
    LaunchedEffect(wantLightStatusBars) {
        if (!view.isInEditMode) {
            onUpdateLightStatusBars(wantLightStatusBars, view)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        MapScreen(
            onOpenSettings = { showSettings = true },
            onRequestRuntimePermissions = onRequestRuntimePermissions,
            onMapBackdropDarkChanged = { isMapDarkBackdrop = it },
        )

        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                initialOffsetX = { fullWidth -> fullWidth / 4 },
            ) + fadeIn(animationSpec = tween(durationMillis = 190)),
            exit = slideOutHorizontally(
                animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> fullWidth / 4 },
            ) + fadeOut(animationSpec = tween(durationMillis = 170)),
        ) {
            BackHandler(enabled = showSettings) {
                showSettings = false
            }
            SettingsScreen(
                onBack = { showSettings = false },
                onRequestRuntimePermissions = onRequestRuntimePermissions,
            )
        }
    }
}
