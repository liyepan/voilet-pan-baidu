package com.linuxacme.voiletpan.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.linuxacme.voiletpan.ui.components.EmptyStateView
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.linuxacme.voiletpan.data.model.FileCategory
import kotlinx.coroutines.flow.distinctUntilChanged
import com.linuxacme.voiletpan.data.model.FileItem
import com.linuxacme.voiletpan.data.model.SortField
import com.linuxacme.voiletpan.ui.components.fileIconFor
import com.linuxacme.voiletpan.ui.components.fileTintFor
import com.linuxacme.voiletpan.ui.components.formatBytes
import com.linuxacme.voiletpan.ui.components.formatTimestamp
import com.linuxacme.voiletpan.ui.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
    viewModel: MainViewModel,
    christmasActive: Boolean = false,
    onScrollingChanged: (Boolean) -> Unit = {}
) {
    val state by viewModel.filesState.collectAsState()
    val settings by viewModel.settings.collectAsState()

    var showSearchBar by remember { mutableStateOf(false) }
    var searchInput by remember { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    var restoredGeneration by remember { mutableLongStateOf(-1L) }

    // Pause ambient snowfall while scrolling so VRR/LTPO stays at max refresh rate
    LaunchedEffect(listState, gridState, settings.isGridView) {
        snapshotFlow {
            if (settings.isGridView) gridState.isScrollInProgress else listState.isScrollInProgress
        }.distinctUntilChanged().collect { scrolling ->
            onScrollingChanged(scrolling)
        }
    }
    DisposableEffect(Unit) {
        onDispose { onScrollingChanged(false) }
    }

    // Restore scroll position after navigation completes (never jump during same-folder refreshes)
    LaunchedEffect(
        state.navigationGeneration,
        state.loadedPath,
        state.isLoading,
        settings.isGridView
    ) {
        if (state.isLoading) return@LaunchedEffect
        if (state.loadedPath != state.currentPath) return@LaunchedEffect
        if (restoredGeneration == state.navigationGeneration) return@LaunchedEffect

        val isDirectoryMode = !state.isSearchActive && state.selectedCategory == FileCategory.ALL
        val target = if (isDirectoryMode) {
            viewModel.getSavedScrollPosition(state.currentPath)
        } else {
            com.linuxacme.voiletpan.ui.viewmodel.ScrollPosition(0, 0)
        }
        val maxIndex = (state.files.lastIndex).coerceAtLeast(0)
        val clampedIndex = target.index.coerceIn(0, maxIndex)
        val clampedOffset = if (clampedIndex == target.index) target.offset else 0

        if (settings.isGridView) {
            gridState.scrollToItem(clampedIndex, clampedOffset)
        } else {
            listState.scrollToItem(clampedIndex, clampedOffset)
        }
        restoredGeneration = state.navigationGeneration
    }

    // Continuously record directory scroll position once the current folder has settled
    LaunchedEffect(
        listState,
        gridState,
        settings.isGridView,
        state.currentPath,
        state.loadedPath,
        state.isLoading,
        state.isSearchActive,
        state.selectedCategory,
        state.navigationGeneration,
        restoredGeneration
    ) {
        val isDirectoryMode = !state.isSearchActive && state.selectedCategory == FileCategory.ALL
        if (!isDirectoryMode || state.isLoading || state.loadedPath != state.currentPath) return@LaunchedEffect
        if (restoredGeneration != state.navigationGeneration) return@LaunchedEffect

        val pathToRecord = state.currentPath
        snapshotFlow {
            if (settings.isGridView) {
                gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
            } else {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            }
        }.distinctUntilChanged().collect { (index, offset) ->
            viewModel.saveDirectoryScroll(pathToRecord, index, offset)
        }
    }
    var showFabMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var sheetItem by remember { mutableStateOf<FileItem?>(null) }
    var renameItem by remember { mutableStateOf<FileItem?>(null) }
    var detailItem by remember { mutableStateOf<FileItem?>(null) }
    var deleteTargets by remember { mutableStateOf<List<FileItem>?>(null) }

    val uploadPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.uploadUris(uris)
        }
    }

    val selectedItems = remember(state.files, state.selectedPaths) {
        state.files.filter { it.path in state.selectedPaths }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            if (state.isMultiSelectMode) {
                TopAppBar(
                    title = { Text("已选 ${state.selectedPaths.size} 项") },
                    navigationIcon = {
                        IconButton(onClick = viewModel::clearSelection) {
                            Icon(Icons.Rounded.Close, contentDescription = "取消选择")
                        }
                    },
                    actions = {
                        IconButton(onClick = viewModel::selectAll) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = "全选")
                        }
                        IconButton(onClick = { viewModel.downloadItems(selectedItems) }) {
                            Icon(Icons.Rounded.Download, contentDescription = "下载")
                        }
                        IconButton(onClick = { viewModel.startMoveOrCopy(selectedItems, isCopy = false) }) {
                            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = "移动")
                        }
                        IconButton(onClick = { viewModel.startMoveOrCopy(selectedItems, isCopy = true) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                        }
                        IconButton(onClick = { deleteTargets = selectedItems }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "删除")
                        }
                    }
                )
            } else {
                TopAppBar(
                    scrollBehavior = scrollBehavior,
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = when {
                                    state.isSearchActive -> "搜索：${state.searchQuery}"
                                    state.selectedCategory != FileCategory.ALL -> state.selectedCategory.label
                                    state.currentPath == "/" -> "全部文件"
                                    else -> state.currentPath.substringAfterLast('/')
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (christmasActive) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = "🎄 圣诞快乐",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        if (state.currentPath != "/" || state.isSearchActive || state.selectedCategory != FileCategory.ALL) {
                            IconButton(onClick = { viewModel.navigateUp() }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回上一级")
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSearchBar = !showSearchBar }) {
                            Icon(Icons.Rounded.Search, contentDescription = "搜索")
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "更多选项")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("解析分享链接") },
                                    leadingIcon = { Icon(Icons.Rounded.AddLink, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.openManualShareSheet()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (settings.isGridView) "切换为列表视图" else "切换为网格视图") },
                                    leadingIcon = {
                                        Icon(
                                            if (settings.isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.toggleGridView()
                                    }
                                )
                                HorizontalDivider()
                                SortField.entries.forEach { field ->
                                    val selected = settings.sortField == field
                                    DropdownMenuItem(
                                        text = {
                                            val dirArrow = if (selected) (if (settings.sortDesc) " ↓" else " ↑") else ""
                                            Text(field.label + dirArrow)
                                        },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null)
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            val nextDesc = if (selected) !settings.sortDesc else (field == SortField.TIME)
                                            viewModel.setSort(field, nextDesc)
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!state.isMultiSelectMode) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showFabMenu) {
                        SmallFloatingActionButton(
                            onClick = {
                                showFabMenu = false
                                showNewFolderDialog = true
                            }
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = "新建文件夹")
                        }
                        SmallFloatingActionButton(
                            onClick = {
                                showFabMenu = false
                                uploadPicker.launch(arrayOf("*/*"))
                            }
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = "上传文件")
                        }
                    }
                    FloatingActionButton(
                        onClick = { showFabMenu = !showFabMenu },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(
                            imageVector = if (showFabMenu) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = "操作"
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showSearchBar) {
                SearchBar(
                    inputField = {
                        SearchBarDefaults.InputField(
                            query = searchInput,
                            onQueryChange = { searchInput = it },
                            onSearch = {
                                showSearchBar = false
                                viewModel.search(searchInput)
                            },
                            expanded = false,
                            onExpandedChange = {},
                            placeholder = { Text("搜索网盘文件…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchInput.isNotEmpty()) {
                                    IconButton(onClick = {
                                        searchInput = ""
                                        viewModel.clearSearch()
                                    }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "清空")
                                    }
                                }
                            }
                        )
                    },
                    expanded = false,
                    onExpandedChange = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {}
            }

            // Clipboard Banner (Move / Copy target picker)
            state.clipboard?.let { clip ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = (if (clip.isCopy) "复制" else "移动") + " ${clip.items.size} 项到当前目录",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Row {
                            TextButton(onClick = viewModel::cancelClipboard) { Text("取消") }
                            Button(onClick = viewModel::pasteClipboardHere) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("粘贴")
                            }
                        }
                    }
                }
            }

            // Category Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(FileCategory.entries) { cat ->
                    FilterChip(
                        selected = !state.isSearchActive && state.selectedCategory == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(cat.label) }
                    )
                }
            }

            // Breadcrumb path bar (only shown inside subfolders to avoid duplicating root title)
            if (!state.isSearchActive && state.selectedCategory == FileCategory.ALL && state.currentPath != "/") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.breadcrumbs.forEachIndexed { idx, (label, path) ->
                        if (idx > 0) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { viewModel.loadDirectory(path, resetScroll = false) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (idx == state.breadcrumbs.lastIndex) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = state.isLoading,
                onRefresh = viewModel::refreshCurrentView,
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    state.errorMessage != null && state.files.isEmpty() -> {
                        EmptyStateView(
                            icon = Icons.Rounded.ErrorOutline,
                            title = "加载失败",
                            subtitle = state.errorMessage,
                            isError = true,
                            actionLabel = "重试",
                            onAction = viewModel::refreshCurrentView
                        )
                    }
                    !state.isLoading && state.files.isEmpty() -> {
                        EmptyStateView(
                            icon = Icons.Rounded.FolderOpen,
                            title = "当前目录为空",
                            subtitle = "点击右下角按钮可上传文件或新建文件夹"
                        )
                    }
                    settings.isGridView -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = state.files,
                                key = { it.path },
                                contentType = { if (it.isDir) "dir" else "file" }
                            ) { item ->
                                FileGridCard(
                                    item = item,
                                    selected = item.path in state.selectedPaths,
                                    onClick = {
                                        if (state.isMultiSelectMode) {
                                            viewModel.toggleSelect(item.path)
                                        } else if (item.isDir) {
                                            viewModel.saveDirectoryScroll(
                                                state.currentPath,
                                                gridState.firstVisibleItemIndex,
                                                gridState.firstVisibleItemScrollOffset
                                            )
                                            viewModel.loadDirectory(item.path, resetScroll = true)
                                        } else {
                                            sheetItem = item
                                        }
                                    },
                                    onLongClick = { viewModel.toggleSelect(item.path) }
                                )
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(bottom = 88.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = state.files,
                                key = { it.path },
                                contentType = { if (it.isDir) "dir" else "file" }
                            ) { item ->
                                FileListRow(
                                    item = item,
                                    selected = item.path in state.selectedPaths,
                                    onClick = {
                                        if (state.isMultiSelectMode) {
                                            viewModel.toggleSelect(item.path)
                                        } else if (item.isDir) {
                                            viewModel.saveDirectoryScroll(
                                                state.currentPath,
                                                listState.firstVisibleItemIndex,
                                                listState.firstVisibleItemScrollOffset
                                            )
                                            viewModel.loadDirectory(item.path, resetScroll = true)
                                        } else {
                                            sheetItem = item
                                        }
                                    },
                                    onLongClick = { viewModel.toggleSelect(item.path) },
                                    onMoreClick = { sheetItem = item }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    // Single-item Bottom Sheet
    sheetItem?.let { item ->
        ModalBottomSheet(onDismissRequest = { sheetItem = null }) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = item.serverFilename,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                HorizontalDivider()
                SheetAction(
                    Icons.Rounded.Download,
                    if (item.isDir) "下载整个文件夹" else "下载到本地"
                ) {
                    sheetItem = null
                    viewModel.downloadItems(listOf(item))
                }
                SheetAction(Icons.Rounded.DriveFileRenameOutline, "重命名") {
                    sheetItem = null
                    renameItem = item
                }
                SheetAction(Icons.AutoMirrored.Rounded.DriveFileMove, "移动到…") {
                    sheetItem = null
                    viewModel.startMoveOrCopy(listOf(item), isCopy = false)
                }
                SheetAction(Icons.Rounded.ContentCopy, "复制到…") {
                    sheetItem = null
                    viewModel.startMoveOrCopy(listOf(item), isCopy = true)
                }
                SheetAction(Icons.Rounded.Info, "文件详情") {
                    sheetItem = null
                    detailItem = item
                }
                SheetAction(Icons.Rounded.Delete, "删除") {
                    sheetItem = null
                    deleteTargets = listOf(item)
                }
            }
        }
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("新建文件夹") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("文件夹名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewFolderDialog = false
                        viewModel.createFolder(folderName.trim())
                    },
                    enabled = folderName.isNotBlank()
                ) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("取消") }
            }
        )
    }

    renameItem?.let { item ->
        var newName by remember(item) { mutableStateOf(item.serverFilename) }
        AlertDialog(
            onDismissRequest = { renameItem = null },
            title = { Text("重命名") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("新名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        renameItem = null
                        viewModel.renameFile(item, newName.trim())
                    },
                    enabled = newName.isNotBlank() && newName != item.serverFilename
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { renameItem = null }) { Text("取消") }
            }
        )
    }

    detailItem?.let { item ->
        AlertDialog(
            onDismissRequest = { detailItem = null },
            title = { Text("文件详情") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("名称：${item.serverFilename}")
                    Text("路径：${item.path}")
                    Text("类型：${if (item.isDir) "文件夹" else "文件"}")
                    if (!item.isDir) Text("大小：${formatBytes(item.size)} (${item.size} B)")
                    Text("修改时间：${formatTimestamp(item.serverMtime)}")
                    Text("FS ID：${item.fsId}")
                    if (item.md5.isNotBlank()) Text("MD5：${item.md5}")
                }
            },
            confirmButton = {
                TextButton(onClick = { detailItem = null }) { Text("关闭") }
            }
        )
    }

    deleteTargets?.let { targets ->
        AlertDialog(
            onDismissRequest = { deleteTargets = null },
            title = { Text("确认删除") },
            text = {
                val desc = if (targets.size == 1) "「${targets.first().serverFilename}」" else "${targets.size} 个项目"
                Text("确定要删除 $desc 吗？删除后可在百度网盘回收站中恢复。")
            },
            confirmButton = {
                Button(onClick = {
                    deleteTargets = null
                    viewModel.deleteItems(targets)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargets = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SheetAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListRow(
    item: FileItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val thumb = remember(item.thumbs) { item.thumbs?.bestUrl() }
    val subtitle = remember(item.isDir, item.size, item.serverMtime) {
        if (item.isDir) {
            formatTimestamp(item.serverMtime)
        } else {
            "${formatBytes(item.size)} · ${formatTimestamp(item.serverMtime)}"
        }
    }
    val icon = remember(item.isDir, item.serverFilename, item.category) { fileIconFor(item) }
    val iconTint = remember(item.isDir, item.serverFilename, item.category) { fileTintFor(item) }
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        headlineContent = {
            Text(
                text = item.serverFilename,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        supportingContent = {
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        },
        leadingContent = {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                if (!item.isDir && !thumb.isNullOrBlank()) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(32.dp)
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "已选中",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(20.dp)
                            .align(Alignment.BottomEnd)
                    )
                }
            }
        },
        trailingContent = {
            IconButton(onClick = onMoreClick) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作")
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCard(
    item: FileItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val thumb = remember(item.thumbs) { item.thumbs?.bestUrl() }
    val icon = remember(item.isDir, item.serverFilename, item.category) { fileIconFor(item) }
    val iconTint = remember(item.isDir, item.serverFilename, item.category) { fileTintFor(item) }
    val sizeLabel = remember(item.isDir, item.size) { if (item.isDir) null else formatBytes(item.size) }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(64.dp)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (!item.isDir && !thumb.isNullOrBlank()) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.serverFilename,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (sizeLabel != null) {
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
