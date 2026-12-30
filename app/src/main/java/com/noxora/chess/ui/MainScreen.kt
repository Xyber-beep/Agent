package com.noxora.chess.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noxora.chess.ChessUtils
import com.noxora.chess.OverlayUiKit
import com.noxora.chess.R
import com.noxora.chess.ui.theme.AppThemeId
import com.noxora.chess.ui.theme.ChessStatusColors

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
    onToggleOverlay: () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var showThemeSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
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
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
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
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status + Touch Passthrough & ABI chips
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.chess_blossom_logo),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.hero_subtitle),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(R.string.touch_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = state.deviceAbi,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // IZIN
                SectionHeader(title = stringResource(R.string.section_permissions))
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        PermissionItem(
                            icon = Icons.Rounded.Layers,
                            label = stringResource(R.string.perm_overlay),
                            active = state.overlayGranted,
                            activeText = stringResource(R.string.status_active),
                            inactiveText = stringResource(R.string.status_allow),
                            darkMode = state.darkMode,
                            onClick = onAskOverlay,
                            modifier = Modifier.testTag("perm_overlay_row")
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        PermissionItem(
                            icon = Icons.Rounded.Cast,
                            label = stringResource(R.string.perm_capture),
                            active = state.screenActive,
                            activeText = stringResource(R.string.status_active),
                            inactiveText = stringResource(R.string.status_off),
                            darkMode = state.darkMode,
                            onClick = null,
                            modifier = Modifier.testTag("perm_capture_row")
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        PermissionItem(
                            icon = Icons.Rounded.AccessibilityNew,
                            label = stringResource(R.string.perm_accessibility),
                            active = state.accessibilityActive,
                            activeText = stringResource(R.string.status_active),
                            inactiveText = stringResource(R.string.status_allow),
                            darkMode = state.darkMode,
                            onClick = onOpenAccessibility,
                            modifier = Modifier.testTag("perm_accessibility_row")
                        )
                    }
                }

                // ENGINE STOCKFISH
                SectionHeader(title = stringResource(R.string.section_engine))
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Memory,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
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

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        val isLite = state.engineIndex < 2
                        val nnueTitle = when {
                            state.copyingNnue -> stringResource(R.string.nnue_copying_title)
                            isLite -> "${ChessUtils.ENGINE_NAMES[state.engineIndex]} • Bawaan (Offline)"
                            state.nnueExists -> state.nnueName
                            else -> stringResource(R.string.nnue_missing_title)
                        }
                        val nnueSub = when {
                            state.copyingNnue -> stringResource(R.string.nnue_copying_sub)
                            isLite -> "Jaringan ringan 3,4 MB tertanam • Hash ${state.autoHashMb} MB, ${state.autoThreads} thread"
                            state.nnueExists -> "${OverlayUiKit.formatBytes(state.nnueBytes)} • Hash ${state.autoHashMb} MB, ${state.autoThreads} thread"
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
                                style = MaterialTheme.typography.titleSmall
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

                // KECEPATAN
                SectionHeader(title = stringResource(R.string.section_speed))
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    val selected = idx == state.speedMode
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            OverlayUiKit.sound()
                                            onSelectSpeed(idx)
                                        },
                                        label = {
                                            Text(
                                                text = ChessUtils.SPEED_MODES[idx],
                                                maxLines = 1,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("speed_btn_$idx")
                                    )
                                }
                            }
                        }
                    }
                }

                // TEMA WARNA (Quick Swatches)
                SectionHeader(title = stringResource(R.string.section_theme))
                ElevatedCard(
                    shape = RoundedCornerShape(20.dp),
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
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                CustomColorPicker(
                                    initialColorArgb = state.customColorArgb,
                                    onColorChanged = onSetCustomColor
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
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

                // BELAJAR
                FilledTonalButton(
                    onClick = {
                        OverlayUiKit.sound()
                        onOpenLearn()
                    },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("learn_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (state.savedGameCount > 0) {
                            stringResource(R.string.btn_learn_count, state.savedGameCount)
                        } else {
                            stringResource(R.string.btn_learn_empty)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // MULAI / MATIKAN OVERLAY
                Button(
                    onClick = {
                        OverlayUiKit.sound()
                        onToggleOverlay()
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = if (state.overlayRunning) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("toggle_overlay_button")
                ) {
                    Icon(
                        imageVector = if (state.overlayRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(
                            if (state.overlayRunning) R.string.btn_stop_overlay else R.string.btn_start_overlay
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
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
        horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun PermissionItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeText: String,
    inactiveText: String,
    darkMode: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val clickMod = if (onClick != null) {
        Modifier.clickable {
            OverlayUiKit.sound()
            onClick()
        }
    } else {
        Modifier
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .then(clickMod)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        val (bg, fg) = if (active) {
            if (darkMode) ChessStatusColors.OkContainerDark to ChessStatusColors.OkDark
            else ChessStatusColors.OkContainerLight to ChessStatusColors.OkLight
        } else {
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        }
        Surface(shape = RoundedCornerShape(12.dp), color = bg) {
            Text(
                text = if (active) activeText else inactiveText,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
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
    Surface(shape = RoundedCornerShape(12.dp), color = bg) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
