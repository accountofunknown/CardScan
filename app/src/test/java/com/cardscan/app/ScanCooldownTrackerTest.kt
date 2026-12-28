package com.cardscan.app

import com.cardscan.app.domain.ScanCooldownTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanCooldownTrackerTest {

    @Test
    fun suppressesAlternatingTwoCodePingPongWithinCooldownWindow() {
        val tracker = ScanCooldownTracker(cooldownMs = 3_500L)
        var accepted = 0
        // Simulate 50 alternating camera frames of CODE-A and CODE-B over 6 seconds (every 120ms)
        for (frame in 0 until 50) {
            val now = 10_000L + frame * 120L
            val code = if (frame % 2 == 0) "CODE-A" else "CODE-B"
            if (tracker.shouldAccept(code, now)) {
                accepted++
            }
        }
        // Only initial pair (t=10000, 10120) and one post-3.5s pair (t=13600, 13720) should pass = 4 total
        assertEquals(4, accepted)
    }

    @Test
    fun suppressesSingleCodeHeldInViewWithinCooldown() {
        val tracker = ScanCooldownTracker(cooldownMs = 3_500L)
        assertTrue(tracker.shouldAccept("8901425004812", nowMs = 1_000L))
        assertFalse(tracker.shouldAccept("8901425004812", nowMs = 2_000L))
        assertFalse(tracker.shouldAccept("8901425004812", nowMs = 4_500L))
        assertTrue(tracker.shouldAccept("8901425004812", nowMs = 4_501L))
    }

    @Test
    fun ignoresBlankCodes() {
        val tracker = ScanCooldownTracker()
        assertFalse(tracker.shouldAccept("   ", nowMs = 1_000L))
        assertEquals(0, tracker.trackedCount())
    }

    @Test
    fun prunesStaleEntriesWhenCapacityExceeded() {
        val tracker = ScanCooldownTracker(cooldownMs = 1_000L, pruneWindowMs = 10_000L, maxEntries = 4)
        for (i in 1..4) {
            assertTrue(tracker.shouldAccept("OLD-$i", nowMs = 1_000L))
        }
        // Advance past pruneWindowMs and insert a 5th code -> triggers pruning of the 4 stale entries
        assertTrue(tracker.shouldAccept("NEW-1", nowMs = 20_000L))
        assertEquals(1, tracker.trackedCount())
    }
}
