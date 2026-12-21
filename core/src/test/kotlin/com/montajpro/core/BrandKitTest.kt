package com.montajpro.core

import com.montajpro.core.engine.BRAND_LOGO_ID
import com.montajpro.core.engine.BrandCorner
import com.montajpro.core.engine.BrandKit
import com.montajpro.core.engine.EditResult
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.core.model.TransformValue
import com.montajpro.core.model.US_PER_SECOND
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandKitTest {
    private val e = editor()

    private fun film(): Project {
        val p = threeClips(e)
        return e.addText(p, "عنوان", US_PER_SECOND, TextStyleSpec(font = "tajawal", colorArgb = 0xFF000000)).ok()
    }

    private fun logos(p: Project) = p.tracks.filter { it.type == TrackType.OVERLAY }.flatMap { it.clips }
        .filter { it.id.startsWith(BRAND_LOGO_ID) }

    @Test fun `a logo covers the whole film in the chosen corner`() {
        val p = film()
        val kit = BrandKit(logo = image("logo.png"), corner = BrandCorner.BOTTOM_START, sizePercent = 20, opacityPercent = 70)
        val branded = e.applyBrand(p, kit).ok()
        val logo = logos(branded).single()
        assertEquals(0L, logo.startUs)
        assertEquals(branded.durationUs, logo.endUs)
        assertEquals(20, logo.transform[TransformValue.SCALE])
        assertTrue(logo.transform[TransformValue.X]!! < 0)
        assertTrue(logo.transform[TransformValue.Y]!! > 0)
        assertEquals(70, logo.transform[TransformValue.OPACITY])
    }

    @Test fun `applying again replaces the old logo`() {
        val p = film()
        val once = e.applyBrand(p, BrandKit(logo = image("a.png"))).ok()
        val twice = e.applyBrand(once, BrandKit(logo = image("b.png"), corner = BrandCorner.TOP_START)).ok()
        val logo = logos(twice).single()
        assertEquals("b.png", logo.media!!.name)
        assertEquals(1, twice.tracks.count { it.type == TrackType.OVERLAY })
    }

    @Test fun `captions take the brand font and colours only when asked`() {
        val p = film()
        val kit = BrandKit(font = "amiri", textArgb = 0xFFFFEB3B, accentArgb = 0xFF00BCD4)
        val styled = e.applyBrand(p, kit).ok()
        val style = styled.tracks.flatMap { it.clips }.first { it.text == "عنوان" }.textStyle!!
        assertEquals("amiri", style.font)
        assertEquals(0xFFFFEB3B, style.colorArgb)
        assertEquals(0xFF00BCD4, style.speakerArgb)

        val kept = e.applyBrand(p, kit.copy(restyleCaptions = false)).ok()
        assertEquals("tajawal", kept.tracks.flatMap { it.clips }.first { it.text == "عنوان" }.textStyle!!.font)
    }

    @Test fun `an empty film or a video logo is refused`() {
        val empty = e.applyBrand(Project("p", "t"), BrandKit(logo = image("l.png")))
        assertEquals(RejectReason.NO_CHANGE, (empty as EditResult.Rejected).reason)
        val wrong = e.applyBrand(film(), BrandKit(logo = video("v.mp4", 3)))
        assertEquals(RejectReason.WRONG_KIND, (wrong as EditResult.Rejected).reason)
    }
}
