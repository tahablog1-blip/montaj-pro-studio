@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.montajpro.feature.importer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.time.TimeFormat
import com.montajpro.media.LibraryItem
import com.montajpro.media.LibrarySort
import com.montajpro.media.ProbeError
import com.montajpro.media.ThumbnailLoader
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpEmptyState
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.MpThumbnail
import com.montajpro.ui.R
import com.montajpro.ui.formatBytes
import com.montajpro.ui.ltr

private const val THUMB_PX = 320

/** What the preview dialog needs, for library items and picked files alike. */
private data class PreviewTarget(
    val uri: String,
    val name: String,
    val kind: MediaKind,
    val durationUs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long?,
)

private enum class Access { NONE, PARTIAL, FULL }

@Composable
fun MediaPickerScreen(
    request: PickerRequest,
    title: String,
    onConfirm: (List<MediaRef>) -> Unit,
    onClose: () -> Unit,
    viewModel: MediaPickerViewModel = hiltViewModel(),
    stock: StockViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val stockState by stock.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var preview by remember { mutableStateOf<PreviewTarget?>(null) }
    var permissionRound by remember { mutableIntStateOf(0) }

    LaunchedEffect(request) {
        viewModel.start(request)
        stock.configure(request.kinds)
    }
    DisposableEffect(Unit) { onDispose { stock.cancelDownloads() } }
    BackHandler(onBack = onClose)
    // Permissions may change in system settings while the app is in the background.
    LifecycleResumeEffect(Unit) {
        permissionRound++
        onPauseOrDispose { }
    }

    val kind = state.tab.kind
    val access = remember(kind, permissionRound) { kind?.let { accessFor(context, it) } ?: Access.FULL }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionRound++
    }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.addDocuments(uris)
    }
    LaunchedEffect(kind, access, permissionRound) {
        if (kind != null && access != Access.NONE) viewModel.load()
    }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Column(Modifier.systemBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            val tabs = state.tabs
            PrimaryTabRow(selectedTabIndex = tabs.indexOf(state.tab).coerceAtLeast(0)) {
                tabs.forEach { tab ->
                    Tab(
                        selected = tab == state.tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(stringResource(tabLabel(tab)), maxLines = 1) },
                        modifier = Modifier.testTag("picker-tab-${tab.name}"),
                    )
                }
            }

            state.message?.let { message ->
                MpBanner(
                    message = messageText(message),
                    onDismiss = viewModel::dismissMessage,
                    isError = true,
                    modifier = Modifier.padding(MpDimens.SpaceS),
                )
            }

            Box(Modifier.weight(1f)) {
                when {
                    state.tab == PickerTab.FILES -> FilesTab(
                        documents = state.documents,
                        selection = state.selection,
                        thumbnails = viewModel.thumbnails,
                        onBrowse = {
                            documents.launch(state.request.kinds.map { mimeOf(it) }.toTypedArray())
                        },
                        onToggle = viewModel::toggle,
                        onPreview = { preview = it },
                    )

                    state.tab == PickerTab.LIBRARY -> StockTab(
                        stock = stock,
                        state = stockState,
                        selection = state.selection,
                        onReady = viewModel::addChecked,
                        onRemove = viewModel::toggle,
                    )

                    access == Access.NONE -> MpEmptyState(
                        icon = MpIcons.Lock,
                        title = stringResource(R.string.picker_permission_title),
                        body = stringResource(R.string.picker_permission_body),
                    ) {
                        MpPrimaryButton(
                            text = stringResource(R.string.picker_permission_action),
                            onClick = { permissions.launch(permissionsFor(kind!!)) },
                            icon = MpIcons.Permission,
                        )
                    }

                    else -> Column {
                        if (access == Access.PARTIAL) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceM),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.picker_partial_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MpColors.Muted,
                                    modifier = Modifier.weight(1f),
                                )
                                MpIconAction(
                                    MpIcons.Permission,
                                    stringResource(R.string.picker_partial_action),
                                    { permissions.launch(permissionsFor(kind!!)) },
                                )
                            }
                        }
                        Filters(state, viewModel)
                        LibraryContent(state, viewModel.thumbnails, viewModel::toggle, viewModel::toggleStar) { preview = it }
                    }
                }
            }

            Surface(color = MpColors.Surface) {
                Row(
                    Modifier.fillMaxWidth().padding(MpDimens.SpaceM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.picker_selected_count, state.selection.size),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    MpPrimaryButton(
                        text = stringResource(R.string.picker_confirm),
                        onClick = {
                            val chosen = state.selection
                            viewModel.start(request)
                            onConfirm(chosen)
                        },
                        enabled = state.selection.isNotEmpty() && state.checking.isEmpty() &&
                            stockState.downloading.isEmpty(),
                        icon = MpIcons.Check,
                        modifier = Modifier.testTag("picker-confirm"),
                    )
                }
            }
        }
    }

    preview?.let { PreviewDialog(it, viewModel.thumbnails) { preview = null } }
}

@Composable
private fun Filters(state: PickerUiState, viewModel: MediaPickerViewModel) {
    var albumsOpen by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = MpDimens.SpaceM)) {
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::setQuery,
            singleLine = true,
            label = { Text(stringResource(R.string.picker_search)) },
            leadingIcon = { Icon(MpIcons.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                TextButton(onClick = { albumsOpen = true }, enabled = state.albums.isNotEmpty()) {
                    Icon(MpIcons.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(MpDimens.SpaceXs))
                    Text(
                        state.albums.firstOrNull { it.id == state.albumId }?.name
                            ?: stringResource(R.string.picker_all_albums),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DropdownMenu(expanded = albumsOpen, onDismissRequest = { albumsOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.picker_all_albums)) },
                        onClick = {
                            albumsOpen = false
                            viewModel.setAlbum(null)
                        },
                    )
                    state.albums.forEach { album ->
                        DropdownMenuItem(
                            text = { Text("${album.name} (${album.count})") },
                            onClick = {
                                albumsOpen = false
                                viewModel.setAlbum(album.id)
                            },
                        )
                    }
                }
            }
            Box {
                TextButton(onClick = { sortOpen = true }) {
                    Icon(MpIcons.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(MpDimens.SpaceXs))
                    Text(stringResource(sortLabel(state.sort)))
                }
                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    val options = LibrarySort.entries.filter {
                        it != LibrarySort.LONGEST || state.tab != PickerTab.IMAGE
                    }
                    options.forEach { sort ->
                        DropdownMenuItem(
                            text = { Text(stringResource(sortLabel(sort))) },
                            onClick = {
                                sortOpen = false
                                viewModel.setSort(sort)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryContent(
    state: PickerUiState,
    thumbnails: ThumbnailLoader,
    onToggle: (String) -> Unit,
    onStar: (String) -> Unit,
    onPreview: (PreviewTarget) -> Unit,
) {
    when {
        state.loading && state.items.isEmpty() ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

        state.totalCount == 0 -> MpEmptyState(
            icon = MpIcons.Folder,
            title = stringResource(R.string.picker_empty_title),
            body = stringResource(R.string.picker_empty_body),
        )

        state.items.isEmpty() -> MpEmptyState(
            icon = MpIcons.Search,
            title = stringResource(R.string.picker_no_results),
            body = stringResource(R.string.picker_no_results_body),
        )

        state.tab == PickerTab.AUDIO -> LazyColumn(Modifier.fillMaxSize()) {
            items(state.items, key = { it.uri }) { item ->
                AudioRow(
                    item.toTarget(), state.order(item.uri), item.uri in state.checking, onToggle, onPreview,
                    starred = item.uri in state.starred, onStar = onStar,
                )
            }
        }

        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(112.dp),
            contentPadding = PaddingValues(MpDimens.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
            modifier = Modifier.fillMaxSize().testTag("picker-grid"),
        ) {
            items(state.items, key = { it.uri }) { item ->
                Tile(
                    target = item.toTarget(),
                    order = state.order(item.uri),
                    checking = item.uri in state.checking,
                    thumbnails = thumbnails,
                    onToggle = onToggle,
                    onPreview = onPreview,
                )
            }
        }
    }
}

private fun PickerUiState.order(uri: String): Int? =
    selection.indexOfFirst { it.uri == uri }.takeIf { it >= 0 }?.plus(1)

private fun LibraryItem.toTarget() = PreviewTarget(uri, name, kind, durationUs, width, height, sizeBytes)

private fun MediaRef.toTarget() = PreviewTarget(uri, name, kind, durationUs, width, height, null)

@Composable
private fun Tile(
    target: PreviewTarget,
    order: Int?,
    checking: Boolean,
    thumbnails: ThumbnailLoader,
    onToggle: (String) -> Unit,
    onPreview: (PreviewTarget) -> Unit,
) {
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .border(
                if (order != null) 3.dp else 0.dp,
                if (order != null) MpColors.VioletLight else Color.Transparent,
                MaterialTheme.shapes.small,
            )
            .clickable { onToggle(target.uri) }
            .testTag("media-${target.name}")
            .semantics {
                contentDescription = target.name
                selected = order != null
            },
    ) {
        val isImage = target.kind == MediaKind.IMAGE
        MpThumbnail(
            key = target.uri,
            load = { thumbnails.load(target.uri, isImage, 0, THUMB_PX) },
            modifier = Modifier.fillMaxSize(),
            placeholder = if (isImage) MpIcons.Image else MpIcons.Video,
        )
        SelectionMark(order, checking, Modifier.align(Alignment.TopStart).padding(6.dp))
        MpIconButton(
            icon = MpIcons.Fullscreen,
            description = stringResource(R.string.picker_preview),
            onClick = { onPreview(target) },
            tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color(0xB3000000))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            val details = buildList {
                if (target.kind != MediaKind.IMAGE) add(TimeFormat.short(target.durationUs))
                target.sizeBytes?.let { add(formatBytes(it)) }
            }.joinToString(" · ")
            Text(ltr(details), style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
            if (target.width > 0) {
                Text(
                    ltr("${target.width}×${target.height}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SelectionMark(order: Int?, checking: Boolean, modifier: Modifier) {
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (order != null) MpColors.Violet else Color(0x80000000))
            .border(1.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            checking -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            order != null -> Text("$order", style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
private fun AudioRow(
    target: PreviewTarget,
    order: Int?,
    checking: Boolean,
    onToggle: (String) -> Unit,
    onPreview: (PreviewTarget) -> Unit,
    starred: Boolean = false,
    onStar: ((String) -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onToggle(target.uri) }
            .testTag("media-${target.name}")
            .semantics { selected = order != null }
            .padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionMark(order, checking, Modifier)
        Spacer(Modifier.width(MpDimens.SpaceM))
        Column(Modifier.weight(1f)) {
            Text(target.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(
                TimeFormat.short(target.durationUs),
                target.sizeBytes?.let(::formatBytes),
            ).joinToString(" · ")
            Text(ltr(details), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        }
        if (onStar != null) {
            MpIconButton(
                if (starred) MpIcons.StarFull else MpIcons.Star,
                stringResource(R.string.sound_favorite),
                { onStar(target.uri) },
            )
        }
        MpIconButton(MpIcons.Play, stringResource(R.string.picker_preview), { onPreview(target) })
    }
}

@Composable
private fun FilesTab(
    documents: List<MediaRef>,
    selection: List<MediaRef>,
    thumbnails: ThumbnailLoader,
    onBrowse: () -> Unit,
    onToggle: (String) -> Unit,
    onPreview: (PreviewTarget) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        MpEmptyState(
            icon = MpIcons.Folder,
            title = stringResource(R.string.picker_browse_files),
            body = stringResource(R.string.picker_files_body),
        ) {
            MpPrimaryButton(text = stringResource(R.string.picker_browse_files), onClick = onBrowse, icon = MpIcons.Folder)
        }
        LazyColumn {
            items(documents, key = { it.uri }) { media ->
                val order = selection.indexOfFirst { it.uri == media.uri }.takeIf { it >= 0 }?.plus(1)
                if (media.kind == MediaKind.AUDIO) {
                    AudioRow(media.toTarget(), order, false, onToggle, onPreview)
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(media.uri) }
                            .semantics { selected = order != null }
                            .padding(MpDimens.SpaceS),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SelectionMark(order, false, Modifier)
                        Spacer(Modifier.width(MpDimens.SpaceS))
                        val isImage = media.kind == MediaKind.IMAGE
                        MpThumbnail(
                            key = media.uri,
                            load = { thumbnails.load(media.uri, isImage, 0, THUMB_PX) },
                            modifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.small),
                        )
                        Spacer(Modifier.width(MpDimens.SpaceS))
                        Text(media.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        MpIconButton(MpIcons.Play, stringResource(R.string.picker_preview), { onPreview(media.toTarget()) })
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewDialog(target: PreviewTarget, thumbnails: ThumbnailLoader, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MpColors.Surface) {
            Column(Modifier.padding(MpDimens.SpaceM), horizontalAlignment = Alignment.CenterHorizontally) {
                val ratio = if (target.width > 0 && target.height > 0) {
                    (target.width.toFloat() / target.height).coerceIn(0.5f, 2.4f)
                } else {
                    1.6f
                }
                if (target.kind == MediaKind.IMAGE) {
                    MpThumbnail(
                        key = "preview-${target.uri}",
                        load = { thumbnails.load(target.uri, true, 0, 1280) },
                        modifier = Modifier.fillMaxWidth().aspectRatio(ratio),
                    )
                } else {
                    val player = remember(target.uri) {
                        ExoPlayer.Builder(context).build().apply {
                            setMediaItem(MediaItem.fromUri(target.uri))
                            repeatMode = Player.REPEAT_MODE_ONE
                            prepare()
                            playWhenReady = true
                        }
                    }
                    var playing by remember(player) { mutableStateOf(true) }
                    DisposableEffect(player) { onDispose { player.release() } }
                    if (target.kind == MediaKind.VIDEO) {
                        PlayerSurface(player = player, modifier = Modifier.fillMaxWidth().aspectRatio(ratio))
                    } else {
                        Icon(MpIcons.Music, contentDescription = null, modifier = Modifier.size(64.dp))
                    }
                    MpIconButton(
                        icon = if (playing) MpIcons.Pause else MpIcons.Play,
                        description = stringResource(if (playing) R.string.common_pause else R.string.common_play),
                        onClick = {
                            playing = !playing
                            player.playWhenReady = playing
                        },
                    )
                }
                Spacer(Modifier.height(MpDimens.SpaceS))
                Text(target.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                val details = buildList {
                    if (target.kind != MediaKind.IMAGE) add(TimeFormat.short(target.durationUs))
                    if (target.width > 0) add("${target.width}×${target.height}")
                    target.sizeBytes?.let { add(formatBytes(it)) }
                }.joinToString(" · ")
                Text(ltr(details), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
            }
        }
    }
}

private fun mimeOf(kind: MediaKind): String = when (kind) {
    MediaKind.VIDEO -> "video/*"
    MediaKind.IMAGE -> "image/*"
    MediaKind.AUDIO -> "audio/*"
}

private fun permissionsFor(kind: MediaKind): Array<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
        val main = when (kind) {
            MediaKind.VIDEO -> Manifest.permission.READ_MEDIA_VIDEO
            MediaKind.IMAGE -> Manifest.permission.READ_MEDIA_IMAGES
            MediaKind.AUDIO -> Manifest.permission.READ_MEDIA_AUDIO
        }
        if (kind != MediaKind.AUDIO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            arrayOf(main, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        } else {
            arrayOf(main)
        }
    }

    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun accessFor(context: Context, kind: MediaKind): Access {
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    if (granted(permissionsFor(kind).first())) return Access.FULL
    val partial = kind != MediaKind.AUDIO &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    return if (partial) Access.PARTIAL else Access.NONE
}

private fun tabLabel(tab: PickerTab): Int = when (tab) {
    PickerTab.VIDEO -> R.string.picker_tab_video
    PickerTab.IMAGE -> R.string.picker_tab_image
    PickerTab.AUDIO -> R.string.picker_tab_audio
    PickerTab.FILES -> R.string.picker_tab_files
    PickerTab.LIBRARY -> R.string.picker_tab_library
}

private fun sortLabel(sort: LibrarySort): Int = when (sort) {
    LibrarySort.NEWEST -> R.string.sort_newest
    LibrarySort.OLDEST -> R.string.sort_oldest
    LibrarySort.NAME -> R.string.sort_name
    LibrarySort.LONGEST -> R.string.sort_longest
    LibrarySort.LARGEST -> R.string.sort_largest
}

@Composable
private fun messageText(message: PickerMessage): String = when (message) {
    is PickerMessage.Unsupported -> stringResource(
        when (message.error) {
            ProbeError.UNREADABLE -> R.string.error_file_unreadable
            ProbeError.UNKNOWN_TYPE -> R.string.error_file_type
            ProbeError.NO_DECODER -> R.string.error_file_codec
            ProbeError.HDR_NOT_SUPPORTED -> R.string.error_file_hdr
        },
        message.name,
    )

    is PickerMessage.KindNotAllowed -> stringResource(R.string.error_kind_not_allowed, message.name)
    PickerMessage.LoadFailed -> stringResource(R.string.picker_load_failed)
}
