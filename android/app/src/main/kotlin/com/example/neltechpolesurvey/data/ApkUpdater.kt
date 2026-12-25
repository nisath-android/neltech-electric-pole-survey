package com.example.neltechpolesurvey.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.CookieHandler
import java.net.CookieManager
import java.net.HttpURLConnection
import java.net.URL

/**
 * Streams an updated APK from a Google Drive share link or direct HTTPS URL directly into
 * app-private cache (bypassing public Downloads) and launches Android's native Package Installer
 * via FileProvider so existing app data is preserved in-place (when signed with matching keystore).
 */
object ApkUpdater {

  sealed class UpdateResult {
    data object InstallerLaunched : UpdateResult()
    data object PermissionRequested : UpdateResult()
    data class Error(val message: String) : UpdateResult()
  }

  fun normalizeDownloadUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    val fileId = extractDriveFileId(trimmed)
    return if (fileId != null) {
      "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
    } else {
      trimmed
    }
  }

  private fun extractDriveFileId(url: String): String? {
    if (!url.contains("drive.google.com", ignoreCase = true) &&
      !url.contains("docs.google.com", ignoreCase = true)
    ) {
      return null
    }
    Regex("/file/d/([a-zA-Z0-9_-]+)").find(url)?.groupValues?.getOrNull(1)?.let { return it }
    Regex("[?&]id=([a-zA-Z0-9_-]+)").find(url)?.groupValues?.getOrNull(1)?.let { return it }
    return null
  }

  suspend fun downloadAndInstall(
    context: Context,
    rawUrl: String,
    onProgress: (Int) -> Unit = {}
  ): UpdateResult = withContext(Dispatchers.IO) {
    if (rawUrl.isBlank()) return@withContext UpdateResult.Error("Update URL is empty")

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      !context.packageManager.canRequestPackageInstalls()
    ) {
      withContext(Dispatchers.Main) {
        val permIntent = Intent(
          Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
          Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(permIntent)
      }
      return@withContext UpdateResult.PermissionRequested
    }

    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val apkFile = File(updatesDir, "neltech-update.apk")
    if (apkFile.exists()) apkFile.delete()

    return@withContext try {
      if (CookieHandler.getDefault() == null) {
        CookieHandler.setDefault(CookieManager())
      }
      val primaryUrl = normalizeDownloadUrl(rawUrl)
      var downloaded = downloadToFile(primaryUrl, apkFile, onProgress)

      // Handle Google Drive HTML virus-scan warning page if returned instead of binary APK
      if (!isValidApkFile(apkFile)) {
        val html = runCatching { apkFile.readText() }.getOrDefault("")
        val confirmedUrl = extractDriveConfirmUrl(html)
        if (confirmedUrl != null) {
          downloaded = downloadToFile(confirmedUrl, apkFile, onProgress)
        }
      }

      if (!downloaded || !isValidApkFile(apkFile)) {
        apkFile.delete()
        return@withContext UpdateResult.Error(
          "Could not stream APK from link. Make sure Drive file sharing is 'Anyone with link'."
        )
      }

      withContext(Dispatchers.Main) {
        val uri = FileProvider.getUriForFile(
          context,
          "${context.packageName}.fileprovider",
          apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
      }
      UpdateResult.InstallerLaunched
    } catch (t: Throwable) {
      apkFile.delete()
      UpdateResult.Error(t.message ?: "APK update failed")
    }
  }

  private fun downloadToFile(
    urlStr: String,
    dest: File,
    onProgress: (Int) -> Unit
  ): Boolean {
    var currentUrl = urlStr
    var hops = 0
    while (hops < 8) {
      val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        instanceFollowRedirects = false
        connectTimeout = 15000
        readTimeout = 30000
        setRequestProperty("User-Agent", "Mozilla/5.0 NelTechUpdater")
      }
      val code = conn.responseCode
      if (code in listOf(301, 302, 303, 307, 308)) {
        val next = conn.getHeaderField("Location") ?: return false
        currentUrl = if (next.startsWith("http")) next else URL(URL(currentUrl), next).toString()
        hops++
        continue
      }
      if (code !in 200..299) return false

      val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
      conn.inputStream.use { input ->
        FileOutputStream(dest).use { out ->
          val buf = ByteArray(16 * 1024)
          var readTotal = 0L
          while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
            readTotal += n
            if (total > 0) {
              onProgress(((readTotal * 100) / total).toInt().coerceIn(0, 100))
            }
          }
          out.flush()
        }
      }
      return dest.exists() && dest.length() > 0
    }
    return false
  }

  private fun extractDriveConfirmUrl(html: String): String? {
    val actionMatch = Regex("""action="(https://drive\.usercontent\.google\.com/download[^"]*)"""")
      .find(html)?.groupValues?.getOrNull(1)
    if (actionMatch != null) {
      val id = Regex("""name="id"\s+value="([^"]+)"""").find(html)?.groupValues?.getOrNull(1) ?: return null
      val uuid = Regex("""name="uuid"\s+value="([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
      val confirm = Regex("""name="confirm"\s+value="([^"]+)"""").find(html)?.groupValues?.getOrNull(1) ?: "t"
      return buildString {
        append(actionMatch).append("?id=").append(id)
        append("&export=download&confirm=").append(confirm)
        if (!uuid.isNullOrBlank()) append("&uuid=").append(uuid)
      }
    }
    val hrefMatch = Regex("""href="(/uc\?export=download[^"]+)"""").find(html)?.groupValues?.getOrNull(1)
    if (hrefMatch != null) {
      return "https://drive.google.com" + hrefMatch.replace("&amp;", "&")
    }
    return null
  }

  private fun isValidApkFile(file: File): Boolean {
    if (!file.exists() || file.length() < 10_000L) return false
    val header = ByteArray(2)
    file.inputStream().use { if (it.read(header) < 2) return false }
    // APK is a ZIP archive starting with 'P' 'K'
    return header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
  }
}
