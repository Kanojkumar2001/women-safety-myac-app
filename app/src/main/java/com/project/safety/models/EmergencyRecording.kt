package com.project.safety.models

/**
 * Firestore document structure for emergency recordings.
 * Stored under: emergencies/{emergencyId}/recordings/{recordingId}
 */
data class EmergencyRecording(
    val userId: String = "",
    val emergencyId: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val address: String = "",
    val audioUrl: String = "",
    val imageUrl: String = "",
    val mapsLink: String = "",
    val durationSeconds: Int = 0,
    val status: String = "emergency",           // emergency | test | cancelled
    val isUploaded: Boolean = false,
    val contactsNotified: List<String> = emptyList()
)
