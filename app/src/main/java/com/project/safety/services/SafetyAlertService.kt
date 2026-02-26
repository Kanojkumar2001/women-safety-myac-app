package com.project.safety.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.firestore.FirebaseFirestore
import com.project.safety.MainActivity
import com.project.safety.R
import com.project.safety.models.SafePlace
import com.project.safety.models.SafePlaceType
import com.project.safety.models.SafetyZone
import com.project.safety.models.RiskLevel
import com.project.safety.utils.Constants
import com.project.safety.utils.OfflineCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Background service that continuously monitors the user's GPS location and fires
 * targeted push notifications when they enter:
 *  - ⚠️  Dangerous areas (HIGH_ALERT / RISKY safety zones)
 *  - 🏥  Safe places (hospitals, police stations)
 *  - 🚨  Reported suspicious-activity zones
 *
 *  Notifications use separate channels so the user can customise each independently.
 *  A per-zone cooldown prevents repeated alerts for the same place.
 */
class SafetyAlertService : Service() {

    companion object {
        // Notification channels
        const val CHANNEL_DANGER   = "channel_danger_zone"
        const val CHANNEL_SAFE     = "channel_safe_zone"
        const val CHANNEL_SUSPICIOUS = "channel_suspicious_zone"

        // Proximity thresholds in metres
        const val DANGER_RADIUS_M   = 300.0
        const val SAFE_RADIUS_M     = 200.0
        const val SUSPECT_RADIUS_M  = 250.0

        // Cooldown: don't re-alert for the same zone within 10 minutes
        private const val ALERT_COOLDOWN_MS = 10 * 60 * 1000L

        // Notification IDs
        private const val NID_DANGER     = 2001
        private const val NID_SAFE       = 2002
        private const val NID_SUSPICIOUS = 2003
        private const val NID_MONITORING = 2004
    }

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private lateinit var db: FirebaseFirestore

    /** Tracks last-alerted timestamp per zone id to enforce cooldown. */
    private val alertCooldowns = mutableMapOf<String, Long>()

    // ──────────────────────────────────────────────────────────────────────────
    override fun onCreate() {
        super.onCreate()
        db = FirebaseFirestore.getInstance()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        createAllChannels()
        buildLocationCallback()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NID_MONITORING, 
                buildMonitoringNotification(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NID_MONITORING, buildMonitoringNotification())
        }
        startLocationUpdates()
        return START_STICKY
    }

    private fun buildMonitoringNotification() =
        NotificationCompat.Builder(this, Constants.SAFETY_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_location)
            .setContentTitle("Safety Shield Active")
            .setContentText("Monitoring nearby safe places and danger zones...")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Location
    // ──────────────────────────────────────────────────────────────────────────

    private fun buildLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { evaluateLocation(it) }
            }
        }
    }

    private fun startLocationUpdates() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 15_000L)
            .setMinUpdateIntervalMillis(10_000L)
            .build()

        fusedLocationClient.requestLocationUpdates(request, locationCallback, mainLooper)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Core evaluation – runs every location update
    // ──────────────────────────────────────────────────────────────────────────

    private fun evaluateLocation(location: Location) {
        CoroutineScope(Dispatchers.IO).launch {
            checkSafetyZones(location)
            checkSafePlaces(location)
        }
    }

    /** Checks FireStore safety_zones collection for danger / suspicious zones. */
    private suspend fun checkSafetyZones(location: Location) {
        try {
            val delta = 0.015 // ~1.5 km bounding box
            val zones = withContext(Dispatchers.IO) {
                db.collection(Constants.COLLECTION_SAFETY_ZONES)
                    .whereGreaterThanOrEqualTo("centerLat", location.latitude - delta)
                    .whereLessThanOrEqualTo("centerLat", location.latitude + delta)
                    .get().await().toObjects(SafetyZone::class.java)
            }

            for (zone in zones) {
                val dist = distanceBetween(location.latitude, location.longitude,
                    zone.centerLat, zone.centerLng)

                when {
                    zone.riskLevel == RiskLevel.HIGH_ALERT && dist <= DANGER_RADIUS_M -> {
                        val key = "danger_${zone.id}"
                        if (isCooledDown(key)) {
                            notifyDanger(zone)
                            markAlerted(key)
                        }
                    }
                    zone.riskLevel == RiskLevel.RISKY && dist <= SUSPECT_RADIUS_M -> {
                        val key = "suspect_${zone.id}"
                        if (isCooledDown(key)) {
                            notifySuspicious(zone)
                            markAlerted(key)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /** Checks FireStore safe_places collection + offline cache for safe places. */
    private suspend fun checkSafePlaces(location: Location) {
        // First try Firestore, fall back to local cache
        val places = mutableListOf<SafePlace>()
        try {
            val delta = 0.015
            val remote = withContext(Dispatchers.IO) {
                db.collection(Constants.COLLECTION_SAFE_PLACES)
                    .whereGreaterThanOrEqualTo("latitude", location.latitude - delta)
                    .whereLessThanOrEqualTo("latitude", location.latitude + delta)
                    .get().await().toObjects(SafePlace::class.java)
            }
            places.addAll(remote)
        } catch (e: Exception) {
            // Offline – load from local cache
            val cached = OfflineCacheManager.getCachedSafePlaces(this)
            places.addAll(cached)
        }

        for (place in places) {
            val dist = distanceBetween(location.latitude, location.longitude,
                place.latitude, place.longitude)
            if (dist <= SAFE_RADIUS_M) {
                val key = "safe_${place.id}"
                if (isCooledDown(key)) {
                    when (place.type) {
                        SafePlaceType.SUSPICIOUS, SafePlaceType.DANGER -> {
                            notifySuspiciousPlace(place)
                        }
                        else -> notifySafePlace(place)
                    }
                    markAlerted(key)
                }
            }
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Notifications
    // ──────────────────────────────────────────────────────────────────────────

    private fun notifyDanger(zone: SafetyZone) {
        val title = "⚠️ Danger Zone Ahead!"
        val text  = zone.description.ifEmpty {
            "You are near a high-alert area. Stay alert and share your location."
        }
        showNotification(NID_DANGER, CHANNEL_DANGER, title, text, R.drawable.ic_warning)
        vibrate(longArrayOf(0, 500, 200, 500, 200, 500))
    }

    private fun notifySuspicious(zone: SafetyZone) {
        val title = "🚨 Suspicious Activity Reported"
        val text  = zone.description.ifEmpty {
            "Suspicious activity has been reported nearby. Be cautious."
        }
        showNotification(NID_SUSPICIOUS, CHANNEL_SUSPICIOUS, title, text, R.drawable.ic_warning)
        vibrate(longArrayOf(0, 300, 100, 300))
    }

    private fun notifySafePlace(place: SafePlace) {
        val title = "${place.type.emoji} ${place.type.label} Nearby"
        val text  = "${place.locationName} is within ${SAFE_RADIUS_M.toInt()} m. Tap to navigate."
        showNotification(NID_SAFE, CHANNEL_SAFE, title, text, R.drawable.ic_location)
    }

    private fun notifySuspiciousPlace(place: SafePlace) {
        val title = "🚨 ${place.type.label} Reported Here"
        val text  = "${place.locationName} – Reported suspicious activity. Avoid this area."
        showNotification(NID_SUSPICIOUS, CHANNEL_SUSPICIOUS, title, text, R.drawable.ic_warning)
        vibrate(longArrayOf(0, 400, 200, 400))
    }

    private fun showNotification(id: Int, channel: String, title: String, text: String, icon: Int) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pi = PendingIntent.getActivity(this, id, intent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this, channel)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, notification)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Notification channels
    // ──────────────────────────────────────────────────────────────────────────

    private fun createAllChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_DANGER, "Danger Zone Alerts", NotificationManager.IMPORTANCE_HIGH
        ).apply { description = "Alerts when you enter high-risk or crime areas" })

        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_SAFE, "Safe Place Nearby", NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Notifies when hospitals or police stations are close" })

        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_SUSPICIOUS, "Suspicious Activity", NotificationManager.IMPORTANCE_HIGH
        ).apply { description = "Alerts for reported suspicious activity zones" })

        // Keep original channel for compatibility
        nm.createNotificationChannel(NotificationChannel(
            Constants.SAFETY_ALERT_CHANNEL_ID, "Safety Alerts", NotificationManager.IMPORTANCE_HIGH
        ).apply { description = "General safety alerts" })
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Helpers
    // ──────────────────────────────────────────────────────────────────────────

    private fun distanceBetween(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, results)
        return results[0].toDouble()
    }

    private fun isCooledDown(key: String): Boolean {
        val last = alertCooldowns[key] ?: 0L
        return System.currentTimeMillis() - last > ALERT_COOLDOWN_MS
    }

    private fun markAlerted(key: String) {
        alertCooldowns[key] = System.currentTimeMillis()
    }

    @Suppress("DEPRECATION")
    private fun vibrate(pattern: LongArray) {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            vibrator.vibrate(pattern, -1)
        }
    }
}