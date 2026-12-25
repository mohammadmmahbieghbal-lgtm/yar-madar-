package ir.yarmadar.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdate(val versionCode: Int, val versionName: String, val apkUrl: String, val requiresManualInstall: Boolean)

object UpdateManager {
    private const val RELEASE_API = "https://api.github.com/repos/mohammadmmahbieghbal-lgtm/yar-madar-/releases/latest"

    suspend fun check(context: Context): AppUpdate? = withContext(Dispatchers.IO) {
        val connection = (URL(RELEASE_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "YarMadar-Android")
        }
        try {
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name").removePrefix("v")
            val remoteCode = tag.toIntOrNull() ?: return@withContext null
            val currentCode = context.packageManager.getPackageInfo(context.packageName, 0).versionCode
            if (remoteCode <= currentCode) return@withContext null
            val assets = json.optJSONArray("assets") ?: return@withContext null
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name") == "Yar-Madar.apk") {
                    apkUrl = asset.optString("browser_download_url")
                    break
                }
            }
            val url = apkUrl ?: return@withContext null
            AppUpdate(remoteCode, json.optString("name", "نسخه جدید"), url, currentCode < 23)
        } finally {
            connection.disconnect()
        }
    }

    fun downloadAndInstall(context: Context, url: String) {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, "ابتدا مجوز نصب برنامه از این منبع را فعال کنید، سپس دوباره به‌روزرسانی را بزنید.", Toast.LENGTH_LONG).show()
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("به‌روزرسانی یار مادر")
            .setDescription("در حال دریافت نسخه جدید…")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "Yar-Madar-update.apk")
        val downloadId = manager.enqueue(request)
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
                try { ctx.unregisterReceiver(this) } catch (_: Exception) {}
                val uri = manager.getUriForDownloadedFile(downloadId) ?: return
                val install = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(install)
            }
        }
        ContextCompat.registerReceiver(context.applicationContext, receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_NOT_EXPORTED)
        Toast.makeText(context, "دانلود به‌روزرسانی شروع شد؛ پس از پایان، نصب را تأیید کنید.", Toast.LENGTH_LONG).show()
    }
}
