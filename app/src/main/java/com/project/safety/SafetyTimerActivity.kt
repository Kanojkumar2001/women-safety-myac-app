package com.project.safety

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.project.safety.databinding.ActivitySafetyTimerBinding
import com.project.safety.services.SOSService
import com.project.safety.utils.Constants
import com.project.safety.utils.SharedPrefManager

class SafetyTimerActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySafetyTimerBinding
    private var countDownTimer: CountDownTimer? = null
    private var isTimerRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySafetyTimerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnStartTimer.setOnClickListener {
            if (isTimerRunning) {
                stopTimer()
            } else {
                startTimer()
            }
        }
    }

    private fun startTimer() {
        val durationStr = binding.etTimerDuration.text.toString()
        if (durationStr.isEmpty()) {
            Toast.makeText(this, "Please enter duration", Toast.LENGTH_SHORT).show()
            return
        }

        val minutes = durationStr.toLong()
        val durationMs = minutes * 60 * 1000

        isTimerRunning = true
        binding.btnStartTimer.text = "STOP TIMER & CHECK-IN"
        binding.etTimerDuration.isEnabled = false

        countDownTimer = object : CountDownTimer(durationMs, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val remainingMinutes = millisUntilFinished / 1000 / 60
                val remainingSeconds = (millisUntilFinished / 1000) % 60
                binding.btnStartTimer.text = String.format("CHECK-IN (%02d:%02d)", remainingMinutes, remainingSeconds)
            }

            override fun onFinish() {
                triggerSOS()
                stopTimer()
            }
        }.start()

        Toast.makeText(this, "Safety Timer started for $minutes minutes", Toast.LENGTH_SHORT).show()
    }

    private fun stopTimer() {
        countDownTimer?.cancel()
        countDownTimer = null
        isTimerRunning = false
        binding.btnStartTimer.text = "START SAFETY TIMER"
        binding.etTimerDuration.isEnabled = true
        Toast.makeText(this, "Check-in successful. Timer stopped.", Toast.LENGTH_SHORT).show()
    }

    private fun triggerSOS() {
        val intent = Intent(this, SOSService::class.java)
        intent.action = Constants.ACTION_START_SOS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        Toast.makeText(this, "Timer expired! SOS Triggered!", Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        countDownTimer?.cancel()
    }
}
