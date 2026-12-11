package com.shabeki.player

import com.shabeki.player.ui.components.sheetShouldClose
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineSheetTest {

    // 56 dp and 125 dp/s on a phone at 2.75 pixels to the dp.
    private val distance = 154f
    private val velocity = 344f

    @Test
    fun aFlingDownPutsTheSheetAwayWhereverItStands() {
        assertTrue(sheetShouldClose(offsetPx = 0f, velocityPx = 900f, distanceThresholdPx = distance, velocityThresholdPx = velocity))
        assertTrue(sheetShouldClose(offsetPx = 40f, velocityPx = velocity, distanceThresholdPx = distance, velocityThresholdPx = velocity))
    }

    @Test
    fun aFlingUpSetsItBackEvenFarDown() {
        assertFalse(sheetShouldClose(offsetPx = 600f, velocityPx = -900f, distanceThresholdPx = distance, velocityThresholdPx = velocity))
    }

    @Test
    fun aSlowLetGoDecidesByHowFarDownItIs() {
        assertTrue(sheetShouldClose(offsetPx = 160f, velocityPx = 20f, distanceThresholdPx = distance, velocityThresholdPx = velocity))
        assertFalse(sheetShouldClose(offsetPx = 100f, velocityPx = 20f, distanceThresholdPx = distance, velocityThresholdPx = velocity))
        assertTrue(sheetShouldClose(offsetPx = 160f, velocityPx = -20f, distanceThresholdPx = distance, velocityThresholdPx = velocity))
    }

    @Test
    fun aSheetAtRestStaysAtRest() {
        assertFalse(sheetShouldClose(offsetPx = 0f, velocityPx = 0f, distanceThresholdPx = distance, velocityThresholdPx = velocity))
    }
}
