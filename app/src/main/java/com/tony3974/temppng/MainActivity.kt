package com.tony3974.temppng

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color as ComposeColor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { App() }
    }
}

/** [parent] is where the back button goes. */
enum class Screen(val parent: Screen?) {
    Camera(null),
    Photos(Camera),
    Settings(Camera),
    CameraSettings(Settings),
    GeneralSettings(Settings),
    Privacy(Settings),
    About(GeneralSettings),
}

/** How often expired photos are cleared and the time-left labels updated while the app is open. */
private const val REFRESH_MS = 15_000L

@Composable
private fun Theme(dynamicColor: Boolean, content: @Composable () -> Unit) {
    val colors = if (dynamicColor && Build.VERSION.SDK_INT >= 31) {
        dynamicDarkColorScheme(LocalContext.current)
    } else {
        darkColorScheme(
            primary = ComposeColor(0xFF5EEAD4),
            onPrimary = ComposeColor(0xFF00382F),
            primaryContainer = ComposeColor(0xFF0F3D39),
            onPrimaryContainer = ComposeColor(0xFFCCFBF1),
            secondaryContainer = ComposeColor(0xFF0F3D39),
            onSecondaryContainer = ComposeColor(0xFFCCFBF1),
        )
    }
    MaterialTheme(
        // The camera looks best on black.
        colorScheme = colors.copy(background = ComposeColor.Black, surface = ComposeColor.Black),
        content = content,
    )
}

@Composable
private fun App() {
    val context = LocalContext.current.applicationContext
    val store = remember { photoStore(context) }
    val settingsStore = remember { SettingsStore(context) }
    var settings by remember { mutableStateOf(settingsStore.load()) }
    var photos by remember { mutableStateOf(emptyList<Photo>()) }
    var stats by remember { mutableStateOf(StatsStore(context).load()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var screen by rememberSaveable { mutableStateOf(Screen.Camera) }
    val scope = rememberCoroutineScope()

    fun change(new: AppSettings) {
        settings = new
        settingsStore.save(new)
    }

    suspend fun refresh() {
        // Read here, not captured earlier, so a setting changed a moment ago is obeyed.
        val current = settings
        val time = System.currentTimeMillis()
        withContext(Dispatchers.IO) {
            store.deleteLeftovers(time)
            if (current.cleanupOnStartup) cleanUp(context, store, current, time)
            ExpiryNotifier.schedule(context)
        }
        photos = withContext(Dispatchers.IO) { store.list() }
        stats = StatsStore(context).load()
        now = time
    }

    // Runs at startup, every time the app comes back to the screen, and at once when a setting
    // that affects expiry changes.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(
        lifecycle,
        settings.lifetime,
        settings.cleanupOnStartup,
        settings.deleteSavedCopies,
        settings.notifyExpiry,
    ) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                refresh()
                delay(REFRESH_MS)
            }
        }
    }

    Theme(settings.dynamicColor) {
        Surface(Modifier.fillMaxSize()) {
            val back = { screen = screen.parent ?: Screen.Camera }
            BackHandler(enabled = screen.parent != null, onBack = back)

            // Each screen remembers where it was while another one is showing.
            rememberSaveableStateHolder().SaveableStateProvider(screen.name) {
                when (screen) {
                    Screen.Camera -> CameraScreen(
                        store = store,
                        settings = settings,
                        onChange = ::change,
                        latest = photos.firstOrNull(),
                        onPhotoSaved = { scope.launch { refresh() } },
                        onOpen = { screen = it },
                    )

                    Screen.Photos -> PhotosScreen(
                        photos = photos,
                        now = now,
                        settings = settings,
                        onDelete = { photo ->
                            scope.launch {
                                withContext(Dispatchers.IO) { store.delete(photo) }
                                refresh()
                            }
                        },
                        onDeleteExpired = {
                            scope.launch {
                                val current = settings
                                withContext(Dispatchers.IO) {
                                    cleanUp(context, store, current, System.currentTimeMillis())
                                }
                                refresh()
                            }
                        },
                        onSave = { photo ->
                            withContext(Dispatchers.IO) {
                                val saved = photo.savedUri
                                if (saved != null && Gallery.exists(context, saved)) {
                                    R.string.already_saved
                                } else {
                                    val uri = Gallery.save(context, photo.file, photo.takenAt)
                                    if (uri == null) {
                                        R.string.save_failed
                                    } else {
                                        store.setSavedUri(photo.takenAt, uri)
                                        R.string.saved_to_gallery
                                    }
                                }
                            }.also { refresh() }
                        },
                        onBack = back,
                    )

                    Screen.Settings -> SettingsScreen(
                        settings = settings,
                        onChange = ::change,
                        stats = stats,
                        photos = photos,
                        onOpen = { screen = it },
                        onBack = back,
                    )

                    Screen.CameraSettings -> CameraSettingsScreen(settings, ::change, back)

                    Screen.GeneralSettings -> GeneralSettingsScreen(
                        settings = settings,
                        onChange = ::change,
                        photos = photos,
                        onOpen = { screen = it },
                        onBack = back,
                    )

                    Screen.Privacy -> PrivacyScreen(back)

                    Screen.About -> AboutScreen(back)
                }
            }
        }
    }
}
