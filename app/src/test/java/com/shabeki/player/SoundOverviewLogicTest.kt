package com.shabeki.player

import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.ui.screens.SoundGroup
import com.shabeki.player.ui.screens.SoundTarget
import com.shabeki.player.ui.screens.isHiResStreamLabel
import com.shabeki.player.ui.screens.soundChainStages
import com.shabeki.player.ui.screens.soundEffectCount
import com.shabeki.player.ui.screens.soundGroupIsActive
import com.shabeki.player.ui.screens.soundOutputTypeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundOverviewLogicTest {

    /** Every effect off, so each test switches on only what it checks. */
    private val quiet = AcousticsState(
        eqEnabled = false,
        speedMultiplier = 1f,
        pitchMultiplier = 1f,
        crossfeed = CrossfeedConfig(enabled = false),
        voiceClarity = VoiceClarityConfig(enabled = false),
        stage3D = Stage3DConfig(enabled = false),
        surround3D = Surround3DConfig(enabled = false),
        monoBass = MonoBassConfig(enabled = false),
        tapeWarmth = TapeWarmthConfig(enabled = false),
        eightD = EightDRotationConfig(enabled = false),
        vinylCrackleEnabled = false,
        loudnessBoostDb = 0f,
        limiterGrDb = 0f,
        usbBitPerfectActive = false,
        usbBitPerfectRequested = false
    )

    private fun labels(a: AcousticsState) = soundChainStages(a).map { it.label }

    @Test
    fun withNothingOnThePathIsEmpty() {
        assertEquals(emptyList<String>(), labels(quiet))
        assertEquals(0, soundEffectCount(soundChainStages(quiet)))
    }

    @Test
    fun theFactoryStateShowsOnlyTheEqualiser() {
        assertEquals(listOf("EQ"), labels(AcousticsState()))
    }

    @Test
    fun stagesFollowTheProcessingOrder() {
        val everything = quiet.copy(
            speedMultiplier = 1.25f,
            pitchMultiplier = 0.9f,
            voiceClarity = VoiceClarityConfig(enabled = true),
            eqEnabled = true,
            tapeWarmth = TapeWarmthConfig(enabled = true),
            monoBass = MonoBassConfig(enabled = true),
            crossfeed = CrossfeedConfig(enabled = true),
            stage3D = Stage3DConfig(enabled = true),
            surround3D = Surround3DConfig(enabled = true),
            eightD = EightDRotationConfig(enabled = true),
            vinylCrackleEnabled = true,
            loudnessBoostDb = 3f,
            limiterGrDb = 2f
        )
        assertEquals(
            listOf(
                "Speed", "Pitch", "Voice", "EQ", "Warmth", "Mono bass", "Crossfeed",
                "Stage", "Surround", "8D", "Crackle", "Boost", "Limiter"
            ),
            labels(everything)
        )
    }

    @Test
    fun theLimiterAppearsOnlyWhileItIsReducingGain() {
        assertFalse("Limiter" in labels(quiet.copy(limiterGrDb = 0.05f)))
        assertTrue("Limiter" in labels(quiet.copy(limiterGrDb = 0.1f)))
    }

    @Test
    fun theLimiterAndDirectUsbAreNotCountedAsEffects() {
        val a = quiet.copy(eqEnabled = true, crossfeed = CrossfeedConfig(enabled = true), limiterGrDb = 3f)
        assertEquals(3, soundChainStages(a).size)
        assertEquals(2, soundEffectCount(soundChainStages(a)))
        assertEquals(0, soundEffectCount(soundChainStages(quiet.copy(usbBitPerfectActive = true))))
    }

    @Test
    fun directUsbReplacesTheWholeChain() {
        val a = quiet.copy(
            usbBitPerfectActive = true,
            eqEnabled = true,
            surround3D = Surround3DConfig(enabled = true),
            limiterGrDb = 4f
        )
        val stages = soundChainStages(a)
        assertEquals(1, stages.size)
        assertEquals("Direct USB", stages.single().label)
        assertEquals(SoundTarget.OUTPUT, stages.single().target)
    }

    @Test
    fun chipsLeadToTheTabThatHoldsTheirControls() {
        val a = quiet.copy(
            eqEnabled = true,
            stage3D = Stage3DConfig(enabled = true),
            surround3D = Surround3DConfig(enabled = true),
            tapeWarmth = TapeWarmthConfig(enabled = true),
            limiterGrDb = 1f
        )
        val targets = soundChainStages(a).associate { it.label to it.target }
        assertEquals(SoundTarget.TONE, targets["EQ"])
        assertEquals(SoundTarget.SPACE, targets["Stage"])
        assertEquals(SoundTarget.SURROUND, targets["Surround"])
        assertEquals(SoundTarget.EXTRAS, targets["Warmth"])
        assertEquals(SoundTarget.OUTPUT, targets["Limiter"])
        assertNull(SoundTarget.SURROUND.group)
        assertEquals(SoundGroup.TONE, SoundTarget.TONE.group)
    }

    @Test
    fun everyTabHasATargetAndEveryTargetWithAGroupHasATab() {
        val groupTargets = SoundTarget.entries.mapNotNull { it.group }.toSet()
        assertEquals(SoundGroup.entries.toSet(), groupTargets)
    }

    @Test
    fun tabDotsFollowWhatIsSwitchedOn() {
        for (group in SoundGroup.entries) {
            assertFalse("$group should be quiet", soundGroupIsActive(group, quiet, crossfadeSeconds = 0))
        }
        assertTrue(soundGroupIsActive(SoundGroup.TONE, quiet.copy(eqEnabled = true), 0))
        assertTrue(soundGroupIsActive(SoundGroup.TONE, quiet.copy(voiceClarity = VoiceClarityConfig(enabled = true)), 0))
        assertTrue(soundGroupIsActive(SoundGroup.SPACE, quiet.copy(stage3D = Stage3DConfig(enabled = true)), 0))
        assertTrue(soundGroupIsActive(SoundGroup.OUTPUT, quiet.copy(usbBitPerfectRequested = true), 0))
        assertTrue(soundGroupIsActive(SoundGroup.EXTRAS, quiet.copy(eightD = EightDRotationConfig(enabled = true)), 0))
        assertTrue(soundGroupIsActive(SoundGroup.EXTRAS, quiet, crossfadeSeconds = 4))
        assertTrue(soundGroupIsActive(SoundGroup.EXTRAS, quiet.copy(speedMultiplier = 1.5f), 0))
    }

    @Test
    fun hiResDetectionMatchesTheOldHardwareCard() {
        assertTrue(isHiResStreamLabel("FLAC, 24-bit, 96 kHz"))
        assertTrue(isHiResStreamLabel("flac 16-bit 192 khz"))
        assertTrue(isHiResStreamLabel("PCM 32-bit 48 kHz"))
        assertTrue(isHiResStreamLabel("DSD 352.8 kHz"))
        assertFalse(isHiResStreamLabel("MP3, 44.1 kHz"))
        assertFalse(isHiResStreamLabel("FLAC, 16-bit, 44.1 kHz"))
        assertFalse(isHiResStreamLabel("Ready"))
    }

    @Test
    fun outputTypesGetFriendlyNames() {
        assertEquals("USB DAC", soundOutputTypeLabel("USB DAC"))
        assertEquals("USB audio", soundOutputTypeLabel("USB AUDIO"))
        assertEquals("Bluetooth", soundOutputTypeLabel("BLUETOOTH"))
        assertEquals("Bluetooth LE", soundOutputTypeLabel("BLE AUDIO"))
        assertEquals("Wired", soundOutputTypeLabel("WIRED"))
        assertEquals("Speaker", soundOutputTypeLabel("INTERNAL"))
        assertEquals("HDMI", soundOutputTypeLabel("HDMI"))
    }
}
