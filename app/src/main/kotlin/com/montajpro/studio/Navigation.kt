package com.montajpro.studio

import android.text.format.DateUtils
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.montajpro.core.domain.AppTheme
import com.montajpro.core.model.MediaKind
import com.montajpro.feature.editor.EditorScreen
import com.montajpro.feature.editor.PROJECT_ID_ARG
import com.montajpro.feature.editor.ProjectPreview
import com.montajpro.feature.export.ExportScreen
import com.montajpro.feature.export.ExportViewModel
import com.montajpro.feature.home.HomeScreen
import com.montajpro.feature.home.NewProjectState
import com.montajpro.feature.home.NewProjectViewModel
import com.montajpro.feature.importer.MediaPickerScreen
import com.montajpro.feature.importer.PickerRequest
import com.montajpro.feature.quran.QuranScreen
import com.montajpro.feature.quran.QuranStep
import com.montajpro.feature.quran.QuranViewModel
import com.montajpro.feature.quran.RecitationsScreen
import com.montajpro.feature.settings.SettingsScreen
import com.montajpro.feature.tactics.TACTICS_AT_ARG
import com.montajpro.feature.tactics.TACTICS_ELEMENT_ARG
import com.montajpro.feature.tactics.TACTICS_PROJECT_ARG
import com.montajpro.feature.tactics.TacticBoardScreen
import com.montajpro.feature.tactics.TacticBoardViewModel
import com.montajpro.feature.tactics.TacticStudioScreen
import com.montajpro.feature.templates.TEMPLATE_ID_ARG
import com.montajpro.feature.templates.TemplateDetailScreen
import com.montajpro.feature.templates.TemplateDetailViewModel
import com.montajpro.feature.templates.TemplateStep
import com.montajpro.feature.templates.TemplatesScreen
import com.montajpro.ui.MP_MOTION_MS
import com.montajpro.ui.MontajTheme
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpEmptyState
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

/** The reciter whose files the downloads screen opens on. */
private const val RECITER_ARG = "reciter"

private object Routes {
    const val HOME = "home"
    const val NEW = "new"
    const val SETTINGS = "settings"
    const val EDITOR = "editor/{$PROJECT_ID_ARG}"
    const val EXPORT = "export/{${ExportViewModel.PROJECT_ARG}}"
    const val TEMPLATES = "templates"
    const val TEMPLATE = "template/{$TEMPLATE_ID_ARG}"
    const val QURAN = "quran"
    const val RECITATIONS = "recitations/{$RECITER_ARG}"
    const val ANALYSIS = "analysis"
    const val BOARD = "board"
    const val TACTICS = "tactics/{$TACTICS_PROJECT_ARG}" +
        "?$TACTICS_AT_ARG={$TACTICS_AT_ARG}&$TACTICS_ELEMENT_ARG={$TACTICS_ELEMENT_ARG}"

    fun editor(id: String) = "editor/$id"

    fun export(id: String) = "export/$id"

    fun template(id: String) = "template/$id"

    fun recitations(reciter: String) = "recitations/$reciter"

    fun tactics(id: String, atUs: Long = 0, element: String? = null) =
        "tactics/$id?$TACTICS_AT_ARG=$atUs" + element?.let { "&$TACTICS_ELEMENT_ARG=$it" }.orEmpty()
}

/** Ignores a second tap while the screen is already leaving, which would empty the back stack. */
private fun NavController.back(from: NavBackStackEntry) {
    if (from.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) popBackStack()
}

private fun NavController.open(route: String) = navigate(route) { launchSingleTop = true }

/** Screens for working on footage stay dark whatever the chosen look. */
private val DarkRoutes = setOf(Routes.EDITOR, Routes.EXPORT, Routes.TACTICS)

/** The four places the bottom bar moves between. */
private enum class Tab(val route: String, val label: Int, val tag: String) {
    PROJECTS(Routes.HOME, R.string.nav_projects, "nav-home"),
    TEMPLATES(Routes.TEMPLATES, R.string.nav_templates, "nav-templates"),
    QURAN(Routes.QURAN, R.string.nav_quran, "nav-quran"),
    SETTINGS(Routes.SETTINGS, R.string.nav_settings, "nav-settings"),
}

private fun Tab.icon(): ImageVector = when (this) {
    Tab.PROJECTS -> MpIcons.Projects
    Tab.TEMPLATES -> MpIcons.Templates
    Tab.QURAN -> MpIcons.Book
    Tab.SETTINGS -> MpIcons.Settings
}

private fun NavController.openTab(tab: Tab) {
    if (tab == Tab.PROJECTS) {
        popBackStack(Routes.HOME, inclusive = false)
        return
    }
    navigate(tab.route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * [theme] is the user's choice of look. [onLight] tells the activity whether the screen
 * now showing is light, so it can set the colour of the status bar icons.
 */
@Composable
fun MontajNavHost(theme: AppTheme = AppTheme.DARK, onLight: (Boolean) -> Unit = {}) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val wantsLight = when (theme) {
        AppTheme.DARK -> false
        AppTheme.LIGHT -> true
        AppTheme.SYSTEM -> !isSystemInDarkTheme()
    }
    val light = wantsLight && route !in DarkRoutes
    val tab = Tab.entries.firstOrNull { it.route == route }
    LaunchedEffect(light) { onLight(light) }

    MontajTheme(light = light) {
        Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .then(if (tab != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
                ) {
                    Screens(nav)
                }
                if (tab != null) BottomBar(selected = tab, onSelect = nav::openTab)
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(containerColor = MpColors.Surface, tonalElevation = 0.dp) {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { if (tab != selected) onSelect(tab) },
                icon = { Icon(tab.icon(), contentDescription = null) },
                label = { Text(stringResource(tab.label), maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = MpColors.OnSurface,
                    indicatorColor = MpColors.Violet,
                    unselectedIconColor = MpColors.Muted,
                    unselectedTextColor = MpColors.Muted,
                ),
                modifier = Modifier.testTag(tab.tag),
            )
        }
    }
}

@Composable
private fun Screens(nav: NavHostController) {
    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { fadeIn(tween(MP_MOTION_MS)) },
        exitTransition = { fadeOut(tween(MP_MOTION_MS)) },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onNewProject = { nav.open(Routes.NEW) },
                onTemplates = { nav.open(Routes.TEMPLATES) },
                onQuran = { nav.open(Routes.QURAN) },
                onTactics = { nav.open(Routes.ANALYSIS) },
                onBoard = { nav.open(Routes.BOARD) },
                onOpenProject = { nav.open(Routes.editor(it)) },
                onSettings = { nav.open(Routes.SETTINGS) },
            )
        }
        composable(Routes.NEW) { entry ->
            NewProject(
                onCreated = { id ->
                    nav.navigate(Routes.editor(id)) { popUpTo(Routes.HOME) }
                },
                onClose = { nav.back(entry) },
            )
        }
        composable(
            Routes.EDITOR,
            arguments = listOf(navArgument(PROJECT_ID_ARG) { type = NavType.StringType }),
        ) { entry ->
            EditorScreen(
                onBack = { nav.back(entry) },
                onExport = { nav.open(Routes.export(it)) },
                onTactics = { id, atUs, element -> nav.open(Routes.tactics(id, atUs, element)) },
            )
        }
        composable(Routes.BOARD) { entry ->
            val context = LocalContext.current
            val date = DateUtils.formatDateTime(
                context,
                System.currentTimeMillis(),
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
            )
            TacticBoardScreen(
                viewModel = hiltViewModel<TacticBoardViewModel>(),
                projectName = stringResource(R.string.board_project_name, date),
                onCreated = { id -> nav.navigate(Routes.tactics(id)) { popUpTo(Routes.HOME) } },
                onBack = { nav.back(entry) },
            )
        }
        composable(Routes.ANALYSIS) { entry ->
            NewAnalysis(
                onCreated = { id -> nav.navigate(Routes.tactics(id)) { popUpTo(Routes.HOME) } },
                onClose = { nav.back(entry) },
            )
        }
        composable(
            Routes.TACTICS,
            arguments = listOf(
                navArgument(TACTICS_PROJECT_ARG) { type = NavType.StringType },
                navArgument(TACTICS_AT_ARG) {
                    type = NavType.LongType
                    defaultValue = 0L
                },
                navArgument(TACTICS_ELEMENT_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val id = entry.arguments?.getString(TACTICS_PROJECT_ARG).orEmpty()
            TacticStudioScreen(
                onBack = {
                    // Opened straight from the home screen, leaving goes on to the editor.
                    if (nav.previousBackStackEntry?.destination?.route == Routes.EDITOR) {
                        nav.back(entry)
                    } else if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        nav.navigate(Routes.editor(id)) { popUpTo(Routes.HOME) }
                    }
                },
                onExport = { nav.open(Routes.export(it)) },
            )
        }
        composable(
            Routes.EXPORT,
            arguments = listOf(navArgument(ExportViewModel.PROJECT_ARG) { type = NavType.StringType }),
        ) { entry ->
            ExportScreen(onBack = { nav.back(entry) })
        }
        composable(Routes.TEMPLATES) { entry ->
            TemplatesScreen(
                onOpen = { nav.open(Routes.template(it)) },
                onBack = { nav.back(entry) },
            )
        }
        composable(
            Routes.TEMPLATE,
            arguments = listOf(navArgument(TEMPLATE_ID_ARG) { type = NavType.StringType }),
        ) { entry ->
            UseTemplate(
                onCreated = { id ->
                    nav.navigate(Routes.editor(id)) { popUpTo(Routes.HOME) }
                },
                onBack = { nav.back(entry) },
            )
        }
        composable(Routes.QURAN) { entry ->
            MakeQuranVideo(
                onCreated = { id ->
                    nav.navigate(Routes.editor(id)) { popUpTo(Routes.HOME) }
                },
                onBack = { nav.back(entry) },
                onRecitations = { nav.open(Routes.recitations(it)) },
            )
        }
        composable(
            Routes.RECITATIONS,
            arguments = listOf(navArgument(RECITER_ARG) { type = NavType.StringType }),
        ) { entry ->
            RecitationsScreen(
                reciterId = entry.arguments?.getString(RECITER_ARG).orEmpty(),
                onBack = { nav.back(entry) },
            )
        }
        composable(Routes.SETTINGS) { entry ->
            SettingsScreen(onBack = { nav.back(entry) })
        }
    }
}

/** "New project" is simply: choose media, then edit it. */
@Composable
private fun NewProject(
    onCreated: (String) -> Unit,
    onClose: () -> Unit,
    viewModel: NewProjectViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val date = DateUtils.formatDateTime(
        context,
        System.currentTimeMillis(),
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
    )
    val name = stringResource(R.string.project_default_name, date)

    when (val current = state) {
        NewProjectState.Choosing -> MediaPickerScreen(
            request = PickerRequest(setOf(MediaKind.VIDEO, MediaKind.IMAGE)),
            title = stringResource(R.string.home_new_project),
            onConfirm = { viewModel.create(name, it) },
            onClose = onClose,
        )

        NewProjectState.Creating -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is NewProjectState.Created -> LaunchedEffect(current.projectId) { onCreated(current.projectId) }

        NewProjectState.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MpEmptyState(
                icon = MpIcons.Warning,
                title = stringResource(R.string.new_project_failed_title),
                body = stringResource(R.string.new_project_failed_body),
            ) {
                MpPrimaryButton(stringResource(R.string.common_back), onClose, icon = MpIcons.Back)
            }
        }
    }
}

/** How long a photo chosen for an analysis stays on the film: time for arrows and runs to move. */
private const val ANALYSIS_PHOTO_US = 10_000_000L

/** A match video or photo is chosen and made into a project, and the tactics studio opens on it. */
@Composable
private fun NewAnalysis(
    onCreated: (String) -> Unit,
    onClose: () -> Unit,
    viewModel: NewProjectViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val date = DateUtils.formatDateTime(
        context,
        System.currentTimeMillis(),
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
    )
    val name = stringResource(R.string.tactics_project_name, date)

    when (val current = state) {
        NewProjectState.Choosing -> MediaPickerScreen(
            request = PickerRequest(setOf(MediaKind.VIDEO, MediaKind.IMAGE)),
            title = stringResource(R.string.tactics_pick_video),
            onConfirm = { viewModel.create(name, it, photoUs = ANALYSIS_PHOTO_US) },
            onClose = onClose,
        )

        NewProjectState.Creating -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is NewProjectState.Created -> LaunchedEffect(current.projectId) { onCreated(current.projectId) }

        NewProjectState.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MpEmptyState(
                icon = MpIcons.Warning,
                title = stringResource(R.string.new_project_failed_title),
                body = stringResource(R.string.new_project_failed_body),
            ) {
                MpPrimaryButton(stringResource(R.string.common_back), onClose, icon = MpIcons.Back)
            }
        }
    }
}

/** A template is looked at, filled in and given the user's media, then edited like any project. */
@Composable
private fun UseTemplate(
    onCreated: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: TemplateDetailViewModel = hiltViewModel(),
) {
    // Kept here, so that the place in the form is not lost while the picker covers it.
    val scroll = rememberScrollState()
    val context = LocalContext.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val templateName = viewModel.template.name.of(arabic)
    val date = DateUtils.formatDateTime(
        context,
        System.currentTimeMillis(),
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
    )
    val name = stringResource(R.string.template_project_name, templateName, date)

    when (val step = viewModel.step) {
        TemplateStep.Editing -> TemplateDetailScreen(
            viewModel = viewModel,
            preview = { project, modifier -> ProjectPreview(project, modifier) },
            scroll = scroll,
            onBack = onBack,
        )

        TemplateStep.PickingMedia -> MediaPickerScreen(
            request = PickerRequest(setOf(MediaKind.VIDEO, MediaKind.IMAGE)),
            title = templateName,
            onConfirm = { viewModel.create(name, it) },
            onClose = viewModel::closePicker,
        )

        TemplateStep.PickingMusic -> MediaPickerScreen(
            request = PickerRequest(setOf(MediaKind.AUDIO), multiple = false),
            title = stringResource(R.string.template_music_pick),
            onConfirm = viewModel::useMusic,
            onClose = viewModel::closePicker,
        )

        TemplateStep.Creating -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is TemplateStep.Created -> LaunchedEffect(step.projectId) { onCreated(step.projectId) }
    }
}

/** The choice of ayat, reciter and look, then the editor with the video already built. */
@Composable
private fun MakeQuranVideo(
    onCreated: (String) -> Unit,
    onBack: () -> Unit,
    onRecitations: (String) -> Unit,
    viewModel: QuranViewModel = hiltViewModel(),
) {
    // Kept here, so that the place in the form is not lost while the picker covers it.
    val scroll = rememberScrollState()

    when (val step = viewModel.step) {
        QuranStep.PickingMedia -> MediaPickerScreen(
            request = PickerRequest(setOf(MediaKind.VIDEO, MediaKind.IMAGE)),
            title = stringResource(R.string.quran_pick_media),
            onConfirm = viewModel::useMedia,
            onClose = viewModel::closePicker,
        )

        QuranStep.PickingRecitation -> MediaPickerScreen(
            request = PickerRequest(setOf(MediaKind.AUDIO), multiple = false),
            title = stringResource(R.string.quran_own_recitation),
            onConfirm = viewModel::useRecitation,
            onClose = viewModel::closePicker,
        )

        is QuranStep.Created -> LaunchedEffect(step.projectId) { onCreated(step.projectId) }

        else -> QuranScreen(
            viewModel = viewModel,
            scroll = scroll,
            onBack = onBack,
            onRecitations = { onRecitations(viewModel.form.reciterId) },
        )
    }
}
