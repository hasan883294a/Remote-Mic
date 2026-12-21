package com.remotemic.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.remotemic.audio.CaptureScenario
import com.remotemic.viewmodel.MainViewModel

@Composable
fun MainScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val ctx = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Remote Mic", style = MaterialTheme.typography.headlineMedium)
        StatusCard(state.isLive, state.level)
        BluetoothCard(state.bluetoothConnected, state.bluetoothDevice,
            onOpenSettings = { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
            onRefresh = { vm.refreshBluetooth() }
        )
        Button(onClick = {
            if (state.isLive) vm.stop(ctx) else vm.start(ctx)
        }, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.isLive) "Stop microphone" else "Start microphone")
        }
        Text("Gain: ${"%.2f".format(state.gain)}")
        Slider(value = state.gain, onValueChange = { vm.setGain(it) }, valueRange = 0.5f..4f)
        ScenarioSelector(state.scenario) { vm.setScenario(it) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Wi-Fi stream", style = MaterialTheme.typography.titleMedium)
                Text(state.streamUrl.ifEmpty { "Start to get link" })
                if (state.streamUrl.isNotEmpty()) QRCodeImage(state.streamUrl)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Hotspot", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.startHotspot() }) { Text("Start hotspot") }
                    TextButton(onClick = { vm.stopHotspot() }) { Text("Stop") }
                }
                if (state.hotspotSsid != null) {
                    Text("SSID: ${state.hotspotSsid}")
                    Text("Password: ${state.hotspotPass}")
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Recording", style = MaterialTheme.typography.titleMedium)
                Button(onClick = { vm.toggleRecording() }) {
                    Text(if (state.isRecording) "Stop recording" else "Start recording")
                }
                if (state.recordingFile != null) Text("Saved: ${state.recordingFile}")
            }
        }
    }
}

@Composable
fun BluetoothCard(connected: Boolean, deviceName: String?, onOpenSettings: () -> Unit, onRefresh: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("Bluetooth output", style = MaterialTheme.typography.titleMedium)
            Text(if (connected) "Connected: ${deviceName ?: "Bluetooth device"}" else "No Bluetooth device connected")
            Text("Pair a Bluetooth speaker or headset in system settings, then return here.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button(onClick = onOpenSettings) { Text("Open Bluetooth settings") }
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        }
    }
}

@Composable
fun StatusCard(isLive: Boolean, level: Float) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (isLive) "LIVE" else "READY", style = MaterialTheme.typography.headlineLarge,
                color = if (isLive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            LinearProgressIndicator(progress = { level.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}

@Composable
fun ScenarioSelector(current: CaptureScenario, onChange: (CaptureScenario) -> Unit) {
    Column {
        Text("Capture scenario", style = MaterialTheme.typography.titleMedium)
        CaptureScenario.values().forEach { s ->
            TextButton(onClick = { onChange(s) }) {
                Text("${if (s == current) "● " else ""}${s.name.replace('_', ' ')}")
            }
        }
    }
}

@Composable
fun QRCodeImage(content: String) {
    val bmp = try {
        val writer = QRCodeWriter()
        val matrix = writer.encode(content, BarcodeFormat.QR_CODE, 256, 256)
        val w = matrix.width; val h = matrix.height
        val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.RGB_565)
        for (x in 0 until w) for (y in 0 until h) {
            bitmap.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
        bitmap
    } catch (e: Exception) { null }
    if (bmp != null) {
        androidx.compose.foundation.Image(bitmap = bmp.asImageBitmap(), contentDescription = "QR")
    }
}
