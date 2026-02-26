package com.project.safety

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.telephony.SmsManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.project.safety.databinding.ActivityOfflineSosBinding
import com.project.safety.utils.SharedPrefManager

class OfflineSOSActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOfflineSosBinding
    private lateinit var sharedPref: SharedPrefManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOfflineSosBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sharedPref = SharedPrefManager.getInstance(this)

        binding.btnSendSmsSos.setOnClickListener {
            sendOfflineSmsSos()
        }
    }

    private fun sendOfflineSmsSos() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.SEND_SMS), 102)
            return
        }

        val contacts = sharedPref.getEmergencyContacts()
        if (contacts.isEmpty()) {
            Toast.makeText(this, "No emergency contacts found", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val smsManager = SmsManager.getDefault()
            val message = "🚨 EMERGENCY! I need help. My last known location is being tracked. (Offline SOS triggered)"
            
            for (contact in contacts) {
                smsManager.sendTextMessage(contact.number, null, message, null, null)
            }
            
            Toast.makeText(this, "SOS SMS sent to ${contacts.size} contacts", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to send SMS: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
