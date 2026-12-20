package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.i18n.I18n
import com.example.i18n.Language
import com.example.processing.GallerySaver
import com.example.ui.Screen
import com.example.ui.components.*
import com.example.ui.theme.AppAccent
import com.example.ui.viewmodel.ScannerViewModel
import com.example.ui.viewmodel.ThemeMode
import kotlinx.coroutines.launch
import com.example.ui.theme.VmGlass
import com.example.ui.components.AppUpdateDialog
import androidx.compose.material.icons.rounded.SystemUpdate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ScannerViewModel,
    modifier: Modifier = Modifier
) {
    BackHandler {
        viewModel.navigateBack()
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lang by viewModel.language.collectAsState()
    val storageInfo by viewModel.storageInfo.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val accent by viewModel.accent.collectAsState()
    val amoledBlack by viewModel.amoledBlack.collectAsState()
    val snapOn by viewModel.snapStandardSizes.collectAsState()

    val isHindi = lang == Language.HINDI

    var showEraseConfirmDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    // Where exported files are saved
    var saveLocationText by remember { mutableStateOf(GallerySaver.describeLocation(context)) }
    var hasCustomFolder by remember { mutableStateOf(GallerySaver.customTreeUri(context) != null) }
    var showRenameAlbumDialog by remember { mutableStateOf(false) }
    var albumNameInput by remember { mutableStateOf(GallerySaver.folderName(context)) }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
            GallerySaver.setCustomTreeUri(context, uri)
            hasCustomFolder = true
            saveLocationText = GallerySaver.describeLocation(context)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                title = {
                    AutoFitText(
                        text = I18n.get("settings_title", lang),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },

            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // --- GROUP 1: Language ---
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsSectionHeader(title = I18n.get("interface_language", lang))
                SegmentedControl(
                    items = listOf(
                        Language.HINDI to "हिन्दी",
                        Language.ENGLISH to "English"
                    ),
                    selected = lang,
                    onSelect = { viewModel.setLanguage(it) },
                    modifier = Modifier.testTag(if (isHindi) "lang_hindi_chip" else "lang_english_chip")
                )
            }

            // --- GROUP 2: Appearance (6+1 Dynamic, AMOLED, Live Preview) ---
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = I18n.get("theme", lang))

                SegmentedControl(
                    items = listOf(
                        ThemeMode.SYSTEM to I18n.get("theme_system", lang),
                        ThemeMode.LIGHT to I18n.get("theme_light", lang),
                        ThemeMode.DARK to I18n.get("theme_dark", lang)
                    ),
                    selected = themeMode,
                    onSelect = { viewModel.setThemeMode(it) }
                )

                // 6 + 1 Dynamic Dual-Tone Swatches
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "थीम रंग" else "Accent Color",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (isHindi) accent.labelHi else accent.labelEn,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppAccent.entries.forEach { option ->
                            DualToneSwatch(
                                accent = option,
                                selected = accent == option,
                                onClick = { viewModel.setAccent(option) }
                            )
                        }
                    }
                }

                // Separate AMOLED Pure Black Switch
                TonalSwitchRow(
                    title = if (isHindi) "AMOLED प्योर ब्लैक" else "AMOLED Pure Black",
                    subtitle = if (isHindi) "डार्क मोड में गहरा काला बैकग्राउंड" else "True black background in dark mode",
                    checked = amoledBlack,
                    onCheckedChange = { viewModel.setAmoledBlack(it) },
                    icon = Icons.Rounded.Contrast,
                    iconTint = MaterialTheme.colorScheme.primary
                )

                // Compact side-by-side Live Preview (~120dp height)
                ThemeLivePreview(
                    isHindi = isHindi,
                    accent = accent,
                    themeMode = themeMode
                )
            }

            // --- GROUP 3: Scanning & Storage ---
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = I18n.get("save_location", lang))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = saveLocationText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).testTag("save_location_text")
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TonalActionButton(
                            text = I18n.get("change_folder", lang),
                            onClick = { folderPicker.launch(null) },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f).testTag("change_save_folder_btn")
                        )
                        if (hasCustomFolder) {
                            TonalActionButton(
                                text = I18n.get("reset_default", lang),
                                onClick = {
                                    GallerySaver.setCustomTreeUri(context, null)
                                    hasCustomFolder = false
                                    saveLocationText = GallerySaver.describeLocation(context)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            TonalActionButton(
                                text = I18n.get("rename_album", lang),
                                onClick = {
                                    albumNameInput = GallerySaver.folderName(context)
                                    showRenameAlbumDialog = true
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Snap to standard paper size (Borderless TonalSwitchRow)
                TonalSwitchRow(
                    title = I18n.get("snap_standard", lang),
                    subtitle = I18n.get("snap_standard_desc", lang),
                    checked = snapOn,
                    onCheckedChange = { viewModel.setSnapStandardSizes(it) },
                    icon = Icons.Rounded.CropFree,
                    iconTint = MaterialTheme.colorScheme.primary
                )

                // Storage Manager quick jump
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { viewModel.navigateTo(Screen.Storage) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = I18n.get("storage_title", lang),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${storageInfo.percent}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // --- GROUP 4: Privacy & About ---
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = I18n.get("about_title", lang))

                // Privacy Notice tonal banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = I18n.get("privacy_notice", lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                // About tonal container
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(14.dp)
                        .testTag("about_card"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "VM Doc Scanner",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${I18n.get("app_version", lang)}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = I18n.get("about_desc", lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Check for Updates — sleek compact settings row matching Storage Meter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { showUpdateDialog = true }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = I18n.get("check_for_updates", lang),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Erase All My Data — calm, safe destructive settings row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { showEraseConfirmDialog = true }
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .testTag("erase_all_data_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = I18n.get("erase_all_data", lang),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showRenameAlbumDialog) {
        AlertDialog(
            containerColor = VmGlass.surfaceColor(MaterialTheme.colorScheme),
            shape = RoundedCornerShape(24.dp),
            onDismissRequest = { showRenameAlbumDialog = false },
            title = { Text(I18n.get("rename_album", lang)) },
            text = {
                SoftRenameTextField(
                    initialName = albumNameInput,
                    onValueChange = { albumNameInput = it },
                    placeholder = I18n.get("rename_album", lang),
                    leadingIcon = Icons.Rounded.FolderOpen
                )
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        GallerySaver.setFolderName(context, albumNameInput)
                        saveLocationText = GallerySaver.describeLocation(context)
                        showRenameAlbumDialog = false
                    }
                ) { Text(I18n.get("save", lang)) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameAlbumDialog = false }) { Text(I18n.get("cancel", lang)) }
            }
        )
    }

    if (showUpdateDialog) {
        AppUpdateDialog(
            lang = lang,
            onDismiss = { showUpdateDialog = false }
        )
    }

    if (showEraseConfirmDialog) {
        AlertDialog(
            containerColor = VmGlass.surfaceColor(MaterialTheme.colorScheme),
            shape = RoundedCornerShape(24.dp),
            onDismissRequest = { showEraseConfirmDialog = false },
            title = { Text(I18n.get("confirm_erase_title", lang)) },
            text = { Text(I18n.get("confirm_erase_desc", lang)) },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        showEraseConfirmDialog = false
                        coroutineScope.launch {
                            viewModel.repository.eraseAllData()
                            viewModel.refreshStorageInfo()
                            viewModel.navigateTo(Screen.Home)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_erase_button")
                ) {
                    Text(I18n.get("confirm_erase_btn", lang))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEraseConfirmDialog = false }) {
                    Text(I18n.get("cancel", lang))
                }
            }
        )
    }
}

/**
 * Compact side-by-side Live Preview (~120dp height) reacting in real time
 * to active theme mode, 6+1 Dynamic accent color, and AMOLED switch.
 */
@Composable
private fun ThemeLivePreview(
    isHindi: Boolean,
    accent: AppAccent,
    themeMode: ThemeMode
) {
    val modeLabel = when (themeMode) {
        ThemeMode.SYSTEM -> if (isHindi) "सिस्टम" else "System"
        ThemeMode.LIGHT -> if (isHindi) "लाइट" else "Light"
        ThemeMode.DARK -> if (isHindi) "डार्क" else "Dark"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(118.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left preview card: Mini document card + tonal chips
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessAuto,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                AutoFitText(
                    text = if (isHindi) "लाइव प्रीव्यू" else "Live Preview",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f))
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    AutoFitText(
                        text = if (isHindi) accent.labelHi else accent.labelEn,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    AutoFitText(
                        text = modeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Right preview card: Accent button + surfaceContainer contrast swatch
        Column(
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PDF",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .size(width = 28.dp, height = 16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(2.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onPrimary)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                AutoFitText(
                    text = if (isHindi) "स्कैन करें" else "Scan Doc",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
