package com.project.safety.managers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.LocationResult
import com.project.safety.MainActivity
import com.project.safety.R
import com.project.safety.models.SafetyZone
import com.project.safety.services.SafetyAlertService
import com.project.safety.utils.Constants

class NotificationManager(private val context: Context) {
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    
    companion object {
        const val CHANNEL_ID = "safety_notifications"
        const val ZONE_ENTRY_NOTIFICATION_ID = 1001
        const val NETWORK_LOSS_NOTIFICATION_ID = 1002
        const val PROXIMITY_SAFE_PLACE_NOTIFICATION_ID = 1003
        const val TIME_BASED_NOTIFICATION_ID = 1004
        const val ROUTE_DEVIATION_NOTIFICATION_ID = 1005
    }
    
    init {
        createNotificationChannels()
    }
    
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_ID,
                    "Safety Notifications",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifications for safety alerts and warnings"
                },
                NotificationChannel(
                    Constants.MEDIA_UPLOAD_CHANNEL_ID,
                    "Media Upload",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Notifications for media upload progress"
                }
            )
            
            channels.forEach { channel ->
                notificationManager.createNotificationChannel(channel)
            }
        }
    }
    
    fun showZoneEntryNotification(zone: SafetyZone) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle("⚠️ Unsafe Area Alert")
            .setContentText("You are entering ${zone.description}. This area has reported ${zone.incidentCount} incidents. Stay alert.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(ZONE_ENTRY_NOTIFICATION_ID, notification)
    }
    
    fun showNetworkLossNotification() {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle("📶 Network Signal Lost")
            .setContentText("Switched to offline maps. Last location shared with emergency contacts.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(false)
            .build()
        
        notificationManager.notify(NETWORK_LOSS_NOTIFICATION_ID, notification)
    }
    
    fun showProximityToSafePlace(placeName: String, distance: Double) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("🛡️ Safe Place Nearby")
            .setContentText("$placeName is ${distance.toInt()} meters ahead. Open 24/7.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(PROXIMITY_SAFE_PLACE_NOTIFICATION_ID, notification)
    }
    
    fun showTimeBasedSafetyNotification() {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_clock)
            .setContentTitle("🌙 Time-Based Safety Alert")
            .setContentText("It's getting late. This area typically becomes isolated after dark. Consider sharing your location.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(TIME_BASED_NOTIFICATION_ID, notification)
    }
    
    fun showRouteDeviationNotification(contactName: String, locationLink: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle("🚨 Route Deviation Alert")
            .setContentText("Alert sent to $contactName: You have deviated from your planned route. Location: $locationLink")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(ROUTE_DEVIATION_NOTIFICATION_ID, notification)
    }
    
    fun cancelNotification(notificationId: Int) {
        notificationManager.cancel(notificationId)
    }
}