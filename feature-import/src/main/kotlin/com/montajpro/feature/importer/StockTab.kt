@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.montajpro.feature.importer

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import com.montajpro.core.library.StockCredit
import com.montajpro.core.library.StockItem
import com.montajpro.core.library.StockProvider
import com.montajpro.core.library.StockSuggestion
import com.montajpro.core.library.StockType
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.time.TimeFormat
import com.montajpro.media.stock.StockFailure
import com.montajpro.ui.MpActionButton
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
import java.text.Bidi

/** How one result stands with respect to the selection. */
private data class ItemState(val downloading: Boolean, val progress: Float?, val selectedUri: String?)

@Composable
internal fun StockTab(
    stock: StockViewModel,
    state: StockUiState,
    selection: List<MediaRef>,
    onReady: (MediaRef) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (!state.allowed) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            MpEmptyState(
                icon = MpIcons.Search,
                title = stringResource(R.string.stock_title),
                body = stringResource(R.string.stock_consent_body),
            ) {
                MpPrimaryButton(
                    text = stringResource(R.string.stock_consent_action),
                    onClick = stock::allow,
                    modifier = Modifier.testTag("stock-allow"),
                    icon = MpIcons.Permission,
                )
            }
        }
        return
    }

    val context = LocalContext.current
    var details by remember { mutableStateOf<StockItem?>(null) }
    var creditsOpen by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf<StockItem?>(null) }
    // Android 9 and older ask before a file can be written to the shared folders.
    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val item = waiting
        waiting = null
        if (granted && item != null) stock.download(item, onReady)
    }

    fun stateOf(item: StockItem): ItemState {
        val uris = state.credits.filter { it.key == item.key }.map { it.uri }
        return ItemState(
            downloading = item.key in state.downloading,
            progress = state.downloading[item.key],
            selectedUri = selection.firstOrNull { it.uri in uris }?.uri,
        )
    }

    fun act(item: StockItem) {
        val current = stateOf(item)
        val needsAsking = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        when {
            // Tapping the progress ring stops the download.
            current.downloading -> stock.cancel(item)
            current.selectedUri != null -> onRemove(current.selectedUri)
            needsAsking -> {
                waiting = item
                storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            else -> stock.download(item, onReady)
        }
    }

    Column(Modifier.fillMaxSize()) {
        state.downloadFailure?.let {
            MpBanner(
                message = failureText(it),
                onDismiss = stock::dismissDownloadFailure,
                isError = true,
                modifier = Modifier.padding(MpDimens.SpaceS),
            )
        }
        val sound = state.type.kind == MediaKind.AUDIO
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            contentPadding = PaddingValues(MpDimens.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            modifier = Modifier.fillMaxSize().testTag("stock-results"),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Header(stock, state) { creditsOpen = true }
            }
            itemsIndexed(
                state.items,
                key = { _, item -> item.key },
                span = { _, _ -> GridItemSpan(if (sound) maxLineSpan else 1) },
            ) { index, item ->
                if (sound) {
                    SoundRow(index, item, stateOf(item), { details = item }) { act(item) }
                } else {
                    PictureTile(index, item, stateOf(item), stock, { details = item }) { act(item) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Footer(stock, state) }
        }
    }

    details?.let { item ->
        DetailsDialog(item, stock, stateOf(item), onAct = { act(item) }, onDismiss = { details = null })
    }
    if (creditsOpen) CreditsDialog(state.credits) { creditsOpen = false }
}

@Composable
private fun Header(stock: StockViewModel, state: StockUiState, onCredits: () -> Unit) {
    val focus = LocalFocusManager.current
    fun run(words: String) {
        focus.clearFocus()
        stock.search(words)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        if (state.types.size > 1) {
            ChipRow {
                state.types.forEach { type ->
                    FilterChip(
                        selected = type == state.type,
                        onClick = { stock.selectType(type) },
                        label = { Text(stringResource(typeLabel(type))) },
                        modifier = Modifier.testTag("stock-type-${type.name}"),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChipRow(Modifier.weight(1f)) {
                StockViewModel.providers(state.type).forEach { provider ->
                    FilterChip(
                        selected = provider == state.provider,
                        onClick = { stock.selectProvider(provider) },
                        label = { Text(provider.title) },
                        modifier = Modifier.testTag("stock-provider-${provider.name}"),
                    )
                }
            }
            MpIconAction(
                MpIcons.Info,
                stringResource(R.string.stock_credits),
                onCredits,
                Modifier.testTag("stock-credits-open"),
            )
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = stock::setQuery,
            singleLine = true,
            label = { Text(stringResource(R.string.stock_search)) },
            trailingIcon = {
                MpIconButton(MpIcons.Search, stringResource(R.string.stock_search_action), { run(state.query) })
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { run(state.query) }),
            modifier = Modifier.fillMaxWidth().testTag("stock-search"),
        )
        ChipRow {
            StockSuggestion.forType(state.type).forEach { suggestion ->
                FilterChip(
                    selected = state.searched == suggestion.query,
                    onClick = { run(suggestion.query) },
                    label = { Text(stringResource(suggestionLabel(suggestion))) },
                    modifier = Modifier.testTag("stock-suggest-${suggestion.name}"),
                )
            }
        }
        if (state.provider == StockProvider.OPENVERSE) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.stock_commercial_only),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = state.commercialOnly, onCheckedChange = stock::setCommercialOnly)
            }
        }
        if (state.type == StockType.VIDEO) {
            Text(
                stringResource(R.string.stock_video_note),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Muted,
            )
        }
    }
}

@Composable
private fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) { content() }
}

/** What stands below the results: progress, a problem, a hint or the next page. */
@Composable
private fun Footer(stock: StockViewModel, state: StockUiState) {
    Column(
        Modifier.fillMaxWidth().padding(MpDimens.SpaceM),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        val failure = state.failure
        val note = when {
            state.loading -> null
            failure != null -> failureText(failure)
            state.searched.isEmpty() -> stringResource(R.string.stock_start)
            state.items.isEmpty() && !state.hasMore -> stringResource(R.string.stock_no_results)
            else -> null
        }
        if (state.loading) CircularProgressIndicator()
        note?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MpColors.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("stock-note"),
            )
        }
        if (!state.loading && failure != null) {
            MpPrimaryButton(stringResource(R.string.stock_retry), stock::retry, icon = MpIcons.Retry)
        } else if (!state.loading && state.hasMore) {
            MpActionButton(MpIcons.MoreResults, stringResource(R.string.stock_more), stock::more)
        }
    }
}

@Composable
private fun PictureTile(
    index: Int,
    item: StockItem,
    status: ItemState,
    stock: StockViewModel,
    onDetails: () -> Unit,
    onAct: () -> Unit,
) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.small)
            .background(MpColors.Surface)
            .clickable(onClick = onDetails)
            .testTag("stock-item-$index"),
    ) {
        Box {
            val thumbnail = item.thumbnailUrl
            MpThumbnail(
                key = item.key,
                load = { thumbnail?.let { stock.images.load(it, THUMB_PX) } },
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                placeholder = if (item.type == StockType.VIDEO) MpIcons.Video else MpIcons.Image,
            )
            ActionButton(
                index,
                status,
                onAct,
                Modifier.align(Alignment.TopStart).padding(4.dp).background(Color(0xB3000000), MaterialTheme.shapes.small),
            )
        }
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            WorkText(item.title, MaterialTheme.typography.labelMedium)
            WorkText(
                listOf(item.license.label, item.creator).filter { it.isNotEmpty() }.joinToString(" · "),
                MaterialTheme.typography.labelSmall,
                color = MpColors.Muted,
            )
        }
    }
}

@Composable
private fun SoundRow(index: Int, item: StockItem, status: ItemState, onDetails: () -> Unit, onAct: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MpColors.Surface)
            .clickable(onClick = onDetails)
            .testTag("stock-item-$index")
            .padding(MpDimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MpIcons.Play, contentDescription = stringResource(R.string.picker_preview))
        Spacer(Modifier.width(MpDimens.SpaceM))
        Column(Modifier.weight(1f)) {
            WorkText(item.title, MaterialTheme.typography.bodyMedium)
            val details = listOfNotNull(
                item.durationMs.takeIf { it > 0 }?.let { TimeFormat.short(it * 1000) },
                item.license.label,
                item.creator.ifEmpty { null },
            ).joinToString(" · ")
            WorkText(details, MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        }
        ActionButton(index, status, onAct, Modifier)
    }
}

/**
 * The words of a work itself, laid out in their own direction. A Latin line aligned to the right of
 * an Arabic screen lost its first letter when shortened, and its punctuation moved to the front.
 */
@Composable
private fun WorkText(text: String, style: TextStyle, color: Color = Color.Unspecified, maxLines: Int = 1) {
    val leftToRight = remember(text) { Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight() }
    Text(
        text,
        style = style.copy(textDirection = if (leftToRight) TextDirection.Ltr else TextDirection.Rtl),
        color = color,
        textAlign = if (leftToRight) TextAlign.Left else TextAlign.Right,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ActionButton(index: Int, status: ItemState, onAct: () -> Unit, modifier: Modifier) {
    // The tag sits on what is clicked: a plain box would be merged into the clickable result around it.
    val tag = Modifier.testTag("stock-get-$index")
    Box(modifier.size(MpDimens.Touch), contentAlignment = Alignment.Center) {
        if (status.downloading) {
            val progress = status.progress
            val label = stringResource(R.string.stock_cancel)
            Box(
                tag.fillMaxSize().clickable(onClickLabel = label, onClick = onAct)
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                val size = Modifier.size(32.dp)
                if (progress == null) CircularProgressIndicator(size) else CircularProgressIndicator({ progress }, size)
                Icon(MpIcons.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
        } else {
            val added = status.selectedUri != null
            MpIconButton(
                icon = if (added) MpIcons.Check else MpIcons.Import,
                description = stringResource(if (added) R.string.stock_added else R.string.stock_get),
                onClick = onAct,
                modifier = tag,
                tint = if (added) MpColors.VioletLight else Color.White,
            )
        }
    }
}

/** Everything to know before downloading: what it looks or sounds like, whose it is, and its terms. */
@Composable
private fun DetailsDialog(
    item: StockItem,
    stock: StockViewModel,
    status: ItemState,
    onAct: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MpColors.Surface) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
            ) {
                Preview(item, stock)
                WorkText(item.title, MaterialTheme.typography.titleSmall, maxLines = 3)
                Fact(stringResource(R.string.stock_from, item.provider.title))
                // Isolated, so that a closing full stop stays at the end of a Latin name.
                val creator = item.creator.takeIf { it.isNotEmpty() }?.let(::isolate)
                    ?: stringResource(R.string.stock_unknown_creator)
                Fact(stringResource(R.string.stock_by, creator))
                Fact(stringResource(R.string.stock_license, ltr(item.license.label)))
                val license = item.license
                Fact(
                    stringResource(
                        if (license.attributionRequired) R.string.stock_credit_required else R.string.stock_credit_free,
                    ),
                )
                Fact(
                    stringResource(
                        if (license.commercialAllowed) R.string.stock_commercial_yes else R.string.stock_commercial_no,
                    ),
                )
                if (license.shareAlike) Fact(stringResource(R.string.stock_share_alike))
                if (item.provider == StockProvider.NASA) Fact(stringResource(R.string.stock_nasa_note))
                val size by produceState<Long?>(item.sizeBytes.takeIf { it > 0 }, item.key) {
                    if (value == null) value = stock.fileSize(item)
                }
                size?.let { Fact(stringResource(R.string.stock_size, ltr(formatBytes(it)))) }
                Spacer(Modifier.size(MpDimens.SpaceS))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpPrimaryButton(
                        text = stringResource(
                            when {
                                status.downloading -> R.string.stock_downloading
                                status.selectedUri != null -> R.string.stock_added
                                else -> R.string.stock_get
                            },
                        ),
                        onClick = onAct,
                        enabled = !status.downloading && status.selectedUri == null,
                        icon = if (status.selectedUri != null) MpIcons.Check else MpIcons.Import,
                        modifier = Modifier.testTag("stock-details-get"),
                    )
                }
                Row {
                    MpIconAction(
                        MpIcons.OpenLink,
                        stringResource(R.string.stock_source_page),
                        { openPage(context, item.sourcePage) },
                    )
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("stock-details-close")) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun Fact(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
}

/** What a preview needs: the address to play or show, once it is known. */
private data class PreviewAddress(val resolved: Boolean, val url: String?)

@Composable
private fun Preview(item: StockItem, stock: StockViewModel) {
    val context = LocalContext.current
    val address by produceState(PreviewAddress(false, null), item.key) {
        value = PreviewAddress(true, stock.previewUrl(item))
    }
    val ratio = if (item.width > 0 && item.height > 0) {
        (item.width.toFloat() / item.height).coerceIn(0.5f, 2.4f)
    } else {
        1.6f
    }
    val url = address.url
    when {
        !address.resolved -> Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        url == null -> Fact(stringResource(R.string.stock_preview_failed))

        // Bounded in height, so that a tall picture leaves the terms and the buttons on screen.
        item.type == StockType.PHOTO -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MpThumbnail(
                key = "preview-${item.key}",
                // A very large original may be refused; the small picture then stands in for it.
                load = { stock.images.load(url, 1280) ?: item.thumbnailUrl?.let { stock.images.load(it, 1280) } },
                modifier = Modifier.heightIn(max = 300.dp).aspectRatio(ratio),
            )
        }

        else -> {
            var failed by remember(url) { mutableStateOf(false) }
            var playing by remember(url) { mutableStateOf(true) }
            val player = remember(url) {
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(url))
                    prepare()
                    playWhenReady = true
                }
            }
            DisposableEffect(player) {
                val listener = object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        Log.w("StockPreview", "Cannot play ${item.key}", error)
                        failed = true
                    }
                }
                player.addListener(listener)
                onDispose {
                    player.removeListener(listener)
                    player.release()
                }
            }
            if (failed) {
                Fact(stringResource(R.string.stock_preview_failed))
            } else {
                if (item.type == StockType.VIDEO) {
                    PlayerSurface(player = player, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                }
                MpIconButton(
                    icon = if (playing) MpIcons.Pause else MpIcons.Play,
                    description = stringResource(if (playing) R.string.common_pause else R.string.common_play),
                    onClick = {
                        playing = !playing
                        if (playing && player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                        player.playWhenReady = playing
                    },
                )
            }
        }
    }
}

@Composable
private fun CreditsDialog(credits: List<StockCredit>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MpColors.Surface) {
            Column(Modifier.padding(MpDimens.SpaceM)) {
                Text(stringResource(R.string.stock_credits), style = MaterialTheme.typography.titleMedium)
                val unique = credits.distinctBy { it.key }.asReversed()
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                ) {
                    if (unique.isEmpty()) Fact(stringResource(R.string.stock_credits_empty))
                    // Credits are pasted as they are, so they are shown as they will read.
                    val asWritten = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr)
                    unique.forEach {
                        Text(it.text(), style = asWritten, textAlign = TextAlign.Left, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (copied) Fact(stringResource(R.string.stock_credits_copied))
                Row {
                    MpIconAction(
                        MpIcons.Copy,
                        stringResource(R.string.stock_credits_copy),
                        {
                            copyText(context, unique.joinToString("\n\n") { it.text() })
                            copied = true
                        },
                        enabled = unique.isNotEmpty(),
                    )
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("stock-credits-close")) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            }
        }
    }
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("credits", text))
}

private fun openPage(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Log.w("StockTab", "No browser for $url", e)
    }
}

@Composable
private fun failureText(failure: StockFailure): String = stringResource(
    when (failure) {
        StockFailure.OFFLINE -> R.string.stock_error_offline
        StockFailure.RATE_LIMITED -> R.string.stock_error_limit
        StockFailure.SERVICE -> R.string.stock_error_service
        StockFailure.UNSUPPORTED -> R.string.stock_error_unsupported
        StockFailure.TOO_LARGE -> R.string.stock_error_too_large
        StockFailure.STORAGE -> R.string.stock_error_storage
    },
)

private fun typeLabel(type: StockType): Int = when (type) {
    StockType.VIDEO -> R.string.stock_type_video
    StockType.PHOTO -> R.string.stock_type_photo
    StockType.MUSIC -> R.string.stock_type_music
    StockType.SOUND -> R.string.stock_type_sound
}

private fun suggestionLabel(suggestion: StockSuggestion): Int = when (suggestion) {
    StockSuggestion.NATURE -> R.string.stock_s_nature
    StockSuggestion.CITY -> R.string.stock_s_city
    StockSuggestion.CARS -> R.string.stock_s_cars
    StockSuggestion.FOOTBALL -> R.string.stock_s_football
    StockSuggestion.EARTH -> R.string.stock_s_earth
    StockSuggestion.MOON -> R.string.stock_s_moon
    StockSuggestion.SUN -> R.string.stock_s_sun
    StockSuggestion.ROCKET -> R.string.stock_s_rocket
    StockSuggestion.CALM -> R.string.stock_s_calm
    StockSuggestion.EPIC -> R.string.stock_s_epic
    StockSuggestion.HAPPY -> R.string.stock_s_happy
    StockSuggestion.CINEMATIC -> R.string.stock_s_cinematic
    StockSuggestion.WHOOSH -> R.string.stock_s_whoosh
    StockSuggestion.APPLAUSE -> R.string.stock_s_applause
    StockSuggestion.RAIN -> R.string.stock_s_rain
}

/** Keeps a name of either direction together inside an Arabic or English sentence. */
private fun isolate(text: String) = "\u2068$text\u2069"

private const val THUMB_PX = 360
