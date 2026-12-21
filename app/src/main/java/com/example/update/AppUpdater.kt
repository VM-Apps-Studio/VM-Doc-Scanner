package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class RemoteAppUpdate(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

enum class InstallOutcome {
    LAUNCHED_INSTALLER,
    NEEDS_PERMISSION
}

/**
 * Self-contained In-App Auto-Updater connected to VM-Apps-Studio/vm-app-releases.
 * - Checks both "vm-doc-scanner" and "VM-Doc-Scanner" keys (picks highest versionCode).
 * - Atomically caches downloaded APKs (.part -> .apk) and reuses valid downloads.
 * - Remembers pending installs across Android "Install unknown apps" Settings redirect
 *   and auto-launches the installer on ON_RESUME without re-downloading.
 */
object AppUpdater {
    private const val VERSIONS_URL =
        "https://raw.githubusercontent.com/VM-Apps-Studio/vm-app-releases/main/versions.json"
    private const val PREFS_NAME = "vm_auto_updater_prefs"
    private const val KEY_PENDING_APK = "pending_apk_path"
    private val KNOWN_KEYS = listOf("vm-doc-scanner", "VM-Doc-Scanner", "vmdocscanner")

    @Volatile
    private var pendingInstallApk: File? = null

    private fun apkFileFor(context: Context, update: RemoteAppUpdate): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeName = update.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, "vm-doc-scanner-v${safeName}-b${update.versionCode}.apk")
    }

    @Suppress("DEPRECATION")
    private val TECH_NOISE_REGEX = Regex(
        """(\.kt|\.kts|\.java|\.xml|\.gradle|\.json|\.js|\.css|\.html|\.zip|\bfiles?\s*\(|\+\d+\s+more|\bUpdate\s+[\w-]+:|\b(?:feat|fix|chore|refactor|ci|docs)\s*\()""",
        RegexOption.IGNORE_CASE
    )

    fun cleanReleaseNotes(raw: String, isHindi: Boolean): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || TECH_NOISE_REGEX.containsMatchIn(trimmed)) {
            return if (isHindi) "बग सुधार, बेहतर स्थिरता और परफॉर्मेंस अपडेट।"
            else "Bug fixes, stability and performance improvements."
        }
        return trimmed
    }

        fun getCachedApkIfValid(context: Context, update: RemoteAppUpdate): File? {
        return try {
            val file = apkFileFor(context, update)
            if (!file.exists() || file.length() < 1_000_000L) return null
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }
            if (info == null || info.packageName != context.packageName) return null
            val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
            if (archiveCode >= update.versionCode.toLong()) file else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun savePendingApk(context: Context, file: File?) {
        pendingInstallApk = file
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            if (file != null) putString(KEY_PENDING_APK, file.absolutePath)
            else remove(KEY_PENDING_APK)
            apply()
        }
    }

    /**
     * Call from MainActivity.onResume(): if the user was redirected to "Install unknown apps",
     * enabled permission, and returned to the app, immediately launch the cached APK installer.
     */
    fun resumePendingInstallIfAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return false
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val file = pendingInstallApk
            ?: prefs.getString(KEY_PENDING_APK, null)?.let { File(it) }
            ?: return false
        if (!file.exists() || file.length() < 1_000_000L) {
            savePendingApk(context, null)
            return false
        }
        savePendingApk(context, null)
        return try {
            openPackageInstaller(context, file)
            true
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun checkForUpdate(): RemoteAppUpdate? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(VERSIONS_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val root = JSONObject(body)
            var best: RemoteAppUpdate? = null
            for (key in KNOWN_KEYS) {
                val obj = root.optJSONObject(key) ?: continue
                val vCode = obj.optInt("versionCode", 0)
                val vName = obj.optString("versionName", "").ifBlank { vCode.toString() }
                val url = obj.optString("apkUrl", "").ifBlank { obj.optString("downloadUrl", "") }
                val notes = obj.optString("notes", "").ifBlank { obj.optString("releaseNotes", "") }
                if (url.isNotBlank() && (best == null || vCode > best.versionCode)) {
                    best = RemoteAppUpdate(vCode, vName, url, notes)
                }
            }
            if (best == null) {
                val iter = root.keys()
                while (iter.hasNext()) {
                    val k = iter.next()
                    if (k.lowercase().contains("doc") && k.lowercase().contains("scan")) {
                        val obj = root.optJSONObject(k) ?: continue
                        val vCode = obj.optInt("versionCode", 0)
                        val vName = obj.optString("versionName", "").ifBlank { vCode.toString() }
                        val url = obj.optString("apkUrl", "").ifBlank { obj.optString("downloadUrl", "") }
                        val notes = obj.optString("notes", "").ifBlank { obj.optString("releaseNotes", "") }
                        if (url.isNotBlank() && (best == null || vCode > best.versionCode)) {
                            best = RemoteAppUpdate(vCode, vName, url, notes)
                        }
                    }
                }
            }

            if (best != null && best.versionCode > BuildConfig.VERSION_CODE) best else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        update: RemoteAppUpdate,
        onProgress: (Float) -> Unit
    ): Result<InstallOutcome> = withContext(Dispatchers.IO) {
        try {
            val outFile = apkFileFor(context, update)
            val cached = getCachedApkIfValid(context, update)
            val targetApk: File = if (cached != null) {
                withContext(Dispatchers.Main) { onProgress(1f) }
                cached
            } else {
                val dir = outFile.parentFile ?: File(context.cacheDir, "updates").apply { mkdirs() }
                // Clean only stale files from other versions; never delete the current version cache
                dir.listFiles()?.forEach {
                    if (it.absolutePath != outFile.absolutePath) it.delete()
                }
                val partFile = File(dir, "${outFile.name}.part")
                if (partFile.exists()) partFile.delete()

                val conn = (URL(update.apkUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                if (conn.responseCode !in 200..299) {
                    conn.disconnect()
                    return@withContext Result.failure(IllegalStateException("HTTP ${conn.responseCode}"))
                }

                val total = conn.contentLengthLong
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                val p = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                withContext(Dispatchers.Main) { onProgress(p) }
                            }
                        }
                    }
                }
                conn.disconnect()

                if (outFile.exists()) outFile.delete()
                if (!partFile.renameTo(outFile)) {
                    partFile.copyTo(outFile, overwrite = true)
                    partFile.delete()
                }
                outFile
            }

            val outcome = withContext(Dispatchers.Main) {
                launchInstaller(context, targetApk)
            }
            Result.success(outcome)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun launchInstaller(context: Context, apkFile: File): InstallOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            savePendingApk(context, apkFile)
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            Toast.makeText(
                context,
                "Enable install permission and press Back — install starts automatically",
                Toast.LENGTH_LONG
            ).show()
            return InstallOutcome.NEEDS_PERMISSION
        }
        savePendingApk(context, null)
        openPackageInstaller(context, apkFile)
        return InstallOutcome.LAUNCHED_INSTALLER
    }

    private fun openPackageInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

/**
 * UI Engine v2.0 styled Update Dialog (surfaceContainerHigh, 22dp radius, full-pill buttons).
 */
@Composable
fun UpdateAvailableDialog(
    context: Context,
    update: RemoteAppUpdate,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var awaitingPermission by remember { mutableStateOf(false) }
    var isCached by remember(update.versionCode) {
        mutableStateOf(AppUpdater.getCachedApkIfValid(context, update) != null)
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(22.dp),
        onDismissRequest = { if (!downloading) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isHindi) "नया अपडेट उपलब्ध" else "Update Available",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isHindi) {
                            "वर्ज़न: ${BuildConfig.VERSION_NAME} → ${update.versionName}"
                        } else {
                            "Version: ${BuildConfig.VERSION_NAME} → ${update.versionName}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isHindi) "बिल्ड: ${update.versionCode}" else "Build: ${update.versionCode}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = AppUpdater.cleanReleaseNotes(update.notes, isHindi),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (awaitingPermission) {
                    Text(
                        text = if (isHindi) {
                            "इंस्टॉल अनुमति चालू करके वापस आएँ — डाउनलोड सुरक्षित है, इंस्टॉल अपने आप शुरू होगा।"
                        } else {
                            "Enable install permission and return — download is saved, install will resume automatically."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (isCached && !downloading) {
                    Text(
                        text = if (isHindi) {
                            "अपडेट पहले से डाउनलोड है — इंस्टॉल करने के लिए तैयार।"
                        } else {
                            "Update already downloaded — ready to install."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = if (isHindi) "डाउनलोड हो रहा है... ${(progress * 100).toInt()}%"
                            else "Downloading... ${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !downloading,
                shape = CircleShape,
                onClick = {
                    downloading = true
                    errorMsg = null
                    scope.launch {
                        val res = AppUpdater.downloadAndInstall(context, update) { progress = it }
                        downloading = false
                        res.onSuccess { outcome ->
                            isCached = true
                            if (outcome == InstallOutcome.NEEDS_PERMISSION) {
                                awaitingPermission = true
                            } else {
                                awaitingPermission = false
                                onDismiss()
                            }
                        }.onFailure {
                            errorMsg = if (isHindi) "डाउनलोड विफल: ${it.message}"
                            else "Download failed: ${it.message}"
                        }
                    }
                }
            ) {
                val label = when {
                    isCached || awaitingPermission -> if (isHindi) "इंस्टॉल करें" else "Install Now"
                    else -> if (isHindi) "अभी अपडेट करें" else "Update Now"
                }
                Text(label)
            }
        },
        dismissButton = {
            if (!downloading) {
                TextButton(onClick = onDismiss) {
                    Text(if (isHindi) "बाद में" else "Later")
                }
            }
        }
    )
}
