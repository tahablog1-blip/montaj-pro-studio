package com.montajpro.core

import com.montajpro.core.graphics.Backdrop
import com.montajpro.core.graphics.EnterMotion
import com.montajpro.core.graphics.ExitMotion
import com.montajpro.core.graphics.Group
import com.montajpro.core.graphics.GraphicCatalog
import com.montajpro.core.graphics.GraphicCategory
import com.montajpro.core.graphics.GraphicEngine
import com.montajpro.core.graphics.GraphicLanguage
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.GraphicStyle
import com.montajpro.core.graphics.GraphicTemplate
import com.montajpro.core.graphics.HoldMotion
import com.montajpro.core.graphics.ImageNode
import com.montajpro.core.graphics.MatchEvent
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.Node
import com.montajpro.core.graphics.PartTweak
import com.montajpro.core.graphics.PictureSlot
import com.montajpro.core.graphics.PlayerInfo
import com.montajpro.core.graphics.Scene
import com.montajpro.core.graphics.ScoreStatus
import com.montajpro.core.graphics.ShapeNode
import com.montajpro.core.graphics.StatKind
import com.montajpro.core.graphics.TeamIdentity
import com.montajpro.core.graphics.TextField
import com.montajpro.core.graphics.TextNode
import com.montajpro.core.graphics.formationLines
import com.montajpro.core.graphics.rankedNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphicsTest {

    private val sizes = listOf(1080 to 1920, 1920 to 1080, 1080 to 1080, 1080 to 1350)

    private val players = (1..16).map { PlayerInfo("لاعب رقم $it", it, "وسط", photo = "/p/$it.png", substitute = it > 11) }

    private val match = MatchIdentity(
        home = TeamIdentity("النجوم", "نجم", logo = "/home.png", primary = 0xFF1D4ED8, score = 3, players = players),
        away = TeamIdentity("الصقور", "صقر", logo = "/away.png", primary = 0xFFB91C1C, score = 2, players = players),
        competition = "كأس الأبطال",
        penaltiesHome = "ooxoo",
        penaltiesAway = "oxoox",
        stats = mapOf(StatKind.POSSESSION to (60 to 40), StatKind.SHOTS to (12 to 8)),
    )

    private fun spec(template: GraphicTemplate) = GraphicSpec(
        template = template.id,
        status = ScoreStatus.FULL_TIME,
        texts = mapOf(TextField.MINUTE to "67", TextField.SUBTITLE to "سطر ثانٍ"),
        // Figures that run up would otherwise differ between instants.
        countUp = false,
    )

    private fun scene(
        spec: GraphicSpec,
        width: Int = 1080,
        height: Int = 1920,
        fraction: Float = 0.5f,
        identity: MatchIdentity = match,
    ): Scene {
        val duration = 4_000_000L
        return GraphicEngine.scene(spec, identity, width, height, (duration * fraction).toLong(), duration)
    }

    private fun flat(nodes: List<Node>): List<Node> = nodes.flatMap { if (it is Group) flat(it.children) else listOf(it) }

    private fun check(nodes: List<Node>, label: String) {
        for (node in nodes) {
            when (node) {
                is Group -> {
                    val numbers = listOf(node.dx, node.dy, node.scaleX, node.scaleY, node.rotate, node.skewX, node.alpha)
                    assertTrue("$label: group $numbers", numbers.all { it.isFinite() })
                    assertTrue("$label: alpha ${node.alpha}", node.alpha in 0f..1.0001f)
                    check(node.children, label)
                }
                is TextNode -> {
                    assertTrue("$label: text $node", listOf(node.x, node.y, node.size, node.maxWidth).all { it.isFinite() })
                    assertTrue("$label: text size ${node.size}", node.size > 0 && node.maxWidth > 0)
                }
                is ImageNode -> assertTrue("$label: image ${node.box}", node.box.w > 0 && node.box.h > 0)
                is ShapeNode -> Unit
            }
        }
    }

    @Test
    fun `ids are unique and every category has designs`() {
        val ids = GraphicCatalog.templates.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { Regex("[a-z]+\\.[a-z0-9_]+").matches(it) })
        for (category in GraphicCategory.entries) assertTrue(category.name, GraphicCatalog.of(category).isNotEmpty())
        for (style in GraphicStyle.entries) {
            assertTrue(style.name, GraphicCatalog.templates.count { it.style == style } >= 2)
        }
    }

    @Test
    fun `every design draws in every shape and both languages`() {
        for (template in GraphicCatalog.templates) {
            for ((width, height) in sizes) {
                for (language in GraphicLanguage.entries) {
                    for (fraction in listOf(0f, 0.04f, 0.15f, 0.5f, 0.93f, 0.999f)) {
                        val label = "${template.id} ${width}x$height $language $fraction"
                        val drawn = scene(spec(template), width, height, fraction, match.copy(language = language))
                        check(drawn.nodes, label)
                        val least = if (template.category == GraphicCategory.STICKER) 1 else 3
                        if (fraction == 0.5f) assertTrue(label, flat(drawn.nodes).size >= least)
                    }
                }
            }
        }
    }

    @Test
    fun `an empty match still draws every design`() {
        for (template in GraphicCatalog.templates) {
            val drawn = GraphicEngine.scene(GraphicSpec(template.id), MatchIdentity(), 1080, 1920, 1_500_000, 3_000_000)
            check(drawn.nodes, template.id)
            assertTrue(template.id, flat(drawn.nodes).isNotEmpty())
        }
    }

    @Test
    fun `every event draws in every event design`() {
        for (template in GraphicCatalog.of(GraphicCategory.EVENT)) {
            val pictures = HashSet<List<Node>>()
            for (event in MatchEvent.entries) {
                val drawn = scene(spec(template).copy(event = event))
                check(drawn.nodes, "${template.id} $event")
                assertTrue("${template.id} $event looks like another event", pictures.add(drawn.nodes))
            }
        }
    }

    @Test
    fun `no two designs draw the same thing`() {
        val seen = HashMap<List<Node>, String>()
        for (template in GraphicCatalog.templates) {
            val before = seen.put(scene(spec(template)).nodes, template.id)
            assertEquals("${template.id} repeats $before", null, before)
        }
    }

    @Test
    fun `nothing is drawn outside the time of the graphic`() {
        val design = spec(GraphicCatalog.templates.first())
        assertTrue(GraphicEngine.scene(design, match, 1080, 1920, -1, 4_000_000).isEmpty)
        assertTrue(GraphicEngine.scene(design, match, 1080, 1920, 4_000_000, 4_000_000).isEmpty)
        assertTrue(GraphicEngine.scene(design.copy(template = "gone.design"), match, 1080, 1920, 1, 4_000_000).isEmpty)
    }

    @Test
    fun `hiding and moving any declared part changes the picture`() {
        val dead = ArrayList<String>()
        for (template in GraphicCatalog.templates) {
            val base = spec(template)
            // Some parts come and go with time: a flash, sparks, an arriving figure.
            val moments = listOf(0.02f, 0.2f, 0.45f, 0.7f)
            val events = if (template.category == GraphicCategory.EVENT) listOf(MatchEvent.SUBSTITUTION, MatchEvent.GOAL) else listOf(MatchEvent.GOAL)
            for (part in template.parts) {
                fun differs(tweak: PartTweak) = events.any { event ->
                    moments.any { at ->
                        scene(base.copy(event = event), fraction = at).nodes !=
                            scene(base.copy(event = event, parts = mapOf(part to tweak)), fraction = at).nodes
                    }
                }
                if (!differs(PartTweak(hidden = true))) dead.add("${template.id}: hiding $part")
                if (!differs(PartTweak(dx = 90, dy = 40, scalePercent = 130))) dead.add("${template.id}: moving $part")
            }
        }
        assertEquals("these parts do nothing", emptyList<String>(), dead)
    }

    @Test
    fun `every motion draws and differs from standing still`() {
        val design = spec(GraphicCatalog.byId("score.bar")!!).copy(hold = HoldMotion.NONE, enter = EnterMotion.NONE, exit = ExitMotion.NONE)
        val still = scene(design, fraction = 0.05f).nodes
        for (motion in EnterMotion.entries - EnterMotion.NONE) {
            val moving = scene(design.copy(enter = motion), fraction = 0.05f)
            check(moving.nodes, "$motion")
            assertNotEquals("$motion", still, moving.nodes)
        }
        val late = scene(design, fraction = 0.95f).nodes
        for (motion in ExitMotion.entries - ExitMotion.NONE) {
            val leaving = scene(design.copy(exit = motion), fraction = 0.95f)
            check(leaving.nodes, "$motion")
            assertNotEquals("$motion", late, leaving.nodes)
        }
        for (hold in HoldMotion.entries - HoldMotion.NONE) {
            val moments = listOf(0.1f, 0.2f, 0.3f, 0.4f, 0.55f)
            assertTrue("$hold", moments.any { scene(design.copy(hold = hold), fraction = it).nodes != scene(design, fraction = it).nodes })
        }
    }

    @Test
    fun `each setting of the editor changes the picture`() {
        val design = spec(GraphicCatalog.byId("score.bar")!!)
        val plain = scene(design).nodes
        val changed = listOf(
            design.copy(textScalePercent = 130),
            design.copy(logoScalePercent = 70),
            design.copy(offsetX = 100),
            design.copy(offsetY = -100),
            design.copy(scalePercent = 60),
            design.copy(opacityPercent = 50),
            design.copy(panelOpacityPercent = 30),
            design.copy(shadowPercent = 0),
            design.copy(font = "tajawal"),
            design.copy(backdrop = Backdrop.DIM),
            design.copy(texts = design.texts + (TextField.HOME_NAME to "اسم آخر")),
            design.copy(texts = design.texts + (TextField.HOME_SCORE to "9")),
            design.copy(pictures = mapOf(PictureSlot.HOME_LOGO to "/other.png")),
        )
        changed.forEachIndexed { i, one -> assertNotEquals("change $i", plain, scene(one).nodes) }
    }

    @Test
    fun `the match identity reaches the designs`() {
        val design = spec(GraphicCatalog.byId("score.bar")!!)
        fun texts(identity: MatchIdentity) = flat(scene(design, identity = identity).nodes).filterIsInstance<TextNode>().map { it.text }
        fun images(identity: MatchIdentity) = flat(scene(design, identity = identity).nodes).filterIsInstance<ImageNode>().map { it.path }
        assertTrue("النجوم" in texts(match))
        assertTrue("3" in texts(match))
        val other = match.copy(home = match.home.copy(name = "الاتحاد", score = 5, logo = "/new.png"))
        assertTrue("الاتحاد" in texts(other))
        assertTrue("5" in texts(other))
        assertTrue("/new.png" in images(other))
        assertTrue("/home.png" !in images(other))
    }

    @Test
    fun `the score counts up while the graphic arrives`() {
        val design = GraphicSpec("score.bar", countUp = true)
        fun homeFigure(fraction: Float) = flat(scene(design, fraction = fraction).nodes).filterIsInstance<TextNode>().map { it.text }
        assertTrue("0" in homeFigure(0.03f))
        assertTrue("3" in homeFigure(0.5f))
    }

    @Test
    fun `formations are read and unusable ones fall back`() {
        assertEquals(listOf(4, 3, 3), formationLines("4-3-3"))
        assertEquals(listOf(4, 2, 3, 1), formationLines("4-2-3-1"))
        assertEquals(listOf(3, 5, 2), formationLines("3 5 2"))
        assertEquals(listOf(4, 1, 4, 1), formationLines("4-1-4-1"))
        assertEquals(listOf(4, 3, 3), formationLines("9-9"))
        assertEquals(listOf(4, 3, 3), formationLines(""))
        assertEquals(listOf(4, 3, 3), formationLines("abc"))
    }

    @Test
    fun `the top five ranking shows the typed names and keeps first place for last`() {
        val design = GraphicCatalog.byId("title.top5")!!
        val typed = GraphicSpec(template = design.id, texts = mapOf(TextField.TITLE to "أفضل الهدافين", TextField.SUBTITLE to "سالم، علي، فهد، ماجد، خالد"))
        fun texts(fraction: Float) = flat(scene(typed, fraction = fraction).nodes).filterIsInstance<TextNode>().map { it.text }
        val early = texts(0.2f)
        assertTrue(early.contains("خالد"))
        assertTrue(!early.contains("سالم"))
        val late = texts(0.7f)
        listOf("أفضل الهدافين", "سالم", "علي", "فهد", "ماجد", "خالد").forEach { assertTrue(it, late.contains(it)) }
        assertEquals(listOf("A", "B", "Name 3", "Name 4", "Name 5"), rankedNames("A, B", rtl = false))
    }
}
