package com.compass.app.ui.metal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.app.data.SettingsRepository
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.MetalDetectorMode
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.SensorBias
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Feature state holder for Metal / EMF Detector settings and per-device sensor bias calibration.
 */
class MetalDetectorStateHolder(
    private val settingsRepository: SettingsRepository,
    private val scope: CoroutineScope,
) {
    fun setSensitivity(sensitivity: MetalDetectorSensitivity) = persist("MetalSensitivity") {
        settingsRepository.setMetalDetectorSensitivity(sensitivity)
    }

    fun setDefaultMode(mode: MetalDetectorMode) = persist("MetalMode") {
        settingsRepository.setMetalDetectorDefaultMode(mode)
    }

    fun setAudioStyle(style: MetalAudioStyle) = persist("MetalAudioStyle") {
        settingsRepository.setMetalDetectorAudioStyle(style)
    }

    fun setSoundEnabled(enabled: Boolean) = persist("MetalSound") {
        settingsRepository.setMetalDetectorSoundEnabled(enabled)
    }

    fun setHapticsEnabled(enabled: Boolean) = persist("MetalHaptics") {
        settingsRepository.setMetalDetectorHapticsEnabled(enabled)
    }

    fun setGraphWindowSeconds(seconds: Int) = persist("MetalGraphWindow") {
        settingsRepository.setMetalDetectorGraphWindowSeconds(seconds)
    }

    fun saveSensorBias(bias: SensorBias) = persist("MetalBiasSave") {
        settingsRepository.saveMetalDetectorSensorBias(bias)
    }

    fun clearSensorBias() = persist("MetalBiasClear") {
        settingsRepository.clearMetalDetectorSensorBias()
    }

    fun markInfoShown() = persist("MetalInfoShown") {
        settingsRepository.setHasShownMetalDetectorInfo(true)
    }

    private inline fun persist(tag: String, crossinline block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }
                .onFailure { err -> AppErrorReporter.recordError(tag, err) }
        }
    }
}

/**
 * Dedicated feature ViewModel for Metal / EMF Detector preferences and calibration storage.
 */
class MetalDetectorViewModel(
    settingsRepository: SettingsRepository,
) : ViewModel() {
    private val holder = MetalDetectorStateHolder(settingsRepository, viewModelScope)

    fun setSensitivity(sensitivity: MetalDetectorSensitivity) = holder.setSensitivity(sensitivity)
    fun setDefaultMode(mode: MetalDetectorMode) = holder.setDefaultMode(mode)
    fun setAudioStyle(style: MetalAudioStyle) = holder.setAudioStyle(style)
    fun setSoundEnabled(enabled: Boolean) = holder.setSoundEnabled(enabled)
    fun setHapticsEnabled(enabled: Boolean) = holder.setHapticsEnabled(enabled)
    fun setGraphWindowSeconds(seconds: Int) = holder.setGraphWindowSeconds(seconds)
    fun saveSensorBias(bias: SensorBias) = holder.saveSensorBias(bias)
    fun clearSensorBias() = holder.clearSensorBias()
    fun markInfoShown() = holder.markInfoShown()
}
