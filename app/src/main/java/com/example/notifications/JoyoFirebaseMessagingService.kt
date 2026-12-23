package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch

class JoyoFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000) {
                    JoyoPushRegistration.register(applicationContext, token)
                }
            } catch (_: Exception) {
                // Startup token sync retries on the next authenticated app launch.
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] != "DIRECT_CALL_INVITE") return
        val inviteId = message.data["inviteId"]
            ?.takeIf { it.matches(Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")) }
            ?: return
        showCallInviteNotification(inviteId)
    }

    private fun showCallInviteNotification(inviteId: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Gelen aramalar",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Joyo sesli arama davetleri"
                    setShowBadge(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                }
            )
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_CALL_INVITE
            data = Uri.parse("joyo://call-invite/$inviteId")
            putExtra(EXTRA_CALL_INVITE_ID, inviteId)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            inviteId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_joyo_notification)
            .setContentTitle("Joyo")
            .setContentText("Gelen sesli arama")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Joyo uygulamasını açarak gelen aramayı yanıtlayabilirsin."))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(inviteId.hashCode(), notification)
        } catch (_: SecurityException) {
            // Notification permission may be denied; foreground inbox polling remains available.
        }
    }


    companion object {
        const val CHANNEL_ID = "joyo_call_invites"
        const val ACTION_OPEN_CALL_INVITE = "com.example.action.OPEN_CALL_INVITE"
        const val EXTRA_CALL_INVITE_ID = "com.example.extra.CALL_INVITE_ID"
    }
}
