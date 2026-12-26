package com.byhim.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Android shows pushes by itself in the background; this shows them while the app is open. */
class PushService : FirebaseMessagingService() {
    companion object {
        const val TOPIC = "all"
        private const val CHANNEL = "news"

        /** Set while the app is alive, so an update push is checked right away. */
        @Volatile var onUpdatePush: (() -> Unit)? = null

        fun createChannel(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "الإشعارات", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.notification?.tag == "byhim-update") onUpdatePush?.invoke()
        val title = message.notification?.title ?: message.data["title"] ?: "BY HIM"
        val body = message.notification?.body ?: message.data["body"] ?: return
        createChannel(this)
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        val tag = message.notification?.tag
        val id = if (tag != null) 0 else System.currentTimeMillis().toInt()
        getSystemService(NotificationManager::class.java).notify(tag, id, notification)
    }
}
