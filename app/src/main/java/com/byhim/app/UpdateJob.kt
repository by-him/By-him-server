package com.byhim.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Checks for a new version in the background and notifies the student once per version. */
class UpdateJob : JobService() {
    companion object {
        private const val JOB_ID = 41
        private const val CHANNEL = "updates"
        private const val EVERY_MS = 12 * 60 * 60 * 1000L

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(JOB_ID)?.intervalMillis == EVERY_MS) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(EVERY_MS)
                .setPersisted(true)
                .build()
            scheduler.schedule(job)
        }
    }

    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            try {
                check()
            } catch (e: Exception) {
                android.util.Log.w("BYHIM_UPDATE", "Background check failed: ${e.message}")
            }
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    private fun read(url: String): JSONObject {
        val connection = URL("$url?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 12000
        connection.setRequestProperty("Cache-Control", "no-cache")
        return try {
            UpdateManager.readJson(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun check() {
        // نفس مصادر الفحص اللي جوه التطبيق، وأعلى إصدار هو اللي يكسب
        val json = UpdateManager.UPDATE_URLS
            .mapNotNull { url -> runCatching { read(url).also { UpdateManager.parse(it) } }.getOrNull() }
            .maxByOrNull { it.optInt("versionCode") } ?: return
        val latest = json.getInt("versionCode")
        @Suppress("DEPRECATION")
        val current = packageManager.getPackageInfo(packageName, 0).versionCode
        val prefs = getSharedPreferences("byhim_update_state", Context.MODE_PRIVATE)
        if (latest <= current || latest == prefs.getInt("notified", 0)) return

        val manager = getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val title = "BY HIM ${json.optString("versionName")} جاهز"
        // The push for this version is still on screen: do not alert a second time.
        if (manager.activeNotifications.any { it.tag == "byhim-update" &&
                it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == title }) {
            prefs.edit().putInt("notified", latest).apply()
            return
        }
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "التحديثات", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("update", "1"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val body = json.optString("changelog", "دوس هنا عشان تحدّث.")
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFF9F67FF.toInt())
            .setContentTitle(title)
            .setContentText(body.lineSequence().first())
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "حدّث دلوقتي", open).build())
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        // Same tag as the Firebase push, so it replaces it instead of adding a second one.
        manager.notify("byhim-update", 0, notification)
        prefs.edit().putInt("notified", latest).apply()
    }
}
