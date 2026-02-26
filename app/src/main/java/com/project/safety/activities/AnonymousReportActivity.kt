package com.project.safety.activities

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.firestore.FirebaseFirestore
import com.project.safety.databinding.ActivityAnonymousReportBinding
import com.project.safety.models.IncidentReport
import com.project.safety.R
import com.project.safety.utils.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AnonymousReportActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAnonymousReportBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var db: FirebaseFirestore
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAnonymousReportBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        db = FirebaseFirestore.getInstance()
        
        setupSpinner()
        setupClickListeners()
    }
    
    private fun setupSpinner() {
        val incidentTypes = resources.getStringArray(R.array.incident_types)
        val adapter = android.widget.ArrayAdapter(
            this,
            R.layout.spinner_item,
            incidentTypes
        )
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        binding.spIncidentType.adapter = adapter
    }
    
    private fun setupClickListeners() {
        binding.btnSubmitReport.setOnClickListener {
            submitAnonymousReport()
        }
    }
    
    private fun submitAnonymousReport() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                Constants.LOCATION_REQUEST_CODE
            )
            return
        }
        
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            location?.let {
                val incidentType = binding.spIncidentType.selectedItem.toString()
                val description = binding.etDescription.text.toString().trim()
                
                if (description.isEmpty()) {
                    Toast.makeText(this, "Please provide a description", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }
                
                val incidentReport = IncidentReport(
                    type = incidentType,
                    description = description,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    isAnonymous = true,
                    timestamp = System.currentTimeMillis()
                )
                
                saveIncidentToFirestore(incidentReport)
            }
        }
    }
    
    private fun saveIncidentToFirestore(incidentReport: IncidentReport) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.collection(Constants.COLLECTION_INCIDENTS)
                    .add(incidentReport)
                    .addOnSuccessListener {
                        runOnUiThread {
                            Toast.makeText(this@AnonymousReportActivity, "Incident reported anonymously", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    }
                    .addOnFailureListener { exception ->
                        runOnUiThread {
                            Toast.makeText(this@AnonymousReportActivity, "Failed to submit report: ${exception.message}", Toast.LENGTH_LONG).show()
                        }
                    }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this@AnonymousReportActivity, "Error submitting report: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}