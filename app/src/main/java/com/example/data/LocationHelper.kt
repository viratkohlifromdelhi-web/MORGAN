package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class DetectedLocation(
    val latitude: Double,
    val longitude: Double,
    val cityOrVillage: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Foreground-only exact location helper using [LocationServices.getFusedLocationProviderClient]
 * and [Geocoder] on [Dispatchers.IO] to resolve exact GPS coordinates and the user's city or village.
 * Never requests or uses background location.
 */
object LocationHelper {
    private const val TAG = "LocationHelper"
    private const val GPS_FIX_TIMEOUT_MS = 12_000L
    private const val GEOCODE_TIMEOUT_MS = 8_000L

    fun hasExactLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasAnyLocationPermission(context: Context): Boolean {
        val appCtx = context.applicationContext
        return ContextCompat.checkSelfPermission(
            appCtx,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun detectExactLocationAndCity(context: Context): Result<DetectedLocation> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        if (!hasAnyLocationPermission(appCtx)) {
            return@withContext Result.failure(
                SecurityException("Location permission is not granted.")
            )
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(appCtx)
        val priority = if (hasExactLocationPermission(appCtx)) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val currentFix: Location? = withTimeoutOrNull(GPS_FIX_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { runCatching { cts.cancel() } }
                fusedClient.getCurrentLocation(priority, cts.token)
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener { err ->
                        Log.w(TAG, "getCurrentLocation failed: ${err.message}")
                        if (cont.isActive) cont.resume(null)
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

        val resolvedLocation: Location? = currentFix ?: withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener { err ->
                        Log.w(TAG, "lastLocation fallback failed: ${err.message}")
                        if (cont.isActive) cont.resume(null)
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

        if (resolvedLocation == null) {
            return@withContext Result.failure(
                IllegalStateException("Could not acquire GPS fix. Turn on device Location and try again.")
            )
        }

        val cityOrVillage = reverseGeocodeCityOrVillage(
            context = appCtx,
            latitude = resolvedLocation.latitude,
            longitude = resolvedLocation.longitude
        )

        Result.success(
            DetectedLocation(
                latitude = resolvedLocation.latitude,
                longitude = resolvedLocation.longitude,
                cityOrVillage = cityOrVillage,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    private suspend fun reverseGeocodeCityOrVillage(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext ""
        val geocoder = Geocoder(context, Locale.getDefault())
        val address: Address? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(
                            latitude,
                            longitude,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) cont.resume(addresses.firstOrNull())
                                }

                                override fun onError(errorMessage: String?) {
                                    Log.w(TAG, "Geocoder async error: $errorMessage")
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        }.onFailure { err ->
            Log.w(TAG, "Reverse geocode failed: ${err.message}")
        }.getOrNull()

        extractCityOrVillage(address)
    }

    internal fun extractCityOrVillage(address: Address?): String {
        if (address == null) return ""
        val candidates = listOf(
            address.locality,
            address.subLocality,
            address.subAdminArea,
            address.adminArea
        )
        return candidates
            .mapNotNull { it?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
    }
}
