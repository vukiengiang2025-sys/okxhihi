package com.example.okxkelly

import android.content.Intent
import android.graphics.Color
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
import com.example.okxkelly.data.ThemeMode
import com.example.okxkelly.ui.AppLink
import com.example.okxkelly.ui.SimulatorScreen
import com.example.okxkelly.ui.SimulatorViewModel
import com.example.okxkelly.ui.theme.OKXKellyTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** The place a notification or the widget asked for, until the screen has gone there. */
    private val link = MutableStateFlow<AppLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity still holds its old intent, which was already followed.
        if (savedInstanceState == null) link.value = AppLink.from(intent)
        enableEdgeToEdge()
        setContent {
            val viewModel: SimulatorViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val pendingLink by link.collectAsStateWithLifecycle()
            val dark = when (state.config.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            OKXKellyTheme(dark) {
                SimulatorScreen(viewModel, state, pendingLink, onLinkFollowed = { link.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AppLink.from(intent)?.let { link.value = it }
    }
}
