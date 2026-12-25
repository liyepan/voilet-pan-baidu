package com.linuxacme.voiletpan

import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.linuxacme.voiletpan.data.model.ThemeMode
import com.linuxacme.voiletpan.ui.VoiletPanRoot
import com.linuxacme.voiletpan.ui.theme.HolidayThemeManager
import com.linuxacme.voiletpan.ui.theme.VoiletPanTheme
import com.linuxacme.voiletpan.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val christmasActive = HolidayThemeManager.isChristmasActiveNow(settings.holidayThemeMode)
            VoiletPanTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor,
                christmasActive = christmasActive
            ) {
                VoiletPanRoot(
                    viewModel = viewModel,
                    christmasActive = christmasActive,
                    darkTheme = darkTheme
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            checkClipboardForShareLink()
        }
    }

    private fun checkClipboardForShareLink() {
        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            if (!cm.hasPrimaryClip()) return
            val clip = cm.primaryClip ?: return
            if (clip.itemCount <= 0) return
            val text = clip.getItemAt(0).coerceToText(this)?.toString()
            viewModel.inspectClipboardText(text)
        }
    }
}
