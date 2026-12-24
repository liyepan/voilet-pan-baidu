package com.linuxacme.voiletpan.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    isBusy: Boolean,
    onSubmitCookie: (rawCookie: String, extraStoken: String) -> Unit
) {
    var showWebLogin by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }

    if (showWebLogin) {
        BaiduWebViewLogin(
            onBack = { showWebLogin = false },
            onCookiesExtracted = { cookie ->
                showWebLogin = false
                onSubmitCookie(cookie, "")
            }
        )
        return
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cloud,
                    contentDescription = null,
                    modifier = Modifier.size(84.dp),
                    tint = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = "紫罗兰网盘",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "基于 Material 3 (Material You) 的百度网盘第三方客户端",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { showWebLogin = true },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Language, contentDescription = null)
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("网页登录（自动提取 BDUSS / STOKEN）")
                        }

                        FilledTonalButton(
                            onClick = { showManualDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Cookie, contentDescription = null)
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("手动粘贴 BDUSS / Cookie")
                        }

                        if (isBusy) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }

                Text(
                    text = "凭证仅加密保存在本地设备，不会上传到任何第三方服务器。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showManualDialog) {
        ManualCookieDialog(
            onDismiss = { showManualDialog = false },
            onConfirm = { raw, stoken ->
                showManualDialog = false
                onSubmitCookie(raw, stoken)
            }
        )
    }
}

@Composable
private fun ManualCookieDialog(
    onDismiss: () -> Unit,
    onConfirm: (rawCookie: String, extraStoken: String) -> Unit
) {
    var cookieInput by remember { mutableStateOf("") }
    var stokenInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("输入 BDUSS 或完整 Cookie") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "可粘贴浏览器中 pan.baidu.com 的完整 Cookie 字符串（如 BDUSS=xxx; STOKEN=yyy），或直接粘贴 BDUSS 值。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = cookieInput,
                    onValueChange = { cookieInput = it },
                    label = { Text("BDUSS 或完整 Cookie") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = stokenInput,
                    onValueChange = { stokenInput = it },
                    label = { Text("STOKEN（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(cookieInput, stokenInput) },
                enabled = cookieInput.isNotBlank()
            ) {
                Text("验证并登录")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BaiduWebViewLogin(
    onBack: () -> Unit,
    onCookiesExtracted: (String) -> Unit
) {
    var extracted by remember { mutableStateOf(false) }

    fun tryExtractCookies() {
        if (extracted) return
        val cm = CookieManager.getInstance()
        val panCookie = cm.getCookie("https://pan.baidu.com").orEmpty()
        val baiduCookie = cm.getCookie("https://baidu.com").orEmpty()
        val combined = listOf(panCookie, baiduCookie).filter { it.isNotBlank() }.joinToString("; ")
        if (combined.contains("BDUSS=")) {
            extracted = true
            onCookiesExtracted(combined)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("百度账号登录") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { tryExtractCookies() }) {
                        Text("提取凭证")
                    }
                }
            )
        }
    ) { innerPadding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (url != null && (url.contains("pan.baidu.com") || url.contains("passport.baidu.com"))) {
                                tryExtractCookies()
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean = false
                    }
                    loadUrl("https://passport.baidu.com/v2/?login&u=https%3A%2F%2Fpan.baidu.com%2Fdisk%2Fmain")
                }
            }
        )
    }
}
