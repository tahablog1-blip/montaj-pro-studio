package com.montajpro.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.montajpro.core.graphics.GraphicCatalog
import com.montajpro.core.graphics.GraphicEngine
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.GraphicTemplate
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.PlayerInfo
import com.montajpro.core.graphics.StatKind
import com.montajpro.core.graphics.TeamIdentity
import com.montajpro.studio.support.keepPicture
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

private val NAMES = listOf(
    "الحارس", "الظهير", "المدافع", "القلب", "الأيسر", "المحور", "الصانع", "الجناح", "المهاجم", "الهداف", "القائد",
)

private fun team(name: String, short: String, primary: Long, score: Int, formation: String) = TeamIdentity(
    name = name,
    shortName = short,
    primary = primary,
    score = score,
    formation = formation,
    players = NAMES.mapIndexed { i, player -> PlayerInfo(player, i + 1) } +
        PlayerInfo("البديل", 19, substitute = true),
)

private val MATCH = MatchIdentity(
    home = team("الصقور", "صقر", 0xFF1D4ED8, 2, "4-3-3"),
    away = team("النمور", "نمر", 0xFFB91C1C, 1, "4-2-3-1"),
    competition = "الدوري التجريبي",
    details = "الجولة 5",
    firstLegHome = 1,
    firstLegAway = 1,
    penaltiesHome = "ooxoo",
    penaltiesAway = "oxoxo",
    stats = StatKind.entries.associateWith { if (it.percent) 58 to 42 else 7 to 4 },
    firstHalfStats = StatKind.entries.associateWith { if (it.percent) 51 to 49 else 3 to 2 },
)

/**
 * Every design of the football studio is drawn by the device's own canvas and fonts, upright and
 * wide, and checked for having put something on screen. The pictures are kept for looking at.
 */
@RunWith(AndroidJUnit4::class)
class FootballRenderTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val app by lazy {
        EntryPointAccessors.fromApplication(context.applicationContext, InspectionEntryPoint::class.java)
    }
    private val renderer by lazy { app.graphics() }

    private fun draw(template: GraphicTemplate, bitmap: Bitmap) {
        val duration = template.durationMs * 1_000L
        val spec = GraphicSpec(template.id)
        val scene = GraphicEngine.scene(spec, MATCH, bitmap.width, bitmap.height, duration * 3 / 5, duration)
        renderer.draw(bitmap, listOf(scene))
    }

    private fun covered(bitmap: Bitmap): Int {
        var count = 0
        for (y in 0 until bitmap.height step 4) {
            for (x in 0 until bitmap.width step 4) if (Color.alpha(bitmap.getPixel(x, y)) > 40) count++
        }
        return count
    }

    private fun sheets(name: String, width: Int, height: Int, columns: Int, rows: Int) {
        val empty = ArrayList<String>()
        val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        var slowest = 0L
        var total = 0L
        GraphicCatalog.templates.chunked(columns * rows).forEachIndexed { page, templates ->
            val sheet = Bitmap.createBitmap(columns * width, rows * height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.rgb(32, 74, 48))
            templates.forEachIndexed { i, template ->
                val before = SystemClock.elapsedRealtime()
                draw(template, frame)
                val spent = SystemClock.elapsedRealtime() - before
                total += spent
                slowest = maxOf(slowest, spent)
                if (covered(frame) < 20) empty.add(template.id)
                canvas.drawBitmap(frame, (i % columns * width).toFloat(), (i / columns * height).toFloat(), null)
            }
            keepPicture("football-$name-${page + 1}", sheet)
            sheet.recycle()
        }
        Log.i("Acceptance", "Football $name: ${total / GraphicCatalog.templates.size} ms a frame, slowest $slowest ms")
        assertTrue("Designs that drew nothing at $name: $empty", empty.isEmpty())
    }

    @Test
    fun everyDesignDrawsUpright() = sheets("upright", 360, 640, 5, 3)

    @Test
    fun everyDesignDrawsWide() = sheets("wide", 640, 360, 3, 5)

    /** What choosing a logo does after the picker: the copy, the colours taken from it, and its place on a design. */
    @Test
    fun anUploadedCrestIsUsed() {
        val picture = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        Canvas(picture).drawCircle(200f, 200f, 190f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.MAGENTA })
        val file = File(context.cacheDir, "crest.png")
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val pictures = app.pictures()
        val path = checkNotNull(runBlocking { pictures.import(Uri.fromFile(file)) }) { "The picture was not copied" }
        val colors = checkNotNull(runBlocking { pictures.colors(path) }) { "No colours from the crest" }
        val primary = colors.first.toInt()
        assertTrue("Not the crest's colour: ${Integer.toHexString(primary)}", isMagenta(primary))

        val frame = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
        val template = checkNotNull(GraphicCatalog.byId("score.bar"))
        val duration = template.durationMs * 1_000L
        val match = MATCH.copy(home = MATCH.home.copy(logo = path))
        val scene = GraphicEngine.scene(GraphicSpec(template.id), match, 540, 960, duration * 3 / 5, duration)
        renderer.draw(frame, listOf(scene))
        keepPicture("football-own-crest", frame)
        var count = 0
        for (y in 0 until frame.height step 2) {
            for (x in 0 until frame.width step 2) if (isMagenta(frame.getPixel(x, y))) count++
        }
        assertTrue("The crest is not on the design: $count", count > 100)
    }

    private fun isMagenta(pixel: Int): Boolean = Color.alpha(pixel) > 200 &&
        Color.red(pixel) > 180 && Color.blue(pixel) > 180 && Color.green(pixel) < 90

    /** A frame of a design at the largest size offered, as the export would draw it. */
    @Test
    fun drawsAtFourK() {
        val bitmap = Bitmap.createBitmap(2160, 3840, Bitmap.Config.ARGB_8888)
        val before = SystemClock.elapsedRealtime()
        draw(checkNotNull(GraphicCatalog.byId("score.bar")), bitmap)
        Log.i("Acceptance", "Football 4K frame: ${SystemClock.elapsedRealtime() - before} ms")
        assertTrue(covered(bitmap) > 500)
    }
}
