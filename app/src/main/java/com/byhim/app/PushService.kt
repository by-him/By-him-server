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
        val TOPIC = if (BuildConfig.HIM_DEV) "dev" else "all"
        private val CHANNELS = mapOf("news" to "الإشعارات", "lectures" to "المحاضرات",
            "exams" to "الامتحانات", "results" to "النتايج", "updates" to "التحديثات")

        fun createChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            CHANNELS.forEach { (id, name) ->
                manager.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                    enableLights(true); lightColor = 0xFF9F67FF.toInt()
                })
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"] ?: "BY HIM"
        val body = message.notification?.body ?: message.data["body"] ?: return
        if (message.notification?.tag == "byhim-update") UpdateManager.onUpdatePush?.invoke()
        createChannel(this)
        val isUpdate = message.notification?.tag == "byhim-update"
        val target = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (isUpdate) target.putExtra("update", "1")
        val open = PendingIntent.getActivity(
            this, if (isUpdate) 1 else 0, target,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val wanted = message.notification?.channelId ?: message.data["channel"]
        val builder = Notification.Builder(this, wanted?.takeIf { it in CHANNELS } ?: "news")
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setColor(0xFF9F67FF.toInt())
            .setShowWhen(true)
            .setGroup("byhim." + (wanted ?: "news"))
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
        val image = message.notification?.imageUrl?.toString() ?: message.data["image"]
        if (image != null && image.startsWith("https://")) runCatching {
            val link = java.net.URL(image).openConnection().apply { connectTimeout = 5000; readTimeout = 5000 }
            val bitmap = link.getInputStream().use { android.graphics.BitmapFactory.decodeStream(it) }
            if (bitmap != null) builder.setStyle(Notification.BigPictureStyle().bigPicture(bitmap).setSummaryText(body))
        }
        val notification = builder.build()
        val tag = message.notification?.tag
        val id = if (tag != null) 0 else System.currentTimeMillis().toInt()
        getSystemService(NotificationManager::class.java).notify(tag, id, notification)
    }
}
