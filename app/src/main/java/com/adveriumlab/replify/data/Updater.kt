package com.adveriumlab.replify.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.adveriumlab.replify.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** The newest app the Admin uploaded (Admin → Landing page & app). */
data class Release(val version: String, val code: Int, val size: Long, val sha256: String, val notes: String?, val required: Boolean)

/**
 * Checks the Replify server for a newer app, downloads it, checks that the file is exactly the one the Admin
 * uploaded (SHA-256), and opens Android's installer. Android always asks the person before installing.
 */
class Updater(private val context: Context, private val store: Store) {

    /** A newer app, when there is one. Screens show a banner (or a blocking screen when `required`). */
    var available by mutableStateOf<Release?>(null)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set

    private var lastCheck = 0L
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val currentVersion: String get() = BuildConfig.VERSION_NAME
    val currentCode: Int get() = BuildConfig.VERSION_CODE

    /** Looks for a newer app; by itself at most every 3 hours, or now when `force`. Returns it, or null. */
    suspend fun check(force: Boolean = false): Release? = withContext(Dispatchers.IO) {
        if (!BuildConfig.SELF_UPDATE) return@withContext null      // Google Play versions are updated by Play
        val now = System.currentTimeMillis()
        if (!force && now - lastCheck < 3 * 60 * 60 * 1000L) return@withContext available
        lastCheck = now
        try {
            val req = Request.Builder().url(store.server + "/api/v1/app/release").get().build()
            val text = http.newCall(req).execute().use { r ->
                if (r.code != 200) throw IOException("The server answered ${r.code}.")
                r.body?.string() ?: ""
            }
            val o = JSONObject(text)
            val rel = if (o.optBoolean("available")) Release(
                version = o.optString("version"),
                code = o.optInt("version_code", 0),
                size = o.optLong("size"),
                sha256 = o.optString("sha256"),
                notes = o.str("notes"),
                required = o.optBoolean("required", false),
            ) else null
            lastError = null
            available = rel?.takeIf { it.code > currentCode }
            available
        } catch (e: Exception) {
            lastError = "Could not check for updates: ${e.message ?: "no connection"}"
            available
        }
    }

    /** Android 8+: Replify must be allowed to install apps (once). */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Downloads the app (reporting 0..1 progress) and checks its SHA-256. */
    suspend fun download(rel: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { if (!it.name.contains(rel.version)) it.delete() }   // old downloads
        val file = File(dir, "Replify-${rel.version}.apk")
        if (file.isFile && sha256(file).equals(rel.sha256, ignoreCase = true)) return@withContext file
        val tmp = File(dir, file.name + ".part")
        val req = Request.Builder().url(store.server + "/download/replify.apk").get().build()
        try {
            http.newCall(req).execute().use { r ->
                if (r.code != 200) throw IOException("The server answered ${r.code}.")
                val body = r.body ?: throw IOException("Empty answer")
                val total = if (body.contentLength() > 0) body.contentLength() else rel.size
                var done = 0L
                body.byteStream().use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } catch (e: IOException) {
            tmp.delete()
            throw ApiException(0, "Download stopped: ${e.message}. Check the internet and try again.")
        }
        if (!sha256(tmp).equals(rel.sha256, ignoreCase = true)) {
            tmp.delete()
            throw ApiException(0, "The downloaded file is not the one the Admin uploaded, so it was not installed. Try again.")
        }
        if (!tmp.renameTo(file)) throw ApiException(0, "Could not save the update.")
        file
    }

    /** Opens Android's own installer for the downloaded file. */
    fun install(activity: Context, file: File) {
        val uri = FileProvider.getUriForFile(activity, activity.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(intent)
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
