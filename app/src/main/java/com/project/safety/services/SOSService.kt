package com.project.safety.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.project.safety.MainActivity
import com.project.safety.R
import com.project.safety.utils.Constants
import com.project.safety.utils.SharedPrefManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * SOSService — central emergency coordinator.
 *
 * When SOS is triggered it:
 *  1. Logs the emergency event to Firestore
 *  2. Starts EmergencyRecordingService → records audio + uploads to Firebase Storage
 *  3. Starts LocationTrackingService   → continuous GPS updates
 *  4. Sends network-aware SMS via NetworkAwareSmsService (online OR offline)
 *  5. Makes an emergency call to the primary contact
 */
class SOSService : Service() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var sharedPref: SharedPrefManager
    private lateinit var notificationManager: NotificationManager
    private lateinit var db: FirebaseFirestore

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sharedPref = SharedPrefManager.getInstance(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        db = FirebaseFirestore.getInstance()
        createNotificationChannel()
        startForegroundNotification()
        
        // Listen for signal restoration
        registerReceiver(airplaneModeReceiver, android.content.IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED))
    }

    private val airplaneModeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val isAirplaneMode = android.provider.Settings.Global.getInt(
                contentResolver, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0
            if (!isAirplaneMode) {
                val pending = sharedPref.getPendingSms()
                if (pending != null) {
                    NetworkAwareSmsService.sendRawSmsToAll(this@SOSService, pending)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Constants.ACTION_START_SOS -> startSOSProcedure()
            Constants.ACTION_STOP_SOS  -> { stopSOSProcedure(); stopSelf() }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopSOSProcedure()
        try { unregisterReceiver(airplaneModeReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    // ──────────────────────────────────────────────────────────────────────────
    // SOS flow
    // ──────────────────────────────────────────────────────────────────────────

    private fun startSOSProcedure() {
        sharedPref.setSOSActive(true)

        // 1. Log emergency to Firestore
        logEmergencyToFirestore()

        // 2. Auto-record audio + upload to Firebase Storage
        startEmergencyRecordingService()

        // 3. Continuous GPS tracking
        startLocationTrackingService()

        // 4. Network-aware alert (SMS works even offline)
        sendNetworkAwareSms()

        // 5. Call primary emergency contact
        makeEmergencyCall()
    }

    private fun stopSOSProcedure() {
        sharedPref.setSOSActive(false)

        // Tell EmergencyRecordingService to stop and finalise upload
        val stopIntent = Intent(this, EmergencyRecordingService::class.java).apply {
            action = EmergencyRecordingService.ACTION_STOP_RECORDING
        }
        startService(stopIntent)

        stopForeground(true)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Step implementations
    // ──────────────────────────────────────────────────────────────────────────

    private fun logEmergencyToFirestore() {
        CoroutineScope(Dispatchers.IO).launch {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                val locationStr = if (location != null)
                    "${location.latitude},${location.longitude}" else "unknown"
                val timestamp = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
                    .format(Date())

                db.collection(Constants.COLLECTION_EMERGENCIES)
                    .add(hashMapOf(
                        "type"      to "SOS",
                        "location"  to locationStr,
                        "timestamp" to timestamp,
                        "status"    to "active"
                    ))
                    .addOnSuccessListener { ref ->
                        sharedPref.setCurrentEmergencyId(ref.id)
                    }
            }
        }
    }

    private fun startEmergencyRecordingService() {
        val intent = Intent(this, EmergencyRecordingService::class.java).apply {
            action = EmergencyRecordingService.ACTION_START_RECORDING
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }

    private fun startLocationTrackingService() {
        val intent = Intent(this, LocationTrackingService::class.java).apply {
            action = Constants.ACTION_START_TRACKING
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }

    /** Sends SMS via NetworkAwareSmsService – works with OR without internet */
    private fun sendNetworkAwareSms() {
        fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
                dispatchSms(location?.latitude ?: 0.0, location?.longitude ?: 0.0)
            }
            .addOnFailureListener {
                dispatchSms(0.0, 0.0)   // Send without coordinates as fallback
            }
    }

    private fun dispatchSms(lat: Double, lng: Double) {
        NetworkAwareSmsService.sendEmergencyAlert(
            context  = this,
            contacts = sharedPref.getEmergencyContacts(),
            lat      = lat,
            lng      = lng,
            address  = "",
            audioUrl = null,            // URL will be sent separately once upload completes
            userId   = sharedPref.getFirebaseUserId() ?: "anonymous"
        )
    }

    private fun makeEmergencyCall() {
        val contacts = sharedPref.getEmergencyContacts()
        if (contacts.isNotEmpty()) {
            val primary = contacts.firstOrNull { it.isPrimary } ?: contacts[0]
            val intent = Intent(Intent.ACTION_CALL).apply {
                data  = android.net.Uri.parse("tel:${primary.number}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            try { startActivity(intent) } catch (_: Exception) {}
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Notification (foreground)
    // ──────────────────────────────────────────────────────────────────────────

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                Constants.SOS_CHANNEL_ID,
                "SOS Emergency",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Emergency SOS alerts"
                setSound(null, null)
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundNotification() {
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, Constants.SOS_CHANNEL_ID)
            .setContentTitle("🚨 SOS ACTIVE")
            .setContentText("Emergency mode is ON. Help is on the way.")
            .setSmallIcon(R.drawable.ic_sos)
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                Constants.SOS_NOTIFICATION_ID, 
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(Constants.SOS_NOTIFICATION_ID, notification)
        }
    }
}
