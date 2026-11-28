package com.sortit.app.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.firestore.FirebaseFirestore
import com.sortit.app.MainActivity

class NotificationHelper(private val context: Context) {
    private val firestore = FirebaseFirestore.getInstance()
    private val notificationsCollection = firestore.collection("notifications")

    companion object {
        const val CHANNEL_ID = "complaints_channel"
    }

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Complaint Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun sendToUser(userId: String, title: String, body: String, complaintId: String) {
        // 1. Firestore entry – now uses "body" instead of "message"
        val notif = hashMapOf(
            "userId" to userId,
            "title" to title,
            "body" to body,               // ← was "message", now corrected
            "complaintId" to complaintId,
            "read" to false,
            "timestamp" to System.currentTimeMillis()
        )
        notificationsCollection.add(notif)

        // 2. System notification: ONLY trigger on this device if the active user is the intended recipient!
        val currentAuthUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
        val currentSession = com.sortit.app.data.local.SessionManager.getInstance(context).currentSession.value
        val isIntendedRecipient = (userId == currentSession.userId || userId == currentAuthUid ||
                (userId == "admin" && currentSession.role == com.sortit.app.model.UserRole.ADMIN) ||
                (userId == "worker" && currentSession.role == com.sortit.app.model.UserRole.WORKER))

        if (isIntendedRecipient) {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("complaintId", complaintId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                System.currentTimeMillis().toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(complaintId.hashCode(), notification)
        }
    }
}