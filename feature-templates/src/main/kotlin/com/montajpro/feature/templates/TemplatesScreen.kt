package com.montajpro.feature.templates

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.core.templates.TemplateCatalog
import com.montajpro.core.templates.TemplateCategory
import com.montajpro.core.templates.UserTemplates
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpConfirmDialog
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import com.montajpro.ui.ltr

/** Whether the app is shown in Arabic, which is also the language of a template's sample words. */
@Composable
internal fun inArabic(): Boolean = LocalConfiguration.current.locales[0].language == "ar"

internal fun ratioText(aspect: AspectRatio): String = ltr("${aspect.w}:${aspect.h}")

/** "How many pictures or videos", worded without Arabic's several plural forms. */
@Composable
internal fun shotsText(template: MontageTemplate): String =
    if (template.minShots == template.maxShots) {
        stringResource(R.string.template_shots_exact, template.minShots)
    } else {
        stringResource(R.string.template_shots_range, template.minShots, template.maxShots)
    }

private fun categoryLabel(category: TemplateCategory?): Int = when (category) {
    null -> R.string.templates_cat_all
    TemplateCategory.SOCIAL -> R.string.templates_cat_social
    TemplateCategory.BUSINESS -> R.string.templates_cat_business
    TemplateCategory.VLOG -> R.string.templates_cat_vlog
    TemplateCategory.LEARN -> R.string.templates_cat_learn
    TemplateCategory.OCCASION -> R.string.templates_cat_occasion
    TemplateCategory.CHANNEL -> R.string.templates_cat_channel
    TemplateCategory.SPORTS -> R.string.templates_cat_sports
    TemplateCategory.RELIGION -> R.string.templates_cat_religion
    TemplateCategory.SHOP -> R.string.templates_cat_shop
    TemplateCategory.FOOD -> R.string.templates_cat_food
    TemplateCategory.TRAVEL -> R.string.templates_cat_travel
    TemplateCategory.PODCAST -> R.string.templates_cat_podcast
    TemplateCategory.KIDS -> R.string.templates_cat_kids
    TemplateCategory.FUN -> R.string.templates_cat_fun
    TemplateCategory.MINE -> R.string.templates_cat_mine
}

@Composable
fun TemplatesScreen(
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: TemplatesViewModel = hiltViewModel(),
) {
    var category by rememberSaveable { mutableStateOf<TemplateCategory?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var savingId by rememberSaveable { mutableStateOf<String?>(null) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    val favorites by viewModel.favorites.collectAsState()
    val arabic = inArabic()
    val mine by viewModel.mine.collectAsState()
    val message by viewModel.message.collectAsState()
    val shown = when (category) {
        null -> mine + TemplateCatalog.all
        TemplateCategory.MINE -> mine
        else -> TemplateCatalog.all.filter { it.category == category }
    }.let { list -> if (starredOnly) list.filter { it.id in favorites } else list }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importFrom)
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = savingId
        if (uri != null && id != null) viewModel.saveFile(id, uri)
        savingId = null
    }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack)
                    Text(
                        stringResource(R.string.templates_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    MpIconButton(
                        MpIcons.Import,
                        stringResource(R.string.templates_import),
                        { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) },
                        modifier = Modifier.testTag("templates-import"),
                    )
                }
                message?.let { current ->
                    MpBanner(
                        message = stringResource(
                            when (current) {
                                TemplatesMessage.IMPORTED -> R.string.templates_imported
                                TemplatesMessage.SAVED_FILE -> R.string.templates_saved_file
                                TemplatesMessage.DELETED -> R.string.templates_deleted
                                TemplatesMessage.BAD_FILE -> R.string.templates_bad_file
                                TemplatesMessage.FILE_ERROR -> R.string.templates_file_error
                            },
                        ),
                        onDismiss = viewModel::clearMessage,
                        isError = current == TemplatesMessage.BAD_FILE || current == TemplatesMessage.FILE_ERROR,
                        modifier = Modifier.padding(horizontal = MpDimens.SpaceL).testTag("templates-message"),
                    )
                }
                Row(Modifier.padding(start = MpDimens.SpaceL), verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(
                        if (starredOnly) MpIcons.StarFull else MpIcons.Star,
                        stringResource(R.string.look_favorites),
                        { starredOnly = !starredOnly },
                        modifier = Modifier.testTag("templates-favorites"),
                        tint = if (starredOnly) MpColors.Warning else MpColors.Muted,
                    )
                    MpChoiceRow(
                        options = listOf<TemplateCategory?>(null) + TemplateCategory.entries,
                        selected = category,
                        label = { stringResource(categoryLabel(it)) },
                        onSelect = { category = it },
                        modifier = Modifier.weight(1f).padding(end = MpDimens.SpaceL),
                        tag = { "templates-category-${it?.name ?: "ALL"}" },
                    )
                }
                if (starredOnly && shown.isEmpty()) {
                    Text(
                        stringResource(R.string.templates_favorites_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpColors.Muted,
                        modifier = Modifier.padding(MpDimens.SpaceL).testTag("templates-favorites-empty"),
                    )
                }
                if (category == TemplateCategory.MINE && mine.isEmpty()) {
                    Text(
                        stringResource(R.string.templates_mine_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpColors.Muted,
                        modifier = Modifier.padding(MpDimens.SpaceL).testTag("templates-mine-empty"),
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.fillMaxSize().testTag("templates-grid"),
                    contentPadding = PaddingValues(MpDimens.SpaceL),
                    horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
                    verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
                ) {
                    items(shown, key = { it.id }) { template ->
                        val own = template.id.startsWith(UserTemplates.ID_PREFIX)
                        TemplateCard(
                            template = template,
                            arabic = arabic,
                            viewModel = viewModel,
                            favorite = template.id in favorites,
                            onClick = { onOpen(template.id) },
                            onSave = if (own) {
                                {
                                    savingId = template.id
                                    saver.launch(viewModel.fileName(template.id))
                                }
                            } else {
                                null
                            },
                            onDelete = if (own) ({ deletingId = template.id }) else null,
                        )
                    }
                }
            }
        }
    }

    deletingId?.let { id ->
        MpConfirmDialog(
            title = stringResource(R.string.templates_delete_title),
            body = stringResource(R.string.templates_delete_body),
            confirmLabel = stringResource(R.string.templates_delete),
            onConfirm = {
                viewModel.delete(id)
                deletingId = null
            },
            onDismiss = { deletingId = null },
        )
    }
}

@Composable
private fun TemplateCard(
    template: MontageTemplate,
    arabic: Boolean,
    viewModel: TemplatesViewModel,
    favorite: Boolean,
    onClick: () -> Unit,
    onSave: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val still by produceState<ImageBitmap?>(viewModel.cached(template, arabic), template.id, arabic) {
        value = viewModel.still(template, arabic)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MpColors.Surface)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("template-${template.id}"),
    ) {
        // One box for every shape of film, so that the cards line up.
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.8f).background(MpColors.SurfaceHigh).padding(MpDimens.SpaceS),
            contentAlignment = Alignment.Center,
        ) {
            still?.let {
                Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
            MpIconButton(
                if (favorite) MpIcons.StarFull else MpIcons.Star,
                stringResource(if (favorite) R.string.home_unstar else R.string.home_star),
                { viewModel.toggleFavorite(template.id) },
                modifier = Modifier.align(Alignment.TopStart).testTag("template-star-${template.id}"),
                tint = if (favorite) MpColors.Warning else MpColors.Muted,
            )
        }
        Column(Modifier.padding(MpDimens.SpaceM)) {
            Text(
                template.name.of(arabic),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                ratioText(template.aspect),
                style = MaterialTheme.typography.labelSmall,
                color = MpColors.Muted,
            )
            if (onSave != null || onDelete != null) {
                Row {
                    onSave?.let {
                        MpIconButton(
                            MpIcons.Share,
                            stringResource(R.string.templates_save_file),
                            it,
                            modifier = Modifier.testTag("template-save-${template.id}"),
                        )
                    }
                    onDelete?.let {
                        MpIconButton(
                            MpIcons.Trash,
                            stringResource(R.string.templates_delete),
                            it,
                            modifier = Modifier.testTag("template-delete-${template.id}"),
                        )
                    }
                }
            }
        }
    }
}
