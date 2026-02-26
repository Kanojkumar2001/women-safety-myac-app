package com.project.safety.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.firestore.FirebaseFirestore
import com.project.safety.R
import com.project.safety.models.EmergencyRecording
import android.util.Base64
import java.io.FileInputStream
import java.io.BufferedInputStream
import com.project.safety.utils.Constants
import com.project.safety.utils.SharedPrefManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Foreground service that handles the full emergency evidence pipeline:
 *
 *  1. Starts audio recording via MediaRecorder
 *  2. Fetches current GPS location
 *  3. Stops recording after [RECORD_DURATION_MS]
 *  4. Uploads audio to Firebase Storage → emergencies/{userId}/{emergencyId}/{file}
 *  5. Saves metadata document to Firestore → emergencies/{emergencyId}/recordings/{id}
 *  6. Broadcasts the download URL so other components can include it in SMS alerts
 *
 *  Trigger via:
 *    Intent(context, EmergencyRecordingService::class.java).also {
 *        it.action = ACTION_START_RECORDING
 *        context.startForegroundService(it)
 *    }
 */
class EmergencyRecordingService : Service() {

    companion object {
        const val ACTION_START_RECORDING = "action_start_emergency_recording"
        const val ACTION_STOP_RECORDING  = "action_stop_emergency_recording"

        /** Broadcast sent when upload is done; extras: EXTRA_AUDIO_URL */
        const val BROADCAST_UPLOAD_DONE  = "com.project.safety.UPLOAD_DONE"
        const val EXTRA_AUDIO_URL        = "audio_url"
        const val EXTRA_EMERGENCY_ID     = "emergency_id"

        /** Max recording length in milliseconds (30 seconds default) */
        private const val RECORD_DURATION_MS = 30_000L

        private const val NOTIFICATION_ID = 3001
        private const val CHANNEL_ID      = "channel_emergency_recording"
    }

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var db: FirebaseFirestore
    private lateinit var sharedPref: SharedPrefManager

    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isRecording = false
    private var currentLat = 0.0
    private var currentLng = 0.0
    private var currentAddress = ""
    private val emergencyId = UUID.randomUUID().toString()

    // ──────────────────────────────────────────────────────────────────────────
    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        db         = FirebaseFirestore.getInstance()
        sharedPref = SharedPrefManager.getInstance(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_RECORDING -> startEmergencyRecording()
            ACTION_STOP_RECORDING  -> stopAndUploadRecording()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        safeStopRecorder()
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Recording lifecycle
    // ──────────────────────────────────────────────────────────────────────────

    private fun startEmergencyRecording() {
        if (isRecording) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID, 
                buildNotification("🎙️ Recording emergency audio…"),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or 
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification("🎙️ Recording emergency audio…"))
        }

        CoroutineScope(Dispatchers.Main).launch {
            fetchLocation()
            beginRecording()

            // Auto-stop and upload after RECORD_DURATION_MS
            kotlinx.coroutines.delay(RECORD_DURATION_MS)
            if (isRecording) stopAndUploadRecording()
        }
    }

    private fun beginRecording() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) return

        try {
            outputFile = File(externalCacheDir, "emergency_${System.currentTimeMillis()}.mp3")

            @Suppress("DEPRECATION")
            mediaRecorder = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                MediaRecorder(this) else MediaRecorder()).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(96000)
                setOutputFile(outputFile!!.absolutePath)
                prepare()
                start()
            }

            isRecording = true
            updateNotification("🎙️ Emergency recording in progress…")
            sharedPref.setRecordingPath(outputFile!!.absolutePath)
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }
    }

    private fun stopAndUploadRecording() {
        safeStopRecorder()
        updateNotification("☁️ Uploading to secure storage…")
        CoroutineScope(Dispatchers.IO).launch {
            uploadToFirebase()
        }
    }

    private fun safeStopRecorder() {
        try {
            if (isRecording) {
                mediaRecorder?.stop()
                mediaRecorder?.release()
                mediaRecorder = null
                isRecording = false
            }
        } catch (_: Exception) {}
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Location
    // ──────────────────────────────────────────────────────────────────────────

    private suspend fun fetchLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return
        try {
            val cts      = CancellationTokenSource()
            val location = fusedLocationClient
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            location?.let {
                currentLat = it.latitude
                currentLng = it.longitude
                currentAddress = reverseGeocode(it)
            }
        } catch (_: Exception) {}
    }

    private fun reverseGeocode(location: Location): String {
        return try {
            val geocoder = Geocoder(this)
            @Suppress("DEPRECATION")
            val addresses: List<Address>? = geocoder.getFromLocation(
                location.latitude, location.longitude, 1)
            if (!addresses.isNullOrEmpty()) {
                val a = addresses[0]
                listOfNotNull(a.featureName, a.locality, a.adminArea, a.countryName)
                    .joinToString(", ")
            } else {
                "Lat: ${location.latitude}, Lng: ${location.longitude}"
            }
        } catch (_: Exception) {
            "Lat: ${location.latitude}, Lng: ${location.longitude}"
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Firebase upload
    // ──────────────────────────────────────────────────────────────────────────

    private suspend fun uploadToFirebase() {
        val file = outputFile ?: run { stopSelf(); return }
        if (!file.exists()) { stopSelf(); return }

        val userId = sharedPref.getFirebaseUserId() ?: "anonymous"

        try {
            // Convert audio to Base64 (Bypasses the need for Firebase Storage Upgrade)
            val audioBase64 = withContext(Dispatchers.IO) {
                val bytes = file.readBytes()
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            }

            // Save metadata and audio string to Firestore
            val recording = EmergencyRecording(
                userId         = userId,
                emergencyId    = emergencyId,
                latitude       = currentLat,
                longitude      = currentLng,
                address        = currentAddress,
                audioUrl       = "base64://$emergencyId", // Placeholder or indicator
                mapsLink       = "https://maps.google.com/?q=$currentLat,$currentLng",
                durationSeconds = (RECORD_DURATION_MS / 1000).toInt(),
                status         = "emergency",
                isUploaded     = true
            )

            val finalData = recording.toMap().toMutableMap()
            finalData["audioData"] = audioBase64 // Storing the actual audio content here

            db.collection(Constants.COLLECTION_EMERGENCIES)
                .document(emergencyId)
                .set(finalData)
                .await()

            withContext(Dispatchers.Main) {
                sendBroadcast(Intent(BROADCAST_UPLOAD_DONE).apply {
                    putExtra(EXTRA_EMERGENCY_ID, emergencyId)
                })
                updateNotification("✅ Evidence saved to Database")
            }

            file.delete()

        } catch (e: Exception) {
            e.printStackTrace()
            withContext(Dispatchers.Main) {
                updateNotification("⚠️ Storage full – saved locally")
            }
        }

        kotlinx.coroutines.delay(4000)
        stopForeground(true)
        stopSelf()
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Notification helpers
    // ──────────────────────────────────────────────────────────────────────────

    private fun buildNotification(text: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("🚨 Emergency Recording")
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Emergency Recording",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Active SOS audio recording and upload" }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }
}

// Extension to convert EmergencyRecording to a plain Map for Firestore
private fun EmergencyRecording.toMap(): Map<String, Any> = mapOf(
    "userId"          to userId,
    "emergencyId"     to emergencyId,
    "timestamp"       to timestamp,
    "latitude"        to latitude,
    "longitude"       to longitude,
    "address"         to address,
    "audioUrl"        to audioUrl,
    "imageUrl"        to imageUrl,
    "mapsLink"        to mapsLink,
    "durationSeconds" to durationSeconds,
    "status"          to status,
    "isUploaded"      to isUploaded
)
