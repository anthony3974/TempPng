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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

const val THUMBNAIL_PX = 360
private const val FULL_PX = 2048

/** The grid of photos, and the one opened from it. */
@Composable
fun PhotosScreen(
    photos: List<Photo>,
    now: Long,
    onDelete: (Photo) -> Unit,
    onBack: () -> Unit,
) {
    var openedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    // Null once the opened photo has been deleted or has expired, which returns to the grid.
    val opened = photos.firstOrNull { it.takenAt == openedAt }

    if (opened != null) {
        BackHandler { openedAt = null }
        PhotoViewer(opened, now, onDelete = { onDelete(opened) }, onBack = { openedAt = null })
        return
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(stringResource(R.string.photos), onBack)
        if (photos.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.no_photos),
                    Modifier.padding(32.dp),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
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
                        Text(
                            timeLeftLabel(photo.timeLeft(now)),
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
}

@Composable
private fun PhotoViewer(photo: Photo, now: Long, onDelete: () -> Unit, onBack: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(timeLeftLabel(photo.timeLeft(now)), onBack) {
            IconButton(onClick = { confirming = true }) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
            }
        }
        PhotoImage(photo.file, FULL_PX, ContentScale.Fit, Modifier.fillMaxWidth().weight(1f))
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.delete_question)) },
            text = { Text(stringResource(R.string.delete_warning)) },
            confirmButton = {
                TextButton(onClick = { confirming = false; onDelete() }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** Shows [file] scaled down so its longer side is about [maxPx], loaded off the main thread. */
@Composable
fun PhotoImage(
    file: File,
    maxPx: Int,
    scale: ContentScale,
    modifier: Modifier,
    description: String? = stringResource(R.string.photo),
) {
    val bitmap by produceState<Bitmap?>(null, file, maxPx) {
        value = withContext(Dispatchers.IO) { decode(file, maxPx) }
    }
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    if (image != null) {
        Image(image, description, modifier, contentScale = scale)
    } else {
        Box(modifier)
    }
}

/** ImageDecoder turns the picture the right way up using the camera's rotation tag. */
private fun decode(file: File, maxPx: Int): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val longest = maxOf(info.size.width, info.size.height)
        decoder.setTargetSampleSize(maxOf(1, longest / maxPx))
    }
} catch (_: Exception) {
    // Deleted or unreadable: leave the space empty.
    null
}
