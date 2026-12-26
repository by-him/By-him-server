package com.byhim.app

import android.app.Activity
import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Checks public GitHub Releases and installs updates through Android's package installer. */
class UpdateManager(private val activity: Activity) {
    companion object {
        // Both must be public. The highest versionCode wins, so either one can publish an update.
        val UPDATE_URLS = listOf(
            "https://by-him-download-94px.vercel.app/app/update.json",
            "https://github.com/by-him/By-him-server/releases/latest/download/update.json"
        )
        private const val PREFS = "byhim_update_state"
        private const val PREF_DOWNLOAD = "download_id"
        private const val CHECK_EVERY_MS = 60_000L
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val apk = File(File(activity.cacheDir, "updates"), "byhim-update.apk")
    private var downloadId = -1L
    private var view: UpdateView? = null
    private var release: ReleaseInfo? = null
    private var poll: Runnable? = null

    /** Called when the update screen opens or closes. */
    var onVisibility: (Boolean) -> Unit = {}

    data class ReleaseInfo(
        val versionCode: Int,
        val versionName: String,
        val changelog: String,
        val apkUrl: String,
        val sha256: String
    )

    /** Version the student postponed with "Later"; not shown again until the next launch. */
    private var skippedVersion = 0

    private var resumedBefore = false

    private val watcher = object : Runnable {
        override fun run() {
            checkForUpdate()
            main.postDelayed(this, CHECK_EVERY_MS)
        }
    }

    init {
        // A notification problem must never stop the app from opening.
        try {
            UpdateJob.schedule(activity)
        } catch (e: Exception) {
            android.util.Log.w("BYHIM_UPDATE", "Could not schedule update job: ${e.message}")
        }
        // Ask for notifications after the intro has appeared.
        main.postDelayed({ askNotifications() }, 7000)
        activity.application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                if (a !== activity) return
                main.removeCallbacks(watcher)
                // The first launch already checks after the intro.
                if (resumedBefore) main.post(watcher) else main.postDelayed(watcher, CHECK_EVERY_MS)
                resumedBefore = true
            }

            override fun onActivityPaused(a: Activity) {
                if (a === activity) main.removeCallbacks(watcher)
            }

            override fun onActivityDestroyed(a: Activity) {
                if (a !== activity) return
                main.removeCallbacks(watcher)
                activity.application.unregisterActivityLifecycleCallbacks(this)
            }

            override fun onActivityCreated(a: Activity, state: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, state: Bundle) {}
        })
    }

    /** Waits while the update screen is open; dismiss() asks again. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT < 33 || view != null || activity.isFinishing || activity.isDestroyed) return
        activity.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
    }

    fun checkForUpdate() {
        executor.execute {
            val found = UPDATE_URLS.mapNotNull { fetch(it) }.maxByOrNull { it.versionCode } ?: return@execute
            if (found.versionCode <= currentVersionCode()) {
                apk.delete()
                return@execute
            }
            val ready = apk.exists() && runCatching { sha256(Uri.fromFile(apk)) }.getOrNull() == found.sha256
            main.post { show(found, ready) }
        }
    }

    private fun fetch(url: String): ReleaseInfo? = try {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
        }
        val json = try {
            check(connection.responseCode in 200..299) { "HTTP ${connection.responseCode}" }
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
        ReleaseInfo(
            json.getInt("versionCode"),
            json.getString("versionName"),
            json.optString("changelog", "يتضمن هذا الإصدار تحسينات وإصلاحات."),
            json.getString("apkUrl"),
            json.getString("sha256").lowercase()
        ).also {
            require(it.apkUrl.startsWith("https://"))
            require(it.sha256.matches(Regex("[a-f0-9]{64}")))
        }
    } catch (e: Exception) {
        android.util.Log.w("BYHIM_UPDATE", "Update check failed: $url ${e.message}")
        null
    }

    private fun currentVersionCode(): Int = try {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            activity.packageManager.getPackageInfo(activity.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") activity.packageManager.getPackageInfo(activity.packageName, 0)
        }
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
    } catch (_: Exception) { 0 }

    private fun show(found: ReleaseInfo, ready: Boolean) {
        if (activity.isFinishing || activity.isDestroyed || view != null || found.versionCode == skippedVersion) return
        release = found
        prefs.edit().putString("notes_${found.versionCode}", found.changelog).apply()
        val screen = UpdateView(activity).apply {
            fromVersion = runCatching { activity.packageManager.getPackageInfo(activity.packageName, 0).versionName }.getOrNull().orEmpty()
            toVersion = found.versionName
            changelog = found.changelog
            if (ready) state = UpdateView.State.READY
            onPrimary = {
                when (state) {
                    UpdateView.State.PERMISSION -> openPermission()
                    UpdateView.State.READY -> install()
                    else -> startDownload()
                }
            }
            onSecondary = { if (state == UpdateView.State.DOWNLOADING) cancelDownload() else dismiss() }
        }
        view = screen
        activity.addContentView(screen, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        main.postDelayed({ if (view === screen) onVisibility(true) }, 1600)
    }

    /** "Later": hide for now; the screen comes back on the next launch. */
    private fun dismiss() {
        skippedVersion = release?.versionCode ?: 0
        view?.let { (it.parent as? ViewGroup)?.removeView(it) }
        view = null
        onVisibility(false)
        askNotifications()
    }

    /** Returns true when the update screen handled the back button. */
    fun onBack(): Boolean {
        val screen = view ?: return false
        if (screen.state != UpdateView.State.DOWNLOADING && screen.state != UpdateView.State.VERIFYING) dismiss()
        return true
    }

    private fun startDownload() {
        val target = release ?: return
        try {
            val old = prefs.getLong(PREF_DOWNLOAD, -1L)
            if (old != -1L) manager.remove(old)
            val request = DownloadManager.Request(Uri.parse(target.apkUrl))
                .setTitle("تحديث BY HIM ${target.versionName}")
                .setMimeType("application/vnd.android.package-archive")
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, "byhim-${target.versionName}.apk")
            downloadId = manager.enqueue(request)
            prefs.edit().putLong(PREF_DOWNLOAD, downloadId).apply()
            view?.apply { progress = 0f; detail = "جارٍ الاتصال…"; state = UpdateView.State.DOWNLOADING }
            poll = object : Runnable {
                override fun run() { pollOnce(target, this) }
            }.also { main.post(it) }
        } catch (e: Exception) {
            fail("تعذر بدء التنزيل")
        }
    }

    private fun pollOnce(target: ReleaseInfo, again: Runnable) {
        manager.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
            if (cursor == null || !cursor.moveToFirst()) return fail("التنزيل اتوقف")
            fun long(name: String) = cursor.getLong(cursor.getColumnIndexOrThrow(name))
            val status = long(DownloadManager.COLUMN_STATUS).toInt()
            val done = long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val total = long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            if (total > 0) view?.apply {
                progress = (done.toFloat() / total).coerceIn(0f, 1f)
                detail = "%.1f من %.1f ميجا".format(done / 1048576f, total / 1048576f)
            }
            if (status == DownloadManager.STATUS_PAUSED) view?.detail = "مستنيين الإنترنت يرجع…"
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> verify(target)
                DownloadManager.STATUS_FAILED -> fail("التنزيل فشل (رمز ${long(DownloadManager.COLUMN_REASON)})")
                else -> main.postDelayed(again, 400)
            }
        }
    }

    private fun cancelDownload() {
        poll?.let { main.removeCallbacks(it) }
        manager.remove(downloadId)
        view?.state = UpdateView.State.AVAILABLE
    }

    private fun sha256(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        activity.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input)
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun verify(target: ReleaseInfo) {
        view?.apply { detail = "ثواني وهيبقى جاهز"; state = UpdateView.State.VERIFYING }
        executor.execute {
            try {
                val uri = requireNotNull(manager.getUriForDownloadedFile(downloadId))
                require(sha256(uri) == target.sha256)
                apk.parentFile?.mkdirs()
                activity.contentResolver.openInputStream(uri).use { input ->
                    FileOutputStream(apk).use { out -> requireNotNull(input).copyTo(out) }
                }
                main.post {
                    view?.state = UpdateView.State.READY
                    install()
                }
            } catch (e: Exception) {
                main.post { fail("الملف مش سليم، جرّب تنزّله تاني") }
            }
        }
    }

    /** Continues the install after the user returns from the permission settings. */
    fun resumePendingInstall() {
        view?.arrive()
        if (view?.state == UpdateView.State.PERMISSION && activity.packageManager.canRequestPackageInstalls()) {
            view?.state = UpdateView.State.READY
            install()
        }
    }

    private fun openPermission() {
        try {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
        } catch (e: Exception) {
            Toast.makeText(activity, "افتح الإعدادات واسمح بالتثبيت من BY HIM", Toast.LENGTH_LONG).show()
        }
    }

    private fun install() {
        if (!apk.exists()) return fail("ملف التحديث مش موجود")
        if (!activity.packageManager.canRequestPackageInstalls()) {
            view?.state = UpdateView.State.PERMISSION
            return
        }
        try {
            val open = {
                try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", apk)
            activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
                } catch (e: Exception) {
                    fail("تعذر فتح مثبّت Android")
                }
            }
            view?.leave(open) ?: open()
        } catch (e: Exception) {
            fail("تعذر فتح مثبّت Android")
        }
    }

    private fun fail(message: String) {
        view?.apply { detail = message; state = UpdateView.State.FAILED }
    }
}
