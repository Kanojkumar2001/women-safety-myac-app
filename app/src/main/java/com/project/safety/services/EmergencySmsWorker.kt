package com.project.safety.services

import android.content.Context
import android.telephony.SmsManager
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.project.safety.models.EmergencyContact

/**
 * Background worker to retry sending SMS when a connection becomes available.
 */
class EmergencySmsWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val message = inputData.getString("message") ?: return Result.failure()
        val contactsJson = inputData.getString("contacts") ?: return Result.failure()
        
        val listType = object : TypeToken<List<EmergencyContact>>() {}.type
        val contacts: List<EmergencyContact> = Gson().fromJson(contactsJson, listType)

        return try {
            val smsManager = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                applicationContext.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            }

            var allSuccess = true
            for (contact in contacts) {
                try {
                    val parts = smsManager.divideMessage(message)
                    smsManager.sendMultipartTextMessage(contact.number, null, parts, null, null)
                    Log.d("SmsWorker", "Successfully resent SMS to ${contact.number}")
                } catch (e: Exception) {
                    allSuccess = false
                    Log.e("SmsWorker", "Failed to resend SMS to ${contact.number}: ${e.message}")
                }
            }

            if (allSuccess) Result.success() else Result.retry()
        } catch (e: Exception) {
            Log.e("SmsWorker", "Worker error: ${e.message}")
            Result.retry()
        }
    }
}
