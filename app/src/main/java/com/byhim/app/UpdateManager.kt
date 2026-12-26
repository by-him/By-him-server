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
        const val TEST_URL = "https://by-him-download-94px.vercel.app/app/test/update.json"
        private const val PREFS = "byhim_update_state"
        private const val PREF_DOWNLOAD = "download_id"
        private const val PREF_SHA = "download_sha"
        private const val CHECK_EVERY_MS = 60_000L
    }

    private var forced = false
    private val executor = Executors.newSingleThreadExecutor()
    // Separate, so verifying a file never waits behind a slow update check.
    private val verifier = Executors.newSingleThreadExecutor()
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

    /** True while another full screen is on top; the update screen waits. */
    var isBlocked: () -> Boolean = { false }

    data class ReleaseInfo(
        val versionCode: Int,
        val versionName: String,
        val changelog: String,
        val apkUrl: String,
        val sha256: String,
        val minVersionCode: Int
    )

    /** Version the student postponed with "Later"; not shown again until the next launch. */
    @Volatile private var skippedVersion = 0

    private var resumedBefore = false
    private var resumed = false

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
                resumed = true
                main.removeCallbacks(watcher)
                // The first launch already checks after the intro.
                if (resumedBefore) main.post(watcher) else main.postDelayed(watcher, CHECK_EVERY_MS)
                resumedBefore = true
            }

            override fun onActivityPaused(a: Activity) {
                if (a !== activity) return
                resumed = false
                main.removeCallbacks(watcher)
            }

            override fun onActivityDestroyed(a: Activity) {
                if (a !== activity) return
                main.removeCallbacksAndMessages(null)
                poll = null
                view = null
                executor.shutdown()
                verifier.shutdown() // a running verification is allowed to finish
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

    private fun urls() = if (prefs.getBoolean("tester", false)) UPDATE_URLS + TEST_URL else UPDATE_URLS

    private fun latest(): ReleaseInfo? = urls().mapNotNull { fetch(it) }.maxByOrNull { it.versionCode }

    fun checkForUpdate() {
        if (view != null) return
        executor.execute {
            val found = latest() ?: return@execute
            if (found.versionCode <= currentVersionCode()) {
                apk.delete()
                forgetDownload() // the installed version no longer needs its downloaded file
                return@execute
            }
            if (found.versionCode == skippedVersion && currentVersionCode() >= found.minVersionCode) return@execute // postponed: do not hash the file again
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
            if (json.has("items")) json.toString() else json.optString("changelog", "يتضمن هذا الإصدار تحسينات وإصلاحات."),
            json.getString("apkUrl"),
            json.getString("sha256").lowercase(),
            json.optInt("minVersionCode")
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
        if (activity.isFinishing || activity.isDestroyed || view != null || isBlocked()) return
        forced = currentVersionCode() < found.minVersionCode
        if (!forced && found.versionCode == skippedVersion) return
        release = found
        prefs.edit().putString("notes_${found.versionCode}", found.changelog).apply()
        val screen = UpdateView(activity)
        screen.apply {
            required = forced
            toVersion = found.versionName
            changelog = found.changelog
            if (ready) state = UpdateView.State.READY
            onOpened = { if (view === screen) onVisibility(true) }
            onPrimary = {
                when (state) {
                    UpdateView.State.AVAILABLE -> startDownload()
                    UpdateView.State.FAILED -> retry()
                    UpdateView.State.PERMISSION -> openPermission()
                    UpdateView.State.READY -> install()
                    else -> {}
                }
            }
            onSecondary = { if (state == UpdateView.State.DOWNLOADING) cancelDownload() else dismiss() }
        }
        view = screen
        activity.addContentView(screen, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** Reads update.json again: a newer release may have replaced the one on screen. */
    private fun retry() {
        val screen = view ?: return
        screen.state = UpdateView.State.CHECKING
        executor.execute {
            val found = latest()
            main.post {
                if (view !== screen) return@post
                if (found == null) return@post fail("مفيش اتصال، اتأكد من الإنترنت")
                if (found.versionCode <= currentVersionCode()) return@post dismiss()
                release = found
                forced = currentVersionCode() < found.minVersionCode
                screen.required = forced
                prefs.edit().putString("notes_${found.versionCode}", found.changelog).apply()
                screen.toVersion = found.versionName
                screen.changelog = found.changelog
                startDownload()
            }
        }
    }

    /** "Later": hide for now; the screen comes back on the next launch. */
    private fun dismiss() {
        if (forced) return
        skippedVersion = release?.versionCode ?: 0
        view?.let { (it.parent as? ViewGroup)?.removeView(it) }
        view = null
        onVisibility(false)
        askNotifications()
    }

    /** Returns true when the update screen handled the back button. */
    fun onBack(): Boolean {
        val screen = view ?: return false
        if (screen.closeSheet()) return true
        val busy = listOf(UpdateView.State.CHECKING, UpdateView.State.DOWNLOADING, UpdateView.State.VERIFYING, UpdateView.State.INSTALLING)
        if (screen.state !in busy) dismiss()
        return true
    }

    /** Status of a saved download, or null if Android no longer has it. */
    private fun downloadStatus(id: Long): Int? =
        manager.query(DownloadManager.Query().setFilterById(id))?.use {
            if (it.moveToFirst()) it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
        }

    private fun forgetDownload() {
        val old = prefs.getLong(PREF_DOWNLOAD, -1L)
        if (old != -1L) runCatching { manager.remove(old) }
        prefs.edit().remove(PREF_DOWNLOAD).remove(PREF_SHA).apply()
    }

    private fun startDownload() {
        val target = release ?: return
        try {
            stopPolling()
            // Continue the same file if it is already downloading or downloaded.
            val old = prefs.getLong(PREF_DOWNLOAD, -1L)
            val status = if (old != -1L && prefs.getString(PREF_SHA, null) == target.sha256) downloadStatus(old) else null
            if (status != null && status != DownloadManager.STATUS_FAILED) {
                downloadId = old
            } else {
                forgetDownload()
                val request = DownloadManager.Request(Uri.parse(target.apkUrl))
                    .setTitle("تحديث BY HIM ${target.versionName}")
                    .setMimeType("application/vnd.android.package-archive")
                    .setAllowedOverMetered(true)
                    .setAllowedOverRoaming(false)
                    .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, "byhim-${target.versionName}.apk")
                downloadId = manager.enqueue(request)
                prefs.edit().putLong(PREF_DOWNLOAD, downloadId).putString(PREF_SHA, target.sha256).apply()
            }
            view?.apply { fraction = 0f; detail = "جارٍ الاتصال…"; state = UpdateView.State.DOWNLOADING }
            poll = object : Runnable {
                override fun run() { pollOnce(target, this) }
            }.also { main.post(it) }
        } catch (e: Exception) {
            fail("تعذر بدء التنزيل")
        }
    }

    private fun stopPolling() {
        poll?.let { main.removeCallbacks(it) }
        poll = null
    }

    private fun pollOnce(target: ReleaseInfo, again: Runnable) {
        manager.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
            if (cursor == null || !cursor.moveToFirst()) return run { forgetDownload(); fail("التنزيل اتوقف") }
            fun long(name: String) = cursor.getLong(cursor.getColumnIndexOrThrow(name))
            val status = long(DownloadManager.COLUMN_STATUS).toInt()
            val done = long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val total = long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            if (total > 0) view?.apply {
                fraction = (done.toFloat() / total).coerceIn(0f, 1f)
                detail = "%.1f من %.1f ميجا".format(java.util.Locale.US, done / 1048576f, total / 1048576f)
            }
            if (status == DownloadManager.STATUS_PAUSED) view?.detail = "مستنيين الإنترنت يرجع…"
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> verify(target)
                DownloadManager.STATUS_FAILED -> {
                    val reason = long(DownloadManager.COLUMN_REASON)
                    forgetDownload()
                    fail("التنزيل فشل (رمز $reason)")
                }
                else -> main.postDelayed(again, 400)
            }
        }
    }

    private fun cancelDownload() {
        stopPolling()
        forgetDownload()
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
        verifier.execute {
            try {
                val uri = requireNotNull(manager.getUriForDownloadedFile(downloadId))
                apk.parentFile?.mkdirs()
                activity.contentResolver.openInputStream(uri).use { input ->
                    FileOutputStream(apk).use { out -> requireNotNull(input).copyTo(out) }
                }
                // Verify our private copy: it is the exact file the installer receives.
                require(sha256(Uri.fromFile(apk)) == target.sha256)
                main.post {
                    view?.state = UpdateView.State.READY
                    install()
                }
            } catch (e: Exception) {
                apk.delete()
                main.post { forgetDownload(); fail("الملف مش سليم، جرّب تنزّله تاني") }
            }
        }
    }

    /** Continues the install after the user returns from the permission settings. */
    fun resumePendingInstall() {
        if (view?.state == UpdateView.State.INSTALLING) view?.state = UpdateView.State.READY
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
        // Only an update of this app may be installed, never a different package.
        if (activity.packageManager.getPackageArchiveInfo(apk.path, 0)?.packageName != activity.packageName) {
            apk.delete()
            forgetDownload()
            return fail("الملف مش سليم، جرّب تنزّله تاني")
        }
        if (!activity.packageManager.canRequestPackageInstalls()) {
            view?.state = UpdateView.State.PERMISSION
            return
        }
        val screen = view ?: return
        // Android blocks opening the installer from the background; the button stays ready.
        if (!resumed) return
        screen.state = UpdateView.State.INSTALLING
        main.postDelayed({
            if (view !== screen) return@postDelayed
            if (!resumed) {
                screen.state = UpdateView.State.READY
                return@postDelayed
            }
            try {
                val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", apk)
                activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
            } catch (e: Exception) {
                fail("تعذر فتح مثبّت Android")
            }
        }, 700)
    }

    private fun fail(message: String) {
        view?.apply { detail = message; state = UpdateView.State.FAILED }
    }
}
