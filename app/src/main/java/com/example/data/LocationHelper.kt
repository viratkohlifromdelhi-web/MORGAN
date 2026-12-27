package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult as GmsLocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class DetectedLocation(
    val latitude: Double,
    val longitude: Double,
    val cityOrVillage: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val accuracyMeters: Double = 0.0,
    val source: String = "FUSED_BALANCED"
)

sealed class LocationResult {
    data class Success(val location: DetectedLocation) : LocationResult()
    data object PermissionMissing : LocationResult()
    data class SettingsResolutionRequired(val exception: ResolvableApiException) : LocationResult()
    data class LocationServicesOff(val message: String) : LocationResult()
    data class Unavailable(val reason: String) : LocationResult()
}

/**
 * Debug-only diagnostic logger (`adb logcat -s MorganLocAudit`).
 * Emits nothing in release builds and avoids leaking raw coordinates in production logs.
 */
object MorganLocAudit {
    private const val TAG = "MorganLocAudit"

    fun d(message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, message)
        }
    }

    fun w(message: String) {
        if (BuildConfig.DEBUG) {
            Log.w(TAG, message)
        }
    }
}

/**
 * Foreground-only exact location helper / share manager hardened for Redmi 10 (MIUI / HyperOS).
 *
 * Privacy guarantee:
 * - Preserves explicit opt-in (`shareLocationConsent == true`, default `false`).
 * - Never requests background location.
 * - Never writes `null`, `NaN`, or `(0.0, 0.0)` ("Null Island").
 * - Never overwrites an existing valid saved coordinate when a refresh fails or times out.
 *
 * Fix chain:
 * - Tier 1: Fresh `lastLocation` cache (<= 2 minutes old)
 * - Tier 2: Active balanced `CurrentLocationRequest` (8s duration, 9s timeout)
 * - Tier 3: One-shot `requestLocationUpdates` fallback on main looper (10s timeout, fixes MIUI quirks)
 * - Tier 4: `LocationManager` `NETWORK_PROVIDER` / `GPS_PROVIDER` fallback (<= 15 minutes old)
 */
object LocationHelper {
    private const val TAG = "LocationHelper"
    private const val MAX_CACHE_AGE_NS = 2L * 60L * 1_000_000_000L // 2 minutes
    private const val MAX_LEGACY_AGE_MS = 15L * 60L * 1000L // 15 minutes
    private const val TIER2_DURATION_MS = 8_000L
    private const val TIER2_TIMEOUT_MS = 9_000L
    private const val TIER3_TIMEOUT_MS = 10_000L
    private const val GEOCODE_TIMEOUT_MS = 8_000L
    private const val PREFS_NAME = "morgan_location_sync"
    private const val MIN_SYNC_INTERVAL_MS = 15L * 60L * 1000L
    private const val MIN_COORD_DELTA_DEG = 0.005 // ~550m

    const val SOURCE_FUSED_CACHE = "FUSED_CACHE"
    const val SOURCE_FUSED_BALANCED = "FUSED_BALANCED"
    const val SOURCE_FUSED_UPDATES = "FUSED_UPDATES"
    const val SOURCE_NETWORK_FALLBACK = "NETWORK_FALLBACK"
    const val SOURCE_GPS_FALLBACK = "GPS_FALLBACK"

    fun isValidCoordinate(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        if (!lat.isFinite() || !lng.isFinite()) return false
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
        if (abs(lat) < 0.0001 && abs(lng) < 0.0001) return false // reject 0.0, 0.0
        return true
    }

    fun formatFriendlySource(source: String): String = when (source.uppercase(Locale.US)) {
        SOURCE_FUSED_CACHE -> "Cached fix"
        SOURCE_FUSED_BALANCED, SOURCE_NETWORK_FALLBACK -> "Wi-Fi/Cell"
        SOURCE_FUSED_UPDATES, SOURCE_GPS_FALLBACK -> "GPS"
        else -> "Verified fix"
    }

    fun formatSavedStatus(location: DetectedLocation): String {
        val accText = if (location.accuracyMeters > 0.0 && location.accuracyMeters.isFinite()) {
            "±${location.accuracyMeters.roundToInt()}m"
        } else {
            "exact"
        }
        val sourceLabel = formatFriendlySource(location.source)
        return if (location.cityOrVillage.isNotBlank()) {
            "Saved • ${location.cityOrVillage} • $accText ($sourceLabel)"
        } else {
            "Saved • $accText ($sourceLabel)"
        }
    }

    fun hasExactLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasCoarseLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasAnyLocationPermission(context: Context): Boolean =
        hasExactLocationPermission(context) || hasCoarseLocationPermission(context)

    private fun isPlayServicesAvailable(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    private fun isLocationProviderEnabled(locationManager: LocationManager?): Pair<Boolean, Boolean> {
        if (locationManager == null) return false to false
        val gps = runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val network = runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        return gps to network
    }

    private suspend fun checkLocationSettings(
        context: Context,
        priority: Int
    ): LocationResult? {
        return try {
            val req = LocationRequest.Builder(priority, 5_000L).build()
            val settingsRequest = LocationSettingsRequest.Builder()
                .addLocationRequest(req)
                .setAlwaysShow(true)
                .build()
            LocationServices.getSettingsClient(context)
                .checkLocationSettings(settingsRequest)
                .await()
            MorganLocAudit.d("SettingsClient check -> OK")
            null
        } catch (ex: ResolvableApiException) {
            MorganLocAudit.w("SettingsClient check -> RESOLVABLE_REQUIRED status=${ex.statusCode}")
            LocationResult.SettingsResolutionRequired(ex)
        } catch (e: Exception) {
            MorganLocAudit.w("SettingsClient check -> EXCEPTION=${e.javaClass.simpleName}:${e.message}")
            null
        }
    }

    /**
     * Multi-tier indoor-friendly fix chain returning a typed [LocationResult].
     * Checks fine vs coarse permissions, device Location switch, and Google Location Accuracy.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchBestFix(context: Context): LocationResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val fineGranted = hasExactLocationPermission(appCtx)
        val coarseGranted = hasCoarseLocationPermission(appCtx)
        val locationManager = appCtx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val (gpsEnabled, networkEnabled) = isLocationProviderEnabled(locationManager)
        val playServicesAvailable = isPlayServicesAvailable(appCtx)

        MorganLocAudit.d(
            "env fineGranted=$fineGranted coarseGranted=$coarseGranted " +
                "gpsEnabled=$gpsEnabled networkEnabled=$networkEnabled " +
                "playServicesAvailable=$playServicesAvailable"
        )

        if (!fineGranted && !coarseGranted) {
            MorganLocAudit.w("Abort -> PERMISSION_MISSING")
            return@withContext LocationResult.PermissionMissing
        }

        // Respect Android 12+ Approximate permission by never forcing HIGH_ACCURACY with coarse-only
        val activePriority = if (fineGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        if (playServicesAvailable) {
            val settingsIssue = checkLocationSettings(appCtx, Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            if (settingsIssue is LocationResult.SettingsResolutionRequired) {
                return@withContext settingsIssue
            }
        }

        if (!gpsEnabled && !networkEnabled) {
            MorganLocAudit.w("Abort -> LOCATION_SERVICES_OFF (gps=false, network=false)")
            return@withContext LocationResult.LocationServicesOff(
                "Turn on device Location (and Google Location Accuracy) to save your location."
            )
        }

        var chosenLoc: Location? = null
        var chosenSource = ""

        if (playServicesAvailable) {
            val fusedClient = LocationServices.getFusedLocationProviderClient(appCtx)

            // Tier 1 — Fresh Cached Fix (lastLocation <= 2 min)
            val cachedLoc: Location? = try {
                fusedClient.lastLocation.await()
            } catch (e: Exception) {
                MorganLocAudit.w("Tier1 lastLocation -> EXCEPTION=${e.javaClass.simpleName}:${e.message}")
                null
            }
            if (cachedLoc != null) {
                val ageNs = (SystemClock.elapsedRealtimeNanos() - cachedLoc.elapsedRealtimeNanos).coerceAtLeast(0L)
                val ageMs = ageNs / 1_000_000L
                val valid = isValidCoordinate(cachedLoc.latitude, cachedLoc.longitude)
                if (valid && ageNs <= MAX_CACHE_AGE_NS) {
                    MorganLocAudit.d("Tier1 lastLocation -> HIT accuracy=${cachedLoc.accuracy} ageMs=$ageMs")
                    chosenLoc = cachedLoc
                    chosenSource = SOURCE_FUSED_CACHE
                } else {
                    MorganLocAudit.d("Tier1 lastLocation -> REJECT valid=$valid ageMs=$ageMs")
                }
            } else {
                MorganLocAudit.d("Tier1 lastLocation -> NULL")
            }

            // Tier 2 — Active Balanced CurrentLocationRequest (fast indoors on Wi-Fi/Cell)
            if (chosenLoc == null) {
                val tier2Cts = CancellationTokenSource()
                val tier2Loc: Location? = try {
                    val req = CurrentLocationRequest.Builder()
                        .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                        .setDurationMillis(TIER2_DURATION_MS)
                        .setMaxUpdateAgeMillis(60_000L)
                        .build()
                    withTimeoutOrNull(TIER2_TIMEOUT_MS) {
                        suspendCancellableCoroutine { cont ->
                            cont.invokeOnCancellation { runCatching { tier2Cts.cancel() } }
                            fusedClient.getCurrentLocation(req, tier2Cts.token)
                                .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                                .addOnFailureListener { err ->
                                    MorganLocAudit.w("Tier2 getCurrentLocation -> EXCEPTION=${err.javaClass.simpleName}:${err.message}")
                                    if (cont.isActive) cont.resume(null)
                                }
                                .addOnCanceledListener { if (cont.isActive) cont.resume(null) }
                        }
                    }
                } catch (e: Exception) {
                    MorganLocAudit.w("Tier2 getCurrentLocation -> EXCEPTION=${e.javaClass.simpleName}:${e.message}")
                    null
                } finally {
                    runCatching { tier2Cts.cancel() }
                }

                if (tier2Loc != null && isValidCoordinate(tier2Loc.latitude, tier2Loc.longitude)) {
                    val ageMs = ((SystemClock.elapsedRealtimeNanos() - tier2Loc.elapsedRealtimeNanos).coerceAtLeast(0L)) / 1_000_000L
                    MorganLocAudit.d("Tier2 getCurrentLocation -> HIT accuracy=${tier2Loc.accuracy} ageMs=$ageMs")
                    chosenLoc = tier2Loc
                    chosenSource = SOURCE_FUSED_BALANCED
                } else {
                    MorganLocAudit.d("Tier2 getCurrentLocation -> ${if (tier2Loc == null) "NULL/TIMEOUT" else "INVALID_COORDS"}")
                }
            }

            // Tier 3 — One-Shot requestLocationUpdates fallback (fixes MIUI/HyperOS getCurrentLocation null quirk)
            if (chosenLoc == null) {
                val tier3Loc: Location? = withTimeoutOrNull(TIER3_TIMEOUT_MS) {
                    suspendCancellableCoroutine { cont ->
                        val request = LocationRequest.Builder(activePriority, 1_000L)
                            .setMaxUpdates(1)
                            .setDurationMillis(TIER3_TIMEOUT_MS)
                            .build()
                        val callback = object : LocationCallback() {
                            override fun onLocationResult(result: GmsLocationResult) {
                                runCatching { fusedClient.removeLocationUpdates(this) }
                                val loc = result.lastLocation
                                if (cont.isActive) cont.resume(loc)
                            }
                        }
                        cont.invokeOnCancellation {
                            runCatching { fusedClient.removeLocationUpdates(callback) }
                        }
                        try {
                            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                                .addOnFailureListener { err ->
                                    runCatching { fusedClient.removeLocationUpdates(callback) }
                                    MorganLocAudit.w("Tier3 requestLocationUpdates -> EXCEPTION=${err.javaClass.simpleName}:${err.message}")
                                    if (cont.isActive) cont.resume(null)
                                }
                        } catch (e: Exception) {
                            runCatching { fusedClient.removeLocationUpdates(callback) }
                            MorganLocAudit.w("Tier3 requestLocationUpdates -> EXCEPTION=${e.javaClass.simpleName}:${e.message}")
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (tier3Loc != null && isValidCoordinate(tier3Loc.latitude, tier3Loc.longitude)) {
                    val ageMs = ((SystemClock.elapsedRealtimeNanos() - tier3Loc.elapsedRealtimeNanos).coerceAtLeast(0L)) / 1_000_000L
                    MorganLocAudit.d("Tier3 requestLocationUpdates -> HIT accuracy=${tier3Loc.accuracy} ageMs=$ageMs")
                    chosenLoc = tier3Loc
                    chosenSource = SOURCE_FUSED_UPDATES
                } else {
                    MorganLocAudit.d("Tier3 requestLocationUpdates -> ${if (tier3Loc == null) "NULL/TIMEOUT" else "INVALID_COORDS"}")
                }
            }
        } else {
            MorganLocAudit.w("Skipping Tiers 1-3 -> Play Services unavailable")
        }

        // Tier 4 — LocationManager NETWORK_PROVIDER / GPS_PROVIDER fallback (<= 15 min)
        if (chosenLoc == null && locationManager != null) {
            val nowMs = System.currentTimeMillis()
            val candidates = mutableListOf<Pair<Location, String>>()
            if (networkEnabled) {
                runCatching { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }
                    .getOrNull()?.let { candidates.add(it to SOURCE_NETWORK_FALLBACK) }
            }
            if (gpsEnabled && fineGranted) {
                runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }
                    .getOrNull()?.let { candidates.add(it to SOURCE_GPS_FALLBACK) }
            }
            val bestLegacy = candidates
                .filter { (loc, _) ->
                    isValidCoordinate(loc.latitude, loc.longitude) &&
                        loc.time > 0L &&
                        (nowMs - loc.time) in 0L..MAX_LEGACY_AGE_MS
                }
                .maxByOrNull { (loc, _) -> loc.time }

            if (bestLegacy != null) {
                val (loc, src) = bestLegacy
                val ageMs = (nowMs - loc.time).coerceAtLeast(0L)
                MorganLocAudit.d("Tier4 LocationManager ($src) -> HIT accuracy=${loc.accuracy} ageMs=$ageMs")
                chosenLoc = loc
                chosenSource = src
            } else {
                MorganLocAudit.d("Tier4 LocationManager -> NULL/STALE (candidates=${candidates.size})")
            }
        }

        val resolved = chosenLoc
        if (resolved == null || !isValidCoordinate(resolved.latitude, resolved.longitude)) {
            return@withContext LocationResult.Unavailable(
                "Could not get a GPS/Wi-Fi fix. Turn on Google Location Accuracy or step near a window and try again."
            )
        }

        val cityOrVillage = reverseGeocodeCityOrVillage(
            context = appCtx,
            latitude = resolved.latitude,
            longitude = resolved.longitude
        )

        val verified = DetectedLocation(
            latitude = resolved.latitude,
            longitude = resolved.longitude,
            cityOrVillage = cityOrVillage,
            updatedAtMs = System.currentTimeMillis(),
            accuracyMeters = if (resolved.hasAccuracy() && resolved.accuracy.isFinite()) resolved.accuracy.toDouble() else 0.0,
            source = chosenSource.ifBlank { SOURCE_FUSED_BALANCED }
        )
        LocationResult.Success(verified)
    }

    /**
     * Compatibility wrapper around [fetchBestFix] for existing callers such as onboarding.
     */
    suspend fun detectExactLocationAndCity(context: Context): Result<DetectedLocation> =
        when (val result = fetchBestFix(context)) {
            is LocationResult.Success -> Result.success(result.location)
            LocationResult.PermissionMissing -> Result.failure(SecurityException("Location permission is not granted."))
            is LocationResult.SettingsResolutionRequired -> Result.failure(
                IllegalStateException("Turn on Google Location Accuracy to detect your location.")
            )
            is LocationResult.LocationServicesOff -> Result.failure(IllegalStateException(result.message))
            is LocationResult.Unavailable -> Result.failure(IllegalStateException(result.reason))
        }

    /**
     * Persists a verified location fix ONLY after [isValidCoordinate] passes.
     * Uses the explicit named Firestore database (`ai-studio-android-morgan-37aecb25-386b-481c-959f-ce91c61aed81`)
     * with `SetOptions.merge()` and never overwrites an existing saved fix on failure.
     */
    suspend fun saveVerifiedLocation(
        context: Context,
        db: FirebaseFirestore? = null,
        uid: String,
        detected: DetectedLocation,
        recordHistory: Boolean = true
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Missing user ID."))
        }
        if (!isValidCoordinate(detected.latitude, detected.longitude)) {
            MorganLocAudit.w("Refusing Firestore write -> invalid coordinate")
            return@withContext Result.failure(IllegalArgumentException("Invalid GPS coordinates rejected."))
        }
        val appCtx = context.applicationContext
        val firestore = db ?: FirebaseProvider.getFirestore(appCtx).getOrElse { err ->
            MorganLocAudit.w("Firestore init failed: ${err.message}")
            return@withContext Result.failure(err)
        }
        val dbName = FirebaseProvider.FIRESTORE_DATABASE_ID
        val path = "users/$cleanUid"
        val cityTrim = detected.cityOrVillage.trim().take(80)
        val safeSource = detected.source.ifBlank { SOURCE_FUSED_BALANCED }.take(32)
        val safeAccuracy = if (detected.accuracyMeters.isFinite() && detected.accuracyMeters >= 0.0) {
            detected.accuracyMeters
        } else {
            0.0
        }

        return@withContext try {
            val userRef = firestore.collection("users").document(cleanUid)
            val privateRef = userRef.collection("private").document("details")

            val userUpdate = mutableMapOf<String, Any>(
                "shareLocationConsent" to true,
                "locationUpdatedAt" to detected.updatedAtMs,
                "location" to mapOf(
                    "lat" to detected.latitude,
                    "lng" to detected.longitude,
                    "accuracyMeters" to safeAccuracy,
                    "source" to safeSource,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (cityTrim.isNotBlank()) {
                userUpdate["city"] = cityTrim
            }
            userRef.set(userUpdate, SetOptions.merge()).await()

            val privateUpdate = mutableMapOf<String, Any>(
                "latitude" to detected.latitude,
                "longitude" to detected.longitude,
                "accuracyMeters" to safeAccuracy,
                "source" to safeSource,
                "locationUpdatedAt" to detected.updatedAtMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cityTrim.isNotBlank()) {
                privateUpdate["city"] = cityTrim
            }
            privateRef.set(privateUpdate, SetOptions.merge()).await()

            if (recordHistory) {
                // Strictly adheres to firestore.rules hasOnly(['latitude','longitude','city','source','recordedAtMs','recordedAt'])
                val entry = hashMapOf<String, Any>(
                    "latitude" to detected.latitude,
                    "longitude" to detected.longitude,
                    "city" to cityTrim,
                    "source" to safeSource,
                    "recordedAtMs" to detected.updatedAtMs,
                    "recordedAt" to FieldValue.serverTimestamp()
                )
                userRef.collection("locations").add(entry).await()
            }

            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putLong("last_ms_$cleanUid", detected.updatedAtMs)
                .putString("last_lat_$cleanUid", detected.latitude.toString())
                .putString("last_lng_$cleanUid", detected.longitude.toString())
                .apply()

            MorganLocAudit.d("Firestore write db=$dbName path=$path source=$safeSource -> SUCCESS")
            Result.success(Unit)
        } catch (e: FirebaseFirestoreException) {
            MorganLocAudit.w("Firestore write db=$dbName path=$path -> FAILURE code=${e.code} msg=${e.message}")
            Result.failure(e)
        } catch (e: Exception) {
            MorganLocAudit.w("Firestore write db=$dbName path=$path -> FAILURE ex=${e.javaClass.simpleName}:${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Explicit opt-in / opt-out toggle handler.
     * Only deletes stored `location` coordinates when the user explicitly turns `shareLocationConsent` OFF.
     */
    suspend fun setShareLocationConsent(
        context: Context,
        db: FirebaseFirestore? = null,
        uid: String,
        enabled: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext Result.failure(IllegalArgumentException("Missing user ID."))
        val firestore = db ?: FirebaseProvider.getFirestore(context.applicationContext).getOrElse {
            return@withContext Result.failure(it)
        }
        val dbName = FirebaseProvider.FIRESTORE_DATABASE_ID
        val path = "users/$cleanUid"
        return@withContext try {
            val userRef = firestore.collection("users").document(cleanUid)
            if (enabled) {
                userRef.set(mapOf("shareLocationConsent" to true), SetOptions.merge()).await()
            } else {
                userRef.set(
                    mapOf(
                        "shareLocationConsent" to false,
                        "location" to FieldValue.delete(),
                        "latitude" to FieldValue.delete(),
                        "longitude" to FieldValue.delete()
                    ),
                    SetOptions.merge()
                ).await()
                runCatching {
                    userRef.collection("private").document("details").set(
                        mapOf(
                            "latitude" to FieldValue.delete(),
                            "longitude" to FieldValue.delete(),
                            "accuracyMeters" to FieldValue.delete(),
                            "source" to FieldValue.delete()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            }
            MorganLocAudit.d("Consent update db=$dbName path=$path consent=$enabled -> SUCCESS")
            Result.success(Unit)
        } catch (e: Exception) {
            MorganLocAudit.w("Consent update db=$dbName path=$path -> FAILURE ex=${e.javaClass.simpleName}:${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Strictly foreground-only sync that runs ONLY when:
     * 1. The user explicitly opted in (`shareLocationConsent == true`, default `false`).
     * 2. Android runtime location permission (fine or coarse) is granted.
     * Throttled to once every 15 minutes unless the device moved ~550m+.
     * Never overwrites existing saved coordinates if the refresh fails or times out.
     */
    suspend fun syncForegroundLocationIfPermitted(
        context: Context,
        db: FirebaseFirestore,
        uid: String
    ) = withContext(Dispatchers.IO) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return@withContext
        val appCtx = context.applicationContext
        if (!hasAnyLocationPermission(appCtx)) {
            MorganLocAudit.d("syncForeground skipped -> permission not granted")
            return@withContext
        }

        // Explicit opt-in privacy gate (default false)
        val consented = runCatching {
            db.collection("users").document(cleanUid).get().await()
                .getBoolean("shareLocationConsent") == true
        }.getOrDefault(false)
        if (!consented) {
            MorganLocAudit.d("syncForeground skipped -> shareLocationConsent != true")
            return@withContext
        }

        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSyncMs = prefs.getLong("last_ms_$cleanUid", 0L)
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastSyncMs < MIN_SYNC_INTERVAL_MS) {
            MorganLocAudit.d("syncForeground skipped -> throttled")
            return@withContext
        }

        val fixResult = fetchBestFix(appCtx)
        val detected = (fixResult as? LocationResult.Success)?.location ?: return@withContext
        val lastLat = prefs.getString("last_lat_$cleanUid", null)?.toDoubleOrNull()
        val lastLng = prefs.getString("last_lng_$cleanUid", null)?.toDoubleOrNull()
        val movedEnough = !isValidCoordinate(lastLat, lastLng) ||
            abs(detected.latitude - lastLat!!) >= MIN_COORD_DELTA_DEG ||
            abs(detected.longitude - lastLng!!) >= MIN_COORD_DELTA_DEG

        saveVerifiedLocation(
            context = appCtx,
            db = db,
            uid = cleanUid,
            detected = detected,
            recordHistory = movedEnough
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
