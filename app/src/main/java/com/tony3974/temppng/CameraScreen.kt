package com.tony3974.temppng

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Paint
import android.media.MediaActionSound
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Marks an option that's switched on. */
private val Active = Color(0xFFFFEB3B)

@Composable
fun CameraScreen(
    store: PhotoStore,
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    latest: Photo?,
    onPhotoSaved: () -> Unit,
    onOpen: (Screen) -> Unit,
) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(hasCameraPermission(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { allowed = it }

    LaunchedEffect(Unit) {
        if (!allowed && !asked) {
            asked = true
            askPermission.launch(Manifest.permission.CAMERA)
        }
    }
    // The permission may have been changed in the phone's settings while we were away.
    LifecycleResumeEffect(Unit) {
        allowed = hasCameraPermission(context)
        onPauseOrDispose { }
    }

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        }
    }
    var ready by remember { mutableStateOf(false) }
    var hasBack by remember { mutableStateOf(false) }
    var hasFront by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    // The camera in use: the remembered choice, unless this device lacks that one.
    val front = hasFront && (settings.frontCamera || !hasBack)

    var countdown by remember { mutableStateOf(0) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var saving by remember { mutableStateOf(false) }
    val busy = saving || timerJob != null
    var showOptions by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Read when the photo is taken, which may be after a countdown.
    val currentSettings by rememberUpdatedState(settings)
    val location = rememberLocation(settings.saveLocation)

    val sound = remember { MediaActionSound().apply { load(MediaActionSound.SHUTTER_CLICK) } }
    DisposableEffect(sound) { onDispose { sound.release() } }

    fun cancelCountdown() {
        timerJob?.cancel()
        timerJob = null
        countdown = 0
    }
    BackHandler(enabled = timerJob != null, onBack = ::cancelCountdown)
    // Leaving the app stops the countdown, since the camera stops too.
    LifecycleResumeEffect(Unit) { onPauseOrDispose { cancelCountdown() } }

    if (allowed) {
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val future = controller.initializationFuture
            future.addListener({
                try {
                    future.get()
                    hasBack = controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    hasFront = controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    ready = hasBack || hasFront
                } catch (e: Exception) {
                    Log.e("TempPng", "Camera didn't start", e)
                    toast(context, R.string.camera_failed)
                }
            }, ContextCompat.getMainExecutor(context))
            controller.bindToLifecycle(owner)
            onDispose { controller.unbind() }
        }
        LaunchedEffect(settings.highQuality) {
            controller.imageCaptureMode = if (settings.highQuality) {
                ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            } else {
                ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
            }
            // High quality also allows the sensor's slower, larger sizes.
            controller.imageCaptureResolutionSelector = if (settings.highQuality) {
                ResolutionSelector.Builder()
                    .setAllowedResolutionMode(
                        ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE,
                    )
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build()
            } else {
                null
            }
        }
        LaunchedEffect(ready, front) {
            if (ready) {
                val selector =
                    if (front) CameraSelector.DEFAULT_FRONT_CAMERA
                    else CameraSelector.DEFAULT_BACK_CAMERA
                controller.cameraSelector = selector
                hasFlash = false
                // The camera may still be starting.
                while (controller.cameraInfo == null) delay(100)
                hasFlash = controller.cameraInfo?.hasFlashUnit() == true
            }
        }
        LaunchedEffect(settings.flash, hasFlash) {
            controller.imageCaptureFlashMode = when {
                !hasFlash -> ImageCapture.FLASH_MODE_OFF
                settings.flash == Flash.On -> ImageCapture.FLASH_MODE_ON
                settings.flash == Flash.Auto -> ImageCapture.FLASH_MODE_AUTO
                else -> ImageCapture.FLASH_MODE_OFF
            }
        }
    }

    fun capture() {
        saving = true
        val taking = currentSettings
        val takenAt = System.currentTimeMillis()
        val part = store.newPartFile(takenAt)
        val metadata = ImageCapture.Metadata()
        if (taking.saveLocation) metadata.location = location()

        fun failed(e: Exception) {
            saving = false
            Log.e("TempPng", "Photo wasn't saved", e)
            part.delete()
            toast(context, R.string.photo_failed)
        }

        try {
            controller.takePicture(
                ImageCapture.OutputFileOptions.Builder(part).setMetadata(metadata).build(),
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onCaptureStarted() {
                        if (taking.shutterSound) sound.play(MediaActionSound.SHUTTER_CLICK)
                    }

                    override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                        val finishing = PhotoSaver.finish(store, part, takenAt, taking)
                        scope.launch {
                            when (finishing.await()) {
                                SaveResult.Saved -> onPhotoSaved()
                                SaveResult.SavedWithoutEdits -> {
                                    toast(context, R.string.edit_failed)
                                    onPhotoSaved()
                                }
                                SaveResult.Failed -> toast(context, R.string.photo_failed)
                            }
                            saving = false
                        }
                    }

                    override fun onError(exception: ImageCaptureException) = failed(exception)
                },
            )
        } catch (e: IllegalStateException) {
            // The camera was closed just as the shutter was pressed.
            failed(e)
        }
    }

    fun pressShutter() {
        val seconds = settings.timer.seconds
        when {
            timerJob != null -> cancelCountdown()
            seconds == 0 -> capture()
            else -> timerJob = scope.launch {
                for (left in seconds downTo 1) {
                    countdown = left
                    delay(1000)
                }
                countdown = 0
                timerJob = null
                capture()
            }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            val (icon, label) = when (settings.flash) {
                Flash.Off -> R.drawable.ic_flash_off to R.string.flash_off
                Flash.Auto -> R.drawable.ic_flash_auto to R.string.flash_auto
                Flash.On -> R.drawable.ic_flash_on to R.string.flash_on
            }
            IconButton(
                onClick = {
                    onChange(settings.copy(flash = settings.flash.next()))
                },
                enabled = hasFlash && !busy,
            ) {
                Icon(painterResource(icon), stringResource(label))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { onOpen(Screen.Settings) }, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (allowed) {
                // The saved photo is cropped to the preview's shape, so what you see is
                // what you get.
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .aspectRatio(settings.ratio.widthOverHeight)
                        // Dims while a photo is being saved, as shutter feedback.
                        .alpha(if (saving) 0.5f else 1f),
                ) {
                    AndroidView(
                        factory = {
                            PreviewView(it).apply {
                                // Needed for the filter to show on the live picture.
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                this.controller = controller
                            }
                        },
                        update = { view ->
                            val paint = Paint().apply {
                                colorFilter = settings.filter.colorFilter()
                            }
                            view.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (settings.grid) Grid(Modifier.fillMaxSize())
                }
                if (countdown > 0) {
                    Text(
                        "$countdown",
                        Modifier.align(Alignment.Center),
                        color = Color.White,
                        fontSize = 120.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (saving) CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                PermissionNeeded(
                    modifier = Modifier.align(Alignment.Center),
                    onAllow = {
                        val activity = context as? Activity
                        // After two refusals Android stops showing the question.
                        if (activity != null &&
                            !activity.shouldShowRequestPermissionRationale(
                                Manifest.permission.CAMERA,
                            ) &&
                            asked
                        ) {
                            openAppSettings(context)
                        } else {
                            asked = true
                            askPermission.launch(Manifest.permission.CAMERA)
                        }
                    },
                )
            }
            if (showOptions) {
                OptionsBar(
                    settings = settings,
                    onChange = onChange,
                    enabled = !busy,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) {
                PhotosButton(latest, enabled = !busy, onClick = { onOpen(Screen.Photos) })
            }
            ShutterButton(
                enabled = allowed && ready && !saving,
                counting = timerJob != null,
                onClick = ::pressShutter,
                modifier = Modifier.align(Alignment.Center),
            )
            Row(Modifier.align(Alignment.CenterEnd)) {
                IconButton(onClick = { showOptions = !showOptions }) {
                    Icon(
                        painterResource(
                            if (showOptions) R.drawable.ic_options_close
                            else R.drawable.ic_options_open,
                        ),
                        stringResource(
                            if (showOptions) R.string.hide_options else R.string.show_options,
                        ),
                        Modifier.size(32.dp),
                    )
                }
                IconButton(
                    onClick = { onChange(settings.copy(frontCamera = !front)) },
                    enabled = allowed && hasBack && hasFront && !busy,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_switch_camera),
                        stringResource(R.string.switch_camera),
                        Modifier.size(32.dp),
                    )
                }
            }
        }
    }
}

private inline fun <reified T : Enum<T>> T.next(): T =
    enumValues<T>().let { it[(ordinal + 1) % it.size] }

/** Filter, self-timer, grid and shape. Each button steps through its choices. */
@Composable
private fun OptionsBar(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    enabled: Boolean,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.75f)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Option(
                label = stringResource(R.string.filter),
                value = settings.filter.label,
                enabled = enabled,
                onClick = { onChange(settings.copy(filter = settings.filter.next())) },
            ) {
                OptionIcon(R.drawable.ic_filter, settings.filter != Filter.None)
            }
            Option(
                label = stringResource(R.string.timer),
                value = if (settings.timer == SelfTimer.Off) stringResource(R.string.off)
                else "${settings.timer.seconds}s",
                enabled = enabled,
                onClick = { onChange(settings.copy(timer = settings.timer.next())) },
            ) {
                OptionIcon(
                    if (settings.timer == SelfTimer.Off) R.drawable.ic_timer_off
                    else R.drawable.ic_timer,
                    settings.timer != SelfTimer.Off,
                )
            }
            Option(
                label = stringResource(R.string.grid),
                value = stringResource(if (settings.grid) R.string.on else R.string.off),
                enabled = enabled,
                onClick = { onChange(settings.copy(grid = !settings.grid)) },
            ) {
                OptionIcon(
                    if (settings.grid) R.drawable.ic_grid else R.drawable.ic_grid_off,
                    settings.grid,
                )
            }
            Option(
                label = stringResource(R.string.shape),
                value = settings.ratio.label,
                caption = stringResource(R.string.shape),
                enabled = enabled,
                onClick = { onChange(settings.copy(ratio = settings.ratio.next())) },
            ) {
                Text(settings.ratio.label, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun Option(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    caption: String = value,
    icon: @Composable () -> Unit,
) {
    val description = "$label: $value"
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { icon() }
        Text(
            caption,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun OptionIcon(icon: Int, active: Boolean) {
    Icon(painterResource(icon), null, Modifier.size(28.dp), tint = if (active) Active else Color.White)
}

/** Rule of thirds lines. */
@Composable
private fun Grid(modifier: Modifier) {
    Canvas(modifier) {
        val line = Color.White.copy(alpha = 0.55f)
        for (third in 1..2) {
            val x = size.width * third / 3
            val y = size.height * third / 3
            drawLine(line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
    }
}

@Composable
private fun ShutterButton(
    enabled: Boolean,
    counting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val label = stringResource(if (counting) R.string.cancel_timer else R.string.take_photo)
    Box(
        modifier
            .size(80.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .border(4.dp, Color.White, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // A stop square while counting down.
        if (counting) Box(Modifier.size(24.dp).background(Color.Red, RoundedCornerShape(4.dp)))
    }
}

/** Opens the photos; shows the newest one once there is one. */
@Composable
private fun PhotosButton(latest: Photo?, enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.photos)
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .size(56.dp)
            .clip(shape)
            .border(2.dp, Color.White.copy(alpha = 0.8f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (latest == null) {
            Icon(painterResource(R.drawable.ic_photos), null, Modifier.size(28.dp))
        } else {
            PhotoImage(
                latest.file,
                THUMBNAIL_PX,
                ContentScale.Crop,
                Modifier.fillMaxSize().padding(2.dp).clip(RoundedCornerShape(12.dp)),
                description = null,
            )
        }
    }
}

@Composable
private fun PermissionNeeded(onAllow: () -> Unit, modifier: Modifier) {
    Column(
        modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.permission_needed), textAlign = TextAlign.Center)
        Button(onClick = onAllow, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.allow_camera))
        }
    }
}

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ),
    )
}

fun toast(context: Context, message: Int) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
