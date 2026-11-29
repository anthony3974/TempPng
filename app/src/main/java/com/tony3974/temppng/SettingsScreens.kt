package com.tony3974.temppng

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect

private const val SOURCE_URL = "https://github.com/anthony3974/TempPng"

/** A titled screen that scrolls. */
@Composable
private fun Page(title: Int, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(stringResource(title), onBack)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), content = content)
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    stats: CleanupStats,
    photos: List<Photo>,
    onOpen: (Screen) -> Unit,
    onBack: () -> Unit,
) {
    Page(R.string.settings, onBack) {
        Panel(highlighted = true) {
            Text(stringResource(R.string.statistics), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.statistics_detail),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Figure("${stats.files}", R.string.files_cleaned, Modifier.weight(1f))
                Figure(sizeLabel(stats.bytes), R.string.space_freed, Modifier.weight(1f))
            }
        }
        LifetimePanel(settings, onChange, photos)
        Link(R.string.camera_settings, stringResource(R.string.camera_settings_detail)) {
            onOpen(Screen.CameraSettings)
        }
        HorizontalDivider()
        Link(R.string.general_settings, stringResource(R.string.general_settings_detail)) {
            onOpen(Screen.GeneralSettings)
        }
        HorizontalDivider()
        Link(R.string.privacy_terms, stringResource(R.string.privacy_terms_detail)) {
            onOpen(Screen.Privacy)
        }
    }
}

@Composable
private fun Panel(highlighted: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = if (highlighted) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun Figure(value: String, label: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(stringResource(label), textAlign = TextAlign.Center)
    }
}

/** Chooses how long photos are kept. Asks first if that would expire any right away. */
@Composable
private fun LifetimePanel(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    photos: List<Photo>,
) {
    var pending by rememberSaveable { mutableStateOf<Lifetime?>(null) }

    fun expiredUnder(lifetime: Lifetime): Int {
        val now = System.currentTimeMillis()
        return photos.count {
            it.isExpired(now, lifetime.millis) && !it.isExpired(now, settings.lifetime.millis)
        }
    }

    Panel {
        Row(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.keep_time),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                settings.lifetime.label,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            stringResource(R.string.keep_time_detail),
            style = MaterialTheme.typography.bodyMedium,
        )
        // Starts scrolled far enough to show the choice in use.
        val scroll = rememberScrollState(
            with(LocalDensity.current) {
                (maxOf(0, settings.lifetime.ordinal - 4) * 64.dp.toPx()).toInt()
            },
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll).padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (lifetime in Lifetime.entries) {
                FilterChip(
                    selected = lifetime == settings.lifetime,
                    onClick = {
                        if (expiredUnder(lifetime) > 0) {
                            pending = lifetime
                        } else {
                            onChange(settings.copy(lifetime = lifetime))
                        }
                    },
                    label = { Text(lifetime.chip) },
                )
            }
        }
    }

    pending?.let { lifetime ->
        val count = expiredUnder(lifetime)
        Confirm(
            title = stringResource(R.string.shorten_question, lifetime.label),
            text = pluralStringResource(
                if (settings.cleanupOnStartup) R.plurals.shorten_deletes
                else R.plurals.shorten_expires,
                count,
                count,
            ),
            action = stringResource(R.string.change),
            onConfirm = { onChange(settings.copy(lifetime = lifetime)) },
            onDismiss = { pending = null },
        )
    }
}

@Composable
fun CameraSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var locationAllowed by remember { mutableStateOf(hasLocationPermission(context)) }
    LifecycleResumeEffect(Unit) {
        locationAllowed = hasLocationPermission(context)
        onPauseOrDispose { }
    }
    val askLocation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        locationAllowed = results.values.any { it }
        if (locationAllowed) {
            onChange(settings.copy(saveLocation = true))
        } else {
            toast(context, R.string.location_denied)
        }
    }

    Page(R.string.camera_settings, onBack) {
        Toggle(R.string.high_quality, R.string.high_quality_detail, settings.highQuality) {
            onChange(settings.copy(highQuality = it))
        }
        HorizontalDivider()
        Toggle(R.string.watermark, R.string.watermark_detail, settings.watermark) {
            onChange(settings.copy(watermark = it))
        }
        HorizontalDivider()
        Toggle(R.string.shutter_sound, R.string.shutter_sound_detail, settings.shutterSound) {
            onChange(settings.copy(shutterSound = it))
        }
        HorizontalDivider()
        Toggle(
            R.string.save_location,
            R.string.save_location_detail,
            settings.saveLocation && locationAllowed,
        ) {
            if (it && !locationAllowed) {
                askLocation.launch(LOCATION_PERMISSIONS)
            } else {
                onChange(settings.copy(saveLocation = it))
            }
        }
        HorizontalDivider()
        Toggle(R.string.blur_detection, R.string.blur_detection_detail, settings.blurDetection) {
            onChange(settings.copy(blurDetection = it))
        }
        if (settings.blurDetection) {
            Toggle(
                R.string.blur_badges,
                R.string.blur_badges_detail,
                settings.blurBadges,
                Modifier.padding(start = 24.dp),
            ) {
                onChange(settings.copy(blurBadges = it))
            }
        }
    }
}

@Composable
fun GeneralSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    photos: List<Photo>,
    onOpen: (Screen) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(ExpiryNotifier.canNotify(context)) }
    LifecycleResumeEffect(Unit) {
        canNotify = ExpiryNotifier.canNotify(context)
        onPauseOrDispose { }
    }
    // Notifications are switched off for the app: only the phone's settings can help.
    fun blocked() {
        toast(context, R.string.notifications_denied)
        openAppSettings(context)
    }
    val askNotify = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        canNotify = ExpiryNotifier.canNotify(context)
        when {
            canNotify -> onChange(settings.copy(notifyExpiry = true))
            granted -> blocked()
            else -> toast(context, R.string.notifications_denied)
        }
    }
    var confirmCleanup by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteSaved by rememberSaveable { mutableStateOf(false) }

    Page(R.string.general_settings, onBack) {
        Toggle(
            R.string.notifications,
            R.string.notifications_detail,
            settings.notifyExpiry && canNotify,
        ) {
            when {
                !it || canNotify -> onChange(settings.copy(notifyExpiry = it))
                Build.VERSION.SDK_INT >= 33 ->
                    askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> blocked()
            }
        }
        HorizontalDivider()
        Toggle(R.string.cleanup, R.string.cleanup_detail, settings.cleanupOnStartup) {
            val now = System.currentTimeMillis()
            if (it && photos.any { p -> p.isExpired(now, settings.lifetime.millis) }) {
                confirmCleanup = true
            } else {
                onChange(settings.copy(cleanupOnStartup = it))
            }
        }
        HorizontalDivider()
        Toggle(R.string.delete_saved, R.string.delete_saved_detail, settings.deleteSavedCopies) {
            if (it) {
                confirmDeleteSaved = true
            } else {
                onChange(settings.copy(deleteSavedCopies = false))
            }
        }
        HorizontalDivider()
        Toggle(R.string.allow_save, R.string.allow_save_detail, settings.allowSave) {
            onChange(settings.copy(allowSave = it))
        }
        HorizontalDivider()
        if (Build.VERSION.SDK_INT >= 31) {
            Toggle(R.string.dynamic_color, R.string.dynamic_color_detail, settings.dynamicColor) {
                onChange(settings.copy(dynamicColor = it))
            }
            HorizontalDivider()
        }
        Link(R.string.about, stringResource(R.string.app_name)) { onOpen(Screen.About) }
    }

    if (confirmCleanup) {
        Confirm(
            title = stringResource(R.string.cleanup_question),
            text = stringResource(R.string.cleanup_warning),
            action = stringResource(R.string.turn_on),
            onConfirm = { onChange(settings.copy(cleanupOnStartup = true)) },
            onDismiss = { confirmCleanup = false },
        )
    }
    if (confirmDeleteSaved) {
        Confirm(
            title = stringResource(R.string.delete_saved_question),
            text = stringResource(R.string.delete_saved_warning),
            action = stringResource(R.string.turn_on),
            onConfirm = { onChange(settings.copy(deleteSavedCopies = true)) },
            onDismiss = { confirmDeleteSaved = false },
        )
    }
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    Page(R.string.privacy_terms, onBack) {
        Section(R.string.privacy_title, R.string.privacy_text)
        Section(R.string.terms_title, R.string.terms_text)
    }
}

@Composable
private fun Section(title: Int, text: Int) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(text),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Page(R.string.about, onBack) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                null,
                Modifier.size(144.dp),
            )
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME))
            Text(
                stringResource(R.string.about_text),
                Modifier.padding(top = 16.dp),
                textAlign = TextAlign.Center,
            )
        }
        Link(R.string.source_code, SOURCE_URL) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, SOURCE_URL.toUri()))
            } catch (_: ActivityNotFoundException) {
                toast(context, R.string.no_browser)
            }
        }
    }
}

@Composable
private fun Toggle(
    title: Int,
    detail: Int,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(detail)) },
        trailingContent = { Switch(checked, onCheckedChange = null) },
        modifier = modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
    )
}

@Composable
private fun Link(title: Int, detail: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(detail) },
        trailingContent = { Icon(painterResource(R.drawable.ic_chevron), null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
