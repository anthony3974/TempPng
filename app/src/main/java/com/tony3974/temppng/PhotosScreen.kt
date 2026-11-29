package com.tony3974.temppng

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

const val THUMBNAIL_PX = 360

/** The longest side of any picture decoded for the screen; much larger ones can't be drawn. */
const val MAX_BITMAP_PX = 4096

private fun BlurLevel.color() = when (this) {
    BlurLevel.Sharp -> Color(0xFF4ADE80)
    BlurLevel.Soft -> Color(0xFFFACC15)
    BlurLevel.Blurry -> Color(0xFFF87171)
}

/** The grid of photos, and the one opened from it. */
@Composable
fun PhotosScreen(
    photos: List<Photo>,
    now: Long,
    settings: AppSettings,
    onDelete: (Photo) -> Unit,
    onDeleteExpired: () -> Unit,
    /** Copies a photo to the gallery and returns the message to show. */
    onSave: suspend (Photo) -> Int,
    onBack: () -> Unit,
) {
    val grid = rememberLazyGridState()
    var openedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    // Null once the opened photo has been deleted or has expired, which returns to the grid.
    val opened = photos.firstOrNull { it.takenAt == openedAt }
    val lifetime = settings.lifetime.millis

    if (opened != null) {
        BackHandler { openedAt = null }
        PhotoViewer(
            photo = opened,
            now = now,
            settings = settings,
            onDelete = { onDelete(opened) },
            onSave = onSave,
            onBack = { openedAt = null },
        )
        return
    }

    var confirming by rememberSaveable { mutableStateOf(false) }
    val expired = photos.count { it.isExpired(now, lifetime) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(stringResource(R.string.photos), onBack) {
            // Only possible with automatic cleanup switched off.
            if (expired > 0 && !settings.cleanupOnStartup) {
                TextButton(onClick = { confirming = true }) {
                    Text(stringResource(R.string.delete_expired, expired))
                }
            }
        }
        if (photos.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.no_photos, settings.lifetime.label),
                    Modifier.padding(32.dp),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                state = grid,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(photos, key = { it.takenAt }) { photo ->
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .background(Color.DarkGray)
                            .clickable { openedAt = photo.takenAt },
                    ) {
                        PhotoImage(photo.file, THUMBNAIL_PX, ContentScale.Crop, Modifier.fillMaxSize())
                        val sharpness = photo.sharpness
                        if (sharpness != null && settings.blurDetection && settings.blurBadges) {
                            BlurBadge(
                                blurLevel(sharpness),
                                Modifier.align(Alignment.TopEnd).padding(4.dp),
                            )
                        }
                        Text(
                            timeLeftLabel(photo.timeLeft(now, lifetime)),
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(vertical = 2.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    if (confirming) {
        Confirm(
            title = stringResource(R.string.delete_expired_question),
            text = stringResource(R.string.delete_warning),
            action = stringResource(R.string.delete),
            onConfirm = onDeleteExpired,
            onDismiss = { confirming = false },
        )
    }
}

@Composable
private fun BlurBadge(level: BlurLevel, modifier: Modifier = Modifier) {
    Text(
        level.label,
        modifier
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        color = level.color(),
        style = MaterialTheme.typography.labelSmall,
    )
}

@Composable
private fun PhotoViewer(
    photo: Photo,
    now: Long,
    settings: AppSettings,
    onDelete: () -> Unit,
    onSave: suspend (Photo) -> Int,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirming by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var showBlur by rememberSaveable { mutableStateOf(false) }
    val level = photo.sharpness?.takeIf { settings.blurDetection }?.let(::blurLevel)

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(timeLeftLabel(photo.timeLeft(now, settings.lifetime.millis)), onBack) {
            if (level != null) {
                IconButton(onClick = { showBlur = !showBlur }) {
                    Icon(
                        painterResource(R.drawable.ic_blur),
                        stringResource(R.string.blur_check),
                        tint = level.color(),
                    )
                }
            }
            if (settings.allowSave) {
                IconButton(
                    onClick = {
                        saving = true
                        scope.launch {
                            toast(context, onSave(photo))
                            saving = false
                        }
                    },
                    enabled = !saving,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_save),
                        stringResource(R.string.save_to_gallery),
                    )
                }
            }
            IconButton(onClick = { confirming = true }) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            ZoomablePhoto(photo.file, Modifier.fillMaxSize())
            if (level != null && showBlur) {
                BlurBadge(level, Modifier.align(Alignment.TopCenter).padding(8.dp))
            }
        }
    }

    if (confirming) {
        Confirm(
            title = stringResource(R.string.delete_question),
            text = stringResource(R.string.delete_warning),
            action = stringResource(R.string.delete),
            onConfirm = onDelete,
            onDismiss = { confirming = false },
        )
    }
}

/** Shows [file] loaded as by [rememberPhoto]. */
@Composable
fun PhotoImage(
    file: File,
    maxPx: Int,
    scale: ContentScale,
    modifier: Modifier,
    description: String? = stringResource(R.string.photo),
) {
    val image = rememberPhoto(file, maxPx)
    if (image != null) {
        Image(image, description, modifier, contentScale = scale)
    } else {
        Box(modifier)
    }
}

/**
 * [file] scaled down so its longer side is about [maxPx], loaded off the main thread. Null until
 * it has loaded.
 */
@Composable
fun rememberPhoto(file: File, maxPx: Int): ImageBitmap? {
    val bitmap by produceState<Bitmap?>(null, file, maxPx) {
        value = withContext(Dispatchers.IO) { decode(file, maxPx) }
    }
    return remember(bitmap) { bitmap?.asImageBitmap() }
}

/** ImageDecoder turns the picture the right way up using the camera's rotation tag. */
private fun decode(file: File, maxPx: Int): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val longest = maxOf(info.size.width, info.size.height)
        val sample = maxOf(1, longest / maxPx)
        if (longest / sample <= MAX_BITMAP_PX) {
            decoder.setTargetSampleSize(sample)
        } else {
            val scale = MAX_BITMAP_PX.toFloat() / longest
            decoder.setTargetSize(
                (info.size.width * scale).toInt(),
                (info.size.height * scale).toInt(),
            )
        }
    }
} catch (_: Exception) {
    // Deleted or unreadable: leave the space empty.
    null
}
