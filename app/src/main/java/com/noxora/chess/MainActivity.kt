package com.noxora.chess

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noxora.chess.ui.ChessBlossomViewModel
import com.noxora.chess.ui.LearnScreen
import com.noxora.chess.ui.MainScreen
import com.noxora.chess.ui.theme.ChessBlossomTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ChessBlossomViewModel by viewModels()
    private var showLearn by mutableStateOf(false)

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            startForegroundService(
                Intent(this, OverlayService::class.java)
                    .putExtra("code", result.resultCode)
                    .putExtra("data", data)
            )
            OverlayService.on = true
            viewModel.refresh()
            moveTaskToBack(true)
        }
    }

    private val nnueLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importNnue(uri) { _, msg ->
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        launchScreenCapture()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        OverlayUiKit.init(this)

        setContent {
            val mainState by viewModel.mainState.collectAsStateWithLifecycle()
            val learnState by viewModel.learnState.collectAsStateWithLifecycle()

            LaunchedEffect(mainState.darkMode) {
                val barStyle = if (mainState.darkMode) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            ChessBlossomTheme(
                themeId = mainState.themeId,
                customColorArgb = mainState.customColorArgb,
                darkMode = mainState.darkMode
            ) {
                if (showLearn) {
                    LearnScreen(
                        state = learnState,
                        onBack = {
                            viewModel.closeReplay()
                            showLearn = false
                        },
                        onClearAll = {
                            viewModel.clearAllGames()
                            Toast.makeText(
                                this,
                                getString(R.string.learn_cleared_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onSelectGame = { viewModel.openGame(it) },
                        onCloseReplay = { viewModel.closeReplay() }
                    )
                } else {
                    MainScreen(
                        state = mainState,
                        onAskOverlay = { askOverlayPermission() },
                        onOpenAccessibility = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onSelectEngine = { viewModel.selectEngine(it) },
                        onUploadNnue = {
                            if (!mainState.copyingNnue) {
                                nnueLauncher.launch(arrayOf("*/*"))
                            }
                        },
                        onDeleteNnue = { viewModel.deleteNnue() },
                        onSelectSpeed = { viewModel.selectSpeed(it) },
                        onSelectTheme = { viewModel.selectTheme(it) },
                        onSetCustomColor = { viewModel.setCustomColor(it) },
                        onToggleDarkMode = { viewModel.setDarkMode(it) },
                        onOpenLearn = {
                            viewModel.refresh()
                            showLearn = true
                        },
                        onToggleOverlay = { handleToggleOverlay() },
                        onSetUserName = { viewModel.setUserName(it) }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun askOverlayPermission() {
        startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun handleToggleOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            askOverlayPermission()
            return
        }
        if (OverlayService.on) {
            stopService(Intent(this, OverlayService::class.java))
            OverlayService.on = false
            viewModel.refresh()
            return
        }
        if (OverlayService.engine == 2 && !StockfishEngine.hasNnue(this)) {
            Toast.makeText(this, getString(R.string.toast_sf19_needs_nnue), Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchScreenCapture()
        }
    }

    private fun launchScreenCapture() {
        val mm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val intent = if (Build.VERSION.SDK_INT >= 34) {
            mm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            mm.createScreenCaptureIntent()
        }
        captureLauncher.launch(intent)
    }
}
