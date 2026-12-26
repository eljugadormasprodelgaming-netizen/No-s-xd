package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.example.data.model.EqualizerBandUi
import com.example.data.model.EqualizerPreset
import com.example.data.model.EqualizerState
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class EqualizerController(
    private val prefsRepo: UserPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var attachedSessionId: Int = 0
    private var minLevelMb: Short = -1500
    private var maxLevelMb: Short = 1500

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    init {
        scope.launch {
            val saved = prefsRepo.preferences.first()
            val preset = EqualizerPreset.entries.find { it.name == saved.eqPresetName }
            val parsedBands = saved.eqBandLevelsCsv
                .split(",")
                .mapNotNull { it.toFloatOrNull() }
                .takeIf { it.size == 5 }
            val initialBands = EqualizerState.defaultBands().mapIndexed { idx, band ->
                val level = parsedBands?.getOrNull(idx)
                    ?: preset?.gainsNormalized?.getOrNull(idx)
                    ?: 0f
                band.copy(normalizedLevel = level.coerceIn(-1f, 1f))
            }
            _state.update {
                it.copy(
                    isEnabled = saved.eqEnabled,
                    bassBoost = saved.eqBassBoost.coerceIn(0f, 1f),
                    selectedPreset = preset,
                    bands = initialBands
                )
            }
        }

        scope.launch {
            AudioSessionBridge.audioSessionId.collect { sessionId ->
                if (sessionId > 0) {
                    attachToSession(sessionId)
                } else {
                    releaseEffects()
                }
            }
        }
    }

    private fun attachToSession(sessionId: Int) {
        if (sessionId == attachedSessionId && equalizer != null) return
        releaseEffects()
        attachedSessionId = sessionId

        val eqResult = runCatching {
            val eq = Equalizer(0, sessionId)
            val range = eq.bandLevelRange
            minLevelMb = range[0]
            maxLevelMb = range[1]
            val bandCount = eq.numberOfBands.toInt()
            val currentBands = _state.value.bands

            val mappedBands = (0 until bandCount).map { i ->
                val freqHz = eq.getCenterFreq(i.toShort()) / 1000
                val label = if (freqHz >= 1000) {
                    val khz = freqHz / 1000f
                    if (khz % 1f == 0f) "${khz.toInt()} kHz" else "%.1f kHz".format(khz)
                } else {
                    "$freqHz Hz"
                }
                val savedNorm = currentBands.getOrNull(i)?.normalizedLevel ?: 0f
                EqualizerBandUi(
                    index = i.toShort(),
                    label = label,
                    normalizedLevel = savedNorm
                )
            }

            equalizer = eq
            eq.enabled = _state.value.isEnabled
            mappedBands.forEach { applyBandToHardware(it.index, it.normalizedLevel) }

            val bb = runCatching {
                BassBoost(0, sessionId).apply {
                    enabled = _state.value.isEnabled
                    if (strengthSupported) {
                        setStrength((_state.value.bassBoost * 1000f).roundToInt().toShort())
                    }
                }
            }.getOrNull()
            bassBoost = bb

            _state.update {
                it.copy(
                    isSupported = true,
                    isSessionAttached = true,
                    bands = mappedBands
                )
            }
        }

        if (eqResult.isFailure) {
            _state.update {
                it.copy(
                    isSupported = false,
                    isSessionAttached = false
                )
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(isEnabled = enabled) }
        runCatching { equalizer?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled }
        persist()
    }

    fun applyPreset(preset: EqualizerPreset) {
        val updatedBands = _state.value.bands.mapIndexed { idx, band ->
            val gain = preset.gainsNormalized.getOrElse(idx) {
                preset.gainsNormalized.lastOrNull() ?: 0f
            }.coerceIn(-1f, 1f)
            applyBandToHardware(band.index, gain)
            band.copy(normalizedLevel = gain)
        }
        val shouldEnable = if (!_state.value.isEnabled && preset != EqualizerPreset.FLAT) {
            runCatching { equalizer?.enabled = true }
            runCatching { bassBoost?.enabled = true }
            true
        } else {
            _state.value.isEnabled
        }
        _state.update {
            it.copy(
                isEnabled = shouldEnable,
                selectedPreset = preset,
                bands = updatedBands
            )
        }
        persist()
    }

    fun setBandLevel(bandIndex: Short, normalized: Float) {
        val clamped = normalized.coerceIn(-1f, 1f)
        applyBandToHardware(bandIndex, clamped)
        _state.update { current ->
            current.copy(
                selectedPreset = null,
                bands = current.bands.map {
                    if (it.index == bandIndex) it.copy(normalizedLevel = clamped) else it
                }
            )
        }
        persist()
    }

    fun setBassBoost(normalized: Float) {
        val clamped = normalized.coerceIn(0f, 1f)
        runCatching {
            bassBoost?.let {
                if (it.strengthSupported) {
                    it.setStrength((clamped * 1000f).roundToInt().toShort())
                }
            }
        }
        _state.update { it.copy(bassBoost = clamped) }
        persist()
    }

    fun reset() {
        applyPreset(EqualizerPreset.FLAT)
        setBassBoost(0f)
    }

    private fun applyBandToHardware(index: Short, normalized: Float) {
        val eq = equalizer ?: return
        val level = if (normalized >= 0f) {
            (normalized * maxLevelMb).roundToInt().toShort()
        } else {
            (-normalized * minLevelMb).roundToInt().toShort()
        }
        runCatching { eq.setBandLevel(index, level) }
    }

    private fun persist() {
        val current = _state.value
        scope.launch {
            prefsRepo.setEqState(
                enabled = current.isEnabled,
                presetName = current.selectedPreset?.name,
                bassBoost = current.bassBoost,
                bandLevels = current.bands.map { it.normalizedLevel }
            )
        }
    }

    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
        _state.update { it.copy(isSessionAttached = false) }
    }
}
