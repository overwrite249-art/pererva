package ua.pererva.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Self-update from GitHub Releases: looks at the latest release of overwrite249-art/pererva,
 * downloads its APK and hands it to PackageInstaller (Android shows its usual "Update?" dialog).
 * The release APKs are signed with the same key, so they install over this one.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/overwrite249-art/pererva/releases/latest"
    private const val PREFS = "updater"

    data class Release(val version: String, val apkUrl: String, val notes: String)

    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "0"

    /** "2.10.0" > "2.9.1" */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = current.removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** The latest release if it's newer than this app, else null (also null when offline). */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val c = (URL(LATEST).openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 8000
                readTimeout = 8000
            }
            val json = c.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(json)
            val tag = o.getString("tag_name").removePrefix("v")
            val assets = o.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") }
                ?.getString("browser_download_url") ?: return@runCatching null
            context.getSharedPreferences(PREFS, 0).edit().putLong("checked", System.currentTimeMillis()).apply()
            if (isNewer(tag, currentVersion(context))) Release(tag, apk, o.optString("body")) else null
        }.getOrNull()
    }

    /** Android 8+: the user must allow "install unknown apps" for Перерва once. */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** Downloads the APK ([onProgress] 0..1) and starts the system install. Throws on failure. */
    suspend fun downloadAndInstall(context: Context, release: Release, onProgress: (Float) -> Unit) {
        val file = File(context.cacheDir, "pererva-update.apk")
        withContext(Dispatchers.IO) {
            var url = URL(release.apkUrl)
            var c: HttpURLConnection
            var hops = 0
            while (true) {   // GitHub redirects to its file CDN
                c = (url.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10000
                    readTimeout = 20000
                }
                val code = c.responseCode
                if (code in 300..399 && hops++ < 5) {
                    url = URL(url, c.getHeaderField("Location"))
                    c.disconnect()
                    continue
                }
                if (code != 200) error("HTTP $code")
                break
            }
            val total = c.contentLengthLong.takeIf { it > 0 } ?: -1L
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) withContext(Dispatchers.Main) { onProgress(done.toFloat() / total) }
                    }
                }
            }
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("pererva.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val pi = PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallResultReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
                )
                session.commit(pi.intentSender)
            }
        }
    }
}

/** PackageInstaller reports here; when Android needs the user to confirm, show its dialog. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { context.startActivity(it) } }
        }
    }
}
