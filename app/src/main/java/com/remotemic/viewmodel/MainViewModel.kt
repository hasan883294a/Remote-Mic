package com.remotemic.viewmodel

import android.app.Application
import android.content.Context
import android.net.wifi.WifiManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.remotemic.audio.AudioEngine
import com.remotemic.audio.BluetoothAudioManager
import com.remotemic.audio.CaptureScenario
import com.remotemic.hotspot.HotspotManager
import com.remotemic.record.Recorder
import com.remotemic.service.MicForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class UiState(
    val isLive: Boolean = false,
    val gain: Float = 1.0f,
    val scenario: CaptureScenario = CaptureScenario.SPEAKER_NEARBY,
    val level: Float = 0f,
    val streamUrl: String = "",
    val hotspotSsid: String? = null,
    val hotspotPass: String? = null,
    val isRecording: Boolean = false,
    val recordingFile: String? = null,
    val bluetoothOn: Boolean = true,
    val bluetoothConnected: Boolean = false,
    val bluetoothDevice: String? = null
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val hotspot = HotspotManager(app)
    private val recorder = Recorder(app)
    private val bluetooth = BluetoothAudioManager(app)

    init {
        bluetooth.onStateChanged = { connected, name ->
            _state.value = _state.value.copy(bluetoothConnected = connected, bluetoothDevice = name)
        }
        bluetooth.refresh()
    }

    override fun onCleared() {
        super.onCleared()
        bluetooth.release()
    }

    fun refreshBluetooth() {
        bluetooth.refresh()
    }

    fun start(context: Context) {
        MicForegroundService.start(context)
        viewModelScope.launch {
            kotlinx.coroutines.delay(500)
            val svc = MicForegroundService.instance
            val engine = svc?.audioEngine
            engine?.onLevel = { lvl -> _state.value = _state.value.copy(level = lvl) }
            engine?.configure(com.remotemic.audio.AudioConfig(scenario = _state.value.scenario, gain = _state.value.gain))
            bluetooth.refresh()
            val ip = getLocalIp(context)
            _state.value = _state.value.copy(isLive = true, streamUrl = "http://$ip:8080/")
        }
    }

    fun stop(context: Context) {
        MicForegroundService.instance?.audioEngine?.stop()
        MicForegroundService.stop(context)
        _state.value = _state.value.copy(isLive = false)
    }

    fun setGain(g: Float) {
        _state.value = _state.value.copy(gain = g)
        MicForegroundService.instance?.audioEngine?.setGain(g)
    }

    fun setScenario(s: CaptureScenario) {
        _state.value = _state.value.copy(scenario = s)
        MicForegroundService.instance?.audioEngine?.setScenario(s)
    }

    fun startHotspot() {
        hotspot.start(
            onResult = { ssid, pass -> _state.value = _state.value.copy(hotspotSsid = ssid, hotspotPass = pass) },
            onError = { }
        )
    }

    fun stopHotspot() = hotspot.stop()

    fun toggleRecording() {
        if (recorder.isRecording) {
            recorder.stop()
            _state.value = _state.value.copy(isRecording = false, recordingFile = recorder.outputFile?.absolutePath)
        } else {
            recorder.start()
            _state.value = _state.value.copy(isRecording = true)
        }
    }

    private fun getLocalIp(context: Context): String {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ip = wm.connectionInfo.ipAddress
        return if (ip == 0) "127.0.0.1" else
            "${ip and 0xFF}.${(ip shr 8) and 0xFF}.${(ip shr 16) and 0xFF}.${(ip shr 24) and 0xFF}"
    }
}
