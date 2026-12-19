package com.montajpro.core

import com.montajpro.core.tactics.GeometryKey
import com.montajpro.core.tactics.TacticEngine
import com.montajpro.core.tactics.TacticShot
import com.montajpro.core.tactics.TacticTool
import com.montajpro.core.tracking.Sight
import com.montajpro.core.tracking.TrackSample
import com.montajpro.core.tracking.TrackTrust
import com.montajpro.core.tracking.TrustLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackTrustTest {
    private fun sample(confidence: Float, sight: Sight = Sight.SEEN, doubtful: Boolean = false) =
        TrackSample(0, 0.5f, 0.5f, 0.1f, 0.2f, sight, confidence, doubtful = doubtful)

    @Test fun `trust falls with frames not seen and frames in doubt`() {
        assertNull(TrackTrust.percent(emptyList()))
        assertEquals(90, TrackTrust.percent(List(4) { sample(0.9f) }))
        val lost = Sight.entries.first { it != Sight.SEEN }
        assertEquals(45, TrackTrust.percent(listOf(sample(0.9f), sample(0.9f, lost))))
        assertEquals(45, TrackTrust.percent(listOf(sample(0.9f, doubtful = true))))
        assertEquals(TrustLevel.GOOD, TrackTrust.level(80))
        assertEquals(TrustLevel.FAIR, TrackTrust.level(60))
        assertEquals(TrustLevel.POOR, TrackTrust.level(30))
    }

    @Test fun `a followed ring shows where it came from and where its run starts and ends`() {
        val ring = TacticTool.PLAYER_RING.create(0.2f, 0.5f, 1920, 1080).copy(
            keys = listOf(
                GeometryKey(0, listOf(0.2f, 0.5f)),
                GeometryKey(1_000_000, listOf(0.4f, 0.5f)),
                GeometryKey(2_000_000, listOf(0.6f, 0.4f)),
            ),
        )
        fun count(spec: com.montajpro.core.tactics.TacticSpec) =
            TacticEngine.scene(listOf(TacticShot(spec, 1_500_000, 3_000_000)), 1920, 1080).nodes.size
        val plain = count(ring)
        assertTrue(count(ring.copy(trail = true, ends = true)) >= plain)
        // Nodes are grouped per element, so compare what is inside.
        fun inside(spec: com.montajpro.core.tactics.TacticSpec): Int {
            fun flat(list: List<com.montajpro.core.graphics.Node>): Int =
                list.sumOf { if (it is com.montajpro.core.graphics.Group) flat(it.children) else 1 }
            return flat(TacticEngine.scene(listOf(TacticShot(spec, 1_500_000, 3_000_000)), 1920, 1080).nodes)
        }
        assertEquals(inside(ring) + 3, inside(ring.copy(trail = true, ends = true)))
    }
}
