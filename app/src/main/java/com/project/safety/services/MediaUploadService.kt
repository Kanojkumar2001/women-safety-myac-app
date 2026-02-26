package com.project.safety.services

import android.app.IntentService
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageReference
import com.project.safety.R
import com.project.safety.utils.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class MediaUploadService : IntentService("MediaUploadService") {
    private val storage = FirebaseStorage.getInstance()
    private val notificationManager by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    
    override fun onHandleIntent(intent: Intent?) {
        intent?.let { handleUploadIntent(it) }
    }
    
    private fun handleUploadIntent(intent: Intent) {
        val mediaUri = intent.getParcelableExtra<Uri>("media_uri")
        val mediaType = intent.getStringExtra("media_type") ?: "unknown"
        val folder = intent.getStringExtra("folder") ?: "evidence"
        
        if (mediaUri != null) {
            val notificationId = (System.currentTimeMillis() % 10000).toInt()
            showUploadProgressNotification(notificationId, "Uploading...")
            
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val storageRef = storage.reference
                    val fileName = "${folder}/${UUID.randomUUID()}_${System.currentTimeMillis()}.${getFileType(mediaUri)}"
                    val fileRef = storageRef.child(fileName)
                    
                    val uploadTask = fileRef.putFile(mediaUri)
                    
                    uploadTask.addOnProgressListener { taskSnapshot ->
                        val progress = (100.0 * taskSnapshot.bytesTransferred / taskSnapshot.totalByteCount).toInt()
                        updateNotificationProgress(notificationId, progress)
                    }.addOnSuccessListener { taskSnapshot ->
                        val downloadUrl = taskSnapshot.metadata?.reference?.downloadUrl
                        downloadUrl?.addOnSuccessListener { url ->
                            Log.d("MediaUploadService", "Upload successful: ${url.toString()}")
                            
                            // Store the URL in Firestore if needed
                            // updateFirestoreWithMediaUrl(url.toString(), mediaType)
                            
                            showUploadSuccessNotification(notificationId, "Upload completed!")
                        }
                    }.addOnFailureListener { exception ->
                        Log.e("MediaUploadService", "Upload failed: ${exception.message}")
                        showUploadFailureNotification(notificationId, "Upload failed: ${exception.message}")
                    }
                } catch (e: Exception) {
                    Log.e("MediaUploadService", "Error uploading media: ${e.message}")
                    showUploadFailureNotification((System.currentTimeMillis() % 10000).toInt(), "Upload failed: ${e.message}")
                }
            }
        }
    }
    
    private fun getFileType(uri: Uri): String {
        val mimeType = contentResolver.getType(uri)
        return when {
            mimeType?.startsWith("image/") == true -> "jpg"
            mimeType?.startsWith("video/") == true -> "mp4"
            mimeType?.startsWith("audio/") == true -> "mp3"
            else -> "dat"
        }
    }
    
    private fun showUploadProgressNotification(id: Int, message: String) {
        val notification = NotificationCompat.Builder(this, com.project.safety.utils.Constants.MEDIA_UPLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cloud_upload)
            .setContentTitle("Media Upload")
            .setContentText(message)
            .setProgress(100, 0, true)
            .setOngoing(true)
            .build()
        
        notificationManager.notify(id, notification)
    }
    
    private fun updateNotificationProgress(id: Int, progress: Int) {
        val notification = NotificationCompat.Builder(this, com.project.safety.utils.Constants.MEDIA_UPLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cloud_upload)
            .setContentTitle("Media Upload")
            .setContentText("Uploading...")
            .setProgress(100, progress, false)
            .build()
        
        notificationManager.notify(id, notification)
    }
    
    private fun showUploadSuccessNotification(id: Int, message: String) {
        val notification = NotificationCompat.Builder(this, com.project.safety.utils.Constants.MEDIA_UPLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_check_circle)
            .setContentTitle("Upload Success")
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(id, notification)
    }
    
    private fun showUploadFailureNotification(id: Int, message: String) {
        val notification = NotificationCompat.Builder(this, com.project.safety.utils.Constants.MEDIA_UPLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_error)
            .setContentTitle("Upload Failed")
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(id, notification)
    }
}