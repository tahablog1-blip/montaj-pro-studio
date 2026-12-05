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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.time.TimeFormat
import com.montajpro.core.tracking.TrackEnd
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import com.montajpro.ui.ltr

/** Shown while a player is being chosen or followed. */
@Composable
internal fun FollowPanel(viewModel: TacticStudioViewModel, following: Following) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MpDimens.SpaceM).testTag("tactics-follow"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Text(stringResource(R.string.tactics_follow_title), style = MaterialTheme.typography.titleSmall)
        when (following) {
            is Following.Picking -> {
                Text(
                    stringResource(R.string.tactics_follow_pick),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MpColors.Muted,
                )
                TextButton(onClick = viewModel::cancelFollowing, modifier = Modifier.testTag("tactics-follow-cancel")) {
                    Text(stringResource(R.string.common_cancel))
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
                    )
                    TextButton(onClick = viewModel::cancelFollowing, modifier = Modifier.testTag("tactics-follow-cancel")) {
                        Text(stringResource(R.string.common_cancel))
                    }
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
        val ended = stringResource(
            when (note.end) {
                TrackEnd.REACHED -> R.string.tactics_follow_reached
                TrackEnd.LOST -> R.string.tactics_follow_lost
                TrackEnd.LEFT -> R.string.tactics_follow_left
                TrackEnd.CUT -> R.string.tactics_follow_cut
                TrackEnd.STOPPED -> R.string.tactics_follow_stopped
            },
            ltr(TimeFormat.precise(note.fromUs)),
            ltr(TimeFormat.precise(note.untilUs)),
        )
        // The two longest stretches are named; more than that would not be read.
        val doubts = note.doubts.sortedByDescending { it.last - it.first }.take(2).sortedBy { it.first }
        if (doubts.isEmpty()) {
            ended
        } else {
            val ranges = doubts.joinToString("، ") {
                ltr("${TimeFormat.precise(it.first)} - ${TimeFormat.precise(it.last)}")
            }
            ended + "\n" + stringResource(R.string.tactics_follow_doubts, ranges)
        }
    }
}
