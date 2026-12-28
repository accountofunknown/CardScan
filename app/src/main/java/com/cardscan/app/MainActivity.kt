package com.cardscan.app

import android.content.pm.ApplicationInfo
import android.graphics.Color
import java.io.File
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cardscan.app.data.prefs.AppThemeMode
import com.cardscan.app.ui.CardScanRoot
import com.cardscan.app.ui.MainViewModel
import com.cardscan.app.ui.MainViewModelFactory
import com.cardscan.app.ui.theme.CardScanTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val app = application as CardScanApp

        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModelFactory(app.repository, app.preferences)
            )
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkBars = when (themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            LaunchedEffect(useDarkBars) {
                val barStyle = if (useDarkBars) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
            }

            // Debug-only hook used by CI emulator audit to import staged mock workbooks automatically.
            val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            val debugImportPath = if (isDebuggable) intent?.getStringExtra("com.cardscan.app.EXTRA_DEBUG_IMPORT_PATH") else null
            LaunchedEffect(debugImportPath) {
                if (!debugImportPath.isNullOrBlank()) {
                    val staged = File(debugImportPath)
                    if (staged.exists() && staged.canRead()) {
                        viewModel.importLocalFile(staged)
                    }
                }
            }

            CardScanTheme(themeMode = themeMode) {
                CardScanRoot(viewModel = viewModel)
            }
        }
    }
}
