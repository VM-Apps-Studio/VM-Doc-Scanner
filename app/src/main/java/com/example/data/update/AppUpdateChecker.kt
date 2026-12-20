package com.example.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val appKey: String,
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

sealed interface UpdateCheckResult {
    data class Success(val info: AppUpdateInfo) : UpdateCheckResult
    data class Failure(val message: String?) : UpdateCheckResult
}

sealed interface ApkDownloadResult {
    data class Success(val file: File) : ApkDownloadResult
    data class Failure(val message: String?) : ApkDownloadResult
}

object AppUpdateChecker {
    const val APP_KEY = "VM-Doc-Scanner"
    const val VERSIONS_URL =
        "https://raw.githubusercontent.com/VM-Apps-Studio/vm-app-releases/main/versions.json"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000

    private val INTERNAL_FILE_REF_REGEX = Regex(
        """\b[\w.-]+\.(?:kt|kts|java|xml|gradle|ya?ml|json|js|ts|jsx|tsx|pro|md|sh)\b""",
        RegexOption.IGNORE_CASE
    )
    private val INTERNAL_COMMIT_PREFIX_REGEX = Regex(
        """^(?:update\s+[\w-]+\s*:|auto[- ]?update\b|bump\s+version\b|merge\s+(?:pull\s+request|branch)\b|chore\s*[:(]|ci\s*[:(]|refactor\s*[:(]|initial(?:\s+commit)?\s*[:(])""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Filters out raw developer git commit messages and source/build filenames
     * so end users only see clean, human-readable release notes.
     */
    fun formatUserFacingNotes(rawNotes: String): String {
        val cleaned = rawNotes.trim()
        if (cleaned.isEmpty()) return ""
        return cleaned.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { line ->
                INTERNAL_COMMIT_PREFIX_REGEX.containsMatchIn(line) ||
                    INTERNAL_FILE_REF_REGEX.containsMatchIn(line)
            }
            .joinToString("\n")
    }

    fun isUpdateAvailable(currentVersionCode: Int, remote: AppUpdateInfo): Boolean =
        remote.versionCode > currentVersionCode && remote.apkUrl.startsWith("https://")

    fun parseUpdateInfo(json: String, appKey: String = APP_KEY): AppUpdateInfo? {
        if (json.isBlank()) return null
        val keyRegex = Regex(
            "\"${Regex.escape(appKey)}\"\\s*:\\s*\\{([^}]*)\\}",
            RegexOption.DOT_MATCHES_ALL
        )
        val block = keyRegex.find(json)?.groupValues?.getOrNull(1) ?: return null

        val code = Regex("\"versionCode\"\\s*:\\s*(\\d+)")
            .find(block)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        val name = extractJsonString(block, "versionName") ?: return null
        val apkUrl = extractJsonString(block, "apkUrl") ?: return null
        val notes = extractJsonString(block, "notes").orEmpty()

        return AppUpdateInfo(
            appKey = appKey,
            versionCode = code,
            versionName = name,
            apkUrl = apkUrl,
            notes = notes
        )
    }

    private fun extractJsonString(block: String, field: String): String? {
        val match = Regex("\"${Regex.escape(field)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            .find(block)?.groupValues?.getOrNull(1) ?: return null
        return match
            .replace("\\n", "\n")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }

    suspend fun checkForUpdate(
        versionsUrl: String = VERSIONS_URL,
        appKey: String = APP_KEY
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(versionsUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.Failure("RELEASE_CHANNEL_NOT_READY")
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Failure("HTTP $code")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val info = parseUpdateInfo(body, appKey)
                ?: return@withContext UpdateCheckResult.Failure("APP_ENTRY_NOT_FOUND")
            UpdateCheckResult.Success(info)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            UpdateCheckResult.Failure(e.message)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadApk(
        apkUrl: String,
        destFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): ApkDownloadResult = withContext(Dispatchers.IO) {
        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        var conn: HttpURLConnection? = null
        try {
            destFile.parentFile?.mkdirs()
            if (partFile.exists()) partFile.delete()
            conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 30_000
                requestMethod = "GET"
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext ApkDownloadResult.Failure("HTTP $code")
            }
            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, totalBytes)
                    }
                    output.fd.sync()
                }
            }
            if (!partFile.exists() || partFile.length() == 0L) {
                partFile.delete()
                return@withContext ApkDownloadResult.Failure("Downloaded APK is empty")
            }
            if (destFile.exists()) destFile.delete()
            check(partFile.renameTo(destFile)) { "Could not finalize APK file" }
            ApkDownloadResult.Success(destFile)
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (e: Exception) {
            partFile.delete()
            ApkDownloadResult.Failure(e.message)
        } finally {
            conn?.disconnect()
        }
    }

    fun installApk(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.1f MB", mb)
    }
}
