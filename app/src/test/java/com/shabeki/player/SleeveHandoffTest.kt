package com.shabeki.player

import androidx.compose.ui.geometry.Rect
import com.shabeki.player.ui.components.CrateSleeve
import com.shabeki.player.ui.components.SleeveHandoff
import com.shabeki.player.ui.components.SleeveKind
import com.shabeki.player.ui.components.SleeveOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleeveHandoffTest {

    private var clock = 0L
    private val handoff = SleeveHandoff { clock }

    private fun origin(id: String) = SleeveOrigin(
        sleeve = CrateSleeve(id, SleeveKind.MOOD, "Title", "Kicker", emptyList(), null, null),
        rect = Rect(0f, 0f, 10f, 10f),
        playing = false,
        buffering = false
    )

    @Test
    fun onlyTheSheetOfTheTappedSleeveClaimsTheHandoff() {
        handoff.begin(origin("crate_a"))
        assertTrue(handoff.claims("crate_a"))
        assertFalse(handoff.claims("crate_b"))
    }

    @Test
    fun aHandoffThatNeverMetASheetIsNotTakenUpLater() {
        handoff.begin(origin("crate_a"))
        clock = 1_999L
        assertTrue(handoff.claims("crate_a"))
        clock = 2_001L
        assertFalse(handoff.claims("crate_a"))
    }

    @Test
    fun theSleeveIsHiddenInTheCrateOnlyWhileItIsInTheAir() {
        assertFalse(handoff.heroHidden)
        assertFalse(handoff.flightActive)

        handoff.begin(origin("crate_a"))
        // Tapped: the sheet keeps its cover out of sight, the crate still shows its sleeve (the flight is not up yet).
        assertEquals(SleeveHandoff.BEGUN, handoff.stage)
        assertTrue(handoff.heroHidden)
        assertTrue(handoff.flightActive)
        assertNull(handoff.hiddenId)

        handoff.cover()
        assertEquals(SleeveHandoff.COVERED, handoff.stage)
        assertTrue(handoff.heroHidden)
        assertEquals("crate_a", handoff.hiddenId)

        handoff.land()
        // Landed: the cover is shown and the crate has its sleeve back, while the flight fades out over the cover.
        assertEquals(SleeveHandoff.LANDED, handoff.stage)
        assertFalse(handoff.heroHidden)
        assertNull(handoff.hiddenId)
        assertTrue(handoff.flightActive)

        handoff.finish()
        assertEquals(SleeveHandoff.DONE, handoff.stage)
        assertFalse(handoff.flightActive)
    }

    @Test
    fun theSafetyPathRevealsTheCoverEvenIfTheFlightNeverStarted() {
        handoff.begin(origin("crate_a"))
        // The sheet's timer lands the hand-off without the flight having covered anything.
        handoff.land()
        assertEquals(SleeveHandoff.LANDED, handoff.stage)
        assertFalse(handoff.heroHidden)
        handoff.finish()
        assertEquals(SleeveHandoff.DONE, handoff.stage)
    }

    @Test
    fun finishingBeforeLandingChangesNothing() {
        handoff.begin(origin("crate_a"))
        handoff.finish()
        assertEquals(SleeveHandoff.BEGUN, handoff.stage)
        handoff.cover()
        handoff.finish()
        assertEquals(SleeveHandoff.COVERED, handoff.stage)
    }

    @Test
    fun aHandoffInProgressOrFinishedCannotBeClaimedAgain() {
        handoff.begin(origin("crate_a"))
        handoff.cover()
        assertFalse(handoff.claims("crate_a"))
        handoff.land()
        handoff.finish()
        assertFalse(handoff.claims("crate_a"))
    }

    @Test
    fun clearingLeavesNothingBehind() {
        handoff.begin(origin("crate_a"))
        handoff.cover()
        handoff.target = { null }
        handoff.clear()
        assertEquals(SleeveHandoff.IDLE, handoff.stage)
        assertNull(handoff.origin)
        assertNull(handoff.target)
        assertNull(handoff.hiddenId)
        assertFalse(handoff.heroHidden)
        assertFalse(handoff.claims("crate_a"))
    }

    @Test
    fun aNewTapReplacesAnOldHandoff() {
        handoff.begin(origin("crate_a"))
        handoff.cover()
        handoff.begin(origin("crate_b"))
        assertEquals(SleeveHandoff.BEGUN, handoff.stage)
        assertNull(handoff.hiddenId)
        assertTrue(handoff.claims("crate_b"))
        assertFalse(handoff.claims("crate_a"))
    }
}
