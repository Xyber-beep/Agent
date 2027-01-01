package com.noxora.chess.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noxora.chess.ChessUtils
import com.noxora.chess.OverlayUiKit
import com.noxora.chess.R
import com.noxora.chess.ui.theme.AppThemeId
import com.noxora.chess.ui.theme.ChessStatusColors

private val SPEED_SHORT_TIME = arrayOf("30 ms", "100 ms", "500 ms", "1.5 s", "3.0 s", "6.0 s")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: MainUiState,
    onAskOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onSelectEngine: (Int) -> Unit,
    onUploadNnue: () -> Unit,
    onDeleteNnue: () -> Unit,
    onSelectSpeed: (Int) -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
    onSetCustomColor: (Int) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onOpenLearn: () -> Unit,
    onToggleOverlay: () -> Unit,
    onSetUserName: (String) -> Unit
) {
    var showThemeSheet by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    val bgColor = MaterialTheme.colorScheme.background
    val engineName = ChessUtils.ENGINE_NAMES[state.engineIndex.coerceIn(0, ChessUtils.ENGINE_NAMES.lastIndex)]
    val speedLabel = ChessUtils.SPEED_MODES[state.speedMode.coerceIn(0, ChessUtils.SPEED_MODES.lastIndex)]
    val speedShort = SPEED_SHORT_TIME[state.speedMode.coerceIn(0, SPEED_SHORT_TIME.lastIndex)]

    Scaffold(
        containerColor = bgColor,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    tonalElevation = 2.dp,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(start = 20.dp, end = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                OverlayUiKit.sound()
                                onToggleDarkMode(!state.darkMode)
                            },
                            modifier = Modifier.testTag("toggle_dark_mode_icon")
                        ) {
                            Icon(
                                imageVector = if (state.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = stringResource(R.string.theme_dark_mode)
                            )
                        }
                        IconButton(
                            onClick = {
                                OverlayUiKit.sound()
                                showThemeSheet = true
                            },
                            modifier = Modifier.testTag("open_theme_sheet_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = stringResource(R.string.theme_title)
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            BottomOverlayDock(
                overlayRunning = state.overlayRunning,
                engineName = engineName,
                speedShort = speedShort,
                darkMode = state.darkMode,
                onToggleOverlay = onToggleOverlay
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // HERO SHOWCASE BANNER
                HeroShowcaseCard(
                    state = state,
                    engineName = engineName,
                    speedLabel = speedLabel,
                    speedShort = speedShort,
                    onEditName = {
                        OverlayUiKit.sound()
                        showEditNameDialog = true
                    }
                )

                // PERMISSIONS 3-COLUMN BENTO GRID
                SectionHeader(title = stringResource(R.string.section_permissions))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PermissionTile(
                        icon = Icons.Rounded.Layers,
                        title = stringResource(R.string.perm_overlay_short),
                        active = state.overlayGranted,
                        activeText = stringResource(R.string.status_active),
                        inactiveText = stringResource(R.string.status_allow),
                        darkMode = state.darkMode,
                        onClick = onAskOverlay,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("perm_overlay_row")
                    )
                    PermissionTile(
                        icon = Icons.Rounded.Cast,
                        title = stringResource(R.string.perm_capture_short),
                        active = state.screenActive,
                        activeText = stringResource(R.string.status_active),
                        inactiveText = stringResource(R.string.status_off),
                        darkMode = state.darkMode,
                        onClick = null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("perm_capture_row")
                    )
                    PermissionTile(
                        icon = Icons.Rounded.AccessibilityNew,
                        title = stringResource(R.string.perm_accessibility_short),
                        active = state.accessibilityActive,
                        activeText = stringResource(R.string.status_active),
                        inactiveText = stringResource(R.string.status_allow),
                        darkMode = state.darkMode,
                        onClick = onOpenAccessibility,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("perm_accessibility_row")
                    )
                }

                // ENGINE STOCKFISH COMMAND CARD
                SectionHeader(title = stringResource(R.string.section_engine))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Memory,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.engine_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.engine_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            EngineStatusPill(status = state.engineStatus, darkMode = state.darkMode)
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ChessUtils.ENGINE_NAMES.forEachIndexed { idx, name ->
                                SegmentedButton(
                                    selected = idx == state.engineIndex,
                                    onClick = {
                                        OverlayUiKit.sound()
                                        onSelectEngine(idx)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = ChessUtils.ENGINE_NAMES.size
                                    ),
                                    modifier = Modifier.testTag("engine_tab_$idx")
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        val isLite = state.engineIndex < 2
                        val netBadge = when {
                            state.copyingNnue -> "…"
                            isLite -> stringResource(R.string.stat_builtin)
                            state.nnueExists -> OverlayUiKit.formatBytes(state.nnueBytes)
                            else -> stringResource(R.string.status_missing)
                        }

                        // Compact 3-metric telemetry strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatChip(
                                label = stringResource(R.string.stat_hash),
                                value = "${state.autoHashMb} MB",
                                modifier = Modifier.weight(1f)
                            )
                            StatChip(
                                label = stringResource(R.string.stat_threads),
                                value = "${state.autoThreads} Core",
                                modifier = Modifier.weight(1f)
                            )
                            StatChip(
                                label = stringResource(R.string.stat_network),
                                value = netBadge,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val nnueTitle = when {
                            state.copyingNnue -> stringResource(R.string.nnue_copying_title)
                            isLite -> "${ChessUtils.ENGINE_NAMES[state.engineIndex]} • Jaringan 3,4 MB (Offline)"
                            state.nnueExists -> state.nnueName
                            else -> stringResource(R.string.nnue_missing_title)
                        }
                        val nnueSub = when {
                            state.copyingNnue -> stringResource(R.string.nnue_copying_sub)
                            isLite -> "Siap langsung dipakai tanpa unduh tambahan."
                            state.nnueExists -> "NNUE kustom aktif untuk SF 19."
                            else -> stringResource(R.string.nnue_missing_sub)
                        }
                        val uploadLabel = when {
                            state.copyingNnue -> stringResource(R.string.btn_processing)
                            isLite -> stringResource(R.string.btn_upload_nnue_sf19)
                            state.nnueExists -> stringResource(R.string.btn_replace_nnue)
                            else -> stringResource(R.string.btn_upload_nnue)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = nnueTitle,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = nnueSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    OverlayUiKit.sound()
                                    onUploadNnue()
                                },
                                enabled = !state.copyingNnue,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("upload_nnue_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = uploadLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (!state.copyingNnue && state.nnueExists) {
                                OutlinedButton(
                                    onClick = {
                                        OverlayUiKit.sound()
                                        onDeleteNnue()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("delete_nnue_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = stringResource(R.string.btn_delete))
                                }
                            }
                        }
                    }
                }

                // SPEED PROFILE 3x2 GRID
                SectionHeader(title = stringResource(R.string.section_speed))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = ChessUtils.SPEED_DESC[state.speedMode.coerceIn(0, ChessUtils.SPEED_DESC.lastIndex)],
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        for (rowIdx in 0..1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (colIdx in 0..2) {
                                    val idx = rowIdx * 3 + colIdx
                                    SpeedTile(
                                        title = ChessUtils.SPEED_MODES[idx],
                                        subtitle = SPEED_SHORT_TIME[idx],
                                        selected = idx == state.speedMode,
                                        onClick = {
                                            OverlayUiKit.sound()
                                            onSelectSpeed(idx)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("speed_btn_$idx")
                                    )
                                }
                            }
                        }
                    }
                }

                // THEME & CUSTOM COLOR CARD
                SectionHeader(title = stringResource(R.string.section_theme))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ThemeSwatchRow(
                            selected = state.themeId,
                            customColorArgb = state.customColorArgb,
                            onSelect = onSelectTheme
                        )
                        AnimatedVisibility(visible = state.themeId == AppThemeId.CUSTOM) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                CustomColorPicker(
                                    initialColorArgb = state.customColorArgb,
                                    onColorChanged = onSetCustomColor
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (state.darkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.theme_dark_mode),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = state.darkMode,
                                onCheckedChange = {
                                    OverlayUiKit.sound()
                                    onToggleDarkMode(it)
                                },
                                modifier = Modifier.testTag("dark_mode_switch")
                            )
                        }
                    }
                }

                // LEARN & REPLAY BENTO CARD
                Surface(
                    onClick = {
                        OverlayUiKit.sound()
                        onOpenLearn()
                    },
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("learn_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.learn_card_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (state.savedGameCount > 0) {
                                    stringResource(R.string.learn_card_count, state.savedGameCount)
                                } else {
                                    stringResource(R.string.learn_card_empty)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.theme_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = stringResource(R.string.theme_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ThemeSwatchRow(
                    selected = state.themeId,
                    customColorArgb = state.customColorArgb,
                    onSelect = onSelectTheme
                )
                AnimatedVisibility(visible = state.themeId == AppThemeId.CUSTOM) {
                    CustomColorPicker(
                        initialColorArgb = state.customColorArgb,
                        onColorChanged = onSetCustomColor,
                        onDone = { showThemeSheet = false }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.theme_dark_mode),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = state.darkMode,
                        onCheckedChange = {
                            OverlayUiKit.sound()
                            onToggleDarkMode(it)
                        }
                    )
                }
            }
        }
    }
    if (state.userName.isBlank() || showEditNameDialog) {
        NameEntryDialog(
            initialName = state.userName,
            isFirstTime = state.userName.isBlank(),
            onDismiss = { showEditNameDialog = false },
            onSave = { name ->
                OverlayUiKit.sound()
                onSetUserName(name)
                showEditNameDialog = false
            }
        )
    }
}

@Composable
private fun NameEntryDialog(
    initialName: String,
    isFirstTime: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember(initialName, isFirstTime) { mutableStateOf(initialName) }
    val trimmed = draft.trim()
    val canSave = trimmed.isNotEmpty()

    AlertDialog(
        onDismissRequest = { if (!isFirstTime) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isFirstTime,
            dismissOnClickOutside = !isFirstTime
        ),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = {
            Text(
                text = stringResource(
                    if (isFirstTime) R.string.name_dialog_title else R.string.name_dialog_edit_title
                ),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.name_dialog_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 28) draft = it },
                    label = { Text(stringResource(R.string.name_dialog_label)) },
                    placeholder = { Text(stringResource(R.string.name_dialog_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (canSave) onSave(trimmed) }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(trimmed) },
                enabled = canSave,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_user_name_button")
            ) {
                Text(text = stringResource(R.string.name_dialog_save))
            }
        },
        dismissButton = if (!isFirstTime) {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(text = stringResource(R.string.name_dialog_cancel))
                }
            }
        } else null
    )
}

@Composable
private fun HeroShowcaseCard(
    state: MainUiState,
    engineName: String,
    speedLabel: String,
    speedShort: String,
    onEditName: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val statusDotColor = when {
        state.overlayRunning -> if (state.darkMode) ChessStatusColors.OkDark else ChessStatusColors.OkLight
        state.engineStatus == EngineStatus.Ready -> primary
        else -> if (state.darkMode) ChessStatusColors.WarnDark else ChessStatusColors.WarnLight
    }
    val heroTitle = when {
        state.userName.isNotBlank() && state.overlayRunning -> "${state.userName} • Overlay aktif"
        state.userName.isNotBlank() -> state.userName
        state.overlayRunning -> "Overlay aktif"
        else -> stringResource(R.string.hero_subtitle)
    }

    Surface(
        onClick = onEditName,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("edit_user_name_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(modifier = Modifier.size(52.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.chess_blossom_logo),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .border(1.5.dp, primary.copy(alpha = 0.85f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = heroTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.hero_edit_name_desc),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "$engineName • $speedLabel ($speedShort)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            ) {
                Text(
                    text = state.deviceAbi,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.2.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionTile(
    icon: ImageVector,
    title: String,
    active: Boolean,
    activeText: String,
    inactiveText: String,
    darkMode: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val okBg = if (darkMode) ChessStatusColors.OkContainerDark else ChessStatusColors.OkContainerLight
    val okFg = if (darkMode) ChessStatusColors.OkDark else ChessStatusColors.OkLight
    val errBg = MaterialTheme.colorScheme.errorContainer
    val errFg = MaterialTheme.colorScheme.onErrorContainer

    val borderCol = if (active) okFg.copy(alpha = 0.38f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val clickMod = if (onClick != null) {
        Modifier.clickable {
            OverlayUiKit.sound()
            onClick()
        }
    } else Modifier

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, borderCol),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .then(clickMod)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (active) okBg else MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) okFg else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (active) okBg else errBg
            ) {
                Text(
                    text = if (active) activeText else inactiveText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.3.sp
                    ),
                    color = if (active) okFg else errFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    letterSpacing = 0.6.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SpeedTile(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "speed_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "speed_fg"
    )
    val border = if (selected) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = border,
        modifier = modifier.height(54.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 0.2.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = fg.copy(alpha = if (selected) 0.88f else 0.72f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BottomOverlayDock(
    overlayRunning: Boolean,
    engineName: String,
    speedShort: String,
    darkMode: Boolean,
    onToggleOverlay: () -> Unit
) {
    val okColor = if (darkMode) ChessStatusColors.OkDark else ChessStatusColors.OkLight
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (overlayRunning) okColor else MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = if (overlayRunning) {
                                    stringResource(R.string.dock_running, engineName)
                                } else {
                                    stringResource(R.string.dock_ready, engineName)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (overlayRunning) "Ketuk berhenti untuk menutup" else "Kecepatan $speedShort",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            OverlayUiKit.sound()
                            onToggleOverlay()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = if (overlayRunning) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("toggle_overlay_button")
                    ) {
                        Icon(
                            imageVector = if (overlayRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (overlayRunning) R.string.btn_stop_overlay else R.string.btn_start_overlay
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatchRow(
    selected: AppThemeId,
    customColorArgb: Int,
    onSelect: (AppThemeId) -> Unit
) {
    val rainbowSweep = remember {
        Brush.sweepGradient(
            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AppThemeId.entries.forEach { theme ->
            val isSelected = theme == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        OverlayUiKit.sound()
                        onSelect(theme)
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("theme_swatch_${theme.key}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .then(
                            when {
                                theme == AppThemeId.CUSTOM && !isSelected -> Modifier.background(rainbowSweep)
                                theme == AppThemeId.CUSTOM -> Modifier.background(Color(customColorArgb or 0xFF000000.toInt()))
                                theme == AppThemeId.DYNAMIC -> Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                                else -> Modifier.background(theme.swatch)
                            }
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    when {
                        isSelected -> Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = if (theme == AppThemeId.DYNAMIC) MaterialTheme.colorScheme.onPrimaryContainer else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        theme == AppThemeId.DYNAMIC -> Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        theme == AppThemeId.CUSTOM -> Icon(
                            imageVector = Icons.Rounded.Colorize,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(theme.labelRes),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun EngineStatusPill(status: EngineStatus, darkMode: Boolean) {
    val (labelRes, bg, fg) = when (status) {
        EngineStatus.Ready -> Triple(
            R.string.status_ready,
            if (darkMode) ChessStatusColors.OkContainerDark else ChessStatusColors.OkContainerLight,
            if (darkMode) ChessStatusColors.OkDark else ChessStatusColors.OkLight
        )
        EngineStatus.NeedsNnue -> Triple(
            R.string.status_need_nnue,
            if (darkMode) ChessStatusColors.WarnContainerDark else ChessStatusColors.WarnContainerLight,
            if (darkMode) ChessStatusColors.WarnDark else ChessStatusColors.WarnLight
        )
        EngineStatus.Missing -> Triple(
            R.string.status_missing,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.30f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                color = fg
            )
        }
    }
}
