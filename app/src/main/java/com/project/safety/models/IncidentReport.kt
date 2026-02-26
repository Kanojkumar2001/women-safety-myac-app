package com.project.safety.models

import com.google.firebase.Timestamp

data class IncidentReport(
    val id: String = "",
    val type: String = "",
    val location: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val description: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isAnonymous: Boolean = true,
    val mediaUrls: List<String> = emptyList(),
    val status: String = "reported", // reported, verified, resolved
    val reportedBy: String? = null, // Will be null for anonymous reports
    val confidenceScore: Double = 0.0, // Based on multiple reports
    val severity: Severity = Severity.MEDIUM
) {
    enum class Severity {
        LOW, MEDIUM, HIGH, CRITICAL
    }
}