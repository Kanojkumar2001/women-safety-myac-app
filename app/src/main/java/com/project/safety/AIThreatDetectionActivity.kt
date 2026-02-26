package com.project.safety

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.project.safety.databinding.ActivityAiThreatDetectionBinding

class AIThreatDetectionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAiThreatDetectionBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAiThreatDetectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.switchScream.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                checkPermissionsAndEnable()
            } else {
                Toast.makeText(this, "Scream detection disabled", Toast.LENGTH_SHORT).show()
                binding.tvAiStatus.text = "● AI Monitoring Inactive"
                binding.tvAiStatus.setBackgroundResource(R.drawable.myac_pulse_ring)
                binding.tvAiStatus.backgroundTintList = getColorStateList(android.R.color.darker_gray)
            }
        }
    }

    private fun checkPermissionsAndEnable() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            binding.switchScream.isChecked = false
        } else {
            Toast.makeText(this, "AI Scream Detection Active", Toast.LENGTH_SHORT).show()
            binding.tvAiStatus.text = "● AI Monitoring Active"
            // Re-apply original pill style or similar
        }
    }
}
