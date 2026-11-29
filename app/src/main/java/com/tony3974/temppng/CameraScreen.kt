package com.tony3974.temppng

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun CameraScreen(
    store: PhotoStore,
    latest: Photo?,
    onPhotoSaved: () -> Unit,
    onOpenPhotos: () -> Unit,
    onOpenSettings: () -> Unit,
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
    var useFront by rememberSaveable { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var hasBack by remember { mutableStateOf(false) }
    var hasFront by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    if (allowed) {
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val future = controller.initializationFuture
            future.addListener({
                try {
                    future.get()
                    hasBack = controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    hasFront = controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    if (!hasBack && hasFront) useFront = true
                    if (!hasFront) useFront = false
                    ready = hasBack || hasFront
                } catch (e: Exception) {
                    Log.e("TempPng", "Camera didn't start", e)
                    toast(context, R.string.camera_failed)
                }
            }, ContextCompat.getMainExecutor(context))
            controller.bindToLifecycle(owner)
            onDispose { controller.unbind() }
        }
        LaunchedEffect(ready, useFront) {
            if (ready) {
                controller.cameraSelector =
                    if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA
                    else CameraSelector.DEFAULT_BACK_CAMERA
            }
        }
    }

    fun takePhoto() {
        saving = true
        val part = store.newPartFile(System.currentTimeMillis())
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(part).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                    saving = false
                    if (store.keep(part)) {
                        onPhotoSaved()
                    } else {
                        toast(context, R.string.photo_failed)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    saving = false
                    Log.e("TempPng", "Photo wasn't saved", exception)
                    part.delete()
                    toast(context, R.string.photo_failed)
                }
            },
        )
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(onClick = onOpenSettings, enabled = !saving) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (allowed) {
                // 3:4 matches the sensor, so the preview shows exactly what gets saved.
                AndroidView(
                    factory = { PreviewView(it).apply { this.controller = controller } },
                    modifier = Modifier
                        .aspectRatio(3f / 4f)
                        // Dims while a photo is being saved, as shutter feedback.
                        .alpha(if (saving) 0.5f else 1f),
                )
            } else {
                PermissionNeeded(
                    onAllow = {
                        val activity = context as? android.app.Activity
                        // After two refusals Android stops showing the question.
                        if (activity != null &&
                            !activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) &&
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
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhotosButton(latest, enabled = !saving, onClick = onOpenPhotos)
            ShutterButton(enabled = allowed && ready && !saving, onClick = ::takePhoto)
            IconButton(
                onClick = { useFront = !useFront },
                enabled = allowed && hasBack && hasFront && !saving,
                modifier = Modifier.size(56.dp),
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

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.take_photo)
    Box(
        Modifier
            .size(80.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .border(4.dp, Color.White, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    )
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
private fun PermissionNeeded(onAllow: () -> Unit) {
    Column(
        Modifier.padding(32.dp),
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

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ),
    )
}

private fun toast(context: Context, message: Int) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
