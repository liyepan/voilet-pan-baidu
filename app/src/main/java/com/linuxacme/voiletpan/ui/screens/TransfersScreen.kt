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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

    val filtered = remember(tasks, filterTab) {
        when (filterTab) {
            1 -> tasks.filter { it.type == TransferType.DOWNLOAD }
            2 -> tasks.filter { it.type == TransferType.UPLOAD }
            else -> tasks
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("传输列表") },
                actions = {
                    IconButton(onClick = viewModel::clearFinishedTransfers) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = "清除已完成")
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
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "暂无传输任务",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
                            onCancel = { viewModel.cancelTransfer(task.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferTaskCard(
    task: TransferTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "取消")
                        }
                    }
                    TransferStatus.PAUSED -> {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "继续")
                        }
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "取消")
                        }
                    }
                    TransferStatus.FAILED, TransferStatus.CANCELLED -> {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "重试")
                        }
                    }
                    TransferStatus.COMPLETED -> Unit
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
