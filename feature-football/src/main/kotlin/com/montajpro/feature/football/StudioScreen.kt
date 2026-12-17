@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.montajpro.feature.football

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.graphics.EnterMotion
import com.montajpro.core.graphics.GraphicCatalog
import com.montajpro.core.graphics.GraphicCategory
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.GraphicStyle
import com.montajpro.core.graphics.GraphicTemplate
import com.montajpro.core.graphics.MatchEvent
import com.montajpro.core.graphics.SavedDesign
import com.montajpro.core.graphics.Uses
import com.montajpro.core.graphics.word
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpActionRow
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpConfirmDialog
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpEmptyState
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

/** What the "featured" tab starts with: one or two of every kind. */
private val FEATURED = listOf(
    "score.wings", "score.capsule", "score.chrome", "score.hex", "score.crescent", "score.stack",
    "score.bar", "event.burst", "player.motm", "score.premium", "stats.bars", "lineup.pitch", "event.strap",
    "title.cinema", "transition.logo", "cinematic.energy", "score.glass", "player.card", "stats.ring", "title.kinetic",
)

private const val CARD_PIXELS = 420
private val CARD_PREVIEW_MAX = 220.dp
private const val DETAIL_PIXELS = 960
private const val COMPARE_PIXELS = 720

/** The football graphics studio: the designs, the match data and the summary maker. */
@Composable
fun FootballStudio(
    page: StudioPage,
    context: StudioContext,
    actions: StudioActions,
    /** The video frame under the playhead, to judge designs against. */
    loadFrame: suspend () -> Bitmap?,
    viewModel: FootballViewModel = hiltViewModel(),
) {
    // A page opened from the grid goes back to the grid; one opened from the editor closes.
    var fromGrid by rememberSaveable { mutableStateOf(false) }
    val frame by produceState<ImageBitmap?>(null) { value = loadFrame()?.asImageBitmap() }
    val leavePage = { actions.showStudio(if (fromGrid && page != StudioPage.BROWSE) StudioPage.BROWSE else null) }
    val open = { next: StudioPage ->
        fromGrid = true
        actions.showStudio(next)
    }

    Surface(Modifier.fillMaxSize().testTag("football-studio"), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding().imePadding()) {
            when (page) {
                StudioPage.BROWSE -> Browse(context, actions, viewModel, frame, open)
                StudioPage.MATCH -> MatchScreen(context, actions, viewModel, onClose = leavePage)
                StudioPage.HIGHLIGHTS -> HighlightsScreen(context, actions, viewModel, frame, onClose = leavePage)
            }
        }
    }
    // After the pages, so that their own overlays can take "back" first.
    BackHandler(onBack = leavePage)
    if (page == StudioPage.BROWSE) DesignOverlays(context, actions, viewModel, frame)
}

@Composable
private fun Browse(
    context: StudioContext,
    actions: StudioActions,
    viewModel: FootballViewModel,
    frame: ImageBitmap?,
    open: (StudioPage) -> Unit,
) {
    val library by viewModel.library.collectAsStateWithLifecycle()
    val state = viewModel.browse
    val resources = LocalResources.current
    var deleting by remember { mutableStateOf<SavedDesign?>(null) }
    val focus = LocalFocusManager.current

    fun ofTemplate(template: GraphicTemplate) = Design(
        template.id,
        template,
        GraphicSpec(template.id, event = state.event),
        template.durationMs * 1000L,
    )

    fun matches(template: GraphicTemplate, extra: String): Boolean {
        val query = state.query.trim()
        if (query.isEmpty()) return true
        return listOf(
            extra,
            resources.getString(templateName(template.id)),
            resources.getString(categoryName(template.category)),
            resources.getString(styleName(template.style)),
        ).any { it.contains(query, ignoreCase = true) }
    }

    val tab = state.tab
    val searching = state.query.isNotBlank()
    val source: List<Design> = when {
        tab == StudioTab.Mine -> library.saved.mapNotNull { saved ->
            val template = GraphicCatalog.byId(saved.spec.template) ?: return@mapNotNull null
            Design(saved.id, template, saved.spec, saved.durationUs, saved)
        }

        // A search looks through everything, whichever tab is open.
        searching -> GraphicCatalog.templates.map(::ofTemplate)
        tab == StudioTab.Featured -> FEATURED.mapNotNull(GraphicCatalog::byId).map(::ofTemplate)
        tab == StudioTab.Favorites -> library.favorites.mapNotNull(GraphicCatalog::byId).map(::ofTemplate)
        tab is StudioTab.Category -> GraphicCatalog.of(tab.category).map(::ofTemplate)
        else -> emptyList()
    }
    val designs = source.filter { design ->
        (state.style == null || design.template.style == state.style) &&
            (state.motion == null || (design.spec.enter ?: design.template.enter) == state.motion) &&
            matches(design.template, design.saved?.name.orEmpty())
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(end = MpDimens.SpaceS), verticalAlignment = Alignment.CenterVertically) {
            MpIconButton(
                MpIcons.Close,
                stringResource(R.string.common_close),
                { actions.showStudio(null) },
                Modifier.testTag("fb-close"),
            )
            Text(
                stringResource(R.string.fb_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            PageButton(MpIcons.Settings, stringResource(R.string.fb_match), "fb-open-match", Modifier.weight(1f)) {
                open(StudioPage.MATCH)
            }
            PageButton(MpIcons.Video, stringResource(R.string.fb_highlights), "fb-open-highlights", Modifier.weight(1f)) {
                open(StudioPage.HIGHLIGHTS)
            }
        }
        Tabs(state)
        if (!context.hasVideo) {
            Hint(stringResource(R.string.fb_needs_video), Modifier.padding(horizontal = MpDimens.SpaceM))
        }
        state.first?.let {
            if (state.second == null) {
                MpBanner(
                    message = stringResource(R.string.fb_compare_pick),
                    onDismiss = { state.first = null },
                    modifier = Modifier.padding(horizontal = MpDimens.SpaceS),
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            state = state.grid,
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("fb-grid"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(MpDimens.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                Filters(state, designs.size, showEvents = designs.any { Uses.EVENT in it.template.uses })
            }
            if (designs.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) { NoDesigns(tab, source.isEmpty()) }
            }
            items(designs, key = { it.key }) { design ->
                DesignCard(
                    design = design,
                    context = context,
                    viewModel = viewModel,
                    frame = frame,
                    favorite = design.template.id in library.favorites,
                    comparing = state.first?.key == design.key,
                    onOpen = {
                        focus.clearFocus()
                        state.detail = design
                    },
                    onAdd = { actions.addGraphic(design.spec, design.durationUs, edit = false) },
                    onEdit = { actions.addGraphic(design.spec, design.durationUs, edit = true) },
                    onFavorite = { viewModel.toggleFavorite(design.template.id) },
                    onCompare = {
                        focus.clearFocus()
                        val first = state.first
                        when {
                            first == null -> state.first = design
                            first.key == design.key -> state.first = null
                            else -> state.second = design
                        }
                    },
                    onDelete = { deleting = design.saved },
                )
            }
        }
    }

    deleting?.let { saved ->
        MpConfirmDialog(
            title = saved.name,
            body = stringResource(R.string.fb_delete_saved),
            confirmLabel = stringResource(R.string.tool_delete),
            onConfirm = {
                viewModel.deleteDesign(saved.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun PageButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = MpDimens.Touch).testTag(tag)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(MpDimens.SpaceS))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Tabs(state: BrowseState) {
    val focus = LocalFocusManager.current
    val tabs = listOf<StudioTab>(StudioTab.Featured) + GraphicCategory.entries.map { StudioTab.Category(it) } +
        listOf(StudioTab.Favorites, StudioTab.Mine)
    LazyRow(
        Modifier.fillMaxWidth().testTag("fb-tabs"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = MpDimens.SpaceS),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        items(tabs) { tab ->
            val label = when (tab) {
                StudioTab.Featured -> stringResource(R.string.fb_tab_featured)
                is StudioTab.Category -> stringResource(categoryName(tab.category))
                StudioTab.Favorites -> stringResource(R.string.fb_tab_favorites)
                StudioTab.Mine -> stringResource(R.string.fb_tab_mine)
            }
            val tag = when (tab) {
                StudioTab.Featured -> "featured"
                is StudioTab.Category -> tab.category.name
                StudioTab.Favorites -> "favorites"
                StudioTab.Mine -> "mine"
            }
            FilterChip(
                selected = state.tab == tab,
                onClick = {
                    focus.clearFocus()
                    state.tab = tab
                    state.query = ""
                    state.style = null
                    state.motion = null
                    // Another section is read from its top, not from where the last one was left.
                    state.grid.requestScrollToItem(0)
                },
                label = { Text(label, maxLines = 1) },
                modifier = Modifier.testTag("fb-tab-$tag"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MpColors.Violet,
                    selectedLabelColor = Color.White,
                ),
            )
        }
    }
}

@Composable
private fun Filters(state: BrowseState, count: Int, showEvents: Boolean) {
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { state.query = it.take(40) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            leadingIcon = { Icon(MpIcons.Search, contentDescription = null) },
            label = { Text(stringResource(R.string.fb_search)) },
            modifier = Modifier.fillMaxWidth().testTag("fb-search"),
        )
        if (showEvents) {
            Hint(stringResource(R.string.fb_event_for_preview))
            EventChoice(state.event) { state.event = it }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Hint(stringResource(R.string.fb_count, count), Modifier.weight(1f).testTag("fb-count"))
            FilterChip(
                selected = state.filtersOpen || state.style != null || state.motion != null,
                onClick = {
                    focus.clearFocus()
                    state.filtersOpen = !state.filtersOpen
                },
                label = { Text(stringResource(R.string.fb_filters), maxLines = 1) },
                modifier = Modifier.testTag("fb-filters"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MpColors.Violet,
                    selectedLabelColor = Color.White,
                ),
            )
        }
        if (state.filtersOpen) StyleAndMotion(state)
    }
}

@Composable
private fun StyleAndMotion(state: BrowseState) {
    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        MpChoiceRow(
            options = listOf<GraphicStyle?>(null) + GraphicStyle.entries,
            selected = state.style,
            label = { stringResource(if (it == null) R.string.fb_all_styles else styleName(it)) },
            onSelect = { state.style = it },
            tag = { "fb-style-${it?.name ?: "all"}" },
        )
        val motions = remember { GraphicCatalog.templates.map { it.enter }.distinct().sorted() }
        MpChoiceRow(
            options = listOf<EnterMotion?>(null) + motions,
            selected = state.motion,
            label = { stringResource(if (it == null) R.string.fb_all_motions else enterName(it)) },
            onSelect = { state.motion = it },
            tag = { "fb-motion-${it?.name ?: "all"}" },
        )
    }
}

@Composable
internal fun EventChoice(selected: MatchEvent, onSelect: (MatchEvent) -> Unit) {
    val language = uiLanguage()
    MpChoiceRow(
        options = MatchEvent.entries,
        selected = selected,
        label = { it.word.of(language) },
        onSelect = onSelect,
        tag = { "fb-event-${it.name}" },
    )
}

@Composable
private fun NoDesigns(tab: StudioTab, sourceEmpty: Boolean) {
    when {
        tab == StudioTab.Favorites && sourceEmpty -> MpEmptyState(
            MpIcons.Heart,
            stringResource(R.string.fb_empty_favorites),
            stringResource(R.string.fb_empty_favorites_body),
        )

        tab == StudioTab.Mine && sourceEmpty -> MpEmptyState(
            MpIcons.Bookmark,
            stringResource(R.string.fb_empty_mine),
            stringResource(R.string.fb_empty_mine_body),
        )

        else -> MpEmptyState(
            MpIcons.Search,
            stringResource(R.string.fb_no_results),
            stringResource(R.string.fb_no_results_body),
        )
    }
}

@Composable
private fun DesignPreview(
    design: Design,
    context: StudioContext,
    viewModel: FootballViewModel,
    frame: ImageBitmap?,
    pixels: Int,
    modifier: Modifier,
    startSettled: Boolean = false,
) {
    val name = design.saved?.name ?: stringResource(templateName(design.template.id))
    GraphicPreview(
        spec = design.spec,
        match = context.match,
        durationUs = design.durationUs,
        size = previewSize(context.aspect, pixels),
        renderer = viewModel.renderer,
        background = frame,
        description = stringResource(R.string.fb_preview_of, name),
        modifier = modifier.aspectRatio(context.aspect),
        startSettled = startSettled,
    )
}

@Composable
private fun DesignCard(
    design: Design,
    context: StudioContext,
    viewModel: FootballViewModel,
    frame: ImageBitmap?,
    favorite: Boolean,
    comparing: Boolean,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
    onEdit: () -> Unit,
    onFavorite: () -> Unit,
    onCompare: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.Surface)
            .border(
                if (comparing) 2.dp else 1.dp,
                if (comparing) MpColors.VioletLight else MpColors.Outline,
                MaterialTheme.shapes.medium,
            )
            .testTag("fb-card-${design.template.id}"),
    ) {
        Box(
            Modifier.fillMaxWidth().background(Color.Black).clickable(role = Role.Button, onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            DesignPreview(
                design,
                context,
                viewModel,
                frame,
                CARD_PIXELS,
                Modifier.heightIn(max = CARD_PREVIEW_MAX),
                startSettled = true,
            )
        }
        Column(Modifier.padding(horizontal = MpDimens.SpaceS, vertical = MpDimens.SpaceXs)) {
            Text(
                design.saved?.name ?: stringResource(templateName(design.template.id)),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Hint(stringResource(styleName(design.template.style)))
        }
        AddButton(
            onAdd,
            context.hasVideo,
            Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceXs).testTag("fb-add-${design.template.id}"),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (design.saved == null) {
                MpIconButton(
                    if (favorite) MpIcons.HeartFull else MpIcons.Heart,
                    stringResource(if (favorite) R.string.fb_unfavorite else R.string.fb_favorite),
                    onFavorite,
                    Modifier.testTag("fb-favorite-${design.template.id}"),
                    tint = if (favorite) MpColors.Danger else MpColors.OnSurface,
                )
            } else {
                MpIconButton(MpIcons.Trash, stringResource(R.string.tool_delete), onDelete)
            }
            MpIconButton(
                MpIcons.Compare,
                stringResource(R.string.fb_compare),
                onCompare,
                Modifier.testTag("fb-compare-${design.template.id}"),
                tint = if (comparing) MpColors.VioletLight else MpColors.OnSurface,
            )
            MpIconButton(
                MpIcons.Adjust,
                stringResource(R.string.fb_add_edit),
                onEdit,
                Modifier.testTag("fb-add-edit-${design.template.id}"),
                enabled = context.hasVideo,
            )
        }
    }
}

/** "Add to video", small enough for half a phone's width. */
@Composable
private fun AddButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.Violet.copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.fb_add),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

/** A design seen large, or two side by side, over the grid. */
@Composable
private fun DesignOverlays(
    context: StudioContext,
    actions: StudioActions,
    viewModel: FootballViewModel,
    frame: ImageBitmap?,
) {
    val library by viewModel.library.collectAsStateWithLifecycle()
    val state = viewModel.browse
    val second = state.second
    val first = state.first
    val comparing = first != null && second != null
    val shown = if (comparing) listOfNotNull(first, second) else listOfNotNull(state.detail)
    if (shown.isEmpty()) return
    val close: () -> Unit = {
        if (comparing) {
            state.first = null
            state.second = null
        } else {
            state.detail = null
        }
    }
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().testTag("fb-detail"), color = MpColors.Background) {
        Column(Modifier.systemBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MpIconButton(MpIcons.Close, stringResource(R.string.common_close), close, Modifier.testTag("fb-detail-close"))
                Text(
                    if (comparing) {
                        stringResource(R.string.fb_compare)
                    } else {
                        shown.first().saved?.name ?: stringResource(templateName(shown.first().template.id))
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
            ) {
                shown.forEach { design ->
                    // A saved design keeps its event; a catalogue design follows the choice here.
                    val current = if (design.saved == null) {
                        Design(
                            design.key,
                            design.template,
                            design.spec.copy(event = viewModel.browse.event),
                            design.durationUs,
                        )
                    } else {
                        design
                    }
                    if (comparing) {
                        Text(
                            current.saved?.name ?: stringResource(templateName(current.template.id)),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    DesignPreview(
                        current,
                        context,
                        viewModel,
                        frame,
                        if (comparing) COMPARE_PIXELS else DETAIL_PIXELS,
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
                    )
                    Hint(
                        stringResource(categoryName(current.template.category)) + " · " +
                            stringResource(styleName(current.template.style)) + " · " +
                            stringResource(enterName(current.spec.enter ?: current.template.enter)),
                    )
                    if (current.saved == null && Uses.EVENT in current.template.uses) {
                        EventChoice(viewModel.browse.event) { viewModel.browse.event = it }
                    }
                    MpPrimaryButton(
                        text = stringResource(R.string.fb_add),
                        onClick = {
                            close()
                            actions.addGraphic(current.spec, current.durationUs, edit = false)
                        },
                        enabled = context.hasVideo,
                        icon = MpIcons.Plus,
                        modifier = Modifier.fillMaxWidth().testTag("fb-detail-add"),
                    )
                    MpActionRow(Modifier.fillMaxWidth()) {
                        MpActionButton(
                            MpIcons.Edit,
                            stringResource(R.string.fb_add_edit),
                            {
                                close()
                                actions.addGraphic(current.spec, current.durationUs, edit = true)
                            },
                            Modifier.testTag("fb-detail-edit"),
                            enabled = context.hasVideo,
                        )
                        if (!comparing && current.saved == null) {
                            val favorite = current.template.id in library.favorites
                            MpActionButton(
                                if (favorite) MpIcons.HeartFull else MpIcons.Heart,
                                stringResource(if (favorite) R.string.fb_unfavorite else R.string.fb_favorite),
                                { viewModel.toggleFavorite(current.template.id) },
                                selected = favorite,
                            )
                        }
                    }
                    Spacer(Modifier.height(MpDimens.SpaceS))
                }
            }
        }
    }
}
