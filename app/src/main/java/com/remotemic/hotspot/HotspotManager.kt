package com.remotemic.hotspot

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build

class HotspotManager(private val context: Context) {
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null

    fun start(onResult: (String?, String?) -> Unit, onError: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            onError("Hotspot requires Android 8+")
            return
        }
        wifiManager.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
            override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation?) {
                this@HotspotManager.reservation = reservation
                val config = reservation?.wifiConfiguration
                onResult(config?.SSID, config?.preSharedKey)
            }
            override fun onStopped() { reservation = null }
            override fun onFailed(reason: Int) { onError("Hotspot failed: $reason") }
        }, null)
    }

    fun stop() {
        reservation?.close()
        reservation = null
    }
}