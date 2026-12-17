package com.montajpro.feature.home

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.montajpro.core.domain.ProjectSummary
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpConfirmDialog
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpEmptyState
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.MpThumbnail
import com.montajpro.ui.R
import com.montajpro.ui.ltr

private const val COVER_PX = 240

private class ProjectActions(
    val open: (ProjectSummary) -> Unit,
    val rename: (ProjectSummary) -> Unit,
    val duplicate: (ProjectSummary) -> Unit,
    val export: (ProjectSummary) -> Unit,
    val delete: (ProjectSummary) -> Unit,
)

@Composable
fun HomeScreen(
    onNewProject: () -> Unit,
    onTemplates: () -> Unit,
    onQuran: () -> Unit,
    onTactics: () -> Unit,
    onOpenProject: (String) -> Unit,
    onSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val projects by viewModel.items.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    // Dialogs and the file launcher keep only the id, so they survive recreation.
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var exportingId by rememberSaveable { mutableStateOf<String?>(null) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importFrom)
    }
    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val id = exportingId
        if (uri != null && id != null) viewModel.exportTo(id, uri)
        exportingId = null
    }

    val copyName = stringResource(R.string.project_copy_name)
    val actions = ProjectActions(
        open = { onOpenProject(it.id) },
        rename = { renamingId = it.id },
        duplicate = { viewModel.duplicate(it.id, copyName.format(it.name)) },
        export = {
            exportingId = it.id
            exporter.launch("${it.name}.montaj")
        },
        delete = { deletingId = it.id },
    )

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
                contentPadding = PaddingValues(MpDimens.SpaceL),
                verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
            ) {
                item(key = "header") { Header(onSettings) }
                message?.let { current ->
                    item(key = "message") {
                        MpBanner(
                            message = stringResource(
                                when (current) {
                                    HomeMessage.IMPORTED -> R.string.home_imported
                                    HomeMessage.EXPORTED -> R.string.home_exported
                                    HomeMessage.BAD_FILE -> R.string.home_bad_file
                                    HomeMessage.FILE_ERROR -> R.string.home_file_error
                                    HomeMessage.DAMAGED -> R.string.editor_corrupt_title
                                },
                            ),
                            onDismiss = viewModel::dismissMessage,
                            isError = current != HomeMessage.IMPORTED && current != HomeMessage.EXPORTED,
                        )
                    }
                }
                item(key = "new") { NewProjectCard(onNewProject) }
                item(key = "sections") {
                    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                        Text(stringResource(R.string.home_sections), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                            SectionTile(MpIcons.Templates, R.string.home_templates, "home-templates", onTemplates, Modifier.weight(1f))
                            SectionTile(MpIcons.Book, R.string.home_quran, "home-quran", onQuran, Modifier.weight(1f))
                            SectionTile(MpIcons.Tactics, R.string.tactics_home, "home-tactics", onTactics, Modifier.weight(1f))
                        }
                    }
                }
                item(key = "recent") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.home_recent),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        MpIconAction(MpIcons.Import, stringResource(R.string.home_import), { importer.launch(arrayOf("*/*")) })
                    }
                }
                val list = projects
                when {
                    list == null -> item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(MpDimens.SpaceXl), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    list.isEmpty() -> item(key = "empty") {
                        MpEmptyState(
                            icon = MpIcons.Projects,
                            title = stringResource(R.string.home_empty_title),
                            body = stringResource(R.string.home_empty_body),
                        )
                    }

                    else -> items(list, key = { it.id }) { ProjectRow(it, viewModel, actions) }
                }
            }
        }
    }

    val renaming = projects?.firstOrNull { it.id == renamingId }
    if (renaming != null) {
        MpTextDialog(
            title = stringResource(R.string.common_rename),
            initial = renaming.name,
            onConfirm = {
                viewModel.rename(renaming.id, it)
                renamingId = null
            },
            onDismiss = { renamingId = null },
        )
    }
    val deleting = projects?.firstOrNull { it.id == deletingId }
    if (deleting != null) {
        MpConfirmDialog(
            title = stringResource(R.string.home_delete_title),
            body = stringResource(R.string.home_delete_body, deleting.name),
            confirmLabel = stringResource(R.string.tool_delete),
            onConfirm = {
                viewModel.delete(deleting.id)
                deletingId = null
            },
            onDismiss = { deletingId = null },
        )
    }
}

@Composable
private fun Header(onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.logo_symbol),
            contentDescription = null,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.width(MpDimens.SpaceM))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
            Text(
                ltr("MONTAJ PRO STUDIO"),
                style = MaterialTheme.typography.labelSmall,
                color = MpColors.Muted,
            )
        }
        MpIconButton(
            MpIcons.Settings,
            stringResource(R.string.settings_title),
            onSettings,
            Modifier.testTag("home-settings"),
        )
    }
}

@Composable
private fun NewProjectCard(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MpColors.Identity)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 104.dp)
            .padding(MpDimens.SpaceXl)
            .testTag("home-new"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MpIcons.Plus, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(MpDimens.SpaceL))
        Column {
            Text(stringResource(R.string.home_new_project), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(stringResource(R.string.home_new_hint), style = MaterialTheme.typography.bodySmall, color = Color.White)
        }
    }
}

/** One of the app's sections, besides a plain project: templates, the Quran maker and the tactics studio. */
@Composable
private fun SectionTile(icon: ImageVector, title: Int, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(MpColors.SurfaceHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 104.dp)
            .padding(vertical = MpDimens.SpaceM, horizontal = MpDimens.SpaceXs)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(MpColors.Violet.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MpColors.VioletLight, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(MpDimens.SpaceS))
        Text(
            stringResource(title),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
private fun ProjectRow(project: ProjectSummary, viewModel: HomeViewModel, actions: ProjectActions) {
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val modified = remember(project.updatedAtMs, context) {
        DateUtils.formatDateTime(
            context,
            project.updatedAtMs,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MpColors.Surface)
            .clickable(role = Role.Button) { actions.open(project) }
            .padding(MpDimens.SpaceS)
            .testTag("project-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cover = project.coverUri
        MpThumbnail(
            key = "$cover@${project.updatedAtMs}",
            load = {
                cover?.let { viewModel.thumbnails.load(it, project.coverIsImage, 0, COVER_PX) }
            },
            modifier = Modifier.size(width = 88.dp, height = 64.dp).clip(MaterialTheme.shapes.medium),
            placeholder = MpIcons.Video,
        )
        Spacer(Modifier.width(MpDimens.SpaceM))
        Column(Modifier.weight(1f)) {
            Text(
                project.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                ltr(TimeFormat.short(project.durationUs)),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.OnSurface,
            )
            Text(modified, style = MaterialTheme.typography.labelSmall, color = MpColors.Muted)
        }
        Box {
            MpIconButton(
                MpIcons.More,
                stringResource(R.string.home_project_options, project.name),
                { menuOpen = true },
                Modifier.testTag("project-menu"),
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                listOf(
                    R.string.home_open to actions.open,
                    R.string.common_rename to actions.rename,
                    R.string.tool_duplicate to actions.duplicate,
                    R.string.home_export_file to actions.export,
                    R.string.tool_delete to actions.delete,
                ).forEach { (label, action) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(label),
                                color = if (label == R.string.tool_delete) MpColors.Danger else MpColors.OnSurface,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            action(project)
                        },
                    )
                }
            }
        }
    }
}
