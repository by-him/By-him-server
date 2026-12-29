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
        // The repo must stay public: phones read its releases without signing in.
        val UPDATE_URLS = listOfNotNull(
            if (BuildConfig.HIM_DEV) "https://github.com/by-him/By-him-server/releases/download/him-dev/update.json"
            else "https://github.com/by-him/By-him-server/releases/latest/download/update.json",
            "https://by-him-download-94px.vercel.app/app/update.json".takeUnless { BuildConfig.HIM_DEV }
        )
        private const val PREFS = "byhim_update_state"
        private const val PREF_DOWNLOAD = "download_id"
        private const val PREF_SHA = "download_sha"
        private const val CHECK_EVERY_MS = 30 * 60_000L
        private const val BACKUP_EVERY_MS = 15 * 60_000L

        /** Set while the app is open: an update push checks at once. */
        @Volatile var onUpdatePush: (() -> Unit)? = null
        private const val PREF_FORCED = "forced_release"
        private const val MAX_METADATA_BYTES = 256 * 1024

        fun readJson(connection: HttpURLConnection): JSONObject {
            val bytes = connection.inputStream.use { Downloads.readAtMost(it, MAX_METADATA_BYTES) }
            return JSONObject(String(bytes, Charsets.UTF_8))
        }

        /** Throws on anything invalid; used by the screen and by the background job. */
        fun parse(json: JSONObject): ReleaseInfo {
            val code = UpdateLogic.wholeNumber(json.opt("versionCode"))
            val min = if (json.has("minVersionCode")) UpdateLogic.wholeNumber(json.opt("minVersionCode")) else 0
            val name = json.getString("versionName")
            val url = json.getString("apkUrl")
            val sha = json.getString("sha256")
            require(UpdateLogic.isValid(code, name, url, sha, min)) { "invalid update metadata" }
            val notes = if (json.has("items")) json.toString() else json.optString("changelog", "يتضمن هذا الإصدار تحسينات وإصلاحات.")
            return ReleaseInfo(code!!, name, notes, url, sha.lowercase(), min!!)
        }
    }

    private var forced = false
    private val checking = java.util.concurrent.atomic.AtomicBoolean(false)

    private class Cached(val etag: String?, val info: ReleaseInfo?, val at: Long)
    /** Used on the executor thread only. */
    private val cache = HashMap<String, Cached>()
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

    /** Newer version name, or null when up to date. */
    var onAvailable: (String?) -> Unit = {}

    /** The intro page draws the update; null when there is nothing to show. */
    var onShow: (UpdateView?) -> Unit = {}

    /** Set by updateNow(): the next screen starts downloading by itself. */
    private var startNow = false

    fun updateNow() {
        skippedVersion = 0
        startNow = true
        val screen = view
        if (screen != null) begin(screen) else checkForUpdate()
    }

    private fun begin(screen: UpdateView) {
        startNow = false
        screen.openNow()
        when (screen.state) {
            UpdateView.State.AVAILABLE -> startDownload()
            UpdateView.State.FAILED -> retry()
            UpdateView.State.READY -> install()
            UpdateView.State.PERMISSION -> openPermission()
            else -> {}
        }
    }

    /** True while another full screen is on top; the update screen waits. */
    var isBlocked: () -> Boolean = { false }

    data class ReleaseInfo(
        val versionCode: Int,
        val versionName: String,
        val changelog: String,
        val apkUrl: String,
        val sha256: String,
        val minVersionCode: Int,
        /** Other links to the very same APK (same version and SHA-256). */
        val mirrors: List<String> = emptyList()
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
        onUpdatePush = {
            main.post {
                if (!executor.isShutdown) {
                    executor.execute { cache.clear() } // ask every link again
                    checkForUpdate()
                }
            }
        }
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
                onUpdatePush = null
                main.removeCallbacksAndMessages(null)
                poll = null
                view = null
                executor.shutdown()
                verifier.shutdown() // a running verification is allowed to finish
                activity.application.unregisterActivityLifecycleCallbacks(this)
            }

            override fun onActivityCreated(a: Activity, state: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {
                // Ask again when the student really left the app, not after a permission dialog.
                if (a === activity) skippedVersion = 0
            }
            override fun onActivitySaveInstanceState(a: Activity, state: Bundle) {}
        })
    }

    /** Waits while the update screen is open; dismiss() asks again. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT < 33 || (view != null && view?.state != UpdateView.State.AVAILABLE) || activity.isFinishing || activity.isDestroyed) return
        if (activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS") ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) return
        activity.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
    }

    private fun latest(): ReleaseInfo? {
        val now = android.os.SystemClock.elapsedRealtime()
        val all = UPDATE_URLS.mapIndexedNotNull { index, url ->
            val old = cache[url]
            // The first link is asked every time; the backup only every 15 minutes.
            val wait = if (old?.info == null) 60_000L else BACKUP_EVERY_MS // a failed backup is retried sooner
            if (index > 0 && old != null && now - old.at < wait) old.info else fetch(url)
        }
        val best = all.maxByOrNull { it.versionCode } ?: return null
        val mirrors = all.filter { it.versionCode == best.versionCode && it.sha256 == best.sha256 }
            .map { it.apkUrl }.filter { it != best.apkUrl }.distinct()
        return best.copy(mirrors = mirrors)
    }

    /** A forced update is remembered, so going offline does not skip it. */
    private fun rememberForced(found: ReleaseInfo) {
        if (!UpdateLogic.isForced(currentVersionCode(), found.minVersionCode)) {
            prefs.edit().remove(PREF_FORCED).apply()
            return
        }
        val json = JSONObject().put("versionCode", found.versionCode).put("versionName", found.versionName)
            .put("changelog", found.changelog).put("apkUrl", found.apkUrl).put("sha256", found.sha256)
            .put("minVersionCode", found.minVersionCode)
        prefs.edit().putString(PREF_FORCED, json.toString()).apply()
    }

    private fun savedForced(): ReleaseInfo? = runCatching {
        val j = JSONObject(prefs.getString(PREF_FORCED, null)!!)
        ReleaseInfo(j.getInt("versionCode"), j.getString("versionName"), j.getString("changelog"),
            j.getString("apkUrl"), j.getString("sha256"), j.getInt("minVersionCode"))
    }.getOrNull()?.takeIf { UpdateLogic.isForced(currentVersionCode(), it.minVersionCode) }

    /** The intro button: 1 = update found (the message opens), 0 = up to date, -1 = offline. */
    fun checkNow(done: (Int) -> Unit) {
        skippedVersion = 0
        executor.execute {
            cache.clear()
            val found = runCatching { latest() }.getOrNull()
            main.post {
                val result = if (found == null) -1 else if (found.versionCode > currentVersionCode()) 1 else 0
                if (result == 1) checkForUpdate()
                done(result)
            }
        }
    }

    fun checkForUpdate() {
        // An open optional screen keeps checking, so a forced release still reaches it.
        val open = view
        if (open != null && (forced || open.state != UpdateView.State.AVAILABLE)) return
        if (!checking.compareAndSet(false, true)) return // one check at a time
        executor.execute {
            var offline = false
            try {
            val online = latest()
            offline = online == null
            val found = online ?: savedForced() ?: return@execute
            if (online != null) rememberForced(online)
            if (found.versionCode <= currentVersionCode()) {
                prefs.edit().remove(PREF_FORCED).apply()
                // تفاصيل النسخة المتثبتة، عشان صفحة "آخر تحديث"
                if (online != null && online.versionCode == currentVersionCode())
                    prefs.edit().putString("notes_${online.versionCode}", online.changelog).apply()
                main.post { onAvailable(null) }
                apk.delete()
                forgetDownload() // the installed version no longer needs its downloaded file
                return@execute
            }
            main.post { onAvailable(found.versionName) }
            if (found.versionCode == skippedVersion && currentVersionCode() >= found.minVersionCode) return@execute // postponed: do not hash the file again
            val ready = apk.exists() && runCatching { sha256(Uri.fromFile(apk)) }.getOrNull() == found.sha256
            main.post { show(found, ready) }
            } catch (e: Exception) {
                android.util.Log.w("BYHIM_UPDATE", "Update check crashed: ${e.message}")
            } finally {
                checking.set(false)
                main.post {
                    if (startNow && offline && view == null && !activity.isFinishing) {
                        Toast.makeText(activity, "مفيش اتصال، اتأكد من الإنترنت", Toast.LENGTH_LONG).show()
                    }
                    startNow = false // nothing to start: do not start something later
                }
            }
        }
    }

    private fun fetch(url: String): ReleaseInfo? = try {
        val old = cache[url]
        val connection = (URL("$url?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            // Unchanged file: the server answers 304 with no body.
            if (old?.info != null && old.etag != null) setRequestProperty("If-None-Match", old.etag)
        }
        try {
            val code = connection.responseCode
            if (code == 304 && old?.info != null) {
                cache[url] = Cached(old.etag, old.info, android.os.SystemClock.elapsedRealtime())
                old.info
            } else {
                check(code in 200..299) { "HTTP $code" }
                parse(readJson(connection)).also {
                    cache[url] = Cached(connection.getHeaderField("ETag"), it, android.os.SystemClock.elapsedRealtime())
                }
            }
        } finally { connection.disconnect() }
    } catch (e: Exception) {
        android.util.Log.w("BYHIM_UPDATE", "Update check failed: $url ${e.message}")
        cache[url] = Cached(null, null, android.os.SystemClock.elapsedRealtime())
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
        if (activity.isFinishing || activity.isDestroyed) return
        view?.let { open ->
            val must = UpdateLogic.isForced(currentVersionCode(), found.minVersionCode)
            if (open.state == UpdateView.State.AVAILABLE && (must || found.versionCode > (release?.versionCode ?: 0))) {
                forced = must
                release = found
                prefs.edit().putString("notes_${found.versionCode}", found.changelog).apply()
                open.required = must
                open.toVersion = found.versionName
                open.changelog = found.changelog
                if (ready) open.state = UpdateView.State.READY
            }
            return
        }
        if (isBlocked()) return
        forced = UpdateLogic.isForced(currentVersionCode(), found.minVersionCode)
        if (!forced && found.versionCode == skippedVersion) return
        release = found
        prefs.edit().putString("notes_${found.versionCode}", found.changelog).apply()
        val screen = UpdateView(activity)
        screen.onCovered = { onVisibility(it) }
        screen.apply {
            required = forced
            toVersion = found.versionName
            changelog = found.changelog
            if (ready) state = UpdateView.State.READY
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
        onShow(screen)
        if (startNow) begin(screen)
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
                rememberForced(found)
                if (found.versionCode <= currentVersionCode()) {
                    forced = false // the release was withdrawn: the screen must be able to close
                    return@post dismiss()
                }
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
        onShow(null)
        onVisibility(false)
        askNotifications()
    }

    /** The update lives inside the intro page, so back behaves normally. */
    fun onBack(): Boolean {
        val screen = view ?: return false
        if (forced) return false // leaves the app; the screen is there again on return
        if (screen.state == UpdateView.State.DOWNLOADING) cancelDownload()
        if (screen.state == UpdateView.State.AVAILABLE || screen.state == UpdateView.State.READY ||
            screen.state == UpdateView.State.FAILED || screen.state == UpdateView.State.PERMISSION) dismiss()
        return true
    }

    /** True while the update screen covers the intro. */
    val isShowing get() = view != null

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

    private fun startDownload(mirror: Int = -1) {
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
                val link = if (mirror < 0) target.apkUrl else target.mirrors[mirror]
                val request = DownloadManager.Request(Uri.parse(link))
                    .setTitle("تحديث BY HIM ${target.versionName}")
                    .setMimeType("application/vnd.android.package-archive")
                    .setAllowedOverMetered(true)
                    .setAllowedOverRoaming(true)
                    .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, "byhim-${target.versionName}.apk")
                downloadId = manager.enqueue(request)
                prefs.edit().putLong(PREF_DOWNLOAD, downloadId).putString(PREF_SHA, target.sha256).apply()
            }
            view?.apply { fraction = 0f; detail = "جارٍ الاتصال…"; state = UpdateView.State.DOWNLOADING }
            poll = object : Runnable {
                override fun run() {
                    try {
                        pollOnce(target, this, mirror)
                    } catch (e: Exception) {
                        android.util.Log.w("BYHIM_UPDATE", "Download poll failed: ${e.message}")
                        fail("التنزيل اتوقف")
                    }
                }
            }.also { main.post(it) }
        } catch (e: Exception) {
            fail("تعذر بدء التنزيل")
        }
    }

    private fun stopPolling() {
        poll?.let { main.removeCallbacks(it) }
        poll = null
    }

    private fun pollOnce(target: ReleaseInfo, again: Runnable, mirror: Int) {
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
                DownloadManager.STATUS_SUCCESSFUL -> verify(target, mirror)
                DownloadManager.STATUS_FAILED -> {
                    val reason = long(DownloadManager.COLUMN_REASON)
                    forgetDownload()
                    if (mirror + 1 < target.mirrors.size) startDownload(mirror + 1)
                    else fail("التنزيل فشل (رمز $reason)")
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

    private fun verify(target: ReleaseInfo, mirror: Int) {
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
                if (e is java.io.IOException && activity.cacheDir.usableSpace < 50L * 1024 * 1024) {
                    // Keep the finished download: after freeing space, retry does not download again.
                    main.post { fail("مفيش مساحة كفاية على الموبايل") }
                } else {
                    main.post {
                        forgetDownload()
                        // الملف باظ من رابط: جرّب الرابط الاحتياطي قبل ما تقول فشل
                        if (mirror + 1 < target.mirrors.size) startDownload(mirror + 1)
                        else fail("الملف مش سليم، جرّب تنزّله تاني")
                    }
                }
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
        val archive = activity.packageManager.getPackageArchiveInfo(apk.path, 0)
        @Suppress("DEPRECATION")
        val archiveCode = archive?.let { if (Build.VERSION.SDK_INT >= 28) it.longVersionCode.toInt() else it.versionCode }
        if (archive?.packageName != activity.packageName || archiveCode != release?.versionCode ||
            (archiveCode ?: 0) <= currentVersionCode()) {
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
