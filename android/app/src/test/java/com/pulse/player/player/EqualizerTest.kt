package com.pulse.player.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerTest {

    private class FakePreferences(
        @JvmField var enabled: Boolean = false,
        @JvmField var presetKey: String? = EqualizerPreset.FLAT.key,
        @JvmField var customLevelsRaw: String? = ""
    ) : EqualizerPreferences {
        var saveCount: Int = 0
        override fun getEnabled(): Boolean = enabled
        override fun getPresetKey(): String? = presetKey
        override fun getCustomLevelsRaw(): String? = customLevelsRaw
        override fun save(enabled: Boolean, presetKey: String, customLevelsRaw: String) {
            this.enabled = enabled
            this.presetKey = presetKey
            this.customLevelsRaw = customLevelsRaw
            saveCount++
        }
    }

    private class FakeEngine(
        val sessionId: Int,
        private val centerFreqsMilliHz: List<Int> = listOf(60_000, 230_000, 910_000, 3_600_000, 14_000_000),
        override val minLevelMb: Int = -1500,
        override val maxLevelMb: Int = 1500,
        var failOnApply: Boolean = false
    ) : EqualizerEngine {
        override val bandCount: Int = centerFreqsMilliHz.size
        val levels = IntArray(bandCount)
        @JvmField var enabled: Boolean = false
        var released: Boolean = false

        override fun getCenterFreqMilliHz(bandIndex: Int): Int = centerFreqsMilliHz[bandIndex]

        override fun getBandLevelMb(bandIndex: Int): Int = levels[bandIndex]

        override fun setBandLevelMb(bandIndex: Int, levelMb: Int) {
            if (failOnApply) throw RuntimeException("control failure")
            levels[bandIndex] = levelMb
        }

        override fun setEnabled(enabled: Boolean) {
            if (failOnApply) throw RuntimeException("enable failure")
            this.enabled = enabled
        }

        override fun release() {
            released = true
        }
    }

    @Test
    fun defaultsOffAndFlat() {
        val prefs = FakePreferences()
        val engine = FakeEngine(sessionId = 10)
        val controller = EqualizerController { engine }

        controller.attach(prefs, owner = "svc", initialSessionId = 10)

        val state = controller.state.value
        assertFalse(state.enabled)
        assertEquals(EqualizerPreset.FLAT, state.preset)
        assertEquals(EqualizerStatus.OFF, state.status)
        assertTrue(state.hasSession)
        assertTrue(state.isSupported)
        assertTrue(state.isFlat)
        assertEquals(5, state.bands.size)
        assertFalse(engine.enabled)
    }

    @Test
    fun presetShapesFollowFrequencyCurves() {
        val freqs5 = listOf(60_000, 230_000, 910_000, 3_600_000, 14_000_000)

        val bass = EqualizerMath.resolveLevelsForPreset(
            EqualizerPreset.BASS_BOOST, freqs5, emptyList(), -1500, 1500
        )
        assertTrue("bass should boost 60 Hz strongly", bass[0] > bass[1])
        assertTrue("bass should taper toward mids", bass[1] > bass[2])
        assertEquals("bass should leave highs flat", 0, bass[4])
        assertTrue("bass should stay moderate (<= 5 dB)", bass.all { it in -500..500 })

        val vocal = EqualizerMath.resolveLevelsForPreset(
            EqualizerPreset.VOCAL, freqs5, emptyList(), -1500, 1500
        )
        assertTrue("vocal should boost 910 Hz/3.6 kHz over lows", vocal[2] > vocal[0] && vocal[3] > vocal[0])
        assertTrue("vocal should stay moderate", vocal.all { it in -500..500 })

        val electronic = EqualizerMath.resolveLevelsForPreset(
            EqualizerPreset.ELECTRONIC, freqs5, emptyList(), -1500, 1500
        )
        assertTrue("electronic should form moderate V shape", electronic[0] > electronic[2] && electronic[4] > electronic[2])
        assertTrue("electronic should stay moderate", electronic.all { it in -500..500 })

        val flat = EqualizerMath.resolveLevelsForPreset(
            EqualizerPreset.FLAT, freqs5, listOf(300, -200, 100, 400, -300), -1500, 1500
        )
        assertEquals(listOf(0, 0, 0, 0, 0), flat)
    }

    @Test
    fun clampsToDeviceBoundsAndHandlesInvalidDb() {
        assertEquals(-600, EqualizerMath.clampLevelMb(-2000, -600, 800))
        assertEquals(800, EqualizerMath.clampLevelMb(1500, -600, 800))
        assertEquals(0, EqualizerMath.dbToMb(Float.NaN, -1000, 1000))
        assertEquals(0, EqualizerMath.dbToMb(Float.POSITIVE_INFINITY, -1000, 1000))
        assertEquals(350, EqualizerMath.dbToMb(3.5f, -1000, 1000))
        assertEquals(-1000, EqualizerMath.dbToMb(-20f, -1000, 1000))

        val tightBass = EqualizerMath.presetGainMb(EqualizerPreset.BASS_BOOST, 60_000, -300, 250)
        assertEquals(250, tightBass)
    }

    @Test
    fun manualChangesAreIndependentAndPreserveCustomAcrossPresets() {
        val prefs = FakePreferences()
        val engine = FakeEngine(sessionId = 7)
        val controller = EqualizerController { engine }
        controller.attach(prefs, owner = "svc", initialSessionId = 7)

        controller.setEnabled(true)
        controller.setBandLevelDb(0, 4.0f)
        controller.setBandLevelDb(3, -2.5f)

        val afterManual = controller.state.value
        assertEquals(EqualizerPreset.CUSTOM, afterManual.preset)
        assertEquals(listOf(400, 0, 0, -250, 0), afterManual.bands.map { it.levelMb })
        assertEquals(listOf(400, 0, 0, -250, 0), afterManual.customLevelsMb)

        controller.selectPreset(EqualizerPreset.BASS_BOOST)
        assertEquals(EqualizerPreset.BASS_BOOST, controller.state.value.preset)
        assertEquals(listOf(400, 0, 0, -250, 0), controller.state.value.customLevelsMb)

        controller.resetFlat()
        assertEquals(EqualizerPreset.FLAT, controller.state.value.preset)
        assertTrue(controller.state.value.isFlat)
        assertEquals(listOf(400, 0, 0, -250, 0), controller.state.value.customLevelsMb)

        controller.selectPreset(EqualizerPreset.CUSTOM)
        assertEquals(EqualizerPreset.CUSTOM, controller.state.value.preset)
        assertEquals(listOf(400, 0, 0, -250, 0), controller.state.value.bands.map { it.levelMb })
        assertEquals(400, engine.levels[0])
        assertEquals(-250, engine.levels[3])
    }

    @Test
    fun persistsAndRestoresManualCustomSettings() {
        val prefs = FakePreferences()
        val engine1 = FakeEngine(sessionId = 1)
        val controller1 = EqualizerController { engine1 }
        controller1.attach(prefs, owner = "svc1", initialSessionId = 1)
        controller1.setEnabled(true)
        controller1.setBandLevelMb(2, 300)
        controller1.detach("svc1")

        assertTrue(engine1.released)
        assertTrue(prefs.enabled)
        assertEquals(EqualizerPreset.CUSTOM.key, prefs.presetKey)

        val engine2 = FakeEngine(sessionId = 2)
        val controller2 = EqualizerController { engine2 }
        controller2.attach(prefs, owner = "svc2", initialSessionId = 2)

        val restored = controller2.state.value
        assertTrue(restored.enabled)
        assertEquals(EqualizerPreset.CUSTOM, restored.preset)
        assertEquals(EqualizerStatus.ACTIVE, restored.status)
        assertEquals(300, restored.bands[2].levelMb)
        assertTrue(engine2.enabled)
        assertEquals(300, engine2.levels[2])
    }

    @Test
    fun handlesSessionTransitionsAndReleasesPreviousEngines() {
        val prefs = FakePreferences(enabled = true)
        val created = mutableListOf<FakeEngine>()
        val controller = EqualizerController { sessionId ->
            FakeEngine(sessionId = sessionId).also { created.add(it) }
        }

        controller.attach(prefs, owner = "svc", initialSessionId = 0)
        assertEquals(0, created.size)
        assertEquals(EqualizerStatus.WAITING_SESSION, controller.state.value.status)

        controller.onAudioSessionIdChanged(11)
        assertEquals(1, created.size)
        assertFalse(created[0].released)
        assertEquals(EqualizerStatus.ACTIVE, controller.state.value.status)

        // Same session id should not recreate or release
        controller.onAudioSessionIdChanged(11)
        assertEquals(1, created.size)
        assertFalse(created[0].released)

        // New session releases previous and attaches new
        controller.onAudioSessionIdChanged(22)
        assertEquals(2, created.size)
        assertTrue(created[0].released)
        assertFalse(created[1].released)
        assertEquals(EqualizerStatus.ACTIVE, controller.state.value.status)

        // Invalid session releases active engine
        controller.onAudioSessionIdChanged(0)
        assertTrue(created[1].released)
        assertEquals(EqualizerStatus.WAITING_SESSION, controller.state.value.status)

        controller.detach("svc")
        assertFalse(controller.state.value.hasSession)
    }

    @Test
    fun handlesUnsupportedDeviceAndControlErrorsGracefully() {
        val prefs = FakePreferences(enabled = true)

        val unsupportedController = EqualizerController {
            throw EqualizerEngineUnsupportedException("no eq")
        }
        unsupportedController.attach(prefs, owner = "svc", initialSessionId = 5)
        assertFalse(unsupportedController.state.value.isSupported)
        assertEquals(EqualizerStatus.UNSUPPORTED, unsupportedController.state.value.status)

        val failingEngine = FakeEngine(sessionId = 9, failOnApply = true)
        val errorController = EqualizerController { failingEngine }
        errorController.attach(prefs, owner = "svc", initialSessionId = 9)
        assertEquals(EqualizerStatus.ERROR, errorController.state.value.status)
    }

    @Test
    fun skipsBandWritesWhenDisabledAndDisablesOnBandWriteFailure() {
        val prefs = FakePreferences()
        val freqs = listOf(60_000, 230_000, 910_000, 3_600_000, 14_000_000)
        var failBandWrites = false
        var bandWriteCalls = 0
        var engineEnabled = false
        var released = false
        val levels = IntArray(freqs.size)

        val engine = object : EqualizerEngine {
            override val bandCount: Int = freqs.size
            override val minLevelMb: Int = -1500
            override val maxLevelMb: Int = 1500

            override fun getCenterFreqMilliHz(bandIndex: Int): Int = freqs[bandIndex]

            override fun getBandLevelMb(bandIndex: Int): Int = levels[bandIndex]

            override fun setBandLevelMb(bandIndex: Int, levelMb: Int) {
                bandWriteCalls++
                if (failBandWrites) throw RuntimeException("band write failure")
                levels[bandIndex] = levelMb
            }

            override fun setEnabled(enabled: Boolean) {
                engineEnabled = enabled
            }

            override fun release() {
                released = true
            }
        }

        val controller = EqualizerController { engine }
        controller.attach(prefs, owner = "svc", initialSessionId = 42)
        assertEquals(0, bandWriteCalls)
        assertFalse(engineEnabled)
        assertEquals(EqualizerStatus.OFF, controller.state.value.status)

        controller.setEnabled(true)
        assertTrue(engineEnabled)
        assertEquals(EqualizerStatus.ACTIVE, controller.state.value.status)

        failBandWrites = true
        controller.setBandLevelMb(1, 300)
        assertEquals(EqualizerStatus.ERROR, controller.state.value.status)
        assertFalse(engineEnabled)
        assertFalse(released)

        val writesBeforeDisable = bandWriteCalls
        controller.setEnabled(false)
        assertEquals(writesBeforeDisable, bandWriteCalls)
        assertFalse(engineEnabled)
        assertEquals(EqualizerStatus.OFF, controller.state.value.status)
    }
}
