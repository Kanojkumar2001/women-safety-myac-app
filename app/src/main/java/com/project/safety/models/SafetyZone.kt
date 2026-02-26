package com.project.safety.models

data class SafetyZone(
    val id: String = "",
    val centerLat: Double = 0.0,
    val centerLng: Double = 0.0,
    val radius: Double = 0.0, // in meters
    val riskLevel: RiskLevel = RiskLevel.SAFE,
    val riskScore: Double = 0.0, // 0.0-10.0 scale
    val incidentCount: Int = 0,
    val incidentTypes: List<String> = emptyList(),
    val timePattern: TimePattern = TimePattern.DAY_ONLY,
    val lastUpdated: Long = System.currentTimeMillis(),
    val description: String = "",
    val safetyTips: List<String> = emptyList()
)

enum class RiskLevel {
    SAFE,      // Green
    MODERATE,  // Yellow
    RISKY,     // Orange
    HIGH_ALERT // Red
}

enum class TimePattern {
    DAY_ONLY,
    NIGHT_ONLY,
    ALL_DAY,
    WEEKENDS,
    WEEKDAYS
}