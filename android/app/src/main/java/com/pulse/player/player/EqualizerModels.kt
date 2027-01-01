package com.pulse.player.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

enum class EqualizerPreset(val key: String) {
    FLAT("flat"),
    BASS_BOOST("bass_boost"),
    VOCAL("vocal"),
    ELECTRONIC("electronic"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): EqualizerPreset {
            return entries.firstOrNull { it.key == key } ?: FLAT
        }
    }
}

enum class EqualizerStatus {
    OFF,
    ACTIVE,
    WAITING_SESSION,
    UNSUPPORTED,
    ERROR
}

data class EqualizerBand(
    val index: Int,
    val centerFreqMilliHz: Int,
    val levelMb: Int
) {
    val centerFreqHz: Int
        get() = (centerFreqMilliHz / 1000).coerceAtLeast(1)

    fun formatFrequency(): String = EqualizerMath.formatFrequency(centerFreqMilliHz)
    fun formatLevelDb(): String = EqualizerMath.formatDb(levelMb)
}

data class EqualizerState(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val minLevelMb: Int = EqualizerMath.DEFAULT_MIN_LEVEL_MB,
    val maxLevelMb: Int = EqualizerMath.DEFAULT_MAX_LEVEL_MB,
    val bands: List<EqualizerBand> = emptyList(),
    val customLevelsMb: List<Int> = emptyList(),
    val status: EqualizerStatus = EqualizerStatus.OFF,
    val hasSession: Boolean = false,
    val isSupported: Boolean = true
) {
    val isFlat: Boolean
        get() = bands.all { it.levelMb == 0 }
}

object EqualizerMath {
    const val DEFAULT_MIN_LEVEL_MB = -1500
    const val DEFAULT_MAX_LEVEL_MB = 1500

    private val BASS_BOOST_ANCHORS = listOf(
        31.0 to 450.0,
        60.0 to 450.0,
        125.0 to 350.0,
        230.0 to 200.0,
        460.0 to 50.0,
        910.0 to 0.0,
        16000.0 to 0.0
    )

    private val VOCAL_ANCHORS = listOf(
        31.0 to -100.0,
        80.0 to -100.0,
        230.0 to 0.0,
        500.0 to 200.0,
        1000.0 to 350.0,
        2000.0 to 350.0,
        3600.0 to 300.0,
        6000.0 to 100.0,
        10000.0 to 0.0,
        16000.0 to 0.0
    )

    private val ELECTRONIC_ANCHORS = listOf(
        31.0 to 400.0,
        60.0 to 400.0,
        125.0 to 250.0,
        250.0 to 50.0,
        500.0 to -50.0,
        1000.0 to -150.0,
        2500.0 to 50.0,
        4000.0 to 250.0,
        8000.0 to 300.0,
        14000.0 to 350.0,
        16000.0 to 350.0
    )

    fun clampLevelMb(levelMb: Int, minMb: Int, maxMb: Int): Int {
        val low = minOf(minMb, maxMb)
        val high = maxOf(minMb, maxMb)
        return levelMb.coerceIn(low, high)
    }

    fun mbToDb(levelMb: Int): Float = levelMb / 100f

    fun dbToMb(levelDb: Float, minMb: Int, maxMb: Int): Int {
        if (!levelDb.isFinite()) return clampLevelMb(0, minMb, maxMb)
        return clampLevelMb((levelDb * 100f).roundToInt(), minMb, maxMb)
    }

    fun formatDb(levelMb: Int): String {
        val db = mbToDb(levelMb)
        val normalized = if (db == -0.0f) 0.0f else db
        return if (normalized > 0f) {
            String.format(Locale.US, "+%.1f dB", normalized)
        } else {
            String.format(Locale.US, "%.1f dB", normalized)
        }
    }

    fun formatFrequency(centerFreqMilliHz: Int): String {
        val hz = (centerFreqMilliHz / 1000f).coerceAtLeast(1f)
        return if (hz >= 1000f) {
            val khz = hz / 1000f
            if (khz == khz.roundToInt().toFloat()) {
                "${khz.roundToInt()} kHz"
            } else {
                String.format(Locale.US, "%.1f kHz", khz)
            }
        } else {
            "${hz.roundToInt()} Hz"
        }
    }

    fun presetGainMb(
        preset: EqualizerPreset,
        centerFreqMilliHz: Int,
        minMb: Int,
        maxMb: Int
    ): Int {
        val rawMb = when (preset) {
            EqualizerPreset.FLAT, EqualizerPreset.CUSTOM -> 0
            EqualizerPreset.BASS_BOOST -> interpolateGain(centerFreqMilliHz, BASS_BOOST_ANCHORS)
            EqualizerPreset.VOCAL -> interpolateGain(centerFreqMilliHz, VOCAL_ANCHORS)
            EqualizerPreset.ELECTRONIC -> interpolateGain(centerFreqMilliHz, ELECTRONIC_ANCHORS)
        }
        return clampLevelMb(rawMb, minMb, maxMb)
    }

    fun resolveLevelsForPreset(
        preset: EqualizerPreset,
        centerFreqsMilliHz: List<Int>,
        customLevelsMb: List<Int>,
        minMb: Int,
        maxMb: Int
    ): List<Int> {
        return centerFreqsMilliHz.mapIndexed { index, freqMilliHz ->
            if (preset == EqualizerPreset.CUSTOM) {
                clampLevelMb(customLevelsMb.getOrElse(index) { 0 }, minMb, maxMb)
            } else {
                presetGainMb(preset, freqMilliHz, minMb, maxMb)
            }
        }
    }

    fun serializeLevels(levels: List<Int>): String = levels.joinToString(",")

    fun parseLevels(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
    }

    private fun interpolateGain(centerFreqMilliHz: Int, anchors: List<Pair<Double, Double>>): Int {
        val hz = (centerFreqMilliHz / 1000.0).coerceAtLeast(1.0)
        if (hz <= anchors.first().first) return anchors.first().second.roundToInt()
        if (hz >= anchors.last().first) return anchors.last().second.roundToInt()

        val logHz = log10(hz)
        for (i in 0 until anchors.lastIndex) {
            val (f1, g1) = anchors[i]
            val (f2, g2) = anchors[i + 1]
            if (hz in f1..f2) {
                val logF1 = log10(f1)
                val logF2 = log10(f2)
                val t = if (logF2 == logF1) 0.0 else (logHz - logF1) / (logF2 - logF1)
                return (g1 + (g2 - g1) * t).roundToInt()
            }
        }
        return 0
    }
}

interface EqualizerEngine {
    val bandCount: Int
    val minLevelMb: Int
    val maxLevelMb: Int
    fun getCenterFreqMilliHz(bandIndex: Int): Int
    fun getBandLevelMb(bandIndex: Int): Int
    fun setBandLevelMb(bandIndex: Int, levelMb: Int)
    fun setEnabled(enabled: Boolean)
    fun release()
}

interface EqualizerPreferences {
    fun getEnabled(): Boolean
    fun getPresetKey(): String?
    fun getCustomLevelsRaw(): String?
    fun save(enabled: Boolean, presetKey: String, customLevelsRaw: String)
}

class EqualizerEngineUnsupportedException(message: String? = null, cause: Throwable? = null) :
    RuntimeException(message, cause)

class EqualizerController(
    private val engineFactory: (audioSessionId: Int) -> EqualizerEngine?
) {
    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private var ownerToken: Any? = null
    private var prefs: EqualizerPreferences? = null
    private var engine: EqualizerEngine? = null
    private var currentSessionId: Int = 0
    private var lastEngineErrorStatus: EqualizerStatus? = null

    fun attach(preferences: EqualizerPreferences, owner: Any, initialSessionId: Int = 0) {
        releaseEngine()
        ownerToken = owner
        prefs = preferences
        currentSessionId = 0
        lastEngineErrorStatus = null

        val restoredEnabled = preferences.getEnabled()
        val restoredPreset = EqualizerPreset.fromKey(preferences.getPresetKey())
        val restoredCustom = EqualizerMath.parseLevels(preferences.getCustomLevelsRaw())

        _state.value = EqualizerState(
            enabled = restoredEnabled,
            preset = restoredPreset,
            customLevelsMb = restoredCustom,
            status = if (restoredEnabled) EqualizerStatus.WAITING_SESSION else EqualizerStatus.OFF,
            hasSession = false,
            isSupported = true
        )

        if (initialSessionId > 0) {
            onAudioSessionIdChanged(initialSessionId)
        }
    }

    fun detach(owner: Any) {
        if (ownerToken !== owner) return
        releaseEngine()
        ownerToken = null
        prefs = null
        currentSessionId = 0
        lastEngineErrorStatus = null
        val prev = _state.value
        _state.value = prev.copy(
            hasSession = false,
            status = if (prev.enabled) EqualizerStatus.WAITING_SESSION else EqualizerStatus.OFF
        )
    }

    fun onAudioSessionIdChanged(audioSessionId: Int) {
        if (audioSessionId == currentSessionId && (audioSessionId <= 0 || engine != null)) {
            return
        }
        releaseEngine()
        currentSessionId = audioSessionId.coerceAtLeast(0)
        lastEngineErrorStatus = null

        if (currentSessionId <= 0) {
            val prev = _state.value
            _state.value = prev.copy(
                hasSession = false,
                status = if (prev.enabled) EqualizerStatus.WAITING_SESSION else EqualizerStatus.OFF
            )
            return
        }

        val created = try {
            engineFactory(currentSessionId)
        } catch (_: EqualizerEngineUnsupportedException) {
            markEngineFailure(EqualizerStatus.UNSUPPORTED)
            return
        } catch (_: UnsupportedOperationException) {
            markEngineFailure(EqualizerStatus.UNSUPPORTED)
            return
        } catch (_: IllegalArgumentException) {
            markEngineFailure(EqualizerStatus.UNSUPPORTED)
            return
        } catch (_: Throwable) {
            markEngineFailure(EqualizerStatus.ERROR)
            return
        }

        if (created == null || created.bandCount <= 0) {
            created?.let { safeRelease(it) }
            markEngineFailure(EqualizerStatus.UNSUPPORTED)
            return
        }

        val minMb = minOf(created.minLevelMb, created.maxLevelMb)
        val maxMb = maxOf(created.minLevelMb, created.maxLevelMb)
        val centerFreqs = try {
            (0 until created.bandCount).map { created.getCenterFreqMilliHz(it) }
        } catch (_: Throwable) {
            safeRelease(created)
            markEngineFailure(EqualizerStatus.ERROR)
            return
        }

        engine = created

        val prev = _state.value
        val clampedCustom = if (prev.customLevelsMb.isEmpty()) {
            List(centerFreqs.size) { 0 }
        } else {
            centerFreqs.indices.map { idx ->
                EqualizerMath.clampLevelMb(prev.customLevelsMb.getOrElse(idx) { 0 }, minMb, maxMb)
            }
        }
        val resolvedLevels = EqualizerMath.resolveLevelsForPreset(
            preset = prev.preset,
            centerFreqsMilliHz = centerFreqs,
            customLevelsMb = clampedCustom,
            minMb = minMb,
            maxMb = maxMb
        )
        val bands = centerFreqs.mapIndexed { idx, freq ->
            EqualizerBand(
                index = idx,
                centerFreqMilliHz = freq,
                levelMb = resolvedLevels[idx]
            )
        }

        val next = prev.copy(
            minLevelMb = minMb,
            maxLevelMb = maxMb,
            bands = bands,
            customLevelsMb = clampedCustom,
            hasSession = true,
            isSupported = true,
            status = if (prev.enabled) EqualizerStatus.ACTIVE else EqualizerStatus.OFF
        )
        _state.value = applyToEngine(next)
    }

    fun setEnabled(enabled: Boolean) {
        val prev = _state.value
        val status = resolveStatus(enabled = enabled, hasEngine = engine != null, isSupported = prev.isSupported)
        val next = prev.copy(enabled = enabled, status = status)
        persist(next)
        _state.value = applyToEngine(next)
    }

    fun selectPreset(preset: EqualizerPreset) {
        val prev = _state.value
        val nextBands = if (prev.bands.isEmpty()) {
            emptyList()
        } else {
            val resolved = EqualizerMath.resolveLevelsForPreset(
                preset = preset,
                centerFreqsMilliHz = prev.bands.map { it.centerFreqMilliHz },
                customLevelsMb = prev.customLevelsMb,
                minMb = prev.minLevelMb,
                maxMb = prev.maxLevelMb
            )
            prev.bands.mapIndexed { idx, band -> band.copy(levelMb = resolved[idx]) }
        }
        val next = prev.copy(
            preset = preset,
            bands = nextBands
        )
        persist(next)
        _state.value = applyToEngine(next)
    }

    fun setBandLevelMb(bandIndex: Int, levelMb: Int) {
        val prev = _state.value
        if (bandIndex !in prev.bands.indices) return
        val clamped = EqualizerMath.clampLevelMb(levelMb, prev.minLevelMb, prev.maxLevelMb)
        val nextBands = prev.bands.mapIndexed { idx, band ->
            if (idx == bandIndex) band.copy(levelMb = clamped) else band
        }
        val nextCustom = nextBands.map { it.levelMb }
        val next = prev.copy(
            preset = EqualizerPreset.CUSTOM,
            bands = nextBands,
            customLevelsMb = nextCustom
        )
        persist(next)
        _state.value = applyToEngine(next)
    }

    fun setBandLevelDb(bandIndex: Int, levelDb: Float) {
        val prev = _state.value
        setBandLevelMb(bandIndex, EqualizerMath.dbToMb(levelDb, prev.minLevelMb, prev.maxLevelMb))
    }

    fun resetFlat() {
        selectPreset(EqualizerPreset.FLAT)
    }

    private fun markEngineFailure(failureStatus: EqualizerStatus) {
        lastEngineErrorStatus = failureStatus
        val prev = _state.value
        _state.value = prev.copy(
            hasSession = false,
            isSupported = failureStatus != EqualizerStatus.UNSUPPORTED,
            status = if (prev.enabled || failureStatus == EqualizerStatus.UNSUPPORTED) {
                failureStatus
            } else {
                EqualizerStatus.OFF
            }
        )
    }

    private fun resolveStatus(enabled: Boolean, hasEngine: Boolean, isSupported: Boolean): EqualizerStatus {
        return when {
            !isSupported -> EqualizerStatus.UNSUPPORTED
            lastEngineErrorStatus != null && enabled -> lastEngineErrorStatus!!
            !enabled -> EqualizerStatus.OFF
            hasEngine -> EqualizerStatus.ACTIVE
            else -> EqualizerStatus.WAITING_SESSION
        }
    }

    private fun applyToEngine(state: EqualizerState): EqualizerState {
        val activeEngine = engine ?: return state
        return try {
            if (state.enabled) {
                state.bands.forEach { band ->
                    activeEngine.setBandLevelMb(
                        band.index,
                        EqualizerMath.clampLevelMb(band.levelMb, state.minLevelMb, state.maxLevelMb)
                    )
                }
                activeEngine.setEnabled(true)
            } else {
                activeEngine.setEnabled(false)
            }
            lastEngineErrorStatus = null
            state.copy(
                hasSession = true,
                isSupported = true,
                status = if (state.enabled) EqualizerStatus.ACTIVE else EqualizerStatus.OFF
            )
        } catch (_: Throwable) {
            val disabled = if (state.enabled) {
                try {
                    activeEngine.setEnabled(false)
                    true
                } catch (_: Throwable) {
                    false
                }
            } else {
                false
            }
            if (!disabled) {
                releaseEngine()
            }
            lastEngineErrorStatus = EqualizerStatus.ERROR
            state.copy(
                hasSession = disabled,
                status = EqualizerStatus.ERROR
            )
        }
    }

    private fun persist(state: EqualizerState) {
        prefs?.save(
            enabled = state.enabled,
            presetKey = state.preset.key,
            customLevelsRaw = EqualizerMath.serializeLevels(state.customLevelsMb)
        )
    }

    private fun releaseEngine() {
        val existing = engine
        engine = null
        if (existing != null) {
            safeRelease(existing)
        }
    }

    private fun safeRelease(target: EqualizerEngine) {
        try {
            target.release()
        } catch (_: Throwable) {
            // Never disrupt playback when releasing audio effects.
        }
    }
}
