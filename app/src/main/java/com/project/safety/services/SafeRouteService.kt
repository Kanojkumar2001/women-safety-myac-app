package com.project.safety.services

import android.content.Context
import android.location.Location
import com.google.android.gms.maps.model.LatLng
import com.google.firebase.firestore.FirebaseFirestore
import com.project.safety.models.SafeRoute
import com.project.safety.models.RoutePoint
import com.project.safety.utils.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class SafeRouteService(private val context: Context) {
    private val db = FirebaseFirestore.getInstance()
    private val safetyZoneManager = com.project.safety.managers.SafetyZoneManager(context)
    
    suspend fun calculateSafeRoute(start: LatLng, destination: LatLng): SafeRoute {
        return withContext(Dispatchers.IO) {
            // Calculate route using Google Directions API with safety factors
            // This is a simplified version - in practice, you'd use Google Directions API
            val routePoints = calculateRoutePoints(start, destination)
            val safetyEnhancedPoints = enhanceRouteWithSafetyData(routePoints)
            
            SafeRoute(
                name = "Safe Route",
                routePoints = safetyEnhancedPoints,
                safetyScore = calculateSafetyScore(safetyEnhancedPoints),
                estimatedTime = estimateTravelTime(safetyEnhancedPoints),
                distance = calculateTotalDistance(safetyEnhancedPoints)
            )
        }
    }
    
    private fun calculateRoutePoints(start: LatLng, destination: LatLng): List<RoutePoint> {
        // Simplified route calculation - in reality, use Google Directions API
        val points = mutableListOf<RoutePoint>()
        val steps = 10 // Divide route into 10 steps
        
        for (i in 0..steps) {
            val fraction = i.toDouble() / steps
            val lat = start.latitude + (destination.latitude - start.latitude) * fraction
            val lng = start.longitude + (destination.longitude - start.longitude) * fraction
            
            points.add(RoutePoint(lat, lng))
        }
        
        return points
    }
    
    private suspend fun enhanceRouteWithSafetyData(points: List<RoutePoint>): List<RoutePoint> {
        val enhancedPoints = mutableListOf<RoutePoint>()
        
        for (point in points) {
            val safetyFeatures = getSafetyFeaturesAround(point.latitude, point.longitude)
            val hazards = getHazardsAround(point.latitude, point.longitude)
            val safetyRating = calculatePointSafetyRating(safetyFeatures, hazards)
            
            enhancedPoints.add(
                RoutePoint(
                    latitude = point.latitude,
                    longitude = point.longitude,
                    safetyRating = safetyRating,
                    features = safetyFeatures
                )
            )
        }
        
        return enhancedPoints
    }
    
    private suspend fun getSafetyFeaturesAround(lat: Double, lng: Double): List<com.project.safety.models.SafetyFeature> {
        // Query Firestore for nearby safety features
        // This would include police stations, hospitals, well-lit areas, etc.
        return emptyList() // Implementation depends on your safety features database
    }
    
    private suspend fun getHazardsAround(lat: Double, lng: Double): List<com.project.safety.models.Hazard> {
        // Query Firestore for nearby hazards
        return emptyList() // Implementation depends on your hazard database
    }
    
    private fun calculatePointSafetyRating(features: List<com.project.safety.models.SafetyFeature>, 
                                         hazards: List<com.project.safety.models.Hazard>): Double {
        var score = 5.0 // Base score
        
        // Increase score for safety features
        features.forEach { feature ->
            when (feature.type) {
                com.project.safety.models.SafetyFeature.FeatureType.POLICE_STATION -> score += 1.5
                com.project.safety.models.SafetyFeature.FeatureType.HOSPITAL -> score += 1.0
                com.project.safety.models.SafetyFeature.FeatureType.WELL_LIT_AREA -> score += 0.8
                com.project.safety.models.SafetyFeature.FeatureType.SAFE_HAVEN -> score += 1.2
                else -> score += 0.5
            }
        }
        
        // Decrease score for hazards
        hazards.forEach { hazard ->
            when (hazard.severity) {
                com.project.safety.models.IncidentReport.Severity.CRITICAL -> score -= 2.0
                com.project.safety.models.IncidentReport.Severity.HIGH -> score -= 1.5
                com.project.safety.models.IncidentReport.Severity.MEDIUM -> score -= 1.0
                com.project.safety.models.IncidentReport.Severity.LOW -> score -= 0.5
            }
        }
        
        return score.coerceIn(0.0, 10.0)
    }
    
    private fun calculateSafetyScore(points: List<RoutePoint>): Double {
        if (points.isEmpty()) return 0.0
        
        val totalScore = points.sumOf { it.safetyRating }
        return totalScore / points.size
    }
    
    private fun estimateTravelTime(points: List<RoutePoint>): Long {
        // Estimate time based on distance and safety considerations
        val distance = calculateTotalDistance(points)
        val baseSpeed = 5.0 // km/h for walking
        val timeInHours = distance / 1000.0 / baseSpeed
        return (timeInHours * 3600).toLong() // Convert to seconds
    }
    
    private fun calculateTotalDistance(points: List<RoutePoint>): Double {
        var totalDistance = 0.0
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            totalDistance += haversineDistance(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
        }
        return totalDistance
    }
    
    private fun haversineDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val R = 6371e3 // Earth's radius in meters
        val φ1 = Math.toRadians(lat1)
        val φ2 = Math.toRadians(lat2)
        val Δφ = Math.toRadians(lat2 - lat1)
        val Δλ = Math.toRadians(lon2 - lon1)
        
        val a = sin(Δφ / 2) * sin(Δφ / 2) +
                cos(φ1) * cos(φ2) *
                sin(Δλ / 2) * sin(Δλ / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        
        return R * c // Distance in meters
    }
    
    // Offline map functionality
    fun cacheMapForRoute(route: SafeRoute) {
        // Cache map tiles for the route area for offline use
        // This would involve using Google Maps SDK caching mechanisms
    }
    
    fun getOfflineRoute(start: LatLng, destination: LatLng): SafeRoute? {
        // Return cached route if available
        return null // Implementation depends on caching mechanism
    }
}