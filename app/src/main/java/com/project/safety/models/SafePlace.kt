package com.project.safety.models

/**
 * Represents a safe place (hospital, police station, shelter, etc.)
 * stored both in Firestore and local cache for offline access.
 */
data class SafePlace(
    val id: String = "",
    val locationName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val type: SafePlaceType = SafePlaceType.SAFE,
    val radius: Double = 200.0,           // meters
    val address: String = "",
    val phoneNumber: String = "",
    val isVerified: Boolean = false,
    val distanceMeters: Double = 0.0,     // computed at runtime
    val lastUpdated: Long = System.currentTimeMillis()
)

enum class SafePlaceType(val emoji: String, val label: String) {
    POLICE_STATION("🚓", "Police Station"),
    HOSPITAL("🏥", "Hospital"),
    SHELTER("🏠", "Safe Shelter"),
    FIRE_STATION("🚒", "Fire Station"),
    TRUSTED_HOME("🏡", "Trusted Home"),
    SAFE("✅", "Safe Zone"),
    DANGER("⚠️", "Danger Zone"),
    SUSPICIOUS("🚨", "Suspicious Activity")
}
