package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class CapturedGpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val provider: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

sealed interface GeofenceCheckResult {
    data class Verified(val distanceMeters: Double, val radiusMeters: Double) : GeofenceCheckResult
    data class OutsideGeofence(val distanceMeters: Double, val radiusMeters: Double) : GeofenceCheckResult
    data object DoctorLocationMissing : GeofenceCheckResult
    data class PoorAccuracy(val accuracyMeters: Double, val maxAcceptableMeters: Double) : GeofenceCheckResult
}

object GpsLocationHelper {
    const val DEFAULT_GEOFENCE_RADIUS_METERS = 200.0
    const val MAX_ACCEPTABLE_ACCURACY_METERS = 120.0

    /**
     * Haversine great-circle distance between two GPS coordinates in meters.
     */
    fun haversineDistanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Double {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2.0).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2.0).pow(2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return earthRadiusMeters * c
    }

    fun hasValidCoordinates(lat: Double, lng: Double): Boolean =
        lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)

    fun evaluateGeofence(
        fix: CapturedGpsFix,
        doctorLat: Double,
        doctorLng: Double,
        geofenceRadiusMeters: Double = DEFAULT_GEOFENCE_RADIUS_METERS,
        maxAccuracyMeters: Double = MAX_ACCEPTABLE_ACCURACY_METERS
    ): GeofenceCheckResult {
        if (fix.accuracyMeters > maxAccuracyMeters) {
            return GeofenceCheckResult.PoorAccuracy(fix.accuracyMeters, maxAccuracyMeters)
        }
        if (!hasValidCoordinates(doctorLat, doctorLng)) {
            return GeofenceCheckResult.DoctorLocationMissing
        }
        val dist = haversineDistanceMeters(fix.latitude, fix.longitude, doctorLat, doctorLng)
        return if (dist <= geofenceRadiusMeters.coerceAtLeast(10.0)) {
            GeofenceCheckResult.Verified(dist, geofenceRadiusMeters)
        } else {
            GeofenceCheckResult.OutsideGeofence(dist, geofenceRadiusMeters)
        }
    }

    /**
     * Fetches the current foreground GPS location using FusedLocationProviderClient with
     * LocationManager fallback. Caller MUST hold runtime location permission.
     */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Result<CapturedGpsFix> = runCatching {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        val fusedLocation: Location? = runCatching {
            fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
        }.getOrNull() ?: runCatching {
            fused.lastLocation.await()
        }.getOrNull()

        if (fusedLocation != null) {
            return@runCatching CapturedGpsFix(
                latitude = fusedLocation.latitude,
                longitude = fusedLocation.longitude,
                accuracyMeters = fusedLocation.accuracy.toDouble(),
                provider = fusedLocation.provider ?: "fused",
                timestampMillis = fusedLocation.time.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: throw IllegalStateException("Location services are unavailable on this device.")
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        val bestLast = providers
            .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
            .minByOrNull { it.accuracy }
            ?: throw IllegalStateException("Could not acquire GPS fix. Turn on device Location and move outdoors.")

        CapturedGpsFix(
            latitude = bestLast.latitude,
            longitude = bestLast.longitude,
            accuracyMeters = bestLast.accuracy.toDouble(),
            provider = bestLast.provider ?: "location_manager",
            timestampMillis = bestLast.time.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
    }
}
