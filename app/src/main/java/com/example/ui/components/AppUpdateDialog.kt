package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.update.ApkDownloadResult
import com.example.data.update.AppUpdateChecker
import com.example.data.update.AppUpdateInfo
import com.example.data.update.UpdateCheckResult
import com.example.i18n.I18n
import com.example.i18n.Language
import com.example.ui.theme.VmGlass
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpdateDialogState {
    data object Checking : UpdateDialogState
    data object UpToDate : UpdateDialogState
    data class Available(val info: AppUpdateInfo) : UpdateDialogState
    data class Downloading(val info: AppUpdateInfo) : UpdateDialogState
    data class Error(val message: String?) : UpdateDialogState
}

@Composable
fun AppUpdateDialog(
    lang: Language,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var uiState by remember { mutableStateOf<UpdateDialogState>(UpdateDialogState.Checking) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(-1L) }

    fun runCheck() {
        uiState = UpdateDialogState.Checking
        scope.launch {
            when (val res = AppUpdateChecker.checkForUpdate()) {
                is UpdateCheckResult.Success -> {
                    val remote = res.info
                    uiState = if (AppUpdateChecker.isUpdateAvailable(BuildConfig.VERSION_CODE, remote)) {
                        UpdateDialogState.Available(remote)
                    } else {
                        UpdateDialogState.UpToDate
                    }
                }
                is UpdateCheckResult.Failure -> {
                    uiState = UpdateDialogState.Error(res.message)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        runCheck()
    }

    AlertDialog(
        onDismissRequest = {
            if (uiState !is UpdateDialogState.Downloading) onDismiss()
        },
        containerColor = VmGlass.surfaceColor(MaterialTheme.colorScheme),
        shape = RoundedCornerShape(24.dp),
        title = { Text(I18n.get("update_dialog_title", lang)) },
        text = {
            when (val s = uiState) {
                UpdateDialogState.Checking -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = I18n.get("update_checking_msg", lang),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                UpdateDialogState.UpToDate -> {
                    Text(
                        text = I18n.get("update_up_to_date_msg", lang)
                            .replace("%s", BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                is UpdateDialogState.Available -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = I18n.get("update_available_msg", lang)
                                .replace("%1\$s", s.info.versionName)
                                .replace("%2\$s", BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val cleanNotes = remember(s.info.notes) {
                            AppUpdateChecker.formatUserFacingNotes(s.info.notes)
                        }
                        Text(
                            text = cleanNotes.ifBlank { I18n.get("update_generic_notes", lang) },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is UpdateDialogState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = I18n.get("update_downloading_msg", lang)
                                .replace("%s", s.info.versionName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "${AppUpdateChecker.formatBytes(downloadedBytes)} / ${AppUpdateChecker.formatBytes(totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = AppUpdateChecker.formatBytes(downloadedBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is UpdateDialogState.Error -> {
                    val msg = when (s.message) {
                        "RELEASE_CHANNEL_NOT_READY", "APP_ENTRY_NOT_FOUND" ->
                            I18n.get("update_channel_not_ready", lang)
                        else -> I18n.get("update_error_msg", lang)
                            .replace("%s", s.message ?: "")
                    }
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            when (val s = uiState) {
                is UpdateDialogState.Available -> {
                    TextButton(
                        onClick = {
                            uiState = UpdateDialogState.Downloading(s.info)
                            downloadedBytes = 0L
                            totalBytes = -1L
                            scope.launch {
                                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                                val apkFile = File(updatesDir, "VM-Doc-Scanner-v${s.info.versionName}.apk")
                                when (val res = AppUpdateChecker.downloadApk(
                                    apkUrl = s.info.apkUrl,
                                    destFile = apkFile,
                                    onProgress = { got, tot ->
                                        downloadedBytes = got
                                        totalBytes = tot
                                    }
                                )) {
                                    is ApkDownloadResult.Success -> {
                                        onDismiss()
                                        AppUpdateChecker.installApk(context, res.file)
                                    }
                                    is ApkDownloadResult.Failure -> {
                                        uiState = UpdateDialogState.Error(res.message)
                                    }
                                }
                            }
                        }
                    ) {
                        Text(I18n.get("update_download_install", lang))
                    }
                }
                is UpdateDialogState.Error -> {
                    TextButton(onClick = { runCheck() }) {
                        Text(I18n.get("update_retry", lang))
                    }
                }
                else -> {}
            }
        },
        dismissButton = {
            if (uiState !is UpdateDialogState.Downloading) {
                TextButton(onClick = onDismiss) {
                    Text(I18n.get("update_close", lang))
                }
            }
        }
    )
}
