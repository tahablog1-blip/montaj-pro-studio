package com.montajpro.core.audio

import kotlin.math.max
import kotlin.math.min

/** What is happening on the pitch, so the stands answer it with the right sound. */
enum class CrowdMoment {
    AMBIENCE, BUILDUP, NEAR_MISS, GOAL, CELEBRATION, SAVE, FOUL, PROTEST, TENSION, CHANT, CLAP, FINAL_WHISTLE, DISAPPOINT,
}

/** One recording of the stands kept in the app, by its file name without the extension. */
data class CrowdSound(val id: String, val moment: CrowdMoment, val durationUs: Long)

/** A moment of the film, from the start of the film, that the stands react to. */
data class MarkedMoment(val atUs: Long, val moment: CrowdMoment)

/** Where one stands sound goes on the film and how loud. A [bed] runs under the whole film. */
data class CrowdPlacement(
    val soundId: String,
    val atUs: Long,
    val lengthUs: Long,
    val volumePercent: Int,
    val fadeInUs: Long,
    val fadeOutUs: Long,
    val bed: Boolean = false,
)

/**
 * The stands of a match film: finds the moments of a clip from its own sound and picture, and
 * picks a sound of the crowd for each moment, over a quiet roar that runs under the whole film.
 */
object CrowdReactions {
    private const val STEP_US = 1_000_000L / SoundAnalysis.PEAKS_PER_SECOND
    private const val MIN_GAP_US = 5_000_000L
    private const val BED_VOLUME = 35

    val catalog: List<CrowdSound> = listOf(
        CrowdSound("amb1", CrowdMoment.AMBIENCE, 20035918L),
        CrowdSound("amb2", CrowdMoment.AMBIENCE, 15046531L),
        CrowdSound("amb3", CrowdMoment.AMBIENCE, 25051429L),
        CrowdSound("amb4", CrowdMoment.AMBIENCE, 30040816L),
        CrowdSound("bld1", CrowdMoment.BUILDUP, 15046531L),
        CrowdSound("bld2", CrowdMoment.BUILDUP, 12042449L),
        CrowdSound("bld3", CrowdMoment.BUILDUP, 10031020L),
        CrowdSound("bld4", CrowdMoment.BUILDUP, 4048980L),
        CrowdSound("ooh1", CrowdMoment.NEAR_MISS, 5041633L),
        CrowdSound("ooh2", CrowdMoment.NEAR_MISS, 8045714L),
        CrowdSound("ooh3", CrowdMoment.NEAR_MISS, 2037551L),
        CrowdSound("ooh4", CrowdMoment.NEAR_MISS, 10031020L),
        CrowdSound("goal1", CrowdMoment.GOAL, 12042449L),
        CrowdSound("goal2", CrowdMoment.GOAL, 5041633L),
        CrowdSound("goal3", CrowdMoment.GOAL, 15046531L),
        CrowdSound("goal4", CrowdMoment.GOAL, 10031020L),
        CrowdSound("goal5", CrowdMoment.GOAL, 8045714L),
        CrowdSound("trial2", CrowdMoment.GOAL, 10031020L),
        CrowdSound("cel1", CrowdMoment.CELEBRATION, 15046531L),
        CrowdSound("cel2", CrowdMoment.CELEBRATION, 15046531L),
        CrowdSound("cel3", CrowdMoment.CELEBRATION, 15046531L),
        CrowdSound("cel4", CrowdMoment.CELEBRATION, 10031020L),
        CrowdSound("save1", CrowdMoment.SAVE, 10031020L),
        CrowdSound("save2", CrowdMoment.SAVE, 8045714L),
        CrowdSound("save3", CrowdMoment.SAVE, 5041633L),
        CrowdSound("foul1", CrowdMoment.FOUL, 10031020L),
        CrowdSound("foul2", CrowdMoment.FOUL, 10031020L),
        CrowdSound("foul3", CrowdMoment.FOUL, 10031020L),
        CrowdSound("foul4", CrowdMoment.FOUL, 5041633L),
        CrowdSound("boo1", CrowdMoment.PROTEST, 15046531L),
        CrowdSound("boo2", CrowdMoment.PROTEST, 10031020L),
        CrowdSound("boo3", CrowdMoment.PROTEST, 12042449L),
        CrowdSound("ten1", CrowdMoment.TENSION, 15046531L),
        CrowdSound("ten2", CrowdMoment.TENSION, 15046531L),
        CrowdSound("ten3", CrowdMoment.TENSION, 15046531L),
        CrowdSound("ten4", CrowdMoment.TENSION, 10031020L),
        CrowdSound("ch1", CrowdMoment.CHANT, 15046531L),
        CrowdSound("ch2", CrowdMoment.CHANT, 15046531L),
        CrowdSound("ch3", CrowdMoment.CHANT, 15046531L),
        CrowdSound("ch4", CrowdMoment.CHANT, 15046531L),
        CrowdSound("ch5", CrowdMoment.CHANT, 15046531L),
        CrowdSound("ch6", CrowdMoment.CHANT, 15046531L),
        CrowdSound("trial1", CrowdMoment.CHANT, 25051429L),
        CrowdSound("clap1", CrowdMoment.CLAP, 12042449L),
        CrowdSound("clap2", CrowdMoment.CLAP, 10031020L),
        CrowdSound("clap3", CrowdMoment.CLAP, 5041633L),
        CrowdSound("trial3", CrowdMoment.CLAP, 15046531L),
        CrowdSound("fin1", CrowdMoment.FINAL_WHISTLE, 6034286L),
        CrowdSound("fin2", CrowdMoment.FINAL_WHISTLE, 8045714L),
        CrowdSound("fin3", CrowdMoment.FINAL_WHISTLE, 8045714L),
        CrowdSound("dis1", CrowdMoment.DISAPPOINT, 12042449L),
        CrowdSound("dis2", CrowdMoment.DISAPPOINT, 10031020L),
        CrowdSound("dis3", CrowdMoment.DISAPPOINT, 12042449L)
    )

    fun sound(id: String): CrowdSound? = catalog.firstOrNull { it.id == id }

    fun of(moment: CrowdMoment): List<CrowdSound> = catalog.filter { it.moment == moment }

    /**
     * Finds the moments of a film. [levels] is the loudness of the film's own sound, 0..1, at
     * [SoundAnalysis.PEAKS_PER_SECOND] to a second. [motion] gives, for moments of the film, how much
     * the picture changed since the frame before, 0..1. The result is a guess, for the user to correct.
     */
    fun detect(levels: FloatArray, motion: List<Pair<Long, Float>>, durationUs: Long): List<MarkedMoment> {
        if (durationUs < 3_000_000) return emptyList()
        val smooth = smooth(levels, 12)
        val found = mutableListOf<MarkedMoment>()
        if (smooth.size >= 50) {
            val sorted = smooth.sorted()
            val median = sorted[sorted.size / 2]
            val high = sorted[(sorted.size * 99) / 100]
            val spread = high - median
            if (spread > 0.04f) {
                val peakLine = median + spread * 0.6f
                val loudLine = median + spread * 0.35f
                var i = 0
                while (i < smooth.size) {
                    if (smooth[i] < peakLine) { i++; continue }
                    var top = i
                    var end = i
                    while (end < smooth.size && smooth[end] >= loudLine) {
                        if (smooth[end] > smooth[top]) top = end
                        end++
                    }
                    var start = i
                    while (start > 0 && smooth[start - 1] >= loudLine) start--
                    val lengthUs = (end - start) * STEP_US
                    val atUs = start * STEP_US
                    if (lengthUs >= 2_500_000 && smooth[top] >= median + spread * 0.85f) {
                        found += MarkedMoment(atUs, CrowdMoment.GOAL)
                        val after = end * STEP_US
                        if (durationUs - after > 4_000_000) found += MarkedMoment(after, CrowdMoment.CELEBRATION)
                    } else {
                        found += MarkedMoment(atUs, CrowdMoment.NEAR_MISS)
                    }
                    val before = atUs - 4_000_000
                    if (before > 0 && rising(smooth, (before / STEP_US).toInt(), start, median)) {
                        found += MarkedMoment(before, CrowdMoment.BUILDUP)
                    }
                    i = max(end, i + 1)
                }
            }
        }
        // Quick play on the picture with no loud answer in the sound: an attack.
        if (motion.size >= 8) {
            val changes = motion.map { it.second }.sorted()
            val busy = max(changes[(changes.size * 80) / 100], 0.08f)
            var runStart = -1L
            for ((t, c) in motion + (Long.MAX_VALUE to 0f)) {
                if (c >= busy && runStart < 0) runStart = t
                if (c < busy && runStart >= 0) {
                    if (t != Long.MAX_VALUE && t - runStart >= 1_500_000) found += MarkedMoment(runStart, CrowdMoment.BUILDUP)
                    runStart = -1
                }
            }
        }
        return tidy(found, durationUs)
    }

    /** Sorts the moments and drops those closer than [MIN_GAP_US] to a stronger one before them. */
    fun tidy(moments: List<MarkedMoment>, durationUs: Long): List<MarkedMoment> {
        val kept = mutableListOf<MarkedMoment>()
        for (m in moments.filter { it.atUs in 0 until durationUs }.sortedBy { it.atUs }) {
            val last = kept.lastOrNull()
            if (last == null || m.atUs - last.atUs >= MIN_GAP_US) {
                kept += m
            } else if (strength(m.moment) > strength(last.moment)) {
                kept[kept.size - 1] = m.copy(atUs = min(m.atUs, last.atUs))
            }
        }
        return kept
    }

    /**
     * The stands sounds for a film of [durationUs] with these [moments]: a quiet roar under the whole
     * film when [withBed], and for each moment a sound of its kind until the next moment. [seed]
     * changes which recording of a kind is picked, so placing again gives other sounds.
     */
    fun plan(moments: List<MarkedMoment>, durationUs: Long, withBed: Boolean = true, seed: Int = 0): List<CrowdPlacement> {
        if (durationUs < 1_000_000) return emptyList()
        val out = mutableListOf<CrowdPlacement>()
        if (withBed) {
            val beds = listOf("amb4", "amb3", "amb1").mapNotNull { sound(it) }
            var at = 0L
            var n = seed
            while (at < durationUs - 500_000) {
                val s = beds[Math.floorMod(n++, beds.size)]
                val length = min(s.durationUs, durationUs - at)
                out += CrowdPlacement(s.id, at, length, BED_VOLUME, if (at == 0L) 800_000 else 400_000, 600_000, bed = true)
                at += length - 400_000
            }
        }
        val used = mutableMapOf<CrowdMoment, Int>()
        val sorted = moments.sortedBy { it.atUs }
        for ((index, m) in sorted.withIndex()) {
            if (m.moment == CrowdMoment.AMBIENCE) continue
            val choices = of(m.moment)
            if (choices.isEmpty()) continue
            val pick = choices[Math.floorMod(seed + (used[m.moment] ?: 0), choices.size)]
            used[m.moment] = (used[m.moment] ?: 0) + 1
            val start = max(0L, m.atUs - lead(m.moment))
            val next = sorted.getOrNull(index + 1)?.atUs ?: durationUs
            val room = min(next + 800_000, durationUs) - start
            val length = min(pick.durationUs, room)
            if (length < 800_000) continue
            out += CrowdPlacement(
                soundId = pick.id,
                atUs = start,
                lengthUs = length,
                volumePercent = volume(m.moment),
                fadeInUs = if (m.moment == CrowdMoment.GOAL || m.moment == CrowdMoment.NEAR_MISS) 80_000 else 300_000,
                fadeOutUs = min(800_000L, length / 3),
            )
        }
        return out
    }

    private fun lead(moment: CrowdMoment): Long = when (moment) {
        CrowdMoment.GOAL, CrowdMoment.NEAR_MISS, CrowdMoment.SAVE -> 200_000
        else -> 0
    }

    private fun volume(moment: CrowdMoment): Int = when (moment) {
        CrowdMoment.GOAL, CrowdMoment.CELEBRATION, CrowdMoment.FINAL_WHISTLE -> 100
        CrowdMoment.TENSION, CrowdMoment.DISAPPOINT -> 70
        else -> 85
    }

    private fun strength(moment: CrowdMoment): Int = when (moment) {
        CrowdMoment.GOAL -> 5
        CrowdMoment.FINAL_WHISTLE -> 4
        CrowdMoment.NEAR_MISS, CrowdMoment.SAVE -> 3
        CrowdMoment.CELEBRATION, CrowdMoment.FOUL, CrowdMoment.PROTEST -> 2
        CrowdMoment.BUILDUP -> 1
        else -> 0
    }

    private fun rising(levels: FloatArray, from: Int, to: Int, median: Float): Boolean {
        if (to - from < 10) return false
        val a = levels.slice(from until from + (to - from) / 3).average()
        val b = levels.slice(to - (to - from) / 3 until to).average()
        return b > a * 1.25 && b > median
    }

    private fun smooth(levels: FloatArray, window: Int): FloatArray {
        if (levels.isEmpty()) return levels
        val out = FloatArray(levels.size)
        var sum = 0.0
        for (i in levels.indices) {
            sum += levels[i]
            if (i >= window) sum -= levels[i - window]
            out[i] = (sum / min(i + 1, window)).toFloat()
        }
        return out
    }
}
