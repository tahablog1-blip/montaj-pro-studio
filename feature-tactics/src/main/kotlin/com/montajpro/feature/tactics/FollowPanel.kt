package com.montajpro.feature.tactics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.tactics.AutoPlan
import com.montajpro.core.tactics.PlayerMark
import com.montajpro.core.time.TimeFormat
import com.montajpro.core.tracking.TrackEnd
import com.montajpro.core.tracking.TrackTrust
import com.montajpro.core.tracking.TrustLevel
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import com.montajpro.ui.ltr

/** Shown while a player is being chosen or followed. */
@Composable
internal fun FollowPanel(
    viewModel: TacticStudioViewModel,
    following: Following,
    direction: FollowDirection,
    mark: PlayerMark,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM).testTag("tactics-follow"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        val auto = (following as? Following.Picking)?.auto
        Text(
            stringResource(if (auto != null) R.string.tactics_auto_title else R.string.tactics_follow_title),
            style = MaterialTheme.typography.titleSmall,
        )
        when (following) {
            is Following.Picking -> {
                if (auto != null) {
                    Text(stringResource(R.string.tactics_auto_choose), style = MaterialTheme.typography.labelMedium)
                    MpChoiceRow(
                        options = AutoPlan.entries,
                        selected = auto,
                        label = { stringResource(it.labelRes) },
                        onSelect = viewModel::setAutoPlan,
                        tag = { "tactics-auto-$it" },
                    )
                }
                val players = following.spotted.count { !it.ball }
                Text(
                    when {
                        following.spotting -> stringResource(R.string.tactics_follow_spotting)
                        following.spotted.isEmpty() -> stringResource(R.string.tactics_follow_spotted_none)
                        following.wholeTeam -> stringResource(R.string.tactics_follow_spotted_team, players)
                        else -> stringResource(R.string.tactics_follow_spotted, players)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MpColors.Muted,
                    modifier = Modifier.testTag("tactics-follow-hint"),
                )
                Text(
                    stringResource(if (auto != null) R.string.tactics_auto_pick else R.string.tactics_follow_pick),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpColors.Muted,
                )
                if (following.spotting) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("tactics-follow-spotting"))
                }
                if (following.elementId == null) {
                    Text(stringResource(R.string.tactics_mark), style = MaterialTheme.typography.labelMedium)
                    MpChoiceRow(
                        options = PlayerMark.entries,
                        selected = mark,
                        label = { stringResource(it.labelRes) },
                        onSelect = viewModel::setPlayerMark,
                        tag = { "tactics-mark-$it" },
                    )
                }
                Text(stringResource(R.string.tactics_follow_way), style = MaterialTheme.typography.labelMedium)
                MpChoiceRow(
                    options = FollowDirection.entries,
                    selected = direction,
                    label = { stringResource(it.labelRes) },
                    onSelect = viewModel::setFollowDirection,
                    tag = { "tactics-follow-way-$it" },
                )
                if (following.elementId == null && auto == null) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.tactics_follow_team),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = following.wholeTeam,
                            onCheckedChange = viewModel::setWholeTeam,
                            modifier = Modifier.testTag("tactics-follow-team"),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    MpIconButton(
                        MpIcons.Close, stringResource(R.string.common_cancel), viewModel::cancelFollowing,
                        Modifier.testTag("tactics-follow-cancel"),
                    )
                }
            }

            is Following.Working -> {
                // The phone must not doze off halfway through.
                val view = LocalView.current
                DisposableEffect(view) {
                    view.keepScreenOn = true
                    onDispose { view.keepScreenOn = false }
                }
                Text(
                    if (following.stopping) {
                        stringResource(R.string.tactics_follow_stopping)
                    } else {
                        stringResource(R.string.tactics_follow_working, (following.progress * 100).toInt())
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MpColors.Muted,
                )
                LinearProgressIndicator(
                    progress = { following.progress },
                    modifier = Modifier.fillMaxWidth().testTag("tactics-follow-progress"),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MpPrimaryButton(
                        stringResource(R.string.tactics_follow_stop),
                        viewModel::stopFollowing,
                        Modifier.testTag("tactics-follow-stop"),
                        enabled = !following.stopping,
                        icon = MpIcons.Stop,
                    )
                    MpIconButton(
                        MpIcons.Close, stringResource(R.string.common_cancel), viewModel::cancelFollowing,
                        Modifier.testTag("tactics-follow-cancel"),
                    )
                }
            }
        }
    }
}

@Composable
internal fun followNoteText(note: FollowNote): String = when (note) {
    is FollowNote.Problem -> stringResource(
        when (note.problem) {
            FollowProblem.NO_VIDEO -> R.string.tactics_follow_no_video
            FollowProblem.NOBODY -> R.string.tactics_follow_nobody
            FollowProblem.UNREADABLE -> R.string.tactics_follow_unreadable
            FollowProblem.LOST_AT_ONCE -> R.string.tactics_follow_lost_at_once
            FollowProblem.FAILED -> R.string.tactics_follow_failed
        },
    )

    is FollowNote.Done -> {
        val from = ltr(TimeFormat.precise(note.fromUs))
        val until = ltr(TimeFormat.precise(note.untilUs))
        val lines = mutableListOf<String>()
        note.drawn?.let { drawn ->
            lines += if (drawn > 0) {
                stringResource(R.string.tactics_auto_drawn, drawn)
            } else {
                stringResource(R.string.tactics_auto_none)
            }
        }
        when {
            note.players > 1 -> lines += stringResource(R.string.tactics_follow_team_done, note.players, from, until)
            note.ball -> lines += stringResource(R.string.tactics_follow_ball_done, from, until)
        }
        val ended = stringResource(
            when (note.end) {
                TrackEnd.REACHED -> R.string.tactics_follow_reached
                TrackEnd.LOST -> R.string.tactics_follow_lost
                TrackEnd.LEFT -> R.string.tactics_follow_left
                TrackEnd.CUT -> R.string.tactics_follow_cut
                TrackEnd.STOPPED -> R.string.tactics_follow_stopped
            },
            from,
            until,
        )
        if (note.players <= 1) lines += ended
        note.stats?.let { stats ->
            lines += stringResource(
                R.string.tactics_follow_stats,
                ltr(oneDecimal(stats.metres)),
                ltr(oneDecimal(stats.seconds)),
                ltr(oneDecimal(stats.topSpeed)),
                ltr(oneDecimal(stats.averageSpeed)),
                stats.sprints,
            )
        }
        note.trust?.let { trust ->
            val level = stringResource(
                when (TrackTrust.level(trust)) {
                    TrustLevel.GOOD -> R.string.tactics_trust_good
                    TrustLevel.FAIR -> R.string.tactics_trust_fair
                    TrustLevel.POOR -> R.string.tactics_trust_poor
                },
            )
            lines += stringResource(R.string.tactics_follow_trust, ltr("$trust%"), level)
        }
        if (note.refound > 0) lines += stringResource(R.string.tactics_follow_refound, note.refound)
        // The two longest stretches are named; more than that would not be read.
        val doubts = note.doubts.sortedByDescending { it.last - it.first }.take(2).sortedBy { it.first }
        if (doubts.isNotEmpty()) {
            val ranges = doubts.joinToString("، ") {
                ltr("${TimeFormat.precise(it.first)} - ${TimeFormat.precise(it.last)}")
            }
            lines += stringResource(R.string.tactics_follow_doubts, ranges)
        }
        lines.joinToString("\n")
    }
}

private fun oneDecimal(value: Float): String = String.format(Locale.ROOT, "%.1f", value)

internal val AutoPlan.labelRes: Int
    get() = when (this) {
        AutoPlan.FULL -> R.string.tactics_auto_full
        AutoPlan.BACK_LINE -> R.string.tactics_auto_back_line
        AutoPlan.SHAPE -> R.string.tactics_auto_shape
        AutoPlan.UNITS -> R.string.tactics_auto_units
        AutoPlan.PRESS -> R.string.tactics_auto_press
        AutoPlan.BALL_OPTIONS -> R.string.tactics_auto_ball
    }

private val FollowDirection.labelRes: Int
    get() = when (this) {
        FollowDirection.FORWARD -> R.string.tactics_follow_forward
        FollowDirection.BACKWARD -> R.string.tactics_follow_backward
        FollowDirection.BOTH -> R.string.tactics_follow_both
    }
