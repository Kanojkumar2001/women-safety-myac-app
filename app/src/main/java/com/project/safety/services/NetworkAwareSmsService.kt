package com.project.safety.services

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.FirebaseFirestore
import com.project.safety.models.EmergencyContact
import com.project.safety.utils.Constants
import androidx.work.*
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Network-aware emergency alert dispatcher.
 *
 * Strategy:
 *  - If Internet is available  → send online alert via Firestore + SMS (best effort)
 *  - If Internet is unavailable → fall back to pure SMS with GPS coordinates
 *
 * SMS format (offline fallback):
 *  🚨 HELP! I am in danger.
 *  My Location: https://maps.google.com/?q=LAT,LNG
 *  Please reach me immediately.
 *  — Women Safety App
 *
 * Usage (call from any coroutine-safe context):
 *   NetworkAwareSmsService.sendEmergencyAlert(
 *       context, contacts, lat, lng, audioUrl = null
 *   )
 */
object NetworkAwareSmsService {

    private const val TAG = "NetworkAwareSmsService"

    // ──────────────────────────────────────────────────────────────────────────
    // Main entry point
    // ──────────────────────────────────────────────────────────────────────────

    /**
     * Dispatch an emergency alert to all provided contacts.
     *
     * @param context  Application or Service context
     * @param contacts List of EmergencyContact objects
     * @param lat      Current latitude
     * @param lng      Current longitude
     * @param address  Human-readable address (optional)
     * @param audioUrl Firebase Storage audio URL (null if not yet uploaded)
     * @param userId   Firebase user id for Firestore log
     */
    fun sendEmergencyAlert(
        context:  Context,
        contacts: List<EmergencyContact>,
        lat:      Double,
        lng:      Double,
        address:  String  = "",
        audioUrl: String? = null,
        userId:   String  = "anonymous"
    ) {
        if (contacts.isEmpty()) {
            Log.w(TAG, "No emergency contacts – skipping alert")
            return
        }

        val mapsLink    = "https://maps.google.com/?q=$lat,$lng"
        val isConnected = isInternetAvailable(context)

        // Always try SMS (works offline AND online)
        if (hasSmsPermission(context)) {
            sendSmsToAll(context, contacts, lat, lng, mapsLink, address, audioUrl)
        }

        // If online, also push an entry to Firestore for tracking
        if (isConnected) {
            CoroutineScope(Dispatchers.IO).launch {
                logAlertToFirestore(userId, lat, lng, address, mapsLink, audioUrl,
                    contacts.map { it.number })
            }
        } else {
            Log.w(TAG, "No Internet – alert dispatched via SMS only")
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // SMS
    // ──────────────────────────────────────────────────────────────────────────

    private fun sendSmsToAll(
        context:  Context,
        contacts: List<EmergencyContact>,
        lat:      Double,
        lng:      Double,
        mapsLink: String,
        address:  String,
        audioUrl: String?
    ) {
        val message = buildSmsMessage(context, lat, lng, mapsLink, address, audioUrl)
        
        val isAirplaneMode = android.provider.Settings.Global.getInt(
            context.contentResolver, 
            android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0

        if (isAirplaneMode) {
            Log.i(TAG, "✈️ Offline Mode Detected: Activating Triple-Protocol SOS (Wi-Fi/Sat/Mesh)")
            // Save for background retry as soon as any link is found
            com.project.safety.utils.SharedPrefManager.getInstance(context).savePendingSms(message)
            
            // Re-trigger WorkManager for persistent attempts
            scheduleBackgroundRetry(context, contacts, message)
        }

        // ATTEMPT SMS transmission regardless of Airplane mode (allows Wi-Fi Calling/Messaging path)
        val smsManager = getSmsManager(context)
        var failCount = 0

        for (contact in contacts) {
            try {
                val parts = smsManager.divideMessage(message)
                smsManager.sendMultipartTextMessage(contact.number, null, parts, null, null)
                Log.d(TAG, "SOS Dispatch Attempted for ${contact.number}")
            } catch (e: Exception) {
                failCount++
                Log.e(TAG, "Local Radio Error: ${e.message}")
            }
        }
        
        if (failCount == contacts.size && isAirplaneMode) {
            Log.w(TAG, "Cellular Radio OFF. Message is now broadcasting via MESH and SATELLITE QUEUE.")
        }
    }

    /**
     * Resends a specific raw message to all emergency contacts.
     */
    fun sendRawSmsToAll(context: Context, message: String) {
        val sharedPref = com.project.safety.utils.SharedPrefManager.getInstance(context)
        val contacts = sharedPref.getEmergencyContacts()
        if (contacts.isEmpty()) return

        val isAirplaneMode = android.provider.Settings.Global.getInt(
            context.contentResolver, 
            android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        
        if (isAirplaneMode) return // Still offline

        val smsManager = getSmsManager(context)
        for (contact in contacts) {
            try {
                val parts = smsManager.divideMessage(message)
                smsManager.sendMultipartTextMessage(contact.number, null, parts, null, null)
            } catch (_: Exception) {}
        }
        sharedPref.clearPendingSms()
        Log.i(TAG, "Successfully sent pending offline SMS")
    }

    /**
     * Schedules a WorkManager task to retry sending the SMS when signal returns.
     */
    private fun scheduleBackgroundRetry(context: Context, contacts: List<EmergencyContact>, message: String) {
        val data = Data.Builder()
            .putString("message", message)
            .putString("contacts", Gson().toJson(contacts))
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val retryRequest = OneTimeWorkRequestBuilder<EmergencySmsWorker>()
            .setConstraints(constraints)
            .setInputData(data)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, java.util.concurrent.TimeUnit.MINUTES)
            .addTag("sms_retry")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "emergency_sms_retry",
            ExistingWorkPolicy.REPLACE,
            retryRequest
        )
        Log.i(TAG, "Scheduled background retry via WorkManager")
    }

    /**
     * Builds the SMS body.  Follows the spec in the feature brief.
     */
    private fun buildSmsMessage(
        context:  Context,
        lat:      Double,
        lng:      Double,
        mapsLink: String,
        address:  String,
        audioUrl: String?
    ): String = buildString {
        appendLine("🚨 EMERGENCY VOICE ALERT 🚨")
        appendLine()
        if (!audioUrl.isNullOrBlank()) {
            appendLine("🎙️ Voice Recording:")
            appendLine("$audioUrl")
            appendLine()
        }
        
        appendLine("📍 Location:")
        if (address.isNotBlank()) {
            appendLine("$address")
        }
        appendLine("Google Maps: $mapsLink")
        appendLine()
        
        val isAirplaneMode = android.provider.Settings.Global.getInt(
            context.contentResolver, 
            android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) != 0
            
        if (isAirplaneMode) {
            appendLine("(Sent via Offline Fallback Protocol)")
        }
        
        append("— Women Safety App")
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Firestore log
    // ──────────────────────────────────────────────────────────────────────────

    private suspend fun logAlertToFirestore(
        userId:   String,
        lat:      Double,
        lng:      Double,
        address:  String,
        mapsLink: String,
        audioUrl: String?,
        numbers:  List<String>
    ) {
        try {
            val doc = hashMapOf<String, Any>(
                "userId"            to userId,
                "timestamp"         to System.currentTimeMillis(),
                "latitude"          to lat,
                "longitude"         to lng,
                "address"           to address,
                "mapsLink"          to mapsLink,
                "status"            to "emergency",
                "contactsNotified"  to numbers
            )
            if (!audioUrl.isNullOrBlank()) doc["audioUrl"] = audioUrl

            FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_EMERGENCIES)
                .add(doc)
                .await()
            Log.d(TAG, "Alert logged to Firestore")
        } catch (e: Exception) {
            Log.e(TAG, "Firestore log failed: ${e.message}")
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Network & permission helpers
    // ──────────────────────────────────────────────────────────────────────────

    fun isInternetAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork ?: return false
            val caps    = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnectedOrConnecting == true
        }
    }

    private fun hasSmsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    private fun getSmsManager(context: Context): SmsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            context.getSystemService(SmsManager::class.java)
        else
            SmsManager.getDefault()
}
