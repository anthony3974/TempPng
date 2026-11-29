package com.tony3974.temppng

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.util.concurrent.TimeUnit

val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/** True if either the precise or the approximate location was allowed. */
fun hasLocationPermission(context: Context) = LOCATION_PERMISSIONS.any {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

/** A location older than this isn't written into a photo. */
private val FRESH_NANOS = TimeUnit.MINUTES.toNanos(2)

/**
 * Follows the phone's location while the screen is showing and [enabled]. Returns a function
 * giving the latest recent location, if there is one.
 */
@SuppressLint("MissingPermission")
@Composable
fun rememberLocation(enabled: Boolean): () -> Location? {
    val context = LocalContext.current
    val latest = remember { arrayOfNulls<Location>(1) }
    LifecycleResumeEffect(enabled) {
        val manager = context.getSystemService(LocationManager::class.java)
        val listener = LocationListenerCompat { latest[0] = it }
        if (enabled && hasLocationPermission(context)) {
            val wanted = if (Build.VERSION.SDK_INT >= 31) {
                listOf(LocationManager.FUSED_PROVIDER)
            } else {
                listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            }
            // High accuracy turns GPS on, if precise location was allowed.
            val request = LocationRequestCompat.Builder(5_000L)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                .build()
            for (provider in wanted.filter { it in manager.allProviders }) {
                try {
                    manager.getLastKnownLocation(provider)?.let { latest[0] = it }
                    LocationManagerCompat.requestLocationUpdates(
                        manager, provider, request, listener, Looper.getMainLooper(),
                    )
                } catch (_: SecurityException) {
                    // GPS needs the precise permission; the others still work without it.
                }
            }
        } else {
            latest[0] = null
        }
        onPauseOrDispose { manager.removeUpdates(listener) }
    }
    return {
        latest[0]?.takeIf {
            SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < FRESH_NANOS
        }
    }
}
