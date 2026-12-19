package com.montajpro.core

import com.montajpro.core.codec.GraphicCodec
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.codec.ProjectFormatException
import com.montajpro.core.engine.EditResult
import com.montajpro.core.graphics.Backdrop
import com.montajpro.core.graphics.ColorRole
import com.montajpro.core.graphics.EnterMotion
import com.montajpro.core.graphics.ExitMotion
import com.montajpro.core.graphics.FromSide
import com.montajpro.core.graphics.GraphicCatalog
import com.montajpro.core.graphics.GraphicLanguage
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.HighlightKind
import com.montajpro.core.graphics.Highlights
import com.montajpro.core.graphics.HoldMotion
import com.montajpro.core.graphics.LogoColors
import com.montajpro.core.graphics.MatchEvent
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.PartTweak
import com.montajpro.core.graphics.PictureSlot
import com.montajpro.core.graphics.PlayerAward
import com.montajpro.core.graphics.PlayerInfo
import com.montajpro.core.graphics.SavedDesign
import com.montajpro.core.graphics.ScoreStatus
import com.montajpro.core.graphics.StatKind
import com.montajpro.core.graphics.StatPeriod
import com.montajpro.core.graphics.StudioLibrary
import com.montajpro.core.graphics.TeamIdentity
import com.montajpro.core.graphics.TeamSide
import com.montajpro.core.graphics.TextField
import com.montajpro.core.model.Project
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.render.RenderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = US_PER_SECOND

class GraphicsProjectTest {
    private val e = editor()
    private val design = GraphicCatalog.templates.first().id

    /** Every field away from its default, so that one left out of the document shows. */
    private val changed = GraphicSpec(
        template = design,
        team = TeamSide.AWAY,
        player = 3,
        secondPlayer = 7,
        event = MatchEvent.RED_CARD,
        status = ScoreStatus.EXTRA_TIME,
        stat = StatKind.CORNERS,
        period = StatPeriod.FIRST_HALF,
        award = PlayerAward.TOP_SCORER,
        texts = mapOf(TextField.TITLE to "هدف \"رائع\"\n", TextField.MINUTE to "90+3"),
        colors = mapOf(ColorRole.PRIMARY to 0xFF112233, ColorRole.TEXT to 0x80FFFFFF),
        pictures = mapOf(PictureSlot.PHOTO to "/data/photo.png"),
        parts = mapOf("logo" to PartTweak(hidden = true, dx = -40, dy = 25, scalePercent = 130)),
        font = "tajawal",
        textScalePercent = 120,
        logoScalePercent = 80,
        offsetX = 50,
        offsetY = -60,
        scalePercent = 90,
        opacityPercent = 85,
        panelOpacityPercent = 40,
        shadowPercent = 10,
        glowPercent = 100,
        borderPercent = 0,
        enter = EnterMotion.GLITCH,
        hold = HoldMotion.SHAKE,
        exit = ExitMotion.BLUR,
        from = FromSide.LEFT,
        speedPercent = 175,
        backdrop = Backdrop.PITCH,
        countUp = false,
    )

    private val match = MatchIdentity(
        home = TeamIdentity(
            "النجوم", "NJM", "/data/home.png", 0xFF00AA55, 0xFF101010, 3,
            listOf(PlayerInfo("سالم", 9, "FW", "/data/p9.png"), PlayerInfo("ماجد", 12, substitute = true)),
            "3-5-2",
        ),
        away = TeamIdentity("الصقور", primary = 0xFFAA0033, score = 2),
        competition = "كأس الحي",
        details = "الجولة 3",
        language = GraphicLanguage.ENGLISH,
        font = "tajawal",
        firstLegHome = 1,
        firstLegAway = 2,
        penaltiesHome = "ooxo",
        penaltiesAway = "oxx",
        stats = mapOf(StatKind.POSSESSION to (61 to 39), StatKind.SHOTS to (14 to 8)),
        firstHalfStats = mapOf(StatKind.FOULS to (4 to 6)),
    )

    private fun withGraphic(atUs: Long = S, durationUs: Long = 4 * S, spec: GraphicSpec = changed): Project =
        e.addGraphic(threeClips(e), spec, atUs, durationUs).ok()

    private fun Project.graphicTracks() = tracks.filter { it.type == TrackType.GRAPHIC }
    private fun Project.graphics() = graphicTracks().flatMap { it.clips }

    @Test fun `a project keeps its graphics and its match exactly`() {
        val project = withGraphic().copy(match = match)
        val read = ProjectCodec.decode(ProjectCodec.encode(project))
        assertEquals(project, read)
        assertEquals(changed, read.graphics().single().graphic)
        assertEquals(match, read.match)
    }

    @Test fun `a plain graphic survives too`() {
        val project = withGraphic(spec = GraphicSpec(design))
        assertEquals(project, ProjectCodec.decode(ProjectCodec.encode(project)))
    }

    @Test fun `an older project opens with an empty match`() {
        val old = ProjectCodec.encode(threeClips(e))
            .replace("\"schemaVersion\":${ProjectCodec.SCHEMA_VERSION}", "\"schemaVersion\":3")
            .replace(Regex(",\"match\":.*}$"), "}")
        val read = ProjectCodec.decode(old)
        assertEquals(MatchIdentity(), read.match)
        assertEquals(threeClips(e).mainTrack.clips.size, read.mainTrack.clips.size)
    }

    @Test fun `unknown choices fall back and impossible numbers are clamped`() {
        val text = ProjectCodec.encode(withGraphic())
            .replace("\"RED_CARD\"", "\"FROM_THE_FUTURE\"")
            .replace("\"GLITCH\"", "\"FROM_THE_FUTURE\"")
            .replace("\"speed\":175", "\"speed\":99999")
        val read = ProjectCodec.decode(text).graphics().single().graphic!!
        assertEquals(MatchEvent.GOAL, read.event)
        assertEquals(null, read.enter)
        assertEquals(300, read.speedPercent)
    }

    @Test fun `a graphic track without a design is refused`() {
        val text = ProjectCodec.encode(withGraphic()).replace("\"graphic\":", "\"somethingElse\":")
        assertThrows(ProjectFormatException::class.java) { ProjectCodec.decode(text) }
    }

    @Test fun `graphics that overlap go to separate tracks`() {
        var p = withGraphic(atUs = S)
        p = e.addGraphic(p, changed, 2 * S, 2 * S).ok()
        assertEquals(2, p.graphicTracks().size)
        p = e.addGraphic(p, changed, 8 * S, 2 * S).ok()
        assertEquals(2, p.graphicTracks().size)
    }

    @Test fun `a sequence is laid end to end on one track`() {
        val items = listOf(changed to 3 * S, changed to 4 * S, changed to 2 * S)
        val result = e.addGraphics(threeClips(e), items, 2 * S) as EditResult.Success
        val clips = result.project.graphicTracks().single().clips
        assertEquals(listOf(2 * S, 5 * S, 9 * S), clips.map { it.startUs })
        assertEquals(listOf(3 * S, 4 * S, 2 * S), clips.map { it.durationUs })
        assertEquals(clips.first().id, result.selectedClipId)
        assertTrue(e.addGraphics(threeClips(e), emptyList(), 0) is EditResult.Rejected)
    }

    @Test fun `lengthening a graphic moves it rather than overlapping`() {
        var p = withGraphic(atUs = 0, durationUs = 2 * S)
        p = e.addGraphic(p, changed, 3 * S, 2 * S).ok()
        val first = p.graphics().first { it.startUs == 0L }
        val inPlace = e.setGraphicDuration(p, first.id, 3 * S).ok()
        assertEquals(1, inPlace.graphicTracks().size)
        val moved = e.setGraphicDuration(p, first.id, 6 * S).ok()
        assertEquals(2, moved.graphicTracks().size)
        assertEquals(6 * S, moved.findClip(first.id)!!.second.durationUs)
        assertEquals(0, moved.findClip(first.id)!!.second.startUs)
    }

    @Test fun `graphics move trim split copy and delete like other clips`() {
        val p = withGraphic(atUs = S, durationUs = 4 * S)
        val id = p.graphics().single().id
        assertEquals(6 * S, e.moveClip(p, id, 6 * S).ok().graphics().single().startUs)
        assertEquals(6 * S, e.trimEnd(p, id, 2 * S).ok().graphics().single().durationUs)
        assertEquals(2, e.split(p, id, 3 * S).ok().graphics().size)
        assertEquals(2, e.duplicate(p, id).ok().graphics().size)
        assertTrue(e.delete(p, id).ok().graphicTracks().isEmpty())
        assertTrue(e.replace(p, id, video("z", 2)) is EditResult.Rejected)
        assertTrue(e.updateText(p, id, "x", com.montajpro.core.model.TextStyleSpec()) is EditResult.Rejected)
    }

    @Test fun `changing a graphic and the match`() {
        val p = withGraphic()
        val id = p.graphics().single().id
        val updated = e.updateGraphic(p, id, changed.copy(opacityPercent = 10)).ok()
        assertEquals(10, updated.graphics().single().graphic!!.opacityPercent)
        assertTrue(e.updateGraphic(p, id, changed) is EditResult.Rejected)
        assertTrue(e.updateGraphic(p, p.mainTrack.clips[0].id, changed) is EditResult.Rejected)
        assertEquals(match, e.setMatch(p, match).ok().match)
        assertTrue(e.setMatch(p, p.match) is EditResult.Rejected)
    }

    @Test fun `the plan carries graphics cut to the film`() {
        val p = withGraphic(atUs = 13 * S, durationUs = 6 * S).copy(match = match)
        val plan = RenderPlanner.plan(p)!!
        val cue = plan.graphics.single()
        assertEquals(13 * S, cue.startUs)
        assertEquals(15 * S, cue.endUs)
        assertEquals(match, plan.match)
        val past = withGraphic(atUs = 20 * S)
        assertTrue(RenderPlanner.plan(past)!!.graphics.isEmpty())
    }

    @Test fun `a muted graphic track is not drawn`() {
        val p = withGraphic().copy(match = match)
        val muted = e.setTrackMuted(p, p.graphicTracks().single().id, true).ok()
        assertTrue(RenderPlanner.plan(muted)!!.graphics.isEmpty())
    }

    @Test fun `changing a match that nothing shows does not change the plan`() {
        val p = threeClips(e)
        assertEquals(RenderPlanner.plan(p), RenderPlanner.plan(p.copy(match = match)))
    }

    @Test fun `a summary draft uses real designs and every step has choices`() {
        val draft = Highlights.draft()
        assertEquals(9, draft.size)
        for (step in draft) assertNotNull(GraphicCatalog.byId(step.spec.template))
        for (kind in HighlightKind.entries) {
            val choices = Highlights.choices(kind)
            assertTrue(kind.name, choices.size >= 4)
            assertEquals(choices.size, choices.map { it.id }.toSet().size)
        }
        val added = e.addGraphics(threeClips(e), draft.map { it.spec to it.durationUs }, 0).ok()
        assertEquals(9, added.graphics().size)
    }

    @Test fun `team colours come from the crest and not its white background`() {
        val green = 0xFF0B7A3B.toInt()
        val yellow = 0xFFF2C200.toInt()
        val pixels = IntArray(100) { i -> if (i < 50) 0xFFFFFFFF.toInt() else if (i < 85) green else if (i < 95) yellow else 0 }
        val (main, second) = LogoColors.pick(pixels)!!
        assertEquals(0xFF0B7A3BL, main)
        assertTrue(second != main)
        assertEquals(null, LogoColors.pick(IntArray(10)))
        val plain = LogoColors.pick(IntArray(10) { 0xFF102040.toInt() })!!
        assertEquals(0xFFFFFFFFL, plain.second)
    }

    @Test fun `the studio library round trips and survives damage`() {
        val library = StudioLibrary(
            favorites = listOf(design, "another"),
            saved = listOf(SavedDesign("one", "المفضلة", changed, 5 * S)),
        )
        val text = GraphicCodec.encodeLibrary(library)
        assertEquals(library, GraphicCodec.decodeLibrary(text))
        for (bad in listOf("", "{", "[]", "null", "{\"saved\":[1,{}]}", text.dropLast(4))) {
            assertNotNull(GraphicCodec.decodeLibrary(bad))
        }
    }
}
