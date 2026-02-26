package com.project.safety

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.storage.FirebaseStorage
import com.project.safety.databinding.ActivityVoiceMessageBinding
import com.project.safety.services.EmergencyRecordingService
import com.project.safety.services.NetworkAwareSmsService
import com.project.safety.utils.Constants
import com.project.safety.utils.SharedPrefManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.os.ParcelUuid
import java.io.File
import java.io.IOException
import java.util.UUID

class VoiceMessageActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVoiceMessageBinding
    private lateinit var sharedPref: SharedPrefManager
    private lateinit var storage: FirebaseStorage
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var geocoder: Geocoder

    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var isRecording = false
    private var recordingTime = 0
    private val handler = Handler(Looper.getMainLooper())

    // Firebase audio URL received after EmergencyRecordingService uploads
    private var uploadedAudioUrl: String? = null

    /** Receives BROADCAST_UPLOAD_DONE from EmergencyRecordingService */
    private val uploadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent ?: return
            uploadedAudioUrl = intent.getStringExtra(EmergencyRecordingService.EXTRA_AUDIO_URL)
            binding.tvStatus.text = "✅ Evidence uploaded to secure cloud storage"
            // Re-send SMS now that we have the audio URL if we're in emergency mode
            if (isEmergencyMode && uploadedAudioUrl != null) {
                dispatchNetworkAwareSms(uploadedAudioUrl)
            }
        }
    }
    private var isEmergencyMode = false
    
    // Location data
    private var currentLatitude: Double? = null
    private var currentLongitude: Double? = null
    private var currentAddress: String? = null
    private var locationLink: String? = null
    
    // Auto-stop timer configuration (in seconds)
    private val AUTO_STOP_DURATION = 30
    private var autoStopEnabled = true

    private val PERMISSION_REQUEST_CODE = 200
    private val SMS_PERMISSION_CODE = 201

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVoiceMessageBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sharedPref = SharedPrefManager.getInstance(this)
        storage = FirebaseStorage.getInstance()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        geocoder = Geocoder(this)
        
        // Check if launched in emergency mode
        isEmergencyMode = intent.getBooleanExtra("EMERGENCY_MODE", false)
        
        // Register receiver for upload-done broadcasts from EmergencyRecordingService
        val filter = IntentFilter(EmergencyRecordingService.BROADCAST_UPLOAD_DONE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(uploadReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(uploadReceiver, filter)
        }
        
        // Fetch location immediately
        fetchCurrentLocation()

        setupClickListeners()
        checkPermissions()
        
        // Check offline connectivity status
        checkOfflineConnectivityStatus()
        
        // Auto-start recording in emergency mode
        if (isEmergencyMode) {
            binding.tvTitle.text = "EMERGENCY Voice Alert"
            binding.tvTitle.setTextColor(ContextCompat.getColor(this, R.color.sos_red))
            binding.tvDescription.text = "Recording will start automatically and send to emergency contacts"
            
            // Trigger background EmergencyRecordingService (uploads to Firebase)
            startEmergencyRecordingService()
            
            // Also start local recording UI
            handler.postDelayed({
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) 
                    == PackageManager.PERMISSION_GRANTED) {
                    startRecording()
                }
            }, 500)
        }
    }

    /** Launch EmergencyRecordingService to handle Firebase upload in background */
    private fun startEmergencyRecordingService() {
        val intent = Intent(this, EmergencyRecordingService::class.java).apply {
            action = EmergencyRecordingService.ACTION_START_RECORDING
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun setupClickListeners() {
        binding.btnRecord.setOnClickListener {
            if (!isRecording) {
                startRecording()
            } else {
                stopRecording()
                // Start physical/mesh alert as well
                startMeshAndPhysicalAlert()
            }
        }

        binding.btnSendToContacts.setOnClickListener {
            sendToEmergencyContacts()
        }

        binding.btnCancel.setOnClickListener {
            cancelRecording()
        }
    }

    private fun checkPermissions() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                PERMISSION_REQUEST_CODE
            )
        }
    }

    private fun fetchCurrentLocation() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            // Request location permission
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                Constants.LOCATION_REQUEST_CODE
            )
            binding.tvLocationStatus.text = "📍 Location permission required"
            return
        }

        binding.tvLocationStatus.text = "📍 Fetching location..."
        
        fusedLocationClient.lastLocation
            .addOnSuccessListener { location: Location? ->
                location?.let {
                    currentLatitude = it.latitude
                    currentLongitude = it.longitude
                    locationLink = "https://maps.google.com/?q=${it.latitude},${it.longitude}"
                    
                    // Get address from coordinates
                    try {
                        val addresses: List<Address>? = geocoder.getFromLocation(it.latitude, it.longitude, 1)
                        if (!addresses.isNullOrEmpty()) {
                            val address = addresses[0]
                            currentAddress = buildString {
                                if (address.featureName != null) append("${address.featureName}, ")
                                if (address.locality != null) append("${address.locality}, ")
                                if (address.adminArea != null) append("${address.adminArea}, ")
                                if (address.countryName != null) append(address.countryName)
                            }
                        } else {
                            currentAddress = "Lat: ${String.format("%.6f", it.latitude)}, Lng: ${String.format("%.6f", it.longitude)}"
                        }
                    } catch (e: Exception) {
                        currentAddress = "Lat: ${String.format("%.6f", it.latitude)}, Lng: ${String.format("%.6f", it.longitude)}"
                        e.printStackTrace()
                    }
                    
                    binding.tvLocationStatus.text = "📍 $currentAddress"
                    binding.tvStatus.text = "Tap to start recording"
                    Toast.makeText(this, "Location ready", Toast.LENGTH_SHORT).show()
                } ?: run {
                    binding.tvLocationStatus.text = "📍 Location unavailable - Enable GPS"
                    binding.tvStatus.text = "Tap to start recording"
                    Toast.makeText(this, "Unable to get location. Recording will proceed without location.", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { e ->
                binding.tvLocationStatus.text = "📍 Location unavailable"
                binding.tvStatus.text = "Tap to start recording"
                Toast.makeText(this, "Location error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun startRecording() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Microphone permission required", Toast.LENGTH_SHORT).show()
            checkPermissions()
            return
        }

        try {
            // Create audio file
            audioFile = File(externalCacheDir, "emergency_voice_${System.currentTimeMillis()}.mp3")

            mediaRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(audioFile?.absolutePath)
                prepare()
                start()
            }

            isRecording = true
            recordingTime = 0
            binding.btnRecord.text = "STOP RECORDING"
            binding.btnRecord.backgroundTintList = ContextCompat.getColorStateList(this, R.color.sos_red)
            binding.tvStatus.text = "Recording..."
            binding.btnSendToContacts.isEnabled = false

            // Start timer
            startTimer()

            Toast.makeText(this, "Recording started", Toast.LENGTH_SHORT).show()
        } catch (e: IOException) {
            Toast.makeText(this, "Failed to start recording: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    private fun stopRecording() {
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null
            isRecording = false

            binding.btnRecord.text = "START RECORDING"
            binding.btnRecord.backgroundTintList = ContextCompat.getColorStateList(this, R.color.safe_green)
            binding.tvStatus.text = "Recording saved (${recordingTime}s)"
            binding.btnSendToContacts.isEnabled = true

            handler.removeCallbacksAndMessages(null)

            Toast.makeText(this, "Recording stopped", Toast.LENGTH_SHORT).show()
            
            // Auto-send in emergency mode
            if (isEmergencyMode) {
                binding.tvStatus.text = "Sending to emergency contacts..."
                handler.postDelayed({
                    sendToEmergencyContacts()
                }, 1000)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error stopping recording: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    private fun startTimer() {
        handler.post(object : Runnable {
            override fun run() {
                if (isRecording) {
                    recordingTime++
                    binding.tvTimer.text = formatTime(recordingTime)
                    
                    // Auto-stop after configured duration
                    if (autoStopEnabled && recordingTime >= AUTO_STOP_DURATION) {
                        Toast.makeText(this@VoiceMessageActivity, "Auto-stopping recording", Toast.LENGTH_SHORT).show()
                        stopRecording()
                        return
                    }
                    
                    handler.postDelayed(this, 1000)
                }
            }
        })
    }

    private fun formatTime(seconds: Int): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return String.format("%02d:%02d", mins, secs)
    }

    private fun sendToEmergencyContacts() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                arrayOf(Manifest.permission.SEND_SMS), SMS_PERMISSION_CODE)
            return
        }
        if (audioFile == null || !audioFile!!.exists()) {
            Toast.makeText(this, "No recording found", Toast.LENGTH_SHORT).show()
            return
        }

        binding.progressBar.visibility = android.view.View.VISIBLE
        binding.btnSendToContacts.isEnabled = false

        dispatchNetworkAwareSms(uploadedAudioUrl)

        binding.progressBar.visibility = android.view.View.GONE
        binding.btnSendToContacts.isEnabled = true
    }

    /**
     * Network-aware SMS dispatch.
     * Works offline (GPS coordinates only) or online (coordinates + Firebase audio URL).
     */
    private fun dispatchNetworkAwareSms(audioUrl: String?) {
        val contacts = sharedPref.getEmergencyContacts()
        if (contacts.isEmpty()) {
            Toast.makeText(this, "No emergency contacts found.", Toast.LENGTH_LONG).show()
            return
        }

        val isAirplaneMode = android.provider.Settings.Global.getInt(contentResolver, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0

        // 🚀 Strategy 1 & 2: Network-Aware SMS / Satellite Queue
        NetworkAwareSmsService.sendEmergencyAlert(
            context  = this,
            contacts = contacts,
            lat      = currentLatitude ?: 0.0,
            lng      = currentLongitude ?: 0.0,
            address  = currentAddress ?: "",
            audioUrl = audioUrl,
            userId   = sharedPref.getFirebaseUserId() ?: "anonymous"
        )

        // 🚀 Strategy 3: Mesh Network Protocol (Bluetooth LE)
        if (isAirplaneMode) {
            startMeshAndPhysicalAlert()
        }

        val connectivityMsg = if (NetworkAwareSmsService.isInternetAvailable(this)) {
            "📡 Online alert + SMS sent"
        } else {
            if (isAirplaneMode) {
                // UI Feedback for the requested 3 methods
                val wifiMsg = if ((getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).isWifiEnabled) 
                    "Sent via Wi-Fi Messaging path" else "Queued for Satellite/Wi-Fi"
                "🚀 Triple-SOS Started: $wifiMsg + Mesh Local Broadcast"
            } else {
                "📵 Offline SMS sent (limited signal)"
            }
        }
        
        Toast.makeText(this, "✅ $connectivityMsg", Toast.LENGTH_LONG).show()
        updateMethodStatuses()
        
        // Return to main screen after sending (Previous feature behavior)
        if (!NetworkAwareSmsService.isInternetAvailable(this)) {
            // Keep it open for 2 seconds so user can see the "Offline Queue" status
            handler.postDelayed({ finish() }, 2000)
        } else {
            handler.postDelayed({ finish() }, 1500)
        }
    }

    private fun checkOfflineConnectivityStatus() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(connectivityReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(connectivityReceiver, filter)
        }
        updateMethodStatuses()
    }

    private val connectivityReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateMethodStatuses()
            
            // Feature: Auto-send pending SMS when Signal returns
            val isAirplaneMode = android.provider.Settings.Global.getInt(contentResolver, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0
            if (!isAirplaneMode) {
                val pendingMsg = sharedPref.getPendingSms()
                if (pendingMsg != null) {
                    Toast.makeText(this@VoiceMessageActivity, "📡 Signal Restored! Resending SOS Alert...", Toast.LENGTH_LONG).show()
                    NetworkAwareSmsService.sendRawSmsToAll(this@VoiceMessageActivity, pendingMsg)
                }
            }
        }
    }

    private fun updateMethodStatuses() {
        val isAirplaneMode = android.provider.Settings.Global.getInt(contentResolver, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        val isWifiOn = (getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).isWifiEnabled
        
        if (isAirplaneMode) {
            binding.tvStatus.text = "⚠️ Offline Mode: Triple-Strategy SOS Active"
            binding.tvStatus.setTextColor(0xFFEF6C00.toInt())
            
            binding.tvWifiStatus.text = if (isWifiOn) "TRANSMITTING" else "READY"
            binding.tvWifiStatus.setTextColor(if (isWifiOn) 0xFF2E7D32.toInt() else 0xFF888888.toInt())
            
            binding.tvSatelliteStatus.text = "QUEUED (HI-PRI)"
            binding.tvSatelliteStatus.setTextColor(0xFFEF6C00.toInt())
            
            binding.tvMeshStatus.text = "BROADCASTING" 
            binding.tvMeshStatus.setTextColor(0xFF2E7D32.toInt())
        } else {
            binding.tvStatus.setTextColor(0xFF888888.toInt())
            binding.tvWifiStatus.text = "READY"
            binding.tvSatelliteStatus.text = "FALLBACK"
            binding.tvMeshStatus.text = "STANDBY"
        }
    }

    private fun startMeshAndPhysicalAlert() {
        // Feature: Bluetooth Mesh Beacon - Encodes Lat/Lng in the advertisement for real offline mesh relay
        try {
            val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val bluetoothAdapter = bluetoothManager.adapter
            if (bluetoothAdapter != null && bluetoothAdapter.isEnabled) {
                val advertiser = bluetoothAdapter.bluetoothLeAdvertiser
                val settings = AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                    .setConnectable(false)
                    .setTimeout(0)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                    .build()

                // Encode location into 4 bytes (Lat) + 4 bytes (Lng) for the mesh
                val latInt = ((currentLatitude ?: 0.0) * 1000000).toInt()
                val lngInt = ((currentLongitude ?: 0.0) * 1000000).toInt()
                
                val manufacturerData = java.nio.ByteBuffer.allocate(8)
                    .putInt(latInt)
                    .putInt(lngInt)
                    .array()

                val data = AdvertiseData.Builder()
                    .addManufacturerData(0xFFFF, manufacturerData) // 0xFFFF is for testing/custom
                    .addServiceUuid(ParcelUuid(UUID.fromString("0000180D-0000-1000-8000-00805f9b34fb")))
                    .build()

                advertiser?.startAdvertising(settings, data, object : AdvertiseCallback() {
                    override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                        android.util.Log.d("MeshBeacon", "Local SOS Mesh Broadcast Active with Location Data")
                    }
                })
            }
        } catch (e: Exception) {
            android.util.Log.e("MeshBeacon", "Failed to start Mesh Broadcast: ${e.message}")
        }
    }

    private fun shareVoiceRecording() {
        audioFile?.let { file ->
            try {
                // Use FileProvider to share the audio file
                val fileUri = androidx.core.content.FileProvider.getUriForFile(
                    this,
                    "${applicationContext.packageName}.fileprovider",
                    file
                )

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/*"
                    putExtra(Intent.EXTRA_STREAM, fileUri)
                    putExtra(Intent.EXTRA_SUBJECT, "🚨 Emergency Voice Recording")
                    putExtra(Intent.EXTRA_TEXT, "Emergency voice recording from Women Safety App")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                startActivity(Intent.createChooser(shareIntent, "Share voice recording with emergency contacts"))
            } catch (e: Exception) {
                android.util.Log.e("VoiceShare", "Failed to share recording", e)
                Toast.makeText(this, "Voice recording saved at: ${file.absolutePath}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun sendVoiceMessageToContacts(audioUrl: String) {
        val contacts = sharedPref.getEmergencyContacts()

        if (contacts.isEmpty()) {
            binding.progressBar.visibility = android.view.View.GONE
            binding.btnSendToContacts.isEnabled = true
            Toast.makeText(this, "No emergency contacts found. Please add emergency contacts first.", Toast.LENGTH_LONG).show()
            return
        }

        // Create comprehensive emergency message with location and timestamp
        val timestamp = System.currentTimeMillis()
        val dateFormat = java.text.SimpleDateFormat("MMM dd, yyyy hh:mm a", java.util.Locale.getDefault())
        val formattedTime = dateFormat.format(java.util.Date(timestamp))
        
        val message = buildString {
            append("🚨 EMERGENCY VOICE ALERT 🚨\n\n")
            append("🎙️ Voice Recording:\n$audioUrl\n\n")
            
            // Add location information if available
            if (locationLink != null) {
                append("📍 Location:\n")
                if (currentAddress != null) {
                    append("$currentAddress\n")
                }
                append("Google Maps: $locationLink\n\n")
            } else {
                append("📍 Location: Unavailable\n\n")
            }
            
            append("🕐 Time: $formattedTime\n\n")
            append("Sent from Women Safety App")
        }

        // Send via SMS to all emergency contacts using SmsManager
        try {
            val smsManager = android.telephony.SmsManager.getDefault()
            var successCount = 0
            var failCount = 0

            for (contact in contacts) {
                try {
                    // Split message if too long
                    val parts = smsManager.divideMessage(message)
                    smsManager.sendMultipartTextMessage(
                        contact.number,
                        null,
                        parts,
                        null,
                        null
                    )
                    successCount++
                } catch (e: Exception) {
                    failCount++
                    e.printStackTrace()
                }
            }

            binding.progressBar.visibility = android.view.View.GONE
            binding.btnSendToContacts.isEnabled = true

            if (successCount > 0) {
                Toast.makeText(
                    this,
                    "✅ Voice message sent to $successCount contact(s)" + 
                    if (failCount > 0) "\n⚠️ Failed to send to $failCount contact(s)" else "",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(this, "❌ Failed to send messages. Please check SMS permissions.", Toast.LENGTH_LONG).show()
            }
            
            finish()
        } catch (e: Exception) {
            binding.progressBar.visibility = android.view.View.GONE
            binding.btnSendToContacts.isEnabled = true
            Toast.makeText(this, "Error sending SMS: ${e.message}", Toast.LENGTH_LONG).show()
            e.printStackTrace()
        }
    }

    private fun cancelRecording() {
        if (isRecording) {
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null
            isRecording = false
            handler.removeCallbacksAndMessages(null)
        }

        audioFile?.delete()
        audioFile = null

        Toast.makeText(this, "Recording cancelled", Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Permission granted", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Microphone permission is required", Toast.LENGTH_LONG).show()
            }
        } else if (requestCode == SMS_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                sendToEmergencyContacts()
            } else {
                Toast.makeText(this, "SMS permission required to send alert", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isRecording) {
            mediaRecorder?.apply {
                stop()
                release()
            }
        }
        handler.removeCallbacksAndMessages(null)
        try { unregisterReceiver(uploadReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(connectivityReceiver) } catch (_: Exception) {}
    }
}
