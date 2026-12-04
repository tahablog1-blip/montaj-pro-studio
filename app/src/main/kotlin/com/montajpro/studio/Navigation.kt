package com.montajpro.studio

import android.text.format.DateUtils
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.montajpro.core.model.MediaKind
import com.montajpro.feature.editor.EditorScreen
import com.montajpro.feature.editor.PROJECT_ID_ARG
import com.montajpro.feature.export.ExportScreen
import com.montajpro.feature.export.ExportViewModel
import com.montajpro.feature.home.HomeScreen
import com.montajpro.feature.home.NewProjectState
import com.montajpro.feature.home.NewProjectViewModel
import com.montajpro.feature.importer.MediaPickerScreen
import com.montajpro.feature.importer.PickerRequest
import com.montajpro.feature.settings.SettingsScreen
import com.montajpro.ui.MP_MOTION_MS
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpEmptyState
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

private object Routes {
    const val HOME = "home"
    const val NEW = "new"
    const val SETTINGS = "settings"
    const val EDITOR = "editor/{$PROJECT_ID_ARG}"
    const val EXPORT = "export/{${ExportViewModel.PROJECT_ARG}}"

    fun editor(id: String) = "editor/$id"

    fun export(id: String) = "export/$id"
}

/** Ignores a second tap while the screen is already leaving, which would empty the back stack. */
private fun NavController.back(from: NavBackStackEntry) {
    if (from.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) popBackStack()
}

private fun NavController.open(route: String) = navigate(route) { launchSingleTop = true }

@Composable
fun MontajNavHost() {
    val nav = rememberNavController()
    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            enterTransition = { fadeIn(tween(MP_MOTION_MS)) },
            exitTransition = { fadeOut(tween(MP_MOTION_MS)) },
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onNewProject = { nav.open(Routes.NEW) },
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
                )
            }
            composable(
                Routes.EXPORT,
                arguments = listOf(navArgument(ExportViewModel.PROJECT_ARG) { type = NavType.StringType }),
            ) { entry ->
                ExportScreen(onBack = { nav.back(entry) })
            }
            composable(Routes.SETTINGS) { entry ->
                SettingsScreen(onBack = { nav.back(entry) })
            }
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
                MpPrimaryButton(stringResource(R.string.common_back), onClose)
            }
        }
    }
}
