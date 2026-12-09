package id.lumentrail.game.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import id.lumentrail.game.domain.Geo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Fix(val geo: Geo, val accuracy: Float, val time: Long = SystemClock.elapsedRealtime())

/**
 * Foreground-only location. Start/stop it with the map screen; coordinates are never stored.
 * Falls back to the platform provider when Play services is missing.
 */
class LocationTracker(context: Context) {
    private val app = context.applicationContext
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(app) }
    private val system = app.getSystemService(LocationManager::class.java)
    private val mutableFix = MutableStateFlow<Fix?>(null)
    val fix: StateFlow<Fix?> = mutableFix
    private var active = false
    private var platform = false

    fun hasPermission() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED }

    private fun accept(location: Location) {
        if (!active || !location.latitude.isFinite() || !location.longitude.isFinite()) return
        val ageMs = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L
        if (ageMs > 60_000L) return
        mutableFix.value = Fix(Geo(location.latitude, location.longitude), location.accuracy)
    }

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) { result.lastLocation?.let(::accept) }
    }
    private val platformListener = object : LocationListener {
        override fun onLocationChanged(location: Location) = accept(location)
        override fun onProviderDisabled(provider: String) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        @Deprecated("Legacy callback")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (active || !hasPermission()) return
        active = true
        try {
            if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(app) != ConnectionResult.SUCCESS) {
                startPlatform(); return
            }
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3_000L)
                .setMinUpdateIntervalMillis(1_500L).setWaitForAccurateLocation(false).build()
            fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { if (active) startPlatform() }
                .addOnSuccessListener { if (!active) fused.removeLocationUpdates(callback) }
            fused.lastLocation.addOnSuccessListener { it?.let(::accept) }
        } catch (_: SecurityException) {
            active = false
        } catch (_: Exception) {
            startPlatform()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startPlatform() {
        if (!active || !hasPermission()) return
        runCatching {
            platform = true
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { system.isProviderEnabled(it) }
                .forEach { system.requestLocationUpdates(it, 3_000L, 0f, platformListener, Looper.getMainLooper()) }
        }
    }

    fun stop() {
        active = false
        if (platform) runCatching { system.removeUpdates(platformListener) }
        runCatching { fused.removeLocationUpdates(callback) }
        platform = false
    }
}
