package com.haven.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LocationHelper"

/**
 * How long a dashboard card is willing to wait for a fix before giving up. The fused provider will
 * happily wait a great deal longer than this, and a card that is still spinning is worse than one
 * saying why it can't show anything.
 */
private const val LOCATION_TIMEOUT_MS = 10_000L

@Singleton
class LocationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /** Whether either location permission has been granted. */
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * The device's current position, or null if it can't be determined.
     *
     * Previously this returned a non-null pair and threw when the location was unavailable — but
     * with location permission denied it did neither: the request simply never completed, the
     * enclosing flow never emitted, and the weather card sat on its loading spinner indefinitely.
     * Observed on-device with `ACCESS_FINE_LOCATION: granted=false`.
     *
     * Three things stop that now: the permission is checked up front so the common case fails
     * instantly instead of waiting, the request is bounded by [LOCATION_TIMEOUT_MS], and failure is
     * expressed as null rather than an exception — so a caller has to decide what to show, which is
     * exactly the decision that was missing.
     */
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): Pair<Double, Double>? {
        if (!hasPermission()) {
            Log.w(TAG, "No location permission — not requesting a fix")
            return null
        }

        val location = withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
            runCatching {
                LocationServices.getFusedLocationProviderClient(context)
                    .getCurrentLocation(
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                        CancellationTokenSource().token
                    )
                    .await()
            }.onFailure { Log.w(TAG, "Location request failed", it) }.getOrNull()
        }

        if (location == null) Log.w(TAG, "No location fix within ${LOCATION_TIMEOUT_MS}ms")
        return location?.let { it.latitude to it.longitude }
    }
}
