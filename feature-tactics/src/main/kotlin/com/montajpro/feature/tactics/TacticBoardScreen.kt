package com.montajpro.feature.tactics

import android.content.Context
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.montajpro.core.domain.ProjectRepository
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.tactics.BoardSetup
import com.montajpro.core.tactics.BoardShape
import com.montajpro.core.tactics.Formation
import com.montajpro.core.tactics.MarkerGlyph
import com.montajpro.core.tactics.PitchLook
import com.montajpro.core.tactics.PressLevel
import com.montajpro.core.tactics.TacticBoard
import com.montajpro.core.tactics.TacticBoardBuilder
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticRanges
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.MpSection
import com.montajpro.ui.MpSettingRow
import com.montajpro.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BoardStep {
    data object Editing : BoardStep
    data object Creating : BoardStep
    data class Created(val projectId: String) : BoardStep
    data object Failed : BoardStep
}

/** The choices for a new tactics board, then the board itself as a project the studio opens. */
@HiltViewModel
class TacticBoardViewModel @Inject constructor(
    private val projects: ProjectRepository,
    private val editor: TimelineEditor,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    var setup by mutableStateOf(BoardSetup())
        private set
    var step by mutableStateOf<BoardStep>(BoardStep.Editing)
        private set

    fun change(transform: (BoardSetup) -> BoardSetup) {
        setup = transform(setup)
    }

    fun create(name: String) {
        if (step == BoardStep.Creating) return
        step = BoardStep.Creating
        val chosen = setup
        viewModelScope.launch {
            step = try {
                val pitch = withContext(Dispatchers.IO) { PitchPainter.save(context, chosen.shape, chosen.look) }
                val empty = projects.create(name, chosen.shape.aspect)
                val board = withContext(Dispatchers.Default) { TacticBoardBuilder(editor).build(empty, pitch, chosen) }
                projects.save(board)
                BoardStep.Created(board.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MontajBoard", "Could not make the board", e)
                BoardStep.Failed
            }
        }
    }

    fun retry() {
        step = BoardStep.Editing
    }
}

private val TEAM_COLOURS = listOf(
    0xFFE5383B.toInt(), 0xFF2F6BFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF1B1F2A.toInt(),
    0xFFFFD60A.toInt(), 0xFF2DC653.toInt(), 0xFF27D3F5.toInt(), 0xFFFF8A00.toInt(),
    0xFF8E44EC.toInt(), 0xFF8B1E3F.toInt(),
)

private val LENGTHS_S = listOf(6, 12, 20, 30, 60)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TacticBoardScreen(
    viewModel: TacticBoardViewModel,
    projectName: String,
    onCreated: (String) -> Unit,
    onBack: () -> Unit,
) {
    val setup = viewModel.setup
    val step = viewModel.step
    if (step is BoardStep.Created) LaunchedEffect(step.projectId) { onCreated(step.projectId) }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack)
                    Text(stringResource(R.string.board_title), style = MaterialTheme.typography.titleMedium)
                }
                BoardPreview(setup, Modifier.fillMaxWidth().heightIn(max = 260.dp).padding(horizontal = MpDimens.SpaceL))
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(MpDimens.SpaceL),
                    verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
                ) {
                    MpSection(stringResource(R.string.board_section_pitch), icon = MpIcons.Ball, tag = "board-pitch") {
                        MpChoiceRow(
                            options = BoardShape.entries,
                            selected = setup.shape,
                            label = { stringResource(shapeName(it)) },
                            onSelect = { value -> viewModel.change { it.copy(shape = value) } },
                            tag = { "board-shape-${it.name}" },
                            title = stringResource(R.string.board_shape),
                            menu = false,
                        )
                        MpChoiceRow(
                            options = PitchLook.entries,
                            selected = setup.look,
                            label = { stringResource(lookName(it)) },
                            onSelect = { value -> viewModel.change { it.copy(look = value) } },
                            tag = { "board-look-${it.name}" },
                            title = stringResource(R.string.board_look),
                            menu = false,
                        )
                    }
                    MpSection(stringResource(R.string.board_section_teams), icon = MpIcons.Team, tag = "board-teams") {
                        MpSettingRow(stringResource(R.string.board_both_teams)) {
                            Switch(setup.bothTeams, { on -> viewModel.change { it.copy(bothTeams = on) } }, Modifier.testTag("board-both"))
                        }
                        TeamChoices(
                            title = stringResource(R.string.board_home),
                            name = setup.homeName,
                            formation = setup.homeFormation,
                            press = setup.homePress,
                            colour = setup.homeColor,
                            tag = "board-home",
                            onName = { value -> viewModel.change { it.copy(homeName = value) } },
                            onFormation = { value -> viewModel.change { it.copy(homeFormation = value) } },
                            onPress = { value -> viewModel.change { it.copy(homePress = value) } },
                            onColour = { value -> viewModel.change { it.copy(homeColor = value) } },
                        )
                        if (setup.bothTeams) {
                            TeamChoices(
                                title = stringResource(R.string.board_away),
                                name = setup.awayName,
                                formation = setup.awayFormation,
                                press = setup.awayPress,
                                colour = setup.awayColor,
                                tag = "board-away",
                                onName = { value -> viewModel.change { it.copy(awayName = value) } },
                                onFormation = { value -> viewModel.change { it.copy(awayFormation = value) } },
                                onPress = { value -> viewModel.change { it.copy(awayPress = value) } },
                                onColour = { value -> viewModel.change { it.copy(awayColor = value) } },
                            )
                        }
                    }
                    MpSection(stringResource(R.string.board_section_more), icon = MpIcons.Adjust, tag = "board-more") {
                        MpSettingRow(stringResource(R.string.board_ball)) {
                            Switch(setup.ball, { on -> viewModel.change { it.copy(ball = on) } }, Modifier.testTag("board-ball"))
                        }
                        MpSettingRow(stringResource(R.string.board_press_line), note = stringResource(R.string.board_press_line_note)) {
                            Switch(setup.pressLine, { on -> viewModel.change { it.copy(pressLine = on) } }, Modifier.testTag("board-press-line"))
                        }
                        MpChoiceRow(
                            options = LENGTHS_S,
                            selected = (setup.durationUs / 1_000_000).toInt(),
                            label = { stringResource(R.string.board_seconds, it) },
                            onSelect = { value -> viewModel.change { it.copy(durationUs = value * 1_000_000L) } },
                            tag = { "board-length-$it" },
                            title = stringResource(R.string.board_length),
                            menu = true,
                        )
                    }
                    Text(stringResource(R.string.board_note), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
                }
                Column(Modifier.fillMaxWidth().background(MpColors.Surface).padding(MpDimens.SpaceL)) {
                    if (step == BoardStep.Failed) {
                        Text(stringResource(R.string.board_failed), color = MpColors.Danger, style = MaterialTheme.typography.bodySmall)
                    }
                    if (step == BoardStep.Creating) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else {
                        MpPrimaryButton(
                            stringResource(R.string.board_create),
                            { viewModel.create(projectName) },
                            Modifier.fillMaxWidth().testTag("board-create"),
                            icon = MpIcons.Tactics,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeamChoices(
    title: String,
    name: String,
    formation: Formation,
    press: PressLevel,
    colour: Int,
    tag: String,
    onName: (String) -> Unit,
    onFormation: (Formation) -> Unit,
    onPress: (PressLevel) -> Unit,
    onColour: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = name,
            onValueChange = { onName(it.take(TacticRanges.MAX_TEXT)) },
            singleLine = true,
            label = { Text(stringResource(R.string.board_team_name)) },
            modifier = Modifier.fillMaxWidth().testTag("$tag-name"),
        )
        MpChoiceRow(
            options = Formation.entries,
            selected = formation,
            label = { it.label },
            onSelect = onFormation,
            tag = { "$tag-formation-${it.name}" },
            title = stringResource(R.string.board_formation),
            menu = true,
        )
        MpChoiceRow(
            options = PressLevel.entries,
            selected = press,
            label = { stringResource(pressName(it)) },
            onSelect = onPress,
            tag = { "$tag-press-${it.name}" },
            title = stringResource(R.string.board_press),
            menu = false,
        )
        Text(stringResource(R.string.board_colour), style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            TEAM_COLOURS.forEachIndexed { i, argb ->
                val chosen = argb == colour
                val label = stringResource(R.string.board_colour_option, i + 1)
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(if (chosen) 3.dp else 1.dp, if (chosen) MpColors.VioletLight else MpColors.Outline, CircleShape)
                        .clickable(role = Role.RadioButton) { onColour(argb) }
                        .semantics {
                            contentDescription = label
                            selected = chosen
                        }
                        .testTag("$tag-colour-$i"),
                )
            }
        }
    }
}

/** The pitch as it will be drawn, with a dot where each player will stand. */
@Composable
private fun BoardPreview(setup: BoardSetup, modifier: Modifier) {
    val pitch by produceState<ImageBitmap?>(null, setup.shape, setup.look) {
        value = withContext(Dispatchers.Default) { PitchPainter.draw(setup.shape, setup.look, scale = 0.35f).asImageBitmap() }
    }
    val specs = remember(setup) { TacticBoard.specs(setup) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val ratio = setup.shape.width.toFloat() / setup.shape.height
        Box(
            Modifier.aspectRatio(ratio).clip(MaterialTheme.shapes.medium).background(Color.Black).testTag("board-preview"),
        ) {
            pitch?.let { Image(it, contentDescription = stringResource(R.string.board_preview), contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }
            Canvas(Modifier.fillMaxSize()) {
                val dot = minOf(size.width, size.height) * 0.024f
                for (spec in specs) {
                    if (spec.kind != TacticKind.MARKER) continue
                    val centre = Offset(spec.points[0] * size.width, spec.points[1] * size.height)
                    val ball = spec.glyph == MarkerGlyph.BALL
                    drawCircle(Color.White, radius = if (ball) dot * 0.7f else dot * 1.15f, center = centre)
                    if (!ball) drawCircle(Color(spec.style.color), radius = dot, center = centre)
                }
            }
        }
    }
}

private fun shapeName(shape: BoardShape) = when (shape) {
    BoardShape.LANDSCAPE -> R.string.board_shape_landscape
    BoardShape.PORTRAIT -> R.string.board_shape_portrait
    BoardShape.SQUARE -> R.string.board_shape_square
}

private fun lookName(look: PitchLook) = when (look) {
    PitchLook.GRASS -> R.string.board_look_grass
    PitchLook.DARK -> R.string.board_look_dark
    PitchLook.CHALK -> R.string.board_look_chalk
}

private fun pressName(press: PressLevel) = when (press) {
    PressLevel.LOW -> R.string.board_press_low
    PressLevel.MID -> R.string.board_press_mid
    PressLevel.HIGH -> R.string.board_press_high
}
