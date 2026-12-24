package com.linuxacme.voiletpan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.linuxacme.voiletpan.data.model.ThemeMode
import com.linuxacme.voiletpan.ui.VoiletPanRoot
import com.linuxacme.voiletpan.ui.theme.VoiletPanTheme
import com.linuxacme.voiletpan.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val settings by viewModel.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            VoiletPanTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor
            ) {
                VoiletPanRoot(viewModel = viewModel)
            }
        }
    }
}
