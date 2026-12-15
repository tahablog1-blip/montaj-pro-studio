package com.montajpro.core.tracking

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class Sight {
    /** The detector saw the player in this frame. */
    SEEN,

    /** Hidden or missed: the place is a guess from where he was heading. */
    GUESSED,

    /** Missing for too long to guess any more. */
    LOST,
}

/**
 * [doubtful] marks a moment worth a second look: the player was hard to see, or a team mate in the
 * same colours was close enough to be taken for him.
 */
data class TrackStep(val box: TrackBox, val sight: Sight, val confidence: Float, val doubtful: Boolean = false)

/**
 * Follows one chosen player from frame to frame. The people around him are followed as well, so that
 * when two cross, the one passing by is not mistaken for him.
 *
 * The idea of letting weak detections continue a track, but never start one, is ByteTrack's.
 */
class PlayerTracker(
    first: Detection,
    private val frameWidth: Int,
    private val frameHeight: Int,
    /** The kits on the pitch: nobody in another team's kit is ever taken for him. */
    private val kits: Kits? = null,
) {

    private class Person(var box: TrackBox, var look: Appearance?) {
        /** Pixels a second, with the camera's own movement taken out. */
        var vx = 0f
        var vy = 0f
        var unseen = 0f

        /** How many frames he has been seen in. */
        var sightings = 1

        /** Where he was seen lately, in places that do not move with the camera. */
        private val past = ArrayDeque<FloatArray>()
        private var clock = 0f
        private var cameraX = 0f
        private var cameraY = 0f

        init {
            remember()
        }

        fun predict(dt: Float, shiftX: Float, shiftY: Float) {
            clock += dt
            cameraX += shiftX
            cameraY += shiftY
            box = box.movedBy(shiftX + vx * dt, shiftY + vy * dt)
            if (unseen > 0f) {
                // A guess that goes on is trusted less and less to keep its speed.
                val keep = COASTING_KEEPS.pow(dt)
                vx *= keep
                vy *= keep
            }
        }

        /** Notes where he is now and takes his speed from the last half second or so. */
        fun remember() {
            past.addLast(floatArrayOf(clock, box.cx - cameraX, box.bottom - cameraY))
            while (past.size > 2 && clock - past.first()[0] > MEMORY) past.removeFirst()
            val from = past.first()
            val span = clock - from[0]
            if (span < 0.12f) return
            val to = past.last()
            val limit = max(box.height, 8f) * MAX_SPEED
            // A short history says little: its speed is taken only in part.
            val weight = min(1f, span / 0.4f)
            vx = (vx * (1 - weight) + (to[1] - from[1]) / span * weight).coerceIn(-limit, limit)
            vy = (vy * (1 - weight) + (to[2] - from[2]) / span * weight).coerceIn(-limit, limit)
        }

        /** After being hidden, what was before says nothing about the way he went meanwhile. */
        fun forgetPast() {
            past.clear()
        }
    }

    private val target = Person(first.box, first.look)

    /** What the player looked like when he was chosen; guards against slowly drifting onto another. */
    private val original = first.look
    private var others = ArrayList<Person>()
    private var confidence = first.score

    val box: TrackBox get() = target.box

    /** Where to look for the player in the next frame, already moved by the camera. */
    fun region(shiftX: Float = 0f, shiftY: Float = 0f): Region {
        val ahead = target.box.movedBy(shiftX, shiftY)
        val side = max(ahead.height * 4f, MIN_REGION * min(frameWidth, frameHeight)) * (1f + min(target.unseen, 1f))
        return Region.around(ahead.cx, ahead.cy, side, frameWidth, frameHeight)
    }

    /**
     * Takes in the next frame, [dt] seconds after the last: how far the camera moved the picture, and
     * who was seen in [looked].
     */
    fun step(dt: Float, shiftX: Float, shiftY: Float, found: List<Detection>, looked: Region): TrackStep {
        target.predict(dt, shiftX, shiftY)
        others.forEach { it.predict(dt, shiftX, shiftY) }

        val people = listOf(target) + others
        val matched = arrayOfNulls<Detection>(people.size)
        val taken = BooleanArray(found.size)
        // Sure sightings are shared out first; faint ones only keep going those left without any.
        assign(people, found, matched, taken, faint = false)
        assign(people, found, matched, taken, faint = true)

        val crowded = others.any { it.box.overlap(target.box) > 0.2f }
        val seen = matched[0]
        val rival = rivalNear(seen, found)
        if (seen != null) {
            confidence = trust(seen, crowded)
            accept(target, seen, learnLook = !crowded && seen.score >= SURE)
        } else {
            target.unseen += dt
            confidence *= 0.5f.pow(dt * 2)
        }

        for (i in 1 until people.size) {
            val person = people[i]
            val detection = matched[i]
            if (detection != null) {
                accept(person, detection, learnLook = detection.score >= SURE)
            } else if (looked.holds(person.box)) {
                person.unseen += dt
            }
        }
        others = ArrayList(
            others.filter {
                it.unseen < FORGET_OTHERS && onScreen(it.box) &&
                    (seen == null || it.box.overlap(target.box) < SAME_PERSON)
            },
        )
        found.forEachIndexed { d, detection ->
            // A faint box, a second one on the player himself, or one round him and a neighbour
            // together is not a new person: it would go on to take his place.
            if (!taken[d] && detection.score >= SURE && !aroundTarget(detection.box) && others.size < MAX_OTHERS) {
                others.add(Person(detection.box, detection.look))
            }
        }

        val sight = when {
            seen != null -> Sight.SEEN
            target.unseen > PATIENCE || !onScreen(target.box) -> Sight.LOST
            else -> Sight.GUESSED
        }
        val doubtful = rival || confidence < DOUBTFUL || (seen == null && target.unseen > SHORT_GAP)
        return TrackStep(target.box, sight, confidence.coerceIn(0f, 1f), doubtful)
    }

    /**
     * Puts the player where his own pixels were found while the detector missed him. He still counts
     * as unseen, so that a match that wanders cannot keep a lost player going for long.
     */
    fun nudge(box: TrackBox) {
        target.box = TrackBox(box.cx, box.cy, target.box.width, target.box.height)
        target.remember()
    }

    private fun aroundTarget(box: TrackBox): Boolean =
        box.overlap(target.box) >= NEW_PERSON_OVERLAP || target.box.inside(box) > 0.6f || box.inside(target.box) > 0.6f

    /** Whether someone dressed like the player stands close enough to be mistaken for him. */
    private fun rivalNear(seen: Detection?, found: List<Detection>): Boolean {
        val mine = original ?: return false
        val box = seen?.box ?: target.box
        fun close(other: TrackBox): Boolean =
            abs(other.cx - box.cx) < box.height * RIVAL_ACROSS && abs(other.cy - box.cy) < box.height * RIVAL_DOWN &&
                other.overlap(box) < SAME_PERSON
        fun alike(look: Appearance?): Boolean = look != null && mine.similarity(look) > SAME_KIT
        return found.any { it !== seen && it.score >= SURE && close(it.box) && alike(it.look) } ||
            others.any { it.sightings >= CONFIRMED && close(it.box) && alike(it.look) }
    }

    /** Pairs followed people with seen ones, cheapest first, each used once. */
    private fun assign(
        people: List<Person>,
        found: List<Detection>,
        matched: Array<Detection?>,
        taken: BooleanArray,
        faint: Boolean,
    ) {
        val pairs = ArrayList<Triple<Float, Int, Int>>()
        for ((p, person) in people.withIndex()) {
            if (matched[p] != null) continue
            for ((d, detection) in found.withIndex()) {
                if (taken[d] || (detection.score >= SURE) == faint) continue
                val cost = cost(person, detection, isTarget = p == 0, faint = faint) ?: continue
                pairs.add(Triple(cost, p, d))
            }
        }
        pairs.sortBy { it.first }
        for ((_, p, d) in pairs) {
            if (matched[p] == null && !taken[d]) {
                matched[p] = found[d]
                taken[d] = true
            }
        }
    }

    /** What it costs to call [seen] the same person, or null if it cannot be. */
    private fun cost(person: Person, seen: Detection, isTarget: Boolean, faint: Boolean): Float? {
        if (isTarget && kits != null && !kits.fits(seen.look)) return null
        val tall = max(person.box.height, 8f)
        val hidden = partly(person.box, seen.box)
        // Part of a player is placed by the end of him that shows, not by the middle of what shows.
        val dy = if (hidden) {
            min(abs(seen.box.top - person.box.top), abs(seen.box.bottom - person.box.bottom))
        } else {
            seen.box.cy - person.box.cy
        }
        val away = hypot(seen.box.cx - person.box.cx, dy) / tall
        // Someone unseen for a while may be further from the guess.
        val gate = (if (faint) FAINT_GATE else GATE) + GATE_GROWTH * min(person.unseen, 1f)
        if (away > gate) return null
        val size = abs(ln(max(seen.box.height, 1f) / tall))
        if (!hidden && size > MAX_SIZE_STEP + 0.3f * min(person.unseen, 1f)) return null
        var cost = away / gate + (if (hidden) 0.3f else size) + 0.6f * (1f - person.box.overlap(seen.box))
        val look = seen.look
        val known = person.look
        if (look != null && known != null) {
            val alike = known.similarity(look)
            if (isTarget) {
                val first = original?.similarity(look) ?: alike
                // The longer he has been gone, the more he must look like himself to be taken back.
                val needed = if (person.unseen > SHORT_GAP || faint) SAME_AGAIN else DIFFERENT_CLOTHES
                if (max(alike, first) < needed) return null
                cost += 2.5f * (1f - (alike + first) / 2)
            } else {
                cost += 2f * (1f - alike)
            }
        }
        // The chosen player is settled first when two fit equally well.
        // Someone only just noticed gives way to the player the user chose.
        return when {
            isTarget -> cost - 0.05f
            person.sightings < CONFIRMED -> cost + NEWCOMER
            else -> cost
        }
    }

    /** Whether [seen] looks like what shows of a player partly behind something. */
    private fun partly(whole: TrackBox, seen: TrackBox): Boolean =
        seen.height < whole.height * 0.85f && seen.height > whole.height * 0.4f && seen.inside(whole) > 0.75f

    private fun trust(seen: Detection, crowded: Boolean): Float {
        val look = seen.look
        val known = target.look
        val alike = if (look != null && known != null) known.similarity(look) else 0.7f
        val base = (0.35f + 0.65f * min(seen.score / 0.7f, 1f)) * (0.3f + 0.7f * alike)
        return if (crowded) base * 0.6f else base
    }

    private fun accept(person: Person, seen: Detection, learnLook: Boolean) {
        val hidden = partly(person.box, seen.box)
        val returned = person.unseen > SHORT_GAP
        person.box = if (hidden) {
            // Keep his size, held to whichever end of him is still in sight.
            val height = person.box.height
            val byHead = abs(seen.box.top - person.box.top) < abs(seen.box.bottom - person.box.bottom)
            val cy = if (byHead) seen.box.top + height / 2 else seen.box.bottom - height / 2
            TrackBox(seen.box.cx, cy, person.box.width, height)
        } else {
            seen.box
        }
        person.unseen = 0f
        person.sightings++
        if (returned) person.forgetPast()
        person.remember()
        val look = seen.look
        if (look != null && !hidden && (person.look == null || learnLook)) {
            person.look = person.look?.towards(look, 0.1f) ?: look
        }
    }

    private fun onScreen(box: TrackBox): Boolean =
        box.cx > 0f && box.cx < frameWidth && box.cy > 0f && box.cy < frameHeight

    private fun Region.holds(box: TrackBox): Boolean =
        box.cx > left && box.cx < left + width && box.cy > top && box.cy < top + height

    companion object {
        /** How long a hidden player is waited for, in seconds. */
        const val PATIENCE = 1.2f

        /** A detection at least this sure may start a person and teach his colours. */
        const val SURE = 0.45f

        /** The weakest detection worth asking the detector for. */
        const val FAINT = 0.15f

        private const val FORGET_OTHERS = 0.6f

        /** Boxes that share this much are the same person seen twice. */
        private const val SAME_PERSON = 0.5f
        private const val NEW_PERSON_OVERLAP = 0.3f
        private const val CONFIRMED = 3
        private const val NEWCOMER = 0.8f

        /** Under this the place is worth checking by eye. */
        private const val DOUBTFUL = 0.55f

        /** How near, in body heights, and how alike a rival is. */
        private const val RIVAL_ACROSS = 0.6f
        private const val RIVAL_DOWN = 0.5f
        private const val SAME_KIT = 0.6f
        private const val MAX_OTHERS = 24

        /** The smallest part of the frame's short side that is looked at around the player. */
        private const val MIN_REGION = 0.3f

        /** How far, in the player's own height, he may be from the guess. */
        private const val GATE = 0.6f
        private const val FAINT_GATE = 0.35f
        private const val GATE_GROWTH = 1.2f
        private const val MAX_SIZE_STEP = 0.4f

        /** Faster than this many body heights a second is a jump, not a run. */
        private const val MAX_SPEED = 5f
        private const val MEMORY = 0.6f
        private const val COASTING_KEEPS = 0.6f
        private const val SHORT_GAP = 0.25f

        /** Below this likeness the colours are another person's, however well the place fits. */
        const val DIFFERENT_CLOTHES = 0.4f
        private const val SAME_AGAIN = 0.65f
    }
}

/** The player a finger at [x], [y] means: the box around it that is closest to it, or one very near. */
fun playerAt(found: List<Detection>, x: Float, y: Float): Detection? {
    val around = found.filter { it.box.contains(x, y) }
    if (around.isNotEmpty()) {
        // Of boxes inside one another the smaller is meant; otherwise the one whose middle is near.
        return around.minByOrNull { hypot(x - it.box.cx, y - it.box.cy) / max(it.box.height, 1f) }
    }
    return found
        .map { it to hypot(x - it.box.cx, y - it.box.cy) / max(it.box.height, 1f) }
        .filter { it.second < 0.8f }
        .minByOrNull { it.second }
        ?.first
}
