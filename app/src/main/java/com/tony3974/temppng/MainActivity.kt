package com.tony3974.temppng

import android.graphics.Color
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import java.io.File
import androidx.compose.ui.graphics.Color as ComposeColor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = ComposeColor(0xFF5EEAD4),
                    onPrimary = ComposeColor(0xFF00382F),
                    background = ComposeColor.Black,
                    surface = ComposeColor.Black,
                ),
            ) {
                Surface(Modifier.fillMaxSize()) { App() }
            }
        }
    }
}

private enum class Screen { Camera, Photos, Settings }

/** How often expired photos are cleared and the time-left labels updated while the app is open. */
private const val REFRESH_MS = 15_000L

@Composable
private fun App() {
    val context = LocalContext.current
    // noBackupFilesDir: private to the app, and never copied to a cloud backup or a new phone.
    val store = remember { PhotoStore(File(context.noBackupFilesDir, "photos")) }
    var photos by remember { mutableStateOf(emptyList<Photo>()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var screen by rememberSaveable { mutableStateOf(Screen.Camera) }
    val scope = rememberCoroutineScope()

    suspend fun refresh() {
        val time = System.currentTimeMillis()
        photos = withContext(Dispatchers.IO) {
            store.deleteExpired(time)
            store.list()
        }
        now = time
    }

    // Runs at startup and every time the app comes back to the screen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                refresh()
                delay(REFRESH_MS)
            }
        }
    }

    BackHandler(enabled = screen != Screen.Camera) { screen = Screen.Camera }

    when (screen) {
        Screen.Camera -> CameraScreen(
            store = store,
            latest = photos.firstOrNull(),
            onPhotoSaved = { scope.launch { refresh() } },
            onOpenPhotos = { screen = Screen.Photos },
            onOpenSettings = { screen = Screen.Settings },
        )

        Screen.Photos -> PhotosScreen(
            photos = photos,
            now = now,
            onDelete = { photo ->
                scope.launch {
                    withContext(Dispatchers.IO) { store.delete(photo) }
                    refresh()
                }
            },
            onBack = { screen = Screen.Camera },
        )

        Screen.Settings -> SettingsScreen(onBack = { screen = Screen.Camera })
    }
}
