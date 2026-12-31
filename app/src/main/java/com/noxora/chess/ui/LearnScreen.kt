package com.noxora.chess.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noxora.chess.ChessUtils
import com.noxora.chess.GameRecord
import com.noxora.chess.OverlayUiKit
import com.noxora.chess.R
import com.noxora.chess.ui.theme.ChessStatusColors
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnScreen(
    state: LearnUiState,
    onBack: () -> Unit,
    onClearAll: () -> Unit,
    onSelectGame: (GameRecord) -> Unit,
    onCloseReplay: () -> Unit
) {
    val selected = state.selectedGame
    BackHandler {
        if (selected != null) onCloseReplay() else onBack()
    }

    if (selected == null) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.learn_title),
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = stringResource(R.string.learn_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                OverlayUiKit.sound()
                                onBack()
                            },
                            modifier = Modifier.testTag("learn_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LearnListContent(
                    games = state.games,
                    cacheBytes = state.cacheBytes,
                    onClearAll = onClearAll,
                    onSelectGame = onSelectGame
                )
            }
        }
    } else {
        LearnReplayScreen(record = selected, onBack = onCloseReplay)
    }
}

@Composable
private fun LearnListContent(
    games: List<GameRecord>,
    cacheBytes: Long,
    onClearAll: () -> Unit,
    onSelectGame: (GameRecord) -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
            ) {
                Text(
                    text = "${games.size} pertandingan • ${OverlayUiKit.formatBytes(cacheBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        OverlayUiKit.sound()
                        onClearAll()
                    },
                    modifier = Modifier.testTag("learn_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.learn_clear),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Text(
                text = stringResource(R.string.section_games),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (games.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.HistoryEdu,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.learn_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.learn_empty_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            games.forEachIndexed { idx, record ->
                val isBlack = record.side.equals("Hitam", ignoreCase = true)
                Surface(
                    onClick = {
                        OverlayUiKit.sound()
                        onSelectGame(record)
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("game_item_card_$idx")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = record.title,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isBlack) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.surfaceContainerLowest
                                        )
                                )
                                Text(
                                    text = "${record.time} • ${record.count} langkah • ${record.side}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.learn_open),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LearnReplayScreen(
    record: GameRecord,
    onBack: () -> Unit
) {
    val moves = remember(record.id, record.moves) {
        record.moves.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
    var step by remember(record.id) { mutableIntStateOf(0) }
    var flipped by remember(record.id) { mutableStateOf(record.side.equals("Hitam", ignoreCase = true)) }

    val (board, lastMove) = remember(record.id, step) {
        var b = ChessUtils.rootBoard(record.base)
        var last: String? = null
        for (i in 0 until step.coerceAtMost(moves.size)) {
            val m = moves[i]
            if (m.length >= 4) {
                b = ChessUtils.applyMove(b, m, handlePromotion = true)
                last = m
            }
        }
        b to last
    }

    val whiteTurn = (step % 2 == 0) == record.baseW

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text = record.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(R.string.learn_replay_mode, record.time),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            OverlayUiKit.sound()
                            onBack()
                        },
                        modifier = Modifier.testTag("replay_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            OverlayUiKit.sound()
                            flipped = !flipped
                        },
                        modifier = Modifier.testTag("replay_flip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = stringResource(R.string.learn_flip)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = if (step == 0 || lastMove == null) {
                                stringResource(R.string.learn_initial_pos)
                            } else {
                                stringResource(R.string.learn_move_label, (step + 1) / 2, lastMove)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = stringResource(
                                    if (whiteTurn) R.string.learn_turn_white else R.string.learn_turn_black
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ReplayChessBoard(
                        board = board,
                        lastMove = lastMove,
                        flipped = flipped,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    moves.forEachIndexed { i, mv ->
                        val idx = i + 1
                        val active = idx == step
                        val label = (if (i % 2 == 0) "${i / 2 + 1}. " else "") + mv
                        FilterChip(
                            selected = active,
                            onClick = {
                                OverlayUiKit.sound()
                                step = idx
                            },
                            label = { Text(text = label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("replay_move_chip_$i")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            OverlayUiKit.sound()
                            step = 0
                        },
                        modifier = Modifier
                            .weight(0.7f)
                            .height(48.dp)
                            .testTag("replay_first_button")
                    ) { Text("|◄") }

                    FilledTonalButton(
                        onClick = {
                            OverlayUiKit.sound()
                            step = (step - 1).coerceAtLeast(0)
                        },
                        modifier = Modifier
                            .weight(1.15f)
                            .height(48.dp)
                            .testTag("replay_prev_button")
                    ) { Text("◄ Prev") }

                    Button(
                        onClick = {
                            OverlayUiKit.sound()
                            step = (step + 1).coerceAtMost(moves.size)
                        },
                        modifier = Modifier
                            .weight(1.15f)
                            .height(48.dp)
                            .testTag("replay_next_button")
                    ) { Text("Next ►") }

                    FilledTonalButton(
                        onClick = {
                            OverlayUiKit.sound()
                            step = moves.size
                        },
                        modifier = Modifier
                            .weight(0.7f)
                            .height(48.dp)
                            .testTag("replay_last_button")
                    ) { Text("►|") }
                }

                Text(
                    text = stringResource(R.string.learn_half_move_count, step, moves.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ReplayChessBoard(
    board: CharArray,
    lastMove: String?,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    val coordPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD } }
    val piecePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
    }
    val strokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
    }

    Canvas(modifier = modifier) {
        val bs = size.minDimension
        val sq = bs / 8f

        val lf = if (lastMove != null && lastMove.length >= 4) lastMove[0] - 'a' else -1
        val lr = if (lastMove != null && lastMove.length >= 4) lastMove[1] - '1' else -1
        val tf = if (lastMove != null && lastMove.length >= 4) lastMove[2] - 'a' else -1
        val tr = if (lastMove != null && lastMove.length >= 4) lastMove[3] - '1' else -1

        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val f = if (flipped) 7 - col else col
                val rk = if (flipped) row else 7 - row
                val light = (f + rk) % 2 == 1
                val hl = (f == lf && rk == lr) || (f == tf && rk == tr)
                val sqColor = when {
                    hl && light -> ChessStatusColors.BoardHighlightLight
                    hl -> ChessStatusColors.BoardHighlightDark
                    light -> ChessStatusColors.BoardLight
                    else -> ChessStatusColors.BoardDark
                }
                val x = col * sq
                val y = row * sq
                drawRect(color = sqColor, topLeft = Offset(x, y), size = Size(sq, sq))

                coordPaint.textSize = sq * 0.20f
                coordPaint.color = if (light) 0xFF739552.toInt() else 0xFFEBECD0.toInt()
                if (col == 0) {
                    coordPaint.textAlign = Paint.Align.LEFT
                    drawContext.canvas.nativeCanvas.drawText(('1' + rk).toString(), x + sq * 0.07f, y + sq * 0.24f, coordPaint)
                }
                if (row == 7) {
                    coordPaint.textAlign = Paint.Align.RIGHT
                    drawContext.canvas.nativeCanvas.drawText(('a' + f).toString(), x + sq * 0.93f, y + sq * 0.93f, coordPaint)
                }
            }
        }

        piecePaint.textSize = sq * 0.78f
        strokePaint.textSize = sq * 0.78f
        strokePaint.strokeWidth = max(2f, sq * 0.045f)
        val fm = piecePaint.fontMetrics

        for (i in 0 until 64) {
            val ch = board[i]
            if (ch == '0') continue
            val f = i % 8
            val rk = i / 8
            val col = if (flipped) 7 - f else f
            val row = if (flipped) rk else 7 - rk
            val cx = (col + 0.5f) * sq
            val cy = (row + 0.5f) * sq - (fm.ascent + fm.descent) * 0.5f
            val isWhite = ch.isUpperCase()
            val g = ChessUtils.pieceGlyph(ch)

            strokePaint.color = if (isWhite) 0xFF1E293B.toInt() else 0xFFF8FAFC.toInt()
            drawContext.canvas.nativeCanvas.drawText(g, cx, cy, strokePaint)

            piecePaint.color = if (isWhite) 0xFFFFFFFF.toInt() else 0xFF141923.toInt()
            drawContext.canvas.nativeCanvas.drawText(g, cx, cy, piecePaint)
        }
    }
}
