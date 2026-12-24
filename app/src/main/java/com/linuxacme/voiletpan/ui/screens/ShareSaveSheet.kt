package com.linuxacme.voiletpan.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linuxacme.voiletpan.data.model.FileItem
import com.linuxacme.voiletpan.data.model.ParsedShareLink
import com.linuxacme.voiletpan.data.model.ShareListResult
import com.linuxacme.voiletpan.data.share.ShareLinkParser
import com.linuxacme.voiletpan.ui.components.FolderPickerDialog
import com.linuxacme.voiletpan.ui.components.fileIconFor
import com.linuxacme.voiletpan.ui.components.fileTintFor
import com.linuxacme.voiletpan.ui.components.formatBytes
import com.linuxacme.voiletpan.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSaveSheet(
    viewModel: MainViewModel,
    initialLink: ParsedShareLink?,
    defaultTargetPath: String,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var linkInput by remember { mutableStateOf(initialLink?.normalizedUrl.orEmpty()) }
    var pwdInput by remember { mutableStateOf(initialLink?.pwd.orEmpty()) }
    var targetPath by remember { mutableStateOf(defaultTargetPath.ifBlank { "/" }) }
    var subscribeChecked by remember { mutableStateOf(false) }

    var isResolving by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var shareResult by remember { mutableStateOf<ShareListResult?>(null) }
    var parsedLink by remember { mutableStateOf(initialLink) }
    val dirStack = remember { mutableStateListOf<String>() }
    var selectedFsIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showFolderPicker by remember { mutableStateOf(false) }

    fun resolve(dir: String? = null) {
        val parsed = ShareLinkParser.parse(linkInput)
        if (parsed == null) {
            errorMsg = "请输入有效的百度网盘分享链接（如 https://pan.baidu.com/s/1...）"
            return
        }
        val effectivePwd = pwdInput.trim().ifBlank { parsed.pwd }
        if (pwdInput.isBlank() && effectivePwd.isNotBlank()) {
            pwdInput = effectivePwd
        }
        parsedLink = parsed.copy(pwd = effectivePwd)

        scope.launch {
            isResolving = true
            errorMsg = null
            try {
                val res = viewModel.resolveShare(
                    surl = parsed.surl,
                    pwd = effectivePwd,
                    dir = dir,
                    shareId = shareResult?.shareId.orEmpty(),
                    uk = shareResult?.uk.orEmpty(),
                    randsk = shareResult?.randsk.orEmpty()
                )
                shareResult = res
                selectedFsIds = res.files.map { it.fsId }.toSet()
            } catch (e: Exception) {
                errorMsg = e.message ?: "解析分享链接失败"
            } finally {
                isResolving = false
            }
        }
    }

    LaunchedEffect(initialLink) {
        if (initialLink != null) {
            resolve(null)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "百度网盘分享链接",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedTextField(
                value = linkInput,
                onValueChange = {
                    linkInput = it
                    ShareLinkParser.parse(it)?.let { p ->
                        if (p.pwd.isNotBlank()) pwdInput = p.pwd
                    }
                },
                label = { Text("分享链接或含提取码文本") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = pwdInput,
                    onValueChange = { pwdInput = it },
                    label = { Text("提取码（可选）") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        dirStack.clear()
                        shareResult = null
                        resolve(null)
                    },
                    enabled = !isResolving && linkInput.isNotBlank()
                ) {
                    Text(if (isResolving) "解析中…" else "解析链接")
                }
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Shared files browser
            val currentRes = shareResult
            if (isResolving) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (currentRes != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (dirStack.isNotEmpty()) {
                            IconButton(onClick = {
                                dirStack.removeAt(dirStack.lastIndex)
                                resolve(dirStack.lastOrNull())
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回上级")
                            }
                        }
                        Text(
                            text = dirStack.lastOrNull()?.substringAfterLast('/') ?: currentRes.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = {
                        selectedFsIds = if (selectedFsIds.size == currentRes.files.size) {
                            emptySet()
                        } else {
                            currentRes.files.map { it.fsId }.toSet()
                        }
                    }) {
                        Text(if (selectedFsIds.size == currentRes.files.size) "取消全选" else "全选")
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    items(currentRes.files, key = { it.fsId }) { item ->
                        val checked = item.fsId in selectedFsIds
                        ListItem(
                            headlineContent = {
                                Text(item.serverFilename, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                if (!item.isDir) {
                                    Text(formatBytes(item.size), style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Text("文件夹 · 点击进入浏览", style = MaterialTheme.typography.bodySmall)
                                }
                            },
                            leadingContent = {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selectedFsIds = if (isChecked) selectedFsIds + item.fsId else selectedFsIds - item.fsId
                                    }
                                )
                            },
                            trailingContent = {
                                Icon(
                                    imageVector = fileIconFor(item),
                                    contentDescription = null,
                                    tint = fileTintFor(item),
                                    modifier = Modifier.size(26.dp)
                                )
                            },
                            modifier = Modifier.clickable {
                                if (item.isDir) {
                                    dirStack.add(item.path)
                                    resolve(item.path)
                                } else {
                                    selectedFsIds = if (checked) selectedFsIds - item.fsId else selectedFsIds + item.fsId
                                }
                            }
                        )
                        HorizontalDivider(thickness = 0.5.dp)
                    }
                }

                // Target path picker
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("保存到网盘位置", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = targetPath,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(onClick = { showFolderPicker = true }) {
                            Text("更改位置")
                        }
                    }
                }

                // Subscribe checkbox
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { subscribeChecked = !subscribeChecked }
                ) {
                    Checkbox(
                        checked = subscribeChecked,
                        onCheckedChange = { subscribeChecked = it }
                    )
                    Text(
                        text = "订阅该分享（保存后自动跟踪新增文件并转存到此目录）",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = {
                        val parsed = parsedLink ?: return@Button
                        scope.launch {
                            isSaving = true
                            errorMsg = null
                            try {
                                viewModel.saveShareToPan(
                                    parsed = parsed,
                                    shareResult = currentRes,
                                    selectedFsIds = selectedFsIds.toList(),
                                    targetPath = targetPath,
                                    subscribe = subscribeChecked
                                )
                                onDismiss()
                            } catch (e: Exception) {
                                errorMsg = e.message ?: "保存失败"
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    enabled = !isSaving && selectedFsIds.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (isSaving) "正在保存…"
                        else if (subscribeChecked) "保存到网盘并订阅（${selectedFsIds.size} 项）"
                        else "保存到网盘（${selectedFsIds.size} 项）"
                    )
                }
            }
        }
    }

    if (showFolderPicker) {
        FolderPickerDialog(
            initialPath = targetPath,
            onLoadFolders = { viewModel.listRemoteFolders(it) },
            onCreateFolder = { parent, name -> viewModel.createFolderDirect(parent, name) },
            onDismiss = { showFolderPicker = false },
            onSelectPath = {
                targetPath = it
                showFolderPicker = false
            }
        )
    }
}
