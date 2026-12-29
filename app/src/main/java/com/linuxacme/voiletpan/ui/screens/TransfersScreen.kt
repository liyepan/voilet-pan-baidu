package com.linuxacme.voiletpan.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.linuxacme.voiletpan.ui.components.EmptyStateView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linuxacme.voiletpan.data.model.TransferStatus
import com.linuxacme.voiletpan.data.model.TransferTask
import com.linuxacme.voiletpan.data.model.TransferType
import com.linuxacme.voiletpan.ui.components.formatBytes
import com.linuxacme.voiletpan.ui.components.formatSpeed
import com.linuxacme.voiletpan.ui.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransfersScreen(viewModel: MainViewModel) {
    val tasks by viewModel.transfers.collectAsState()
    var filterTab by remember { mutableIntStateOf(0) }
    var deleteDialogTask by remember { mutableStateOf<TransferTask?>(null) }
    var deleteLocalChecked by remember { mutableStateOf(false) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val filtered = remember(tasks, filterTab) {
        when (filterTab) {
            1 -> tasks.filter { it.type == TransferType.DOWNLOAD }
            2 -> tasks.filter { it.type == TransferType.UPLOAD }
            else -> tasks
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text("传输列表") },
                actions = {
                    if (tasks.isNotEmpty()) {
                        IconButton(onClick = viewModel::clearFinishedTransfers) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = "清空已完成")
                        }
                        IconButton(onClick = { showClearAllDialog = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "清空全部")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = filterTab) {
                Tab(selected = filterTab == 0, onClick = { filterTab = 0 }, text = { Text("全部 (${tasks.size})") })
                Tab(
                    selected = filterTab == 1,
                    onClick = { filterTab = 1 },
                    text = { Text("下载 (${tasks.count { it.type == TransferType.DOWNLOAD }})") }
                )
                Tab(
                    selected = filterTab == 2,
                    onClick = { filterTab = 2 },
                    text = { Text("上传 (${tasks.count { it.type == TransferType.UPLOAD }})") }
                )
            }

            if (filtered.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Rounded.SwapVert,
                    title = "暂无传输任务",
                    subtitle = "在文件页选择文件或文件夹即可开始下载或上传"
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { task ->
                        TransferTaskCard(
                            task = task,
                            onPause = { viewModel.pauseTransfer(task.id) },
                            onResume = { viewModel.resumeTransfer(task.id) },
                            onDelete = {
                                if (task.type == TransferType.DOWNLOAD &&
                                    task.status == TransferStatus.COMPLETED &&
                                    !task.savedUriOrPath.isNullOrBlank()
                                ) {
                                    deleteLocalChecked = false
                                    deleteDialogTask = task
                                } else {
                                    viewModel.deleteTransfer(task.id, deleteLocalFile = false)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    deleteDialogTask?.let { task ->
        AlertDialog(
            onDismissRequest = { deleteDialogTask = null },
            title = { Text("删除传输记录") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("确定删除「${task.fileName}」的下载记录吗？")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = deleteLocalChecked,
                            onCheckedChange = { deleteLocalChecked = it }
                        )
                        Text("同时删除本地已下载文件")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val delLocal = deleteLocalChecked
                    deleteDialogTask = null
                    viewModel.deleteTransfer(task.id, deleteLocalFile = delLocal)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialogTask = null }) { Text("取消") }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("清空全部传输任务") },
            text = { Text("将取消所有进行中的任务、清理未完成的临时缓存文件，并清空传输列表（不会删除已完成的本地文件）。") },
            confirmButton = {
                Button(onClick = {
                    showClearAllDialog = false
                    viewModel.clearAllTransfers()
                }) { Text("清空全部") }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun TransferTaskCard(
    task: TransferTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (task.type == TransferType.DOWNLOAD) Icons.Rounded.CloudDownload else Icons.Rounded.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = task.remotePath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                when (task.status) {
                    TransferStatus.RUNNING, TransferStatus.QUEUED -> {
                        IconButton(onClick = onPause) {
                            Icon(Icons.Rounded.Pause, contentDescription = "暂停")
                        }
                    }
                    TransferStatus.PAUSED -> {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "继续")
                        }
                    }
                    TransferStatus.FAILED, TransferStatus.CANCELLED -> {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "重试")
                        }
                    }
                    TransferStatus.COMPLETED -> Unit
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "删除任务",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { task.progress },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${formatBytes(task.transferredBytes)} / ${formatBytes(task.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val statusText = when (task.status) {
                    TransferStatus.RUNNING -> formatSpeed(task.speedBytesPerSec)
                    else -> task.status.label
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == TransferStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }

            if (!task.message.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = task.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (task.status == TransferStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
