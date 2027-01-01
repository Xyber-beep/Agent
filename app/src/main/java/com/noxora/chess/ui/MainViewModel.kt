package com.noxora.chess.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noxora.chess.AutoAccessibilityService
import com.noxora.chess.ChessUtils
import com.noxora.chess.GameRecord
import com.noxora.chess.GameStore
import com.noxora.chess.OverlayService
import com.noxora.chess.OverlayUiKit
import com.noxora.chess.StockfishEngine
import com.noxora.chess.ui.theme.AppThemeId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class EngineStatus { Ready, NeedsNnue, Missing }

data class MainUiState(
    val overlayGranted: Boolean = false,
    val screenActive: Boolean = false,
    val accessibilityActive: Boolean = false,
    val overlayRunning: Boolean = false,
    val engineIndex: Int = 1,
    val speedMode: Int = 2,
    val engineStatus: EngineStatus = EngineStatus.Ready,
    val nnueExists: Boolean = false,
    val nnueName: String = "stockfish.nnue",
    val nnueBytes: Long = 0L,
    val copyingNnue: Boolean = false,
    val autoHashMb: Int = 64,
    val autoThreads: Int = 2,
    val savedGameCount: Int = 0,
    val themeId: AppThemeId = AppThemeId.RUBY,
    val customColorArgb: Int = AppThemeId.DEFAULT_CUSTOM_COLOR,
    val darkMode: Boolean = true,
    val deviceAbi: String = "arm64-v8a",
    val userName: String = ""
)

data class LearnUiState(
    val games: List<GameRecord> = emptyList(),
    val cacheBytes: Long = 0L,
    val selectedGame: GameRecord? = null
)

class ChessBlossomViewModel(application: Application) : AndroidViewModel(application) {
    private val app: Application = application
    private val prefs = app.getSharedPreferences("game", Context.MODE_PRIVATE)
    private val uiPrefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)

    private val _mainState = MutableStateFlow(MainUiState())
    val mainState: StateFlow<MainUiState> = _mainState.asStateFlow()

    private val _learnState = MutableStateFlow(LearnUiState())
    val learnState: StateFlow<LearnUiState> = _learnState.asStateFlow()

    init {
        if (!OverlayService.on) {
            OverlayService.mode = prefs.getInt("mode", 2).coerceIn(0, ChessUtils.SPEED_MODES.lastIndex)
            OverlayService.engine = prefs.getInt("engine", 1).coerceIn(0, ChessUtils.ENGINE_NAMES.lastIndex)
        }
        OverlayUiKit.init(app)
        refresh()
    }

    fun refresh() {
        val engIdx = OverlayService.engine.coerceIn(0, ChessUtils.ENGINE_NAMES.lastIndex)
        val spdIdx = OverlayService.mode.coerceIn(0, ChessUtils.SPEED_MODES.lastIndex)
        val isLite = engIdx < 2
        val binOk = File(app.applicationInfo.nativeLibraryDir, ChessUtils.ENGINE_BINS[engIdx]).canExecute()
        val nf = StockfishEngine.nnueFile(app)
        val nnueOk = nf.exists() && nf.length() > 1024L
        val netName = ChessUtils.ENGINE_NETS[engIdx]
        val netOk = if (isLite && netName != null) {
            File(app.applicationInfo.nativeLibraryDir, netName).exists()
        } else {
            nnueOk
        }
        val status = when {
            binOk && netOk -> EngineStatus.Ready
            binOk -> EngineStatus.NeedsNnue
            else -> EngineStatus.Missing
        }
        val games = GameStore.loadAll(app)
        val cacheBytes = GameStore.cacheSize(app)
        val savedTheme = AppThemeId.fromKey(uiPrefs.getString("theme_id", AppThemeId.RUBY.key))
        val savedCustomColor = uiPrefs.getInt("custom_color", AppThemeId.DEFAULT_CUSTOM_COLOR)
        val savedDark = uiPrefs.getBoolean("dark_mode", true)
        val savedUserName = uiPrefs.getString("user_name", "")?.trim().orEmpty()
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"

        OverlayUiKit.applyTheme(savedTheme.effectiveAccent(savedCustomColor), savedDark)

        _mainState.update { cur ->
            cur.copy(
                overlayGranted = Settings.canDrawOverlays(app),
                screenActive = OverlayService.screen,
                accessibilityActive = AutoAccessibilityService.instance != null,
                overlayRunning = OverlayService.on,
                engineIndex = engIdx,
                speedMode = spdIdx,
                engineStatus = status,
                nnueExists = nnueOk,
                nnueName = prefs.getString("nnue_name", "stockfish.nnue") ?: "stockfish.nnue",
                nnueBytes = if (nnueOk) nf.length() else 0L,
                autoHashMb = StockfishEngine.autoHashMb(app),
                autoThreads = StockfishEngine.autoThreads(),
                savedGameCount = games.size,
                themeId = savedTheme,
                customColorArgb = savedCustomColor,
                darkMode = savedDark,
                deviceAbi = primaryAbi,
                userName = savedUserName
            )
        }
        _learnState.update { it.copy(games = games, cacheBytes = cacheBytes) }
    }

    fun selectTheme(themeId: AppThemeId) {
        uiPrefs.edit().putString("theme_id", themeId.key).apply()
        OverlayUiKit.applyTheme(themeId.effectiveAccent(_mainState.value.customColorArgb), _mainState.value.darkMode)
        OverlayService.themeChanged = true
        _mainState.update { it.copy(themeId = themeId) }
    }

    fun setCustomColor(argb: Int) {
        val solid = argb or 0xFF000000.toInt()
        uiPrefs.edit()
            .putString("theme_id", AppThemeId.CUSTOM.key)
            .putInt("custom_color", solid)
            .apply()
        OverlayUiKit.applyTheme(solid, _mainState.value.darkMode)
        OverlayService.themeChanged = true
        _mainState.update { it.copy(themeId = AppThemeId.CUSTOM, customColorArgb = solid) }
    }

    fun setDarkMode(dark: Boolean) {
        uiPrefs.edit().putBoolean("dark_mode", dark).apply()
        OverlayUiKit.applyTheme(_mainState.value.themeId.effectiveAccent(_mainState.value.customColorArgb), dark)
        OverlayService.themeChanged = true
        _mainState.update { it.copy(darkMode = dark) }
    }

    fun setUserName(raw: String) {
        val clean = raw.trim().replace(Regex("\\s+"), " ").take(28)
        if (clean.isEmpty()) return
        uiPrefs.edit().putString("user_name", clean).apply()
        _mainState.update { it.copy(userName = clean) }
    }

    fun selectEngine(index: Int) {
        OverlayService.engine = index
        prefs.edit().putInt("engine", index).apply()
        refresh()
    }

    fun selectSpeed(index: Int) {
        OverlayService.mode = index
        prefs.edit().putInt("mode", index).apply()
        refresh()
    }

    fun deleteNnue() {
        if (_mainState.value.copyingNnue) return
        val f = StockfishEngine.nnueFile(app)
        if (f.exists()) f.delete()
        prefs.edit().remove("nnue_name").apply()
        OverlayService.nnueChanged = true
        refresh()
    }

    fun importNnue(uri: Uri, onResult: (Boolean, String) -> Unit) {
        if (_mainState.value.copyingNnue) return
        _mainState.update { it.copy(copyingNnue = true) }
        val displayName = queryDisplayName(uri)

        viewModelScope.launch {
            val (ok, msg) = withContext(Dispatchers.IO) {
                val tmp = File(app.filesDir, "stockfish.nnue.tmp")
                val dst = StockfishEngine.nnueFile(app)
                try {
                    val input = app.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Tidak bisa membuka file")
                    var total = 0L
                    input.use { stream ->
                        FileOutputStream(tmp).use { out ->
                            val buf = ByteArray(65536)
                            while (true) {
                                val r = stream.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                                total += r
                            }
                            out.flush()
                        }
                    }
                    if (total < 1024L) {
                        tmp.delete()
                        throw IllegalStateException("File terlalu kecil / tidak valid")
                    }
                    if (dst.exists()) dst.delete()
                    if (!tmp.renameTo(dst)) throw IllegalStateException("Gagal menyimpan NNUE")
                    true to "NNUE siap digunakan"
                } catch (e: Exception) {
                    tmp.delete()
                    false to (e.message ?: "Gagal menyimpan NNUE")
                }
            }
            _mainState.update { it.copy(copyingNnue = false) }
            if (ok) {
                prefs.edit().putString("nnue_name", displayName).apply()
                OverlayService.nnueChanged = true
                OverlayUiKit.sound()
            }
            refresh()
            onResult(ok, msg)
        }
    }

    fun openGame(record: GameRecord) {
        _learnState.update { it.copy(selectedGame = record) }
    }

    fun closeReplay() {
        _learnState.update { it.copy(selectedGame = null) }
    }

    fun clearAllGames() {
        GameStore.clearAll(app)
        _learnState.update { it.copy(selectedGame = null) }
        refresh()
    }

    private fun queryDisplayName(uri: Uri): String {
        var name = "stockfish.nnue"
        try {
            app.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val n = c.getString(idx)
                        if (!n.isNullOrEmpty()) name = n
                    }
                }
            }
        } catch (_: Exception) {
        }
        return name
    }
}
