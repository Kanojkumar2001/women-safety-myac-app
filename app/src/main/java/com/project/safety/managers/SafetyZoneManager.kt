package com.project.safety.managers

import android.content.Context
import android.location.Location
import com.google.firebase.firestore.FirebaseFirestore
import com.project.safety.models.SafetyZone
import com.project.safety.utils.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class SafetyZoneManager(private val context: Context) {
    private val db = FirebaseFirestore.getInstance()
    
    suspend fun getSafetyZones(lat: Double, lng: Double, radius: Double = 1000.0): List<SafetyZone> {
        return withContext(Dispatchers.IO) {
            // Query Firestore for safety zones near the given location
            // Using a simple bounding box query for demonstration
            // In production, you might want to use geohashes or other geo-query techniques
            val minLat = lat - 0.01 // Rough approximation for 1km
            val maxLat = lat + 0.01
            val minLng = lng - 0.01
            val maxLng = lng + 0.01
            
            db.collection(Constants.COLLECTION_SAFETY_ZONES)
                .whereGreaterThanOrEqualTo("centerLat", minLat)
                .whereLessThanOrEqualTo("centerLat", maxLat)
                .whereGreaterThanOrEqualTo("centerLng", minLng)
                .whereLessThanOrEqualTo("centerLng", maxLng)
                .get()
                .await()
                .toObjects(SafetyZone::class.java)
        }
    }
    
    suspend fun isUserInHighRiskArea(location: Location): Boolean {
        val zones = getSafetyZones(location.latitude, location.longitude)
        return zones.any { it.riskLevel == com.project.safety.models.RiskLevel.HIGH_ALERT }
    }
    
    fun calculateDistance(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, results)
        return results[0].toDouble()
    }
}