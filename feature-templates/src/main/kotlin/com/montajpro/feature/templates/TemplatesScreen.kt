package com.montajpro.feature.templates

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
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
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
}

@Composable
fun TemplatesScreen(
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: TemplatesViewModel = hiltViewModel(),
) {
    var category by rememberSaveable { mutableStateOf<TemplateCategory?>(null) }
    val arabic = inArabic()
    val shown = TemplateCatalog.all.filter { category == null || it.category == category }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack)
                    Text(stringResource(R.string.templates_title), style = MaterialTheme.typography.titleLarge)
                }
                MpChoiceRow(
                    options = listOf<TemplateCategory?>(null) + TemplateCategory.entries,
                    selected = category,
                    label = { stringResource(categoryLabel(it)) },
                    onSelect = { category = it },
                    modifier = Modifier.padding(horizontal = MpDimens.SpaceL),
                    tag = { "templates-category-${it?.name ?: "ALL"}" },
                )
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.fillMaxSize().testTag("templates-grid"),
                    contentPadding = PaddingValues(MpDimens.SpaceL),
                    horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
                    verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
                ) {
                    items(shown, key = { it.id }) { template ->
                        TemplateCard(template, arabic, viewModel) { onOpen(template.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(
    template: MontageTemplate,
    arabic: Boolean,
    viewModel: TemplatesViewModel,
    onClick: () -> Unit,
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
        }
    }
}
