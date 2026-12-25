package ir.yarmadar.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.database.Cursor
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppUpdate(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String
)

data class DownloadProgress(
    val id: Long,
    val status: Int,
    val downloaded: Long,
    val total: Long,
    val reason: Int = 0
) {
    val percent: Int get() = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
    val isRunning: Boolean get() = status == DownloadManager.STATUS_PENDING || status == DownloadManager.STATUS_RUNNING || status == DownloadManager.STATUS_PAUSED
    val isSuccessful: Boolean get() = status == DownloadManager.STATUS_SUCCESSFUL
    val isFailed: Boolean get() = status == DownloadManager.STATUS_FAILED
}

object UpdateManager {
    private const val RELEASE_API = "https://api.github.com/repos/mohammadmmahbieghbal-lgtm/yar-madar-/releases/latest"
    private const val PREFS = "yar_madar_updates"
    private const val KEY_DOWNLOAD_ID = "active_download_id"
    private const val APK_NAME = "Yar-Madar-update.apk"

    suspend fun check(context: Context): AppUpdate? = withContext(Dispatchers.IO) {
        val connection = (URL(RELEASE_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "YarMadar-Android")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("GitHub HTTP $code: $detail")
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (json.optBoolean("draft", false)) return@withContext null
            val tag = json.optString("tag_name").trim().removePrefix("v")
            val remoteCode = tag.toIntOrNull() ?: throw IOException("نسخه منتشرشده معتبر نیست")
            val packageInfo = if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val currentCode = if (Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode.toInt() else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
            if (remoteCode <= currentCode) return@withContext null

            val assets = json.optJSONArray("assets") ?: throw IOException("فایل نصب در انتشار پیدا نشد")
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name") == "Yar-Madar.apk" && asset.optLong("size", 0L) > 0L) {
                    apkUrl = asset.optString("browser_download_url").takeIf { it.startsWith("https://") }
                    break
                }
            }
            val url = apkUrl ?: throw IOException("فایل APK نسخه جدید موجود نیست")
            AppUpdate(
                remoteCode,
                json.optString("name").ifBlank { "نسخه $tag" },
                url,
                json.optString("body").take(1200)
            )
        } finally {
            connection.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun startDownload(context: Context, url: String): Long {
        require(url.startsWith("https://")) { "آدرس دانلود امن نیست" }
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previousId = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        if (previousId != -1L) {
            try {
                val previous = getProgress(context, previousId)
                if (previous?.isRunning == true) manager.remove(previousId)
            } catch (_: Exception) { }
        }

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("به‌روزرسانی یار مادر")
            .setDescription("دریافت فایل نصب امن")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, APK_NAME)

        val id = manager.enqueue(request)
        prefs.edit().putLong(KEY_DOWNLOAD_ID, id).apply()
        return id
    }

    fun savedDownloadId(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DOWNLOAD_ID, -1L)

    fun getProgress(context: Context, id: Long): DownloadProgress? {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        var cursor: Cursor? = null
        return try {
            val resultCursor = manager.query(DownloadManager.Query().setFilterById(id)) ?: return null
            cursor = resultCursor
            if (!resultCursor.moveToFirst()) return null
            fun value(column: String): Int {
                val index = resultCursor.getColumnIndex(column)
                return if (index >= 0) resultCursor.getInt(index) else 0
            }
            fun longValue(column: String): Long {
                val index = resultCursor.getColumnIndex(column)
                return if (index >= 0) resultCursor.getLong(index) else 0L
            }
            DownloadProgress(
                id = id,
                status = value(DownloadManager.COLUMN_STATUS),
                downloaded = longValue(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
                total = longValue(DownloadManager.COLUMN_TOTAL_SIZE_BYTES),
                reason = value(DownloadManager.COLUMN_REASON)
            )
        } catch (_: Exception) {
            null
        } finally {
            cursor?.close()
        }
    }

    fun installDownloaded(context: Context, id: Long): Boolean {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val uri = manager.getUriForDownloadedFile(id) ?: return false
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_DOWNLOAD_ID).apply()
        return true
    }

    fun clearDownload(context: Context, id: Long) {
        try {
            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(id)
        } catch (_: Exception) { }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_DOWNLOAD_ID).apply()
    }
}
