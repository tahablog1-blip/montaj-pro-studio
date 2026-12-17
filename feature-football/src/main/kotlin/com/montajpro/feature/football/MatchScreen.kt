@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.montajpro.feature.football

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.montajpro.core.graphics.GraphicLanguage
import com.montajpro.core.graphics.GraphicRanges
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.PlayerInfo
import com.montajpro.core.graphics.StatKind
import com.montajpro.core.graphics.StatPeriod
import com.montajpro.core.graphics.TeamIdentity
import com.montajpro.core.graphics.TeamSide
import com.montajpro.core.graphics.word
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColorChoice
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R

private val FORMATIONS = listOf("4-3-3", "4-2-3-1", "4-4-2", "3-5-2", "3-4-3")
private const val CUSTOM = ""

private fun MatchIdentity.withTeam(side: TeamSide, change: (TeamIdentity) -> TeamIdentity): MatchIdentity =
    if (side == TeamSide.HOME) copy(home = change(home)) else copy(away = change(away))

private fun TeamIdentity.withPlayer(index: Int, change: (PlayerInfo) -> PlayerInfo): TeamIdentity =
    copy(players = players.mapIndexed { i, player -> if (i == index) change(player) else player })

/** The match data every design reads. Entered once; each change is saved as it is made. */
@Composable
internal fun MatchScreen(
    context: StudioContext,
    actions: StudioActions,
    viewModel: FootballViewModel,
    onClose: () -> Unit,
) {
    // This screen is the source of what it shows while open, so that typing never lags or jumps.
    var match by remember { mutableStateOf(context.match) }
    val change = { next: MatchIdentity ->
        match = next
        actions.setMatch(next)
    }
    var pictureFailed by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf("") }
    val pick = rememberPicturePicker(viewModel, onFailed = { pictureFailed = true }) { key, path ->
        pictureFailed = false
        val side = if (key.startsWith("home")) TeamSide.HOME else TeamSide.AWAY
        val player = key.substringAfter(':', "").toIntOrNull()
        change(
            match.withTeam(side) { team ->
                if (player == null) team.copy(logo = path) else team.withPlayer(player) { it.copy(photo = path) }
            },
        )
    }

    Column(Modifier.fillMaxSize().testTag("fb-match")) {
        PageBar(stringResource(R.string.fb_match), onClose)
        if (pictureFailed) {
            MpBanner(stringResource(R.string.fb_picture_failed), { pictureFailed = false }, isError = true)
        }
        LazyColumn(
            Modifier.weight(1f).testTag("fb-match-list"),
            contentPadding = PaddingValues(MpDimens.SpaceM),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            item { Hint(stringResource(R.string.fb_match_hint)) }
            item {
                Field(
                    stringResource(R.string.fb_competition),
                    match.competition,
                    { change(match.copy(competition = it)) },
                    Modifier.fillMaxWidth().testTag("fb-competition"),
                )
            }
            item {
                Field(
                    stringResource(R.string.fb_details),
                    match.details,
                    { change(match.copy(details = it)) },
                    Modifier.fillMaxWidth(),
                )
            }
            TeamSide.entries.forEach { side ->
                val prefix = side.name.lowercase()
                val team = match.team(side)
                val update = { next: (TeamIdentity) -> TeamIdentity -> change(match.withTeam(side, next)) }
                item(key = "$prefix-name") {
                    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                        SectionTitle(
                            stringResource(if (side == TeamSide.HOME) R.string.fb_home_team else R.string.fb_away_team),
                        )
                        Field(
                            stringResource(R.string.fb_team_name),
                            team.name,
                            { text -> update { it.copy(name = text) } },
                            Modifier.fillMaxWidth().testTag("fb-$prefix-name"),
                        )
                        Field(
                            stringResource(R.string.fb_team_short),
                            team.shortName,
                            { text -> update { it.copy(shortName = text) } },
                            Modifier.fillMaxWidth(),
                            maxLength = 16,
                        )
                    }
                }
                item(key = "$prefix-logo") {
                    Column {
                        PictureLine(
                            label = stringResource(R.string.fb_logo),
                            path = team.logo,
                            chooseLabel = stringResource(R.string.fb_choose_logo),
                            onChoose = { pick(prefix) },
                            onRemove = { update { it.copy(logo = "") } },
                            tag = "fb-$prefix-logo",
                        )
                        if (team.logo.isBlank()) {
                            Hint(stringResource(R.string.fb_demo_logo))
                        } else {
                            MpIconAction(
                                MpIcons.Dropper,
                                stringResource(R.string.fb_colors_from_logo),
                                {
                                viewModel.colorsOf(team.logo) { colors ->
                                    if (colors != null) {
                                        change(
                                            match.withTeam(side) {
                                                it.copy(primary = colors.first, secondary = colors.second)
                                            },
                                        )
                                    }
                                }
                            },
                            )
                        }
                    }
                }
                item(key = "$prefix-colors") {
                    Column {
                        MpColorChoice(
                            tag = "fb-$prefix-primary",
                            label = stringResource(R.string.fb_primary),
                            current = team.primary,
                            allowNone = false,
                            onChoose = { color -> update { it.copy(primary = color) } },
                            onDrag = { color -> update { it.copy(primary = color) } },
                            onDragEnd = {},
                        )
                        MpColorChoice(
                            tag = "fb-$prefix-secondary",
                            label = stringResource(R.string.fb_secondary),
                            current = team.secondary,
                            allowNone = false,
                            onChoose = { color -> update { it.copy(secondary = color) } },
                            onDrag = { color -> update { it.copy(secondary = color) } },
                            onDragEnd = {},
                        )
                        Stepper(
                            stringResource(R.string.fb_goals),
                            team.score,
                            GraphicRanges.score,
                            { value -> update { it.copy(score = value) } },
                            tag = "fb-$prefix-score",
                        )
                    }
                }
                item(key = "$prefix-formation") {
                    Column {
                        Text(stringResource(R.string.fb_formation), style = MaterialTheme.typography.labelLarge)
                        val ready = team.formation in FORMATIONS
                        MpChoiceRow(
                            options = FORMATIONS + CUSTOM,
                            selected = if (ready) team.formation else CUSTOM,
                            label = {
                                if (it == CUSTOM) stringResource(R.string.fb_formation_custom_short)
                                else "\u2066$it\u2069"
                            },
                            onSelect = { choice ->
                                update { it.copy(formation = if (choice == CUSTOM) "4-1-4-1" else choice) }
                            },
                        )
                        if (!ready) {
                            Field(
                                stringResource(R.string.fb_formation),
                                team.formation,
                                { text -> update { it.copy(formation = text) } },
                                Modifier.fillMaxWidth(),
                                maxLength = 12,
                            )
                            Hint(stringResource(R.string.fb_formation_custom))
                        }
                    }
                }
                item(key = "$prefix-players") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MpDimens.Touch)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MpColors.Surface)
                            .clickable(role = Role.Button) { expanded = if (expanded == prefix) "" else prefix }
                            .padding(horizontal = MpDimens.SpaceM)
                            .testTag("fb-$prefix-players"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${stringResource(R.string.fb_players)} (\u2066${team.players.size}\u2069)",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.Icon(
                            if (expanded == prefix) MpIcons.Up else MpIcons.Down,
                            contentDescription = null,
                        )
                    }
                }
                if (expanded == prefix) {
                    team.players.forEachIndexed { index, player ->
                        item(key = "$prefix-player-$index") {
                            PlayerRow(
                                player = player,
                                canMoveUp = index > 0,
                                onChange = { next -> update { it.withPlayer(index) { _ -> next } } },
                                onPhoto = { pick("$prefix:$index") },
                                onUp = {
                                    update {
                                        val list = it.players.toMutableList()
                                        list.add(index - 1, list.removeAt(index))
                                        it.copy(players = list)
                                    }
                                },
                                onDelete = {
                                    update { it.copy(players = it.players.filterIndexed { i, _ -> i != index }) }
                                },
                                tag = "fb-$prefix-player-$index",
                            )
                        }
                    }
                    item(key = "$prefix-add-player") {
                        Column {
                            MpActionButton(
                                MpIcons.PersonAdd,
                                stringResource(R.string.fb_add_player),
                                { update { it.copy(players = it.players + PlayerInfo(name = "")) } },
                                Modifier.testTag("fb-$prefix-add-player"),
                                enabled = team.players.size < GraphicRanges.MAX_PLAYERS,
                            )
                            Hint(stringResource(R.string.fb_players_hint))
                        }
                    }
                }
            }
            item(key = "language") {
                Column {
                    SectionTitle(stringResource(R.string.fb_language))
                    MpChoiceRow(
                        options = GraphicLanguage.entries,
                        selected = match.language,
                        label = {
                            stringResource(
                                if (it == GraphicLanguage.ARABIC) R.string.fb_lang_ar else R.string.fb_lang_en,
                            )
                        },
                        onSelect = { change(match.copy(language = it)) },
                    )
                    SectionTitle(stringResource(R.string.fb_font))
                    FontStrip(match.font, { font -> if (font != null) change(match.copy(font = font)) })
                }
            }
            item(key = "first-leg") {
                Column {
                    SectionTitle(stringResource(R.string.fb_first_leg))
                    Stepper(
                        stringResource(R.string.fb_home_team),
                        match.firstLegHome,
                        GraphicRanges.score,
                        { change(match.copy(firstLegHome = it)) },
                    )
                    Stepper(
                        stringResource(R.string.fb_away_team),
                        match.firstLegAway,
                        GraphicRanges.score,
                        { change(match.copy(firstLegAway = it)) },
                    )
                }
            }
            item(key = "penalties") {
                Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
                    SectionTitle(stringResource(R.string.fb_penalties))
                    Kicks(stringResource(R.string.fb_home_team), match.penaltiesHome) {
                        change(match.copy(penaltiesHome = it))
                    }
                    Kicks(stringResource(R.string.fb_away_team), match.penaltiesAway) {
                        change(match.copy(penaltiesAway = it))
                    }
                }
            }
            StatPeriod.entries.forEach { period ->
                val key = "stats-${period.name}"
                item(key = key) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MpDimens.Touch)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MpColors.Surface)
                            .clickable(role = Role.Button) { expanded = if (expanded == key) "" else key }
                            .padding(horizontal = MpDimens.SpaceM)
                            .testTag("fb-$key"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(
                                if (period == StatPeriod.FULL_MATCH) R.string.fb_stats_full else R.string.fb_stats_half,
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.Icon(
                            if (expanded == key) MpIcons.Up else MpIcons.Down,
                            contentDescription = null,
                        )
                    }
                }
                if (expanded == key) {
                    StatKind.entries.forEach { kind ->
                        item(key = "$key-${kind.name}") {
                            StatRow(kind, match.stat(kind, period), tag = "fb-stat-${period.name}-${kind.name}") { pair ->
                                change(
                                    if (period == StatPeriod.FIRST_HALF) {
                                        match.copy(firstHalfStats = match.firstHalfStats + (kind to pair))
                                    } else {
                                        match.copy(stats = match.stats + (kind to pair))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        MpPrimaryButton(
            text = stringResource(R.string.fb_done),
            onClick = onClose,
            icon = MpIcons.Check,
            modifier = Modifier.fillMaxWidth().padding(MpDimens.SpaceS).testTag("fb-match-done"),
        )
    }
}

@Composable
internal fun PageBar(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onClose, Modifier.testTag("fb-back"))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PlayerRow(
    player: PlayerInfo,
    canMoveUp: Boolean,
    onChange: (PlayerInfo) -> Unit,
    onPhoto: () -> Unit,
    onUp: () -> Unit,
    onDelete: () -> Unit,
    tag: String,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .border(1.dp, MpColors.Outline, MaterialTheme.shapes.medium)
            .padding(MpDimens.SpaceS),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            Field(
                stringResource(R.string.fb_number),
                if (player.number > 0) player.number.toString() else "",
                { onChange(player.copy(number = toNumber(it).coerceIn(GraphicRanges.shirt))) },
                Modifier.width(88.dp).testTag("$tag-number"),
                number = true,
                maxLength = 3,
            )
            Field(
                stringResource(R.string.fb_player_name),
                player.name,
                { onChange(player.copy(name = it)) },
                Modifier.weight(1f).testTag("$tag-name"),
                maxLength = 40,
            )
        }
        Field(
            stringResource(R.string.fb_position),
            player.position,
            { onChange(player.copy(position = it)) },
            Modifier.fillMaxWidth(),
            maxLength = 24,
        )
        SwitchLine(stringResource(R.string.fb_substitute), player.substitute, { onChange(player.copy(substitute = it)) })
        PictureLine(
            label = stringResource(R.string.fb_picture_photo),
            path = player.photo,
            chooseLabel = stringResource(R.string.fb_choose_photo),
            onChoose = onPhoto,
            onRemove = { onChange(player.copy(photo = "")) },
            tag = "$tag-photo",
        )
        Row {
            MpIconButton(MpIcons.Up, stringResource(R.string.fb_move_player_up), onUp, enabled = canMoveUp)
            MpIconButton(MpIcons.Trash, stringResource(R.string.fb_delete_player), onDelete)
        }
    }
}

/** A shoot-out as it happened: one mark for each kick. */
@Composable
private fun Kicks(label: String, kicks: String, onChange: (String) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                "\u2066" + kicks.map { if (it == 'o') '●' else '✕' }.joinToString(" ") + "\u2069",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
            val room = kicks.length < GraphicRanges.MAX_KICKS
            MpActionButton(
                MpIcons.Goal,
                stringResource(R.string.fb_kick_scored),
                { onChange(kicks + "o") },
                enabled = room,
            )
            MpActionButton(
                MpIcons.Miss,
                stringResource(R.string.fb_kick_missed),
                { onChange(kicks + "x") },
                enabled = room,
            )
            MpActionButton(
                MpIcons.Undo,
                stringResource(R.string.fb_kick_undo),
                { onChange(kicks.dropLast(1)) },
                enabled = kicks.isNotEmpty(),
            )
        }
    }
}

@Composable
private fun StatRow(kind: StatKind, value: Pair<Int, Int>, tag: String, onChange: (Pair<Int, Int>) -> Unit) {
    val limit = if (kind.percent) 100 else 999
    Column {
        Text(kind.word.of(uiLanguage()), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            Field(
                stringResource(R.string.fb_home_team),
                value.first.toString(),
                { text ->
                    val home = toNumber(text).coerceIn(0, limit)
                    // The two sides of possession are one whole.
                    onChange(home to if (kind == StatKind.POSSESSION) 100 - home else value.second)
                },
                Modifier.weight(1f).testTag("$tag-home"),
                number = true,
                maxLength = 3,
            )
            Field(
                stringResource(R.string.fb_away_team),
                value.second.toString(),
                { text ->
                    val away = toNumber(text).coerceIn(0, limit)
                    onChange((if (kind == StatKind.POSSESSION) 100 - away else value.first) to away)
                },
                Modifier.weight(1f).testTag("$tag-away"),
                number = true,
                maxLength = 3,
            )
        }
    }
}
