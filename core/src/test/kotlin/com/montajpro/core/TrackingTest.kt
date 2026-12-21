package com.montajpro.core

import com.montajpro.core.motion.Pose
import kotlinx.coroutines.runBlocking
import com.montajpro.core.tracking.PlayerSpotting
import com.montajpro.core.tracking.PlayerFollowing
import com.montajpro.core.tracking.FrameSource
import com.montajpro.core.tracking.FollowTarget
import com.montajpro.core.tracking.FollowOutcome
import com.montajpro.core.tracking.FollowRequest
import com.montajpro.core.tracking.LiveFollow
import com.montajpro.core.tracking.LensPicture
import com.montajpro.core.tracking.FilmPoint
import com.montajpro.core.render.RenderPlanner
import com.montajpro.core.model.DEFAULT_IMAGE_US
import com.montajpro.core.model.Project
import com.montajpro.core.export.FrameSize
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.TimelineEditor
import com.montajpro.core.tactics.GeometryKey
import com.montajpro.core.tactics.TacticGeometry
import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tracking.Appearance
import com.montajpro.core.tracking.CameraMotion
import com.montajpro.core.tracking.Detection
import com.montajpro.core.tracking.Follower
import com.montajpro.core.tracking.FrameMapping
import com.montajpro.core.tracking.PathPoint
import com.montajpro.core.tracking.Picture
import com.montajpro.core.tracking.Place
import com.montajpro.core.tracking.PlayerDetector
import com.montajpro.core.tracking.Region
import com.montajpro.core.tracking.Sight
import com.montajpro.core.tracking.Thumb
import com.montajpro.core.tracking.TrackBinding
import com.montajpro.core.tracking.TrackBox
import com.montajpro.core.tracking.TrackEnd
import com.montajpro.core.tracking.TrackResult
import com.montajpro.core.tracking.TrackSample
import com.montajpro.core.tracking.TrackSmoothing
import com.montajpro.core.tracking.Yolox
import com.montajpro.core.tracking.YuvPicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln

private const val W = 640
private const val H = 360
private const val STEP_US = 80_000L
private const val WHITE = 0xEEEEEE
private const val RED = 0xC22A2A
private const val BLACK = 0x151515

/** A player of a made-up match: where his feet are on the pitch, in pixels, at a given frame. */
private class Actor(val shirt: Int, val shorts: Int, val feet: (Int) -> Pair<Float, Float>) {
    fun box(frame: Int, camera: Pair<Float, Float>): TrackBox {
        val (x, y) = feet(frame)
        return TrackBox(x + camera.first, y + camera.second - 30f, 24f, 60f)
    }
}

/** One frame: striped grass that moves with the camera, and the players on it, the later in front. */
private class Scene(
    private val actors: List<Actor>,
    private val frame: Int,
    private val camera: Pair<Float, Float>,
    private val pitch: Int = 0,
) : Picture {
    override val width = W
    override val height = H
    private val boxes = actors.map { it.box(frame, camera) }

    override fun rgb(x: Int, y: Int): Int {
        for (i in actors.indices.reversed()) {
            val box = boxes[i]
            if (box.contains(x + 0.5f, y + 0.5f)) {
                return if (y + 0.5f < box.cy) actors[i].shirt else actors[i].shorts
            }
        }
        val wx = Math.floorDiv((x - camera.first).toInt(), 20)
        val wy = Math.floorDiv((y - camera.second).toInt(), 20)
        val noise = ((wx * 73856093) xor (wy * 19349663) xor (pitch * 83492791)).ushr(7) and 63
        // A second pitch is far darker, as another shot would be.
        return if (pitch == 0) ((40 + noise) shl 16) or ((130 + noise) shl 8) or 40 else (noise shl 16) or (noise shl 8) or noise
    }
}

/** Sees every actor whose middle is in the region, unless told otherwise for a frame. */
private class Film(
    val actors: List<Actor>,
    val camera: (Int) -> Pair<Float, Float> = { 0f to 0f },
    val cutAt: Int = Int.MAX_VALUE,
    val report: (frame: Int, actor: Int, box: TrackBox) -> List<TrackBox> = { _, _, box -> listOf(box) },
) {
    private var current = 0

    fun picture(frame: Int): Picture {
        current = frame
        return Scene(actors, frame, camera(frame), if (frame >= cutAt) 1 else 0)
    }

    val detector = PlayerDetector { picture, region ->
        actors.indices.flatMap { i ->
            report(current, i, actors[i].box(current, camera(current)))
                .filter { inRegion(it, region) && it.cx > 0 && it.cx < picture.width }
                .map { Detection(it, 0.9f) }
        }
    }

    private fun inRegion(box: TrackBox, region: Region) =
        box.cx >= region.left && box.cx <= region.left + region.width &&
            box.cy >= region.top && box.cy <= region.top + region.height

    /** Taps the actor in the first frame and follows him to [frames]. */
    fun follow(actor: Int, frames: Int): Pair<TrackResult, Follower> {
        val first = picture(0)
        val box = actors[actor].box(0, camera(0))
        val chosen = Follower.find(detector, first, box.cx / W, box.cy / H)
        assertNotNull("the tapped player should be found", chosen)
        val follower = Follower.start(detector, 0, first, chosen!!)
        for (frame in 1..frames) {
            if (!follower.next(frame * STEP_US, picture(frame))) break
        }
        return follower.finish() to follower
    }

    /** How far, in pixels, the sample is from the actor's true place. */
    fun error(actor: Int, sample: TrackSample): Float {
        val frame = (sample.timeUs / STEP_US).toInt()
        val truth = actors[actor].box(frame, camera(frame))
        return maxOf(abs(sample.cx * W - truth.cx), abs(sample.cy * H - truth.cy))
    }
}

class TrackingTest {
    @Test
    fun readsAPersonOutOfTheModelsAnswer() {
        val output = FloatArray(Yolox.rows() * 85)
        // The cell 10, 6 of the finest grid (8 pixels), a box 40 by 80 in the model's picture.
        val row = (6 * 52 + 10) * 85
        output[row] = 0.5f
        output[row + 1] = 0.5f
        output[row + 2] = ln(40f / 8)
        output[row + 3] = ln(80f / 8)
        output[row + 4] = 0.9f
        output[row + 5] = 0.8f
        // A ball in another cell is of no interest.
        val other = (20 * 52 + 20) * 85
        output[other + 4] = 0.9f
        output[other + 5 + 32] = 0.9f
        // The region is 832 wide at 100, 50: two of its pixels for each of the model's.
        val found = Yolox.people(output, Region(100f, 50f, 832f, 832f))
        assertEquals(1, found.size)
        val box = found[0].box
        assertEquals(100f + 84f * 2, box.cx, 0.1f)
        assertEquals(50f + 52f * 2, box.cy, 0.1f)
        assertEquals(80f, box.width, 0.1f)
        assertEquals(160f, box.height, 0.1f)
        assertEquals(0.72f, found[0].score, 0.001f)
    }

    @Test
    fun coloursTellTeamsApart() {
        val actors = listOf(
            Actor(WHITE, WHITE) { 100f to 200f },
            Actor(WHITE, WHITE) { 200f to 200f },
            Actor(RED, BLACK) { 300f to 200f },
        )
        val picture = Scene(actors, 0, 0f to 0f)
        val looks = actors.map { Appearance.of(picture, it.box(0, 0f to 0f))!! }
        assertTrue(looks[0].similarity(looks[1]) > 0.9f)
        assertTrue(looks[0].similarity(looks[2]) < 0.4f)
    }

    @Test
    fun findsHowTheCameraMovedAndNoticesACut() {
        val first = Thumb.of(Scene(emptyList(), 0, 0f to 0f))
        val moved = Thumb.of(Scene(emptyList(), 1, 17f to -7f))
        val shift = CameraMotion.between(first, moved)
        assertEquals(17f / W, shift.dx, 0.004f)
        assertEquals(-7f / H, shift.dy, 0.008f)
        assertTrue(!CameraMotion.isCut(first, moved, shift))
        val elsewhere = Thumb.of(Scene(emptyList(), 2, 0f to 0f, pitch = 1))
        assertTrue(CameraMotion.isCut(first, elsewhere, CameraMotion.between(first, elsewhere)))
    }

    @Test
    fun followsARunningPlayerWhileTheCameraPans() {
        val film = Film(
            listOf(Actor(WHITE, WHITE) { f -> (120f + 3f * f) to 220f }, Actor(RED, BLACK) { _ -> 300f to 150f }),
            camera = { f -> 6f * f to 0f },
        )
        val (result, _) = film.follow(0, 30)
        assertEquals(TrackEnd.REACHED, result.end)
        assertEquals(31, result.samples.size)
        assertTrue(result.samples.all { it.sight == Sight.SEEN && film.error(0, it) < 4f })
        // The camera's movement was measured on the way.
        assertEquals(6f * 30 / W, result.samples.last().cameraX, 0.03f)
    }

    @Test
    fun staysOnHisManWhenAnOpponentCrosses() {
        val film = Film(
            listOf(
                Actor(WHITE, WHITE) { f -> (150f + 8f * f) to 200f },
                Actor(RED, BLACK) { f -> (390f - 8f * f) to 204f },
            ),
        )
        val (result, _) = film.follow(0, 30)
        assertEquals(TrackEnd.REACHED, result.end)
        assertTrue(film.error(0, result.samples.last()) < 4f)
    }

    @Test
    fun marksTheMomentATeamMateCouldBeTakenForHim() {
        val film = Film(
            listOf(
                Actor(WHITE, WHITE) { f -> (150f + 8f * f) to 200f },
                Actor(WHITE, WHITE) { f -> (390f - 8f * f) to 212f },
            ),
        )
        val (result, _) = film.follow(0, 30)
        // They pass each other at the fifteenth frame.
        val doubts = result.doubts()
        assertTrue("expected the crossing to be marked, got $doubts", doubts.any { 15 * STEP_US in it.first - STEP_US..it.last + STEP_US })
        assertTrue("the first frames are in no doubt", doubts.none { 0L in it })
    }

    @Test
    fun aBoxRoundTwoPlayersDoesNotTakeHisPlace() {
        val film = Film(
            listOf(Actor(WHITE, WHITE) { f -> (150f + 5f * f) to 200f }),
            // For two frames the detector draws one tall wide box round him and something beside him.
            report = { frame, _, box ->
                if (frame in 8..9) listOf(TrackBox(box.cx + 10f, box.cy + 20f, 48f, 108f)) else listOf(box)
            },
        )
        val (result, _) = film.follow(0, 30)
        assertEquals(TrackEnd.REACHED, result.end)
        assertTrue(result.samples.filter { it.timeUs > 12 * STEP_US }.all { it.sight == Sight.SEEN && film.error(0, it) < 4f })
    }

    @Test
    fun givesUpOnAPlayerWhoStaysHiddenAndDropsTheGuesses() {
        val film = Film(
            listOf(Actor(WHITE, WHITE) { f -> (150f + 3f * f) to 200f }),
            report = { frame, _, box -> if (frame < 10) listOf(box) else emptyList() },
        )
        val (result, _) = film.follow(0, 60)
        assertEquals(TrackEnd.LOST, result.end)
        assertEquals(9 * STEP_US, result.samples.last().timeUs)
    }

    @Test
    fun saysWhenHeLeftThePicture() {
        val film = Film(listOf(Actor(WHITE, WHITE) { f -> (560f + 9f * f) to 200f }))
        val (result, _) = film.follow(0, 60)
        assertEquals(TrackEnd.LEFT, result.end)
        assertTrue(result.samples.last().cx > 0.95f)
    }

    @Test
    fun stopsWhereTheShotChanges() {
        val film = Film(listOf(Actor(WHITE, WHITE) { _ -> 300f to 200f }), cutAt = 12)
        val (result, _) = film.follow(0, 30)
        assertEquals(TrackEnd.CUT, result.end)
        assertEquals(11 * STEP_US, result.samples.last().timeUs)
    }

    @Test
    fun smoothingTakesOutTheShakeAndKeepsThePath() {
        val samples = (0..40).map { i ->
            val shake = if (i % 2 == 0) 0.006f else -0.006f
            TrackSample(i * STEP_US, 0.2f + 0.01f * i + shake, 0.5f + shake, 0.04f, 0.2f, Sight.SEEN, 1f)
        }
        val smooth = TrackSmoothing.smooth(samples)
        for (i in 5..35) {
            assertEquals(0.2f + 0.01f * i, smooth[i].cx, 0.0025f)
            assertEquals(0.5f, smooth[i].cy, 0.0025f)
        }
        assertEquals(samples.first().cx, smooth.first().cx, 0.0001f)
        assertEquals(samples.last().cx, smooth.last().cx, 0.0001f)
    }

    @Test
    fun mapsPlacesBetweenTheSourceAndTheFilmBothWays() {
        // A wide video fitted into a tall film leaves bands above and below.
        val fitted = FrameMapping(1920, 1080, 1080, 1920)
        val corner = fitted.toFilm(Place(0f, 0f))
        assertEquals(0f, corner.x, 0.001f)
        assertEquals(0.5f - 607.5f / 1920 / 2, corner.y, 0.001f)
        // Filling it instead cuts the sides off.
        val filled = FrameMapping(1920, 1080, 1080, 1920, fill = true)
        assertTrue(filled.toFilm(Place(0f, 0f)).x < -1f)
        assertEquals(0f, filled.toFilm(Place(0f, 0f)).y, 0.001f)
        // A quarter turn clockwise puts the top left corner at the top right.
        val turned = FrameMapping(1920, 1080, 1080, 1920, rotationDegrees = 90)
        assertEquals(1f, turned.toFilm(Place(0f, 0f)).x, 0.001f)
        assertEquals(0f, turned.toFilm(Place(0f, 0f)).y, 0.001f)

        val pose = Pose(dx = 0.1f, dy = -0.05f, scale = 1.4f, rotationDegrees = 20f)
        for (rotation in listOf(0, 90, 180, 270)) {
            for (mirrored in listOf(false, true)) {
                for (fill in listOf(false, true)) {
                    val mapping = FrameMapping(1280, 720, 1080, 1080, mirrored, rotation, fill)
                    val back = mapping.toSource(mapping.toFilm(Place(0.3f, 0.8f), pose), pose)
                    assertEquals(0.3f, back.x, 0.001f)
                    assertEquals(0.8f, back.y, 0.001f)
                }
            }
        }
    }

    @Test
    fun theLensPictureLiesOnTheFilmJustAsThePlayersFoundOnIt() {
        // Three corners are enough, however the picture is turned, mirrored, grown or moved.
        val pose = Pose(dx = 0.1f, dy = -0.05f, scale = 1.4f, rotationDegrees = 20f)
        for (rotation in listOf(0, 90, 180, 270)) {
            for (mirrored in listOf(false, true)) {
                for (fill in listOf(false, true)) {
                    val mapping = FrameMapping(1280, 720, 1080, 1080, mirrored, rotation, fill)
                    val lens = LensPicture(
                        1, 1, IntArray(1),
                        mapping.toFilm(Place(0f, 0f), pose), mapping.toFilm(Place(1f, 0f), pose),
                        mapping.toFilm(Place(0f, 1f), pose),
                    )
                    for ((x, y) in listOf(0.3f to 0.8f, 0.9f to 0.1f, 0.5f to 0.5f)) {
                        val want = mapping.toFilm(Place(x, y), pose)
                        val got = lens.onFilm(x, y)
                        assertEquals(want.x, got.x, 0.001f)
                        assertEquals(want.y, got.y, 0.001f)
                    }
                }
            }
        }
    }

    @Test
    fun aToolWaitingForATouchGetsTheFrameForItsLensAlone() = runBlocking {
        val film = runner()
        val target = target(matchProject(editor()), 8 * STEP_US)
        val picture = PlayerSpotting.picture(source(film), target)!!
        val spotted = ArrayList<LensPicture>()
        PlayerSpotting.spot(film.detector, source(film), target) { spotted.add(it) }
        assertEquals(spotted.single().origin, picture.origin)
        assertTrue(picture.pixels.contentEquals(spotted.single().pixels))
        assertEquals(null, PlayerSpotting.picture(FrameSource { _, _, _, _ -> }, target))
    }

    @Test
    fun theLensGetsTheFrameBeforeThePlayersOnItAreFound() = runBlocking {
        val film = runner()
        val events = ArrayList<String>()
        var lens: LensPicture? = null
        val detector = PlayerDetector { picture, region ->
            events.add("look")
            film.detector.detect(picture, region)
        }
        val found = PlayerSpotting.spot(detector, source(film), target(matchProject(editor()), 8 * STEP_US)) {
            events.add("picture")
            lens = it
        }!!
        assertEquals("picture", events.first())
        val picture = lens!!
        assertTrue(picture.width <= LensPicture.LONGEST && picture.height <= LensPicture.LONGEST)
        // The runner's feet are where the lens shows them, and in his own colour.
        val feet = found.first { !it.ball }.feet
        val frame = film.picture(8)
        val fx = ((100f + 3f * 8) / W * picture.width).toInt()
        val fy = (215f / H * picture.height).toInt()
        assertEquals(frame.rgb((100 + 3 * 8), 215), picture.pixels[fy * picture.width + fx] and 0xFFFFFF)
        assertEquals(0xFF, picture.pixels[0] ushr 24)
        val onFilm = picture.onFilm((100f + 3f * 8) / W, 220f / H)
        assertEquals(feet.x, onFilm.x, 0.02f)
        assertEquals(feet.y, onFilm.y, 0.03f)
    }

    private fun walk(from: Int, to: Int): List<PathPoint> = (from..to).map { i ->
        val x = 0.2f + 0.01f * i
        PathPoint(i * STEP_US, Place(x, 0.4f), Place(x, 0.6f))
    }

    @Test
    fun aRingGoesUnderHisFeetAndAStraightRunNeedsFewKeys() {
        val ring = TacticSpec(TacticKind.CIRCLE, listOf(0.5f, 0.5f))
        val path = walk(0, 30)
        val bound = TrackBinding.bind(ring, path, TrackBinding.boundPoints(ring, 0, path.first()))
        assertEquals(2, bound.keys.size)
        val middle = TacticGeometry.pointsAt(bound, 15 * STEP_US)
        assertEquals(0.35f, middle[0], 0.002f)
        assertEquals(0.6f, middle[1], 0.002f)
        // After the path ends the ring stays where it was left.
        assertEquals(0.5f, TacticGeometry.pointsAt(bound, 100 * STEP_US)[0], 0.002f)
    }

    @Test
    fun anArrowKeepsItsPlaceBesideHimAndACardPointsAtHisHead() {
        val arrow = TacticSpec(TacticKind.ARROW, listOf(0.25f, 0.55f, 0.45f, 0.35f))
        val path = walk(0, 20)
        val bound = TrackBinding.bind(arrow, path, TrackBinding.boundPoints(arrow, 0, path.first()))
        val end = TacticGeometry.pointsAt(bound, 20 * STEP_US)
        listOf(0.45f, 0.55f, 0.65f, 0.35f).forEachIndexed { i, expected -> assertEquals(expected, end[i], 0.003f) }

        val tag = TacticSpec(TacticKind.TAG, listOf(0.9f, 0.9f))
        val tagged = TrackBinding.bind(tag, path, listOf(0))
        assertEquals(0.4f, TacticGeometry.pointsAt(tagged, 10 * STEP_US)[1], 0.002f)
    }

    @Test
    fun aLineGivesEachCornerItsOwnPlayerAndRedoingKeepsWhatCameBefore() {
        val line = TacticSpec(TacticKind.LINE, listOf(0.2f, 0.6f, 0.8f, 0.7f))
        val first = walk(0, 20)
        val corner = TrackBinding.boundPoints(line, 0, first.first())
        assertEquals(listOf(0), corner)
        val one = TrackBinding.bind(line, first, corner)
        // The other corner has its own man, who stands still elsewhere.
        val second = (0..20).map { PathPoint(it * STEP_US, Place(0.7f, 0.5f), Place(0.7f, 0.75f)) }
        val two = TrackBinding.bind(one, second, TrackBinding.boundPoints(one, 0, second.first()))
        val at = TacticGeometry.pointsAt(two, 10 * STEP_US)
        listOf(0.3f, 0.6f, 0.7f, 0.75f).forEachIndexed { i, expected -> assertEquals(expected, at[i], 0.003f) }

        // Following again from the middle changes only what comes after.
        val again = (10..20).map { PathPoint(it * STEP_US, Place(0.1f, 0.1f), Place(0.1f, 0.2f)) }
        val redone = TrackBinding.bind(two, again, listOf(0))
        assertEquals(0.25f, TacticGeometry.pointsAt(redone, 5 * STEP_US)[0], 0.003f)
        assertEquals(0.1f, TacticGeometry.pointsAt(redone, 15 * STEP_US)[0], 0.003f)
        assertEquals(0.7f, TacticGeometry.pointsAt(redone, 15 * STEP_US)[2], 0.003f)
        assertTrue(redone.keys.zipWithNext().all { (a: GeometryKey, b: GeometryKey) -> b.atUs > a.atUs })
    }

    /** A project whose one clip is the made-up match, shown as it is. */
    private fun matchProject(e: TimelineEditor) =
        e.appendToMain(Project("p", "match"), listOf(video("m", 10, W, H))).ok()

    private fun source(film: Film) = FrameSource { from, to, _, onFrame ->
        var time = from
        while (time <= to && onFrame(time, film.picture((time / STEP_US).toInt()))) time += STEP_US
    }

    private fun target(project: Project, atUs: Long) =
        FollowTarget.at(RenderPlanner.plan(project)!!, FrameSize(W, H), atUs)!!

    private fun runner() = Film(listOf(Actor(WHITE, WHITE) { f -> (100f + 3f * f) to 220f }))

    /** Where the middle of the runner is on the film at a frame. */
    private fun tapOn(frame: Int) = Place((100f + 3f * frame) / W, (220f - 30f) / H)

    @Test
    fun followingFromATapGivesPlacesOnTheFilm() = runBlocking {
        val film = runner()
        val progress = ArrayList<Float>()
        val outcome = PlayerFollowing.follow(
            film.detector, source(film), target(matchProject(editor()), 8 * STEP_US), tapOn(8),
            onProgress = { progress.add(it) },
        )
        val followed = outcome as FollowOutcome.Followed
        assertEquals(STEP_US, followed.stepUs)
        assertEquals(8 * STEP_US, followed.points.first().filmUs)
        assertTrue(followed.points.size > 40)
        for (point in followed.points) {
            val frame = (point.filmUs / STEP_US).toInt()
            assertEquals((100f + 3f * frame) / W, point.feet.x, 0.01f)
            assertEquals(220f / H, point.feet.y, 0.012f)
            assertEquals(160f / H, point.head.y, 0.012f)
        }
        assertTrue(progress.isNotEmpty() && progress.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun followingShowsWhereHeIsAsItGoes() = runBlocking {
        val film = runner()
        val live = ArrayList<LiveFollow>()
        val target = target(matchProject(editor()), 8 * STEP_US)
        PlayerFollowing.followMany(
            film.detector, source(film), target, listOf(FollowRequest(tapOn(8))), onLive = { live.add(it) },
        )
        assertTrue("only ${live.size} live places", live.size > 40)
        assertTrue(live.zipWithNext().all { (a, b) -> b.filmUs > a.filmUs })
        for (now in live) {
            val place = now.places.single()!!
            val frame = (now.filmUs / STEP_US).toInt()
            // Not smoothed yet, but on him.
            assertEquals((100f + 3f * frame) / W, place.feet.x, 0.02f)
            assertEquals(220f / H, place.feet.y, 0.02f)
        }
    }

    @Test
    fun followingSaysWhenNobodyIsThereOrNothingCanBeRead() = runBlocking {
        val film = runner()
        val target = target(matchProject(editor()), 0)
        val empty = PlayerFollowing.follow(film.detector, source(film), target, Place(0.9f, 0.2f))
        assertEquals(FollowOutcome.NobodyThere, empty)
        val unreadable = PlayerFollowing.follow(film.detector, { _, _, _, _ -> }, target, tapOn(0))
        assertEquals(FollowOutcome.Unreadable, unreadable)
    }

    @Test
    fun stoppingKeepsWhatWasFollowed() = runBlocking {
        val film = runner()
        var frames = 0
        val outcome = PlayerFollowing.follow(
            film.detector, source(film), target(matchProject(editor()), 0), tapOn(0),
            stopRequested = { frames > 10 },
            onProgress = { frames++ },
        )
        val followed = outcome as FollowOutcome.Followed
        assertEquals(TrackEnd.STOPPED, followed.end)
        assertEquals(12, followed.points.size)
    }

    @Test
    fun videoAndPhotosUnderThePlayheadCanBeFollowed() {
        val e = editor()
        val project = e.appendToMain(Project("p", "t"), listOf(video("m", 4, W, H), image("still"))).ok()
        val plan = RenderPlanner.plan(project)!!
        val film = FrameSize(W, H)
        val inside = FollowTarget.at(plan, film, 1_000_000)!!
        assertEquals(1_000_000, inside.fromUs)
        assertEquals(4_000_000, inside.toUs)
        // A photo is followed through its own length, as a video whose picture never changes.
        val still = FollowTarget.at(plan, film, 4_500_000)!!
        assertEquals(500_000, still.fromUs)
        assertEquals(DEFAULT_IMAGE_US, still.toUs)
        assertEquals(4_500_000, still.filmUs(still.fromUs))
        assertEquals(null, FollowTarget.at(plan, film, project.durationUs + 1))
    }

    private fun points(fromUs: Long, count: Int) = (0 until count).map { i ->
        val x = 0.2f + 0.01f * i
        FilmPoint(fromUs + i * STEP_US, Place(x, 0.4f), Place(x, 0.6f))
    }

    @Test
    fun aFollowedElementLastsAsLongAsHeWasFollowed() {
        val e = editor()
        var project = e.addTactic(matchProject(e), TacticSpec(TacticKind.CIRCLE, listOf(0.5f, 0.5f)), 0, 4_000_000).ok()
        val id = project.tracks.last().clips.single().id

        // Pointed at him one second in: the ring keeps its beginning and waits where he will be found.
        project = e.followPlayer(project, id, points(1_000_000, 26), STEP_US, sizePermille = 90).ok()
        var clip = project.findClip(id)!!.second
        assertEquals(0L, clip.startUs)
        assertEquals(1_000_000 + 26 * STEP_US, clip.endUs)
        assertEquals(90, clip.tactic!!.sizePermille)
        assertEquals(0.5f, TacticGeometry.pointsAt(clip.tactic!!, 0)[0], 0.002f)
        assertEquals(0.3f, TacticGeometry.pointsAt(clip.tactic!!, 1_000_000 + 10 * STEP_US)[0], 0.003f)

        // Pointed at him again from the middle: the same element, ending where the new run ends.
        project = e.followPlayer(project, id, points(2_000_000, 5), STEP_US).ok()
        clip = project.findClip(id)!!.second
        assertEquals(0L, clip.startUs)
        assertEquals(2_000_000 + 5 * STEP_US, clip.endUs)
        assertEquals(0.3f, TacticGeometry.pointsAt(clip.tactic!!, 1_000_000 + 10 * STEP_US)[0], 0.003f)

        // Pointed at him long after it had ended: it stays, and a copy of it goes with him.
        val before = project.findClip(id)!!.second
        val result = e.followPlayer(project, id, points(6_000_000, 10), STEP_US) as EditResult.Success
        assertEquals(before, result.project.findClip(id)!!.second)
        val copy = result.project.findClip(result.selectedClipId!!)!!.second
        assertTrue(copy.id != id)
        assertEquals(90, copy.tactic!!.sizePermille)
        assertEquals(6_000_000L, copy.startUs)
        assertEquals(10 * STEP_US, copy.durationUs)
        assertEquals(0.25f, TacticGeometry.pointsAt(copy.tactic!!, 5 * STEP_US)[0], 0.003f)
    }

    @Test
    fun aStillElementMovesToWhereHeIsFollowedAndStaysInTheFilm() {
        val e = editor()
        var project = e.addTactic(matchProject(e), TacticSpec(TacticKind.CIRCLE, listOf(0.5f, 0.5f)), 0, 2_000_000).ok()
        val id = project.tracks.last().clips.single().id
        project = e.followPlayer(project, id, points(9_800_000, 10), STEP_US).ok()
        val clip = project.findClip(id)!!.second
        assertEquals(9_800_000L, clip.startUs)
        assertEquals(project.durationUs, clip.endUs)
    }

    @Test
    fun followingASecondManDoesNotStretchALine() {
        val e = editor()
        val line = TacticSpec(TacticKind.LINE, listOf(0.2f, 0.6f, 0.8f, 0.7f))
        var project = e.addTactic(matchProject(e), line, 0, 4_000_000).ok()
        val id = project.tracks.last().clips.single().id
        project = e.followPlayer(project, id, points(0, 20), STEP_US).ok()
        assertEquals(20 * STEP_US, project.findClip(id)!!.second.endUs)
        val other = (0 until 40).map { FilmPoint(it * STEP_US, Place(0.8f, 0.5f), Place(0.8f, 0.75f)) }
        project = e.followPlayer(project, id, other, STEP_US).ok()
        val clip = project.findClip(id)!!.second
        assertEquals(20 * STEP_US, clip.endUs)
        val at = TacticGeometry.pointsAt(clip.tactic!!, 10 * STEP_US)
        listOf(0.3f, 0.6f, 0.8f, 0.75f).forEachIndexed { i, expected -> assertEquals(expected, at[i], 0.003f) }
    }

    @Test
    fun theRingIsSizedForThePlayer() {
        // He is 72 of the film's 360 lines: 200 thousandths of its short side.
        assertEquals(150, TrackBinding.ringSize(points(0, 5), W, H))
        assertEquals(null, TrackBinding.ringSize(emptyList(), W, H))
    }

    @Test
    fun readsADecodedFrameTheWayItIsShown() {
        // Four by two as stored: bright at the left of the top row, dark elsewhere.
        val y = byteArrayOf(235.toByte(), 16, 16, 16, 16, 16, 16, 126)
        val u = byteArrayOf(128.toByte(), 128.toByte())
        val v = byteArrayOf(128.toByte(), 128.toByte())
        val upright = YuvPicture(4, 2, y, u, v)
        assertEquals(0xFFFFFF, upright.rgb(0, 0))
        assertEquals(0x000000, upright.rgb(1, 0))
        assertEquals(255, upright.luma(0, 0))

        // Turned a quarter clockwise it is two wide, and the stored top left is its top right.
        val turned = YuvPicture(4, 2, y, u, v, rotationDegrees = 90)
        assertEquals(2, turned.width)
        assertEquals(4, turned.height)
        assertEquals(0xFFFFFF, turned.rgb(1, 0))
        assertEquals(0x000000, turned.rgb(0, 0))
        assertEquals(0xFFFFFF, YuvPicture(4, 2, y, u, v, rotationDegrees = 180).rgb(3, 1))
        assertEquals(0xFFFFFF, YuvPicture(4, 2, y, u, v, rotationDegrees = 270).rgb(0, 3))

        // Pure red the television way (BT.709, limited range).
        val red = YuvPicture(2, 2, ByteArray(4) { 63 }, byteArrayOf(102), byteArrayOf(240.toByte())).rgb(1, 1)
        assertTrue("red was $red", (red shr 16) >= 252 && (red shr 8 and 0xFF) <= 3 && (red and 0xFF) <= 3)
    }

    @Test
    fun aLongWanderingPathStaysWithinTheKeyLimit() {
        val ring = TacticSpec(TacticKind.CIRCLE, listOf(0.5f, 0.5f))
        val path = (0..1500).map { i ->
            val x = 0.5f + if (i % 2 == 0) 0.05f else -0.05f
            PathPoint(i * STEP_US, Place(x, 0.4f), Place(x, 0.6f))
        }
        val bound = TrackBinding.bind(ring, path, listOf(0))
        assertTrue(bound.keys.size in 2..600)
    }

    @Test
    fun spottingFindsEveryPlayerWithHisTeam() = runBlocking {
        val red = 0xD03030
        val film = Film(
            listOf(
                Actor(WHITE, WHITE) { 100f to 200f }, Actor(WHITE, WHITE) { 220f to 260f },
                Actor(red, red) { 160f to 300f }, Actor(red, red) { 300f to 180f },
            ),
        )
        val spotted = PlayerSpotting.spot(film.detector, source(film), target(matchProject(editor()), 0L))
        assertNotNull(spotted)
        spotted!!
        assertEquals(4, spotted.size)
        val byX = spotted.sortedBy { it.feet.x }
        // Two kits make two teams; feet stand below heads.
        assertEquals(byX[0].team, byX[2].team)
        assertTrue(byX[0].team != byX[1].team)
        assertTrue(byX[0].team >= 0)
        for (s in spotted) assertTrue(s.feet.y > s.head.y)
        assertEquals(100f / W, byX[0].feet.x, 0.01f)
    }
}
