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
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs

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
    private const val PREFS_NAME = "morgan_location_sync"
    private const val MIN_SYNC_INTERVAL_MS = 15L * 60L * 1000L
    private const val MIN_COORD_DELTA_DEG = 0.005 // ~550m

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

    /**
     * Strictly foreground-only sync that runs ONLY when the user has already granted Android
     * location permission. Throttled to once every 15 minutes unless the device moved ~550m+.
     * Writes exact coordinates to `users/{uid}/private/details` and appends an immutable entry
     * to `users/{uid}/locations/{locId}` (readable only by the owner and Super Admin/Inspector),
     * while updating only non-sensitive `city`/`locationUpdatedAt` on `users/{uid}`.
     */
    suspend fun syncForegroundLocationIfPermitted(
        context: Context,
        db: FirebaseFirestore,
        uid: String
    ) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext
        val appCtx = context.applicationContext
        if (!hasAnyLocationPermission(appCtx)) return@withContext

        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSyncMs = prefs.getLong("last_ms_$cleanUid", 0L)
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastSyncMs < MIN_SYNC_INTERVAL_MS) return@withContext

        val detected = detectExactLocationAndCity(appCtx).getOrNull() ?: return@withContext
        val lastLat = prefs.getString("last_lat_$cleanUid", null)?.toDoubleOrNull()
        val lastLng = prefs.getString("last_lng_$cleanUid", null)?.toDoubleOrNull()
        val movedEnough = lastLat == null || lastLng == null ||
            abs(detected.latitude - lastLat) >= MIN_COORD_DELTA_DEG ||
            abs(detected.longitude - lastLng) >= MIN_COORD_DELTA_DEG

        runCatching {
            val userRef = db.collection("users").document(cleanUid)
            val privateRef = userRef.collection("private").document("details")
            val cityTrim = detected.cityOrVillage.trim().take(80)

            val privateUpdate = mutableMapOf<String, Any>(
                "latitude" to detected.latitude,
                "longitude" to detected.longitude,
                "locationUpdatedAt" to detected.updatedAtMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cityTrim.isNotBlank()) {
                privateUpdate["city"] = cityTrim
            }
            privateRef.set(privateUpdate, SetOptions.merge()).await()

            val publicUpdate = mutableMapOf<String, Any>(
                "locationUpdatedAt" to detected.updatedAtMs
            )
            if (cityTrim.isNotBlank()) {
                publicUpdate["city"] = cityTrim
            }
            userRef.set(publicUpdate, SetOptions.merge()).await()

            if (movedEnough) {
                val entry = hashMapOf<String, Any>(
                    "latitude" to detected.latitude,
                    "longitude" to detected.longitude,
                    "city" to cityTrim,
                    "source" to "foreground",
                    "recordedAtMs" to detected.updatedAtMs,
                    "recordedAt" to FieldValue.serverTimestamp()
                )
                userRef.collection("locations").add(entry).await()
            }

            prefs.edit()
                .putLong("last_ms_$cleanUid", detected.updatedAtMs)
                .putString("last_lat_$cleanUid", detected.latitude.toString())
                .putString("last_lng_$cleanUid", detected.longitude.toString())
                .apply()
        }.onFailure { err ->
            Log.w(TAG, "Foreground location sync skipped: ${err.message}")
        }
    }
}
