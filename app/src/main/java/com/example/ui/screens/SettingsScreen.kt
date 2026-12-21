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
import com.example.update.AppUpdater
import com.example.update.RemoteAppUpdate
import com.example.update.UpdateAvailableDialog
import androidx.compose.material.icons.rounded.SystemUpdate
import android.widget.Toast
import com.example.ui.viewmodel.ScannerViewModel
import com.example.ui.viewmodel.ThemeMode
import kotlinx.coroutines.launch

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
    val themeMode by viewModel.themeMode.collectAsState()
    val accent by viewModel.accent.collectAsState()
    val amoledBlack by viewModel.amoledBlack.collectAsState()
    val snapOn by viewModel.snapStandardSizes.collectAsState()

    val isHindi = lang == Language.HINDI

    var showEraseConfirmDialog by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<RemoteAppUpdate?>(null) }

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
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateBack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = I18n.get("back", lang)
                        )
                    }
                }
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

            // --- GROUP 2: Appearance (Unified card matching reference layout) ---
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsSectionHeader(title = if (isHindi) "दिखावट" else "Appearance")

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Theme Mode
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isHindi) "थीम मोड" else "Theme Mode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SegmentedControl(
                            items = listOf(
                                ThemeMode.SYSTEM to I18n.get("theme_system", lang),
                                ThemeMode.LIGHT to I18n.get("theme_light", lang),
                                ThemeMode.DARK to I18n.get("theme_dark", lang)
                            ),
                            selected = themeMode,
                            onSelect = { viewModel.setThemeMode(it) }
                        )
                    }

                    // AMOLED Pure Black
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { viewModel.setAmoledBlack(!amoledBlack) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "AMOLED प्योर ब्लैक" else "AMOLED Pure Black",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isHindi) "डार्क मोड में शुद्ध काला बैकग्राउंड" else "Pure black surfaces in Dark mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BorderlessSwitch(
                            checked = amoledBlack,
                            onCheckedChange = { viewModel.setAmoledBlack(it) }
                        )
                    }

                    // Accent Color (3x2 grid + Dynamic option)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "थीम रंग" else "Accent Color",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            // Optional Material You Dynamic pill
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (accent == AppAccent.DYNAMIC) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable { viewModel.setAccent(AppAccent.DYNAMIC) }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isHindi) AppAccent.DYNAMIC.labelHi else AppAccent.DYNAMIC.labelEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (accent == AppAccent.DYNAMIC) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val solidAccents = listOf(
                            AppAccent.BLUE, AppAccent.TEAL, AppAccent.GREEN,
                            AppAccent.PURPLE, AppAccent.SAFFRON, AppAccent.ROSE
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            solidAccents.take(3).forEach { opt ->
                                DualToneSwatch(
                                    accent = opt,
                                    selected = accent == opt,
                                    label = if (isHindi) opt.labelHi else opt.labelEn,
                                    onClick = { viewModel.setAccent(opt) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            solidAccents.drop(3).forEach { opt ->
                                DualToneSwatch(
                                    accent = opt,
                                    selected = accent == opt,
                                    label = if (isHindi) opt.labelHi else opt.labelEn,
                                    onClick = { viewModel.setAccent(opt) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Live Preview (true Light + Dark/AMOLED side-by-side)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isHindi) "लाइव प्रीव्यू" else "Live Preview",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ThemeLivePreview(
                            isHindi = isHindi,
                            accent = accent,
                            amoledBlack = amoledBlack
                        )
                    }
                }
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
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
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
                                text = "${I18n.get("app_version", lang)}: ${BuildConfig.VERSION_NAME}",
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

                // Check for Updates (UI Engine v2.0 tonal action row)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable(enabled = !checkingUpdate) {
                            checkingUpdate = true
                            coroutineScope.launch {
                                val upd = AppUpdater.checkForUpdate()
                                checkingUpdate = false
                                if (upd != null) {
                                    availableUpdate = upd
                                } else {
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "आप लेटेस्ट वर्ज़न (${BuildConfig.VERSION_NAME}) पर हैं"
                                        else "Already on latest version (${BuildConfig.VERSION_NAME})",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("check_updates_row"),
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
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "अपडेट जाँचें" else "Check for Updates",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHindi) "वर्ज़न ${BuildConfig.VERSION_NAME}" else "Version ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (checkingUpdate) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Erase All Data (modern Material 3 subtle destructive row card)
                Surface(
                    onClick = { showEraseConfirmDialog = true },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().testTag("erase_all_data_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = I18n.get("erase_all_data", lang),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isHindi) "सभी स्कैन और फ़ोल्डर स्थायी रूप से हटाएँ" else "Permanently remove all scans & folders",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    availableUpdate?.let { upd ->
        UpdateAvailableDialog(
            context = context,
            update = upd,
            isHindi = isHindi,
            onDismiss = { availableUpdate = null }
        )
    }

    if (showRenameAlbumDialog) {
        AlertDialog(
            onDismissRequest = { showRenameAlbumDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(22.dp),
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

    if (showEraseConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showEraseConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(22.dp),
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
    amoledBlack: Boolean
) {
    val palette = accent.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PreviewMiniCard(
            modifier = Modifier.weight(1f),
            title = if (isHindi) "लाइट" else "Light",
            bgColor = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            searchBg = androidx.compose.ui.graphics.Color(0xFFF1F4F9),
            titleColor = palette.primaryLight,
            textColor = androidx.compose.ui.graphics.Color(0xFF0F172A),
            subTextColor = androidx.compose.ui.graphics.Color(0xFF475569),
            pillBg = androidx.compose.ui.graphics.Color(0xFFF1F4F9),
            pillText = androidx.compose.ui.graphics.Color(0xFF0F172A),
            btnBg = palette.primaryLight,
            btnText = palette.onPrimaryLight,
            isHindi = isHindi
        )
        PreviewMiniCard(
            modifier = Modifier.weight(1f),
            title = if (isHindi) "डार्क" else "Dark",
            bgColor = if (amoledBlack) androidx.compose.ui.graphics.Color(0xFF000000) else androidx.compose.ui.graphics.Color(0xFF0D1117),
            searchBg = if (amoledBlack) androidx.compose.ui.graphics.Color(0xFF171A20) else androidx.compose.ui.graphics.Color(0xFF1E2633),
            titleColor = palette.primaryDark,
            textColor = androidx.compose.ui.graphics.Color(0xFFF1F5F9),
            subTextColor = androidx.compose.ui.graphics.Color(0xFF94A3B8),
            pillBg = if (amoledBlack) androidx.compose.ui.graphics.Color(0xFF171A20) else androidx.compose.ui.graphics.Color(0xFF1E2633),
            pillText = androidx.compose.ui.graphics.Color(0xFFF1F5F9),
            btnBg = palette.primaryDark,
            btnText = palette.onPrimaryDark,
            isHindi = isHindi
        )
    }
}

@Composable
private fun PreviewMiniCard(
    modifier: Modifier,
    title: String,
    bgColor: androidx.compose.ui.graphics.Color,
    searchBg: androidx.compose.ui.graphics.Color,
    titleColor: androidx.compose.ui.graphics.Color,
    textColor: androidx.compose.ui.graphics.Color,
    subTextColor: androidx.compose.ui.graphics.Color,
    pillBg: androidx.compose.ui.graphics.Color,
    pillText: androidx.compose.ui.graphics.Color,
    btnBg: androidx.compose.ui.graphics.Color,
    btnText: androidx.compose.ui.graphics.Color,
    isHindi: Boolean
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = titleColor
        )
        // Soft borderless search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(searchBg)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = subTextColor,
                modifier = Modifier.size(14.dp)
            )
            AutoFitText(
                text = if (isHindi) "खोजें..." else "Search files...",
                style = MaterialTheme.typography.labelSmall,
                color = subTextColor
            )
        }
        // Folder preview row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = titleColor,
                modifier = Modifier.size(20.dp)
            )
            Column {
                AutoFitText(
                    text = if (isHindi) "स्कैन फ़ाइलें" else "Documents",
                    style = MaterialTheme.typography.labelLarge,
                    color = textColor
                )
                AutoFitText(
                    text = if (isHindi) "24 आइटम" else "24 items",
                    style = MaterialTheme.typography.labelSmall,
                    color = subTextColor
                )
            }
        }
        // Borderless tonal pill + solid accent pill button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(pillBg)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "PDF",
                    style = MaterialTheme.typography.labelMedium,
                    color = pillText
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(btnBg)
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isHindi) "खोलें" else "Open",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = btnText
                )
            }
        }
    }
}
