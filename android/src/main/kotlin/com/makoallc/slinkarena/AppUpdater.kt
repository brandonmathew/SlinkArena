package com.makoallc.slinkarena

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * In-app auto-updater (plan §8, day-1 integration).
 *
 * - Checks this repo's GitHub Releases. STABLE channel: only full releases.
 *   BETA channel: pre-releases included (beta is a release channel, not a
 *   branch).
 * - Downloads the APK asset **in-app** (HttpURLConnection — never Android
 *   DownloadManager) plus the `SHA256SUMS.txt` checksum asset published with
 *   the release, and verifies the APK's SHA-256 before offering install.
 * - Install happens only via the Android package-installer intent after the
 *   user taps Install. No silent installs.
 */
object AppUpdater {
    private const val RELEASES_URL =
        "https://api.github.com/repos/brandonmathew/SlinkArena/releases?per_page=20"
    private const val CHECKSUM_ASSET = "SHA256SUMS.txt"

    private val executor = Executors.newSingleThreadExecutor()

    data class UpdateInfo(
        val tag: String,
        val versionName: String,
        val apkName: String,
        val apkUrl: String,
        val checksumUrl: String?
    )

    sealed class CheckResult {
        data class UpdateAvailable(val info: UpdateInfo) : CheckResult()
        object UpToDate : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    fun checkForUpdate(
        channel: UpdateChannel,
        currentVersionName: String,
        onResult: (CheckResult) -> Unit
    ) {
        executor.execute {
            val result = try {
                doCheck(channel, currentVersionName)
            } catch (e: Exception) {
                AppLogger.log("Updater", "check failed: $e")
                CheckResult.Error(e.message ?: "unknown error")
            }
            onResult(result)
        }
    }

    private fun doCheck(channel: UpdateChannel, currentVersionName: String): CheckResult {
        AppLogger.log("Updater", "checking releases (channel=$channel, current=$currentVersionName)")
        val json = httpGetText(RELEASES_URL)
        val releases = JSONArray(json)
        for (i in 0 until releases.length()) {
            val rel = releases.getJSONObject(i)
            val prerelease = rel.optBoolean("prerelease", false)
            if (channel == UpdateChannel.STABLE && prerelease) continue
            val tag = rel.optString("tag_name")
            val version = tag.removePrefix("v")
            val assets = rel.optJSONArray("assets") ?: continue
            var apkName: String? = null
            var apkUrl: String? = null
            var checksumUrl: String? = null
            for (j in 0 until assets.length()) {
                val asset = assets.getJSONObject(j)
                val name = asset.optString("name")
                when {
                    name.endsWith(".apk") -> {
                        apkName = name
                        apkUrl = asset.optString("browser_download_url")
                    }
                    name == CHECKSUM_ASSET ->
                        checksumUrl = asset.optString("browser_download_url")
                }
            }
            if (apkUrl == null) continue
            // Releases are returned newest first; the first usable one on this
            // channel is the candidate. Only offer it if it is actually newer.
            return if (compareVersions(version, currentVersionName) > 0) {
                AppLogger.log("Updater", "update available: $tag")
                CheckResult.UpdateAvailable(UpdateInfo(tag, version, apkName ?: "app.apk", apkUrl, checksumUrl))
            } else {
                AppLogger.log("Updater", "up to date (latest on channel: $tag)")
                CheckResult.UpToDate
            }
        }
        AppLogger.log("Updater", "no releases found on channel $channel")
        return CheckResult.UpToDate
    }

    /**
     * Downloads the APK + checksum, verifies SHA-256, and returns the APK
     * file. [onProgress] receives 0..100. Throws on any failure — a checksum
     * mismatch or a missing checksum asset is a hard failure, never a pass.
     */
    fun downloadAndVerify(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit
    ): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "updates").apply { mkdirs() }
        val apkFile = File(dir, info.apkName)
        downloadToFile(info.apkUrl, apkFile, onProgress)

        val checksumUrl = info.checksumUrl
            ?: throw IllegalStateException("release ${info.tag} has no $CHECKSUM_ASSET asset; refusing to install unverified APK")
        val checksumText = httpGetText(checksumUrl)
        val expected = checksumText.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.endsWith(info.apkName) }
            ?.split(Regex("\\s+"))?.firstOrNull()?.lowercase()
            ?: throw IllegalStateException("no checksum entry for ${info.apkName} in $CHECKSUM_ASSET")
        val actual = sha256Hex(apkFile)
        AppLogger.log("Updater", "SHA-256 expected=$expected actual=$actual")
        if (!expected.equals(actual, ignoreCase = true)) {
            apkFile.delete()
            throw IllegalStateException("SHA-256 mismatch for ${info.apkName}; download discarded")
        }
        AppLogger.log("Updater", "download verified: ${apkFile.absolutePath}")
        return apkFile
    }

    /** Hands the verified APK to the Android package installer. User taps
     *  through the system install prompt — this never installs silently. */
    fun installApk(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        AppLogger.log("Updater", "launching installer for ${apkFile.name}")
        context.startActivity(intent)
    }

    private fun httpGetText(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "SlinkArena-Updater")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode} for $url")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadToFile(url: String, dest: File, onProgress: (Int) -> Unit) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "SlinkArena-Updater")
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode} downloading update")
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                dest.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        read += n
                        if (total > 0) onProgress((read * 100 / total).toInt())
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Compares version names like "0.1.0" / "0.1.0-beta.2": returns >0 if [a]
     * is newer than [b]. A stable release beats a beta of the same core
     * version; betas compare by their number.
     */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String): Pair<List<Int>, Int?> {
            val core = v.substringBefore('-')
            val beta = v.substringAfter('-', "").removePrefix("beta.").toIntOrNull()
            val nums = core.split('.').map { it.toIntOrNull() ?: 0 }
            return nums to beta
        }
        val (ac, ab) = parts(a)
        val (bc, bb) = parts(b)
        val size = maxOf(ac.size, bc.size)
        for (i in 0 until size) {
            val diff = (ac.getOrElse(i) { 0 }) - (bc.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        // Same core version: stable (null beta) > any beta; else compare beta no.
        if (ab == null && bb == null) return 0
        if (ab == null) return 1
        if (bb == null) return -1
        return ab - bb
    }
}
