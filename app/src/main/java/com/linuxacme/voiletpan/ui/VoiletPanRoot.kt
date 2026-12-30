package com.linuxacme.voiletpan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.linuxacme.voiletpan.data.model.TransferStatus
import com.linuxacme.voiletpan.ui.components.SnowfallOverlay
import com.linuxacme.voiletpan.ui.screens.FilesScreen
import com.linuxacme.voiletpan.ui.screens.LoginScreen
import com.linuxacme.voiletpan.ui.screens.SettingsScreen
import com.linuxacme.voiletpan.ui.screens.ShareSaveSheet
import com.linuxacme.voiletpan.ui.screens.SocialShareScreen
import com.linuxacme.voiletpan.ui.screens.TransfersScreen
import com.linuxacme.voiletpan.ui.viewmodel.MainViewModel

@Composable
fun VoiletPanRoot(
    viewModel: MainViewModel,
    christmasActive: Boolean = false,
    darkTheme: Boolean = false
) {
    val creds by viewModel.credentials.collectAsState()
    val isAuthBusy by viewModel.isAuthBusy.collectAsState()
    val transfers by viewModel.transfers.collectAsState()
    val showShareSheet by viewModel.showShareSheet.collectAsState()
    val pendingShareLink by viewModel.pendingShareLink.collectAsState()
    val currentPanDir = viewModel.filesState.collectAsState().value.currentPath
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var isListScrolling by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (!creds.isLoggedIn) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                LoginScreen(
                    isBusy = isAuthBusy,
                    onSubmitCookie = viewModel::loginWithCookieString
                )
            }
        }
        return
    }

    val activeTransferCount = transfers.count {
        it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED
    }

    BackHandler(enabled = selectedTab == 0) {
        viewModel.navigateUp()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Folder, contentDescription = "文件") },
                    label = { Text("文件") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.Group, contentDescription = "分享") },
                    label = { Text("分享") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (activeTransferCount > 0) {
                                    Badge { Text(activeTransferCount.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = "传输")
                        }
                    },
                    label = { Text("传输") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "设置") },
                    label = { Text("设置") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> FilesScreen(
                    viewModel = viewModel,
                    christmasActive = christmasActive,
                    onScrollingChanged = { isListScrolling = it }
                )
                1 -> SocialShareScreen(
                    viewModel = viewModel,
                    onOpenManualShare = viewModel::openManualShareSheet
                )
                2 -> TransfersScreen(viewModel = viewModel)
                else -> SettingsScreen(viewModel = viewModel, christmasActive = christmasActive)
            }
            if (christmasActive) {
                SnowfallOverlay(darkTheme = darkTheme, paused = isListScrolling)
            }
        }
    }

    if (showShareSheet) {
        ShareSaveSheet(
            viewModel = viewModel,
            initialLink = pendingShareLink,
            defaultTargetPath = currentPanDir,
            onDismiss = viewModel::dismissShareSheet
        )
    }
}
