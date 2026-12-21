package com.example.update

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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

/**
 * Self-contained In-App Auto-Updater connected to VM-Apps-Studio/vm-app-releases.
 * Smartly checks both "vm-doc-scanner" and "VM-Doc-Scanner" keys (picks the highest
 * versionCode) so case mismatches in versions.json never hide a newer release.
 */
object AppUpdater {
    private const val VERSIONS_URL =
        "https://raw.githubusercontent.com/VM-Apps-Studio/vm-app-releases/main/versions.json"
    private val KNOWN_KEYS = listOf("vm-doc-scanner", "VM-Doc-Scanner", "vmdocscanner")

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
            // Fallback: scan any key matching doc+scanner case-insensitively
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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Remove older cached APKs to keep storage clean
            dir.listFiles()?.forEach { it.delete() }
            val outFile = File(dir, "vm-doc-scanner-v${update.versionName}.apk")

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
                FileOutputStream(outFile).use { output ->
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

            withContext(Dispatchers.Main) {
                launchInstaller(context, outFile)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun launchInstaller(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            Toast.makeText(
                context,
                "Allow install permission, then tap Update again",
                Toast.LENGTH_LONG
            ).show()
            return
        }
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
                Text(
                    text = if (isHindi) {
                        "वर्ज़न ${BuildConfig.VERSION_NAME} → ${update.versionName}"
                    } else {
                        "Version ${BuildConfig.VERSION_NAME} → ${update.versionName}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (update.notes.isNotBlank()) {
                    Text(
                        text = update.notes,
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
                        res.onSuccess { onDismiss() }
                            .onFailure {
                                errorMsg = if (isHindi) "डाउनलोड विफल: ${it.message}"
                                else "Download failed: ${it.message}"
                            }
                    }
                }
            ) {
                Text(if (isHindi) "अभी अपडेट करें" else "Update Now")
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
