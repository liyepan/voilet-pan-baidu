package com.linuxacme.voiletpan

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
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
        requestHighestRefreshRate()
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

    override fun onResume() {
        super.onResume()
        requestHighestRefreshRate()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            requestHighestRefreshRate()
            checkClipboardForShareLink()
        }
    }

    /**
     * Explicitly requests the highest refresh-rate Display.Mode matching the current physical
     * resolution so LTPO/VRR governors (e.g. Honor MagicOS in dark mode) do not cap the window at 60Hz.
     */
    private fun requestHighestRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        runCatching {
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return

            val currentMode = currentDisplay.mode
            val bestMode = currentDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return

            val params = window.attributes
            var changed = false
            if (params.preferredDisplayModeId != bestMode.modeId) {
                params.preferredDisplayModeId = bestMode.modeId
                changed = true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                params.preferredRefreshRate != bestMode.refreshRate
            ) {
                params.preferredRefreshRate = bestMode.refreshRate
                changed = true
            }
            if (changed) {
                window.attributes = params
            }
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
