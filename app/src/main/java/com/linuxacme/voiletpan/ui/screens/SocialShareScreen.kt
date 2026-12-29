package com.linuxacme.voiletpan.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.linuxacme.voiletpan.ui.components.EmptyStateView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.linuxacme.voiletpan.data.model.BaiduFriend
import com.linuxacme.voiletpan.data.model.BaiduGroup
import com.linuxacme.voiletpan.data.model.FileItem
import com.linuxacme.voiletpan.data.model.MboxSharedEntry
import com.linuxacme.voiletpan.data.model.ShareSubscription
import com.linuxacme.voiletpan.ui.components.FolderPickerDialog
import com.linuxacme.voiletpan.ui.components.fileIconFor
import com.linuxacme.voiletpan.ui.components.fileTintFor
import com.linuxacme.voiletpan.ui.components.formatBytes
import com.linuxacme.voiletpan.ui.components.formatTimestamp
import com.linuxacme.voiletpan.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialShareScreen(
    viewModel: MainViewModel,
    onOpenManualShare: () -> Unit
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    val subscriptions by viewModel.subscriptions.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val friends by viewModel.friends.collectAsState()
    val groupsLoading by viewModel.groupsLoading.collectAsState()
    val groupsError by viewModel.groupsError.collectAsState()
    val friendsLoading by viewModel.friendsLoading.collectAsState()
    val friendsError by viewModel.friendsError.collectAsState()
    val currentPanDir = viewModel.filesState.collectAsState().value.currentPath
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var editingSubTarget by remember { mutableStateOf<ShareSubscription?>(null) }
    var activeGroup by remember { mutableStateOf<BaiduGroup?>(null) }
    var activeFriend by remember { mutableStateOf<BaiduFriend?>(null) }

    // Preload groups and friends when entering the Share tab so tab counts are accurate immediately
    LaunchedEffect(Unit) {
        if (groups.isEmpty() && !groupsLoading) viewModel.loadGroups()
        if (friends.isEmpty() && !friendsLoading) viewModel.loadFriends()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text("分享与群组") },
                actions = {
                    IconButton(onClick = onOpenManualShare) {
                        Icon(Icons.Rounded.AddLink, contentDescription = "解析分享链接")
                    }
                    when (subTab) {
                        0 -> IconButton(onClick = viewModel::syncAllSubscriptions) {
                            Icon(Icons.Rounded.Sync, contentDescription = "全部立即检查")
                        }
                        1 -> IconButton(onClick = viewModel::loadGroups) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "刷新群组")
                        }
                        2 -> IconButton(onClick = viewModel::loadFriends) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "刷新好友")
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
            PrimaryTabRow(selectedTabIndex = subTab) {
                Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("订阅 (${subscriptions.size})") })
                Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("群组 (${groups.size})") })
                Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("好友 (${friends.size})") })
            }

            when (subTab) {
                0 -> SubscriptionsTabContent(
                    subscriptions = subscriptions,
                    onOpenManualShare = onOpenManualShare,
                    onToggle = viewModel::setSubscriptionEnabled,
                    onSyncOne = viewModel::syncSubscription,
                    onChangeTarget = { editingSubTarget = it },
                    onDelete = viewModel::removeSubscription
                )
                1 -> GroupsTabContent(
                    groups = groups,
                    isLoading = groupsLoading,
                    errorMsg = groupsError,
                    onRetry = viewModel::loadGroups,
                    onClickGroup = { activeGroup = it }
                )
                2 -> FriendsTabContent(
                    friends = friends,
                    isLoading = friendsLoading,
                    errorMsg = friendsError,
                    onRetry = viewModel::loadFriends,
                    onClickFriend = { activeFriend = it }
                )
            }
        }
    }

    editingSubTarget?.let { sub ->
        FolderPickerDialog(
            initialPath = sub.targetPath,
            onLoadFolders = { viewModel.listRemoteFolders(it) },
            onCreateFolder = { parent, name -> viewModel.createFolderDirect(parent, name) },
            onDismiss = { editingSubTarget = null },
            onSelectPath = { path ->
                viewModel.updateSubscriptionTargetPath(sub.id, path)
                editingSubTarget = null
            }
        )
    }

    activeGroup?.let { group ->
        MboxShareBrowserDialog(
            title = "群分享：${group.name}",
            type = 2,
            gid = group.gid,
            defaultTargetPath = currentPanDir,
            viewModel = viewModel,
            onLoadRoot = { viewModel.loadGroupShares(group.gid) },
            onDismiss = { activeGroup = null }
        )
    }

    activeFriend?.let { friend ->
        MboxShareBrowserDialog(
            title = "好友分享：${friend.displayName}",
            type = 1,
            gid = "",
            defaultTargetPath = currentPanDir,
            viewModel = viewModel,
            onLoadRoot = { viewModel.loadFriendShares(friend.uk) },
            onDismiss = { activeFriend = null }
        )
    }
}

@Composable
private fun SubscriptionsTabContent(
    subscriptions: List<ShareSubscription>,
    onOpenManualShare: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onSyncOne: (ShareSubscription) -> Unit,
    onChangeTarget: (ShareSubscription) -> Unit,
    onDelete: (String) -> Unit
) {
    if (subscriptions.isEmpty()) {
        EmptyStateView(
            icon = Icons.Rounded.BookmarkBorder,
            title = "暂无订阅分享",
            subtitle = "复制百度网盘分享链接，或手动解析并勾选订阅以自动转存新增文件",
            actionLabel = "解析分享链接",
            onAction = onOpenManualShare
        )
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(subscriptions, key = { it.id }) { sub ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sub.title.ifBlank { sub.surl },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "保存目录：${sub.targetPath}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Switch(
                            checked = sub.enabled,
                            onCheckedChange = { onToggle(sub.id, it) }
                        )
                    }
                    Text(
                        text = "状态：${sub.lastStatus} · 累计转存 ${sub.totalSavedCount} 项",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (sub.lastCheckedAt > 0L) {
                        Text(
                            text = "上次检查：${formatTimestamp(sub.lastCheckedAt / 1000L)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = { onChangeTarget(sub) }) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("改目录")
                        }
                        TextButton(onClick = { onSyncOne(sub) }) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("立即同步")
                        }
                        TextButton(onClick = { onDelete(sub.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("取消订阅")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupsTabContent(
    groups: List<BaiduGroup>,
    isLoading: Boolean,
    errorMsg: String?,
    onRetry: () -> Unit,
    onClickGroup: (BaiduGroup) -> Unit
) {
    when {
        isLoading && groups.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        errorMsg != null && groups.isEmpty() -> EmptyStateView(
            icon = Icons.Rounded.ErrorOutline,
            title = "加载群组失败",
            subtitle = errorMsg,
            isError = true,
            actionLabel = "重试",
            onAction = onRetry
        )
        groups.isEmpty() -> EmptyStateView(
            icon = Icons.Rounded.Group,
            title = "暂无加入的群组",
            subtitle = "加入百度网盘群组后可在此浏览并转存群分享文件",
            actionLabel = "刷新",
            onAction = onRetry
        )
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(groups, key = { it.gid }) { group ->
                ListItem(
                    headlineContent = { Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            if (group.memberCount > 0) "GID: ${group.gid} · ${group.memberCount} 人"
                            else "GID: ${group.gid}"
                        )
                    },
                    leadingContent = {
                        if (group.avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = group.avatarUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(42.dp).clip(CircleShape)
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Group,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    },
                    modifier = Modifier.clickable { onClickGroup(group) }
                )
                HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
}

@Composable
private fun FriendsTabContent(
    friends: List<BaiduFriend>,
    isLoading: Boolean,
    errorMsg: String?,
    onRetry: () -> Unit,
    onClickFriend: (BaiduFriend) -> Unit
) {
    when {
        isLoading && friends.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        errorMsg != null && friends.isEmpty() -> EmptyStateView(
            icon = Icons.Rounded.ErrorOutline,
            title = "加载好友失败",
            subtitle = errorMsg,
            isError = true,
            actionLabel = "重试",
            onAction = onRetry
        )
        friends.isEmpty() -> EmptyStateView(
            icon = Icons.Rounded.Person,
            title = "暂无好友",
            subtitle = "添加百度网盘好友后可在此查看并转存好友分享的文件",
            actionLabel = "刷新",
            onAction = onRetry
        )
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(friends, key = { it.uk }) { friend ->
                ListItem(
                    headlineContent = { Text(friend.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("UK: ${friend.uk}") },
                    leadingContent = {
                        if (friend.avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = friend.avatarUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(42.dp).clip(CircleShape)
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    },
                    modifier = Modifier.clickable { onClickFriend(friend) }
                )
                HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
}

@Composable
private fun MboxShareBrowserDialog(
    title: String,
    type: Int,
    gid: String,
    defaultTargetPath: String,
    viewModel: MainViewModel,
    onLoadRoot: suspend () -> List<MboxSharedEntry>,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var rootEntries by remember { mutableStateOf<List<MboxSharedEntry>>(emptyList()) }

    // Subfolder stack: each level tracks (fromUk, msgId, folderName, items)
    data class SubLevel(val fromUk: Long, val msgId: String, val folderName: String, val items: List<FileItem>)
    val subStack = remember { mutableStateListOf<SubLevel>() }

    // Pending transfer item waiting for destination folder choice
    data class PendingTransfer(val fromUk: Long, val msgId: String, val file: FileItem)
    var pendingTransfer by remember { mutableStateOf<PendingTransfer?>(null) }

    fun loadRoot() {
        scope.launch {
            isLoading = true
            errorMsg = null
            try {
                rootEntries = onLoadRoot()
            } catch (e: Exception) {
                errorMsg = e.message ?: "获取分享文件失败"
            } finally {
                isLoading = false
            }
        }
    }

    fun openSubfolder(fromUk: Long, msgId: String, folder: FileItem) {
        scope.launch {
            isLoading = true
            errorMsg = null
            try {
                val children = viewModel.loadMboxSubfolder(fromUk, msgId, folder.fsId, type, gid)
                subStack.add(SubLevel(fromUk, msgId, folder.serverFilename, children))
            } catch (e: Exception) {
                errorMsg = e.message ?: "打开文件夹失败"
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadRoot() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (subStack.isNotEmpty()) {
                    IconButton(onClick = { subStack.removeAt(subStack.lastIndex) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                }
                Text(
                    text = subStack.lastOrNull()?.folderName ?: title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 420.dp)
            ) {
                when {
                    isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    errorMsg != null -> Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { loadRoot() }) { Text("重试") }
                    }
                    subStack.isNotEmpty() -> {
                        val level = subStack.last()
                        if (level.items.isEmpty()) {
                            Text("空文件夹", modifier = Modifier.align(Alignment.Center))
                        } else {
                            LazyColumn {
                                items(level.items, key = { it.fsId }) { file ->
                                    ListItem(
                                        headlineContent = { Text(file.serverFilename, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        supportingContent = {
                                            Text(if (file.isDir) "文件夹" else formatBytes(file.size))
                                        },
                                        leadingContent = {
                                            Icon(fileIconFor(file), contentDescription = null, tint = fileTintFor(file))
                                        },
                                        trailingContent = {
                                            IconButton(onClick = {
                                                pendingTransfer = PendingTransfer(level.fromUk, level.msgId, file)
                                            }) {
                                                Icon(Icons.Rounded.SaveAlt, contentDescription = "保存到网盘")
                                            }
                                        },
                                        modifier = Modifier.clickable {
                                            if (file.isDir) openSubfolder(level.fromUk, level.msgId, file)
                                            else pendingTransfer = PendingTransfer(level.fromUk, level.msgId, file)
                                        }
                                    )
                                    HorizontalDivider(thickness = 0.5.dp)
                                }
                            }
                        }
                    }
                    rootEntries.isEmpty() -> Text(
                        text = "暂无共享文件",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    else -> LazyColumn {
                        items(rootEntries, key = { "${it.msgId}_${it.file.fsId}" }) { entry ->
                            val file = entry.file
                            ListItem(
                                headlineContent = { Text(file.serverFilename, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    val meta = buildString {
                                        if (entry.fromName.isNotBlank()) append(entry.fromName).append(" · ")
                                        append(if (file.isDir) "文件夹" else formatBytes(file.size))
                                    }
                                    Text(meta, style = MaterialTheme.typography.bodySmall)
                                },
                                leadingContent = {
                                    Icon(fileIconFor(file), contentDescription = null, tint = fileTintFor(file))
                                },
                                trailingContent = {
                                    IconButton(onClick = {
                                        pendingTransfer = PendingTransfer(entry.fromUk, entry.msgId, file)
                                    }) {
                                        Icon(Icons.Rounded.SaveAlt, contentDescription = "保存到网盘")
                                    }
                                },
                                modifier = Modifier.clickable {
                                    if (file.isDir) openSubfolder(entry.fromUk, entry.msgId, file)
                                    else pendingTransfer = PendingTransfer(entry.fromUk, entry.msgId, file)
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )

    pendingTransfer?.let { pending ->
        FolderPickerDialog(
            initialPath = defaultTargetPath,
            onLoadFolders = { viewModel.listRemoteFolders(it) },
            onCreateFolder = { parent, name -> viewModel.createFolderDirect(parent, name) },
            onDismiss = { pendingTransfer = null },
            onSelectPath = { destPath ->
                val itemToSave = pending
                pendingTransfer = null
                viewModel.saveMboxFileToPan(
                    fromUk = itemToSave.fromUk,
                    msgId = itemToSave.msgId,
                    fsId = itemToSave.file.fsId,
                    fileName = itemToSave.file.serverFilename,
                    targetPath = destPath,
                    type = type,
                    gid = gid
                )
            }
        )
    }
}
