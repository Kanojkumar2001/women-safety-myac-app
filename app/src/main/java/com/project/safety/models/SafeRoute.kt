package com.project.safety.models

data class SafeRoute(
    val id: String = "",
    val name: String = "",
    val routePoints: List<RoutePoint> = emptyList(),
    val safetyScore: Double = 0.0, // 0.0-10.0 scale
    val estimatedTime: Long = 0, // in seconds
    val distance: Double = 0.0, // in meters
    val safetyFeatures: List<SafetyFeature> = emptyList(),
    val hazards: List<Hazard> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val safetyRating: Double = 0.0,
    val features: List<SafetyFeature> = emptyList()
)

data class SafetyFeature(
    val type: FeatureType,
    val name: String,
    val distance: Double, // meters from current point
    val rating: Double = 0.0
) {
    enum class FeatureType {
        POLICE_STATION,
        HOSPITAL,
        PHARMACY,
        WELL_LIT_AREA,
        BUSY_STREET,
        CCTV_COVERED,
        SAFE_HAVEN
    }
}

data class Hazard(
    val type: HazardType,
    val description: String,
    val distance: Double, // meters from current point
    val severity: IncidentReport.Severity
) {
    enum class HazardType {
        POOR_LIGHTING,
        ISOLATED_AREA,
        HIGH_CRIME_ZONE,
        CONSTRUCTION_ZONE,
        ROAD_BLOCK
    }
}