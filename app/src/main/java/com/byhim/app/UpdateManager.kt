package com.byhim.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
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
        // This endpoint must be publicly reachable. Private GitHub Releases cannot be fetched
        // by an unauthenticated installed app; never embed a GitHub token in the APK.
        private const val UPDATE_JSON_URL =
            "https://by-him.vercel.app/app/update.json"
        private const val PREFS = "byhim_update_state"
        private const val PREF_LAST_PROMPTED = "last_prompted_version"
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var downloadId: Long = -1L
    private var progressDialog: AlertDialog? = null
    private var progressBar: ProgressBar? = null
    private var progressText: TextView? = null
    private var pendingApk: File? = null
    private var cancelled = false

    data class ReleaseInfo(
        val versionCode: Int,
        val versionName: String,
        val changelog: String,
        val apkUrl: String,
        val sha256: String
    )

    fun checkForUpdate() {
        executor.execute {
            try {
                val connection = (URL(UPDATE_JSON_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12000
                    readTimeout = 12000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val jsonText = try {
                    if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP ${connection.responseCode}")
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } finally { connection.disconnect() }
                val json = JSONObject(jsonText)
                val release = ReleaseInfo(
                    versionCode = json.getInt("versionCode"),
                    versionName = json.getString("versionName"),
                    changelog = json.optString("changelog", "يتضمن هذا الإصدار تحسينات وإصلاحات."),
                    apkUrl = json.getString("apkUrl"),
                    sha256 = json.getString("sha256").lowercase()
                )
                require(release.apkUrl.startsWith("https://")) { "رابط APK غير آمن" }
                require(release.sha256.matches(Regex("[a-f0-9]{64}"))) { "بصمة SHA-256 غير صحيحة" }
                val installed = currentVersionCode()
                if (release.versionCode > installed) {
                    main.post { showUpdateDialog(release) }
                }
            } catch (e: Exception) {
                // Update checks are non-blocking; do not interrupt normal app startup.
                android.util.Log.w("BYHIM_UPDATE", "Update check failed: ${e.message}")
            }
        }
    }

    private fun currentVersionCode(): Int = try {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            activity.packageManager.getPackageInfo(activity.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") activity.packageManager.getPackageInfo(activity.packageName, 0)
        }
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
    } catch (_: Exception) { 0 }

    private fun showUpdateDialog(release: ReleaseInfo) {
        if (activity.isFinishing || activity.isDestroyed) return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt(PREF_LAST_PROMPTED, -1) == release.versionCode) return
        AlertDialog.Builder(activity)
            .setTitle("تحديث جديد متاح")
            .setMessage("BY HIM ${release.versionName}\n\n${release.changelog}\n\nهل تريد تنزيل التحديث الآن؟")
            .setPositiveButton("تنزيل") { _, _ ->
                prefs.edit().putInt(PREF_LAST_PROMPTED, release.versionCode).apply()
                startDownload(release)
            }
            .setNegativeButton("لاحقاً") { _, _ -> prefs.edit().putInt(PREF_LAST_PROMPTED, release.versionCode).apply() }
            .show()
    }

    private fun startDownload(release: ReleaseInfo) {
        try {
            val request = DownloadManager.Request(Uri.parse(release.apkUrl))
                .setTitle("تحديث BY HIM ${release.versionName}")
                .setDescription("جارٍ تنزيل تحديث التطبيق")
                .setMimeType("application/vnd.android.package-archive")
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, "byhim-${release.versionName}.apk")
            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            downloadId = manager.enqueue(request)
            cancelled = false
            showProgressDialog()
            pollDownload(manager, release)
        } catch (e: Exception) {
            Toast.makeText(activity, "تعذر بدء التنزيل: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showProgressDialog() {
        val container = android.widget.LinearLayout(activity).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 28, 48, 12)
        }
        progressText = TextView(activity).apply { text = "جارٍ تجهيز التنزيل…" }
        progressBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 100
        }
        container.addView(progressText)
        container.addView(progressBar, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        progressDialog = AlertDialog.Builder(activity)
            .setTitle("تحديث BY HIM")
            .setView(container)
            .setNegativeButton("إلغاء") { _, _ -> cancelled = true }
            .setCancelable(false)
            .show()
    }

    private fun pollDownload(manager: DownloadManager, release: ReleaseInfo) {
        main.post(object : Runnable {
            override fun run() {
                if (cancelled) {
                    manager.remove(downloadId)
                    progressDialog?.dismiss()
                    return
                }
                val query = DownloadManager.Query().setFilterById(downloadId)
                manager.query(query).use { cursor ->
                    if (cursor == null || !cursor.moveToFirst()) {
                        failDownload("لم يتم العثور على مهمة التنزيل")
                        return
                    }
                    val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    if (total > 0) {
                        val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                        progressBar?.isIndeterminate = false
                        progressBar?.progress = percent
                        progressText?.text = "تم تنزيل $percent%"
                    }
                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            val uri = manager.getUriForDownloadedFile(downloadId)
                            if (uri == null) failDownload("تعذر فتح الملف بعد التنزيل")
                            else verifyAndInstall(uri, release)
                        }
                        DownloadManager.STATUS_FAILED -> {
                            val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                            failDownload("فشل التنزيل (رمز $reason)")
                        }
                        else -> main.postDelayed(this, 500)
                    }
                }
            }
        })
    }

    private fun verifyAndInstall(downloadUri: Uri, release: ReleaseInfo) {
        progressText?.text = "جارٍ التحقق من سلامة الملف…"
        executor.execute {
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                activity.contentResolver.openInputStream(downloadUri).use { input ->
                    requireNotNull(input) { "تعذر قراءة APK" }
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                }
                val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                require(actual.equals(release.sha256, ignoreCase = true)) { "فشل التحقق من SHA-256" }
                val output = File(activity.cacheDir, "updates").apply { mkdirs() }
                val apk = File(output, "byhim-update.apk")
                activity.contentResolver.openInputStream(downloadUri).use { input ->
                    requireNotNull(input) { "تعذر إعادة قراءة APK" }
                    FileOutputStream(apk).use { out -> input.copyTo(out) }
                }
                main.post {
                    progressDialog?.dismiss()
                    pendingApk = apk
                    installApkIfAllowed()
                }
            } catch (e: Exception) {
                main.post { failDownload("تعذر التحقق من التحديث: ${e.localizedMessage}") }
            }
        }
    }

    fun resumePendingInstall() {
        if (pendingApk?.exists() == true) installApkIfAllowed()
    }

    private fun installApkIfAllowed() {
        val apk = pendingApk ?: return
        if (!apk.exists()) return
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity)
                .setTitle("السماح بتثبيت التحديث")
                .setMessage("اسمح لـ BY HIM بتثبيت التطبيقات من هذا المصدر، ثم ارجع إلى التطبيق لإكمال التحديث.")
                .setPositiveButton("فتح الإعدادات") { _, _ ->
                    activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
                }
                .setNegativeButton("إلغاء", null)
                .show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(intent)
            pendingApk = null
        } catch (e: Exception) {
            Toast.makeText(activity, "تعذر فتح مثبت Android: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun failDownload(message: String) {
        progressDialog?.dismiss()
        if (!activity.isFinishing) Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
    }
}
