package com.project.safety.models

import com.google.firebase.Timestamp

data class MediaFile(
    val id: String = "",
    val fileName: String = "",
    val fileType: String = "", // image, video, audio
    val downloadUrl: String = "",
    val uploadedBy: String? = null, // User ID or null for anonymous
    val uploadedAt: Timestamp = Timestamp.now(),
    val incidentId: String? = null, // Associated incident report
    val fileSize: Long = 0, // in bytes
    val duration: Long = 0, // for audio/video in milliseconds
    val status: Status = Status.PENDING, // PENDING, APPROVED, REJECTED
    val reviewNotes: String = "",
    val isAnonymous: Boolean = false
) {
    enum class Status {
        PENDING, APPROVED, REJECTED
    }
}