package com.stepan.boostr.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.EngineStatusStore
import com.stepan.boostr.data.OutputDevice
import com.stepan.boostr.data.PHONE_SPEAKER

/**
 * Hlídá, kam jde zvuk (sluchátka, reproduktor…).
 * - aktuální zařízení posílá do EngineStatusStore (karta na Home)
 * - při změně zařízení načte preset, který je k němu přiřazený, nebo preset na tahle sluchátka (auto-switch)
 */
class DeviceWatcher(context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var lastKey: String? = null

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
    }

    fun start() {
        // Callback se hned po registraci zavolá se všemi připojenými zařízeními → refresh()
        audioManager?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        refresh()
    }

    fun stop() {
        audioManager?.unregisterAudioDeviceCallback(callback)
    }

    private fun refresh() {
        val device = currentOutput()
        EngineStatusStore.update { it.copy(device = device) }
        if (device.key != lastKey) {
            lastKey = device.key
            BoostrStore.state.value.autoPresetFor(device.key, device.name)?.let { BoostrStore.applyPresetByName(it) }
        }
    }

    private fun currentOutput(): OutputDevice {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return PHONE_SPEAKER
        for ((type, kind, headphones) in PRIORITY) {
            val d = devices.firstOrNull { it.type == type } ?: continue
            val name = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: kind
            return OutputDevice(key = "$type:$name", name = name, kind = "$kind · Connected", isHeadphones = headphones)
        }
        return PHONE_SPEAKER
    }

    private companion object {
        /** Pořadí, ve kterém Android typicky volí výstup: nejdřív sluchátka, pak reproduktor. */
        val PRIORITY = listOf(
            Triple(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "Bluetooth", true),
            Triple(AudioDeviceInfo.TYPE_BLE_HEADSET, "Bluetooth LE", true),
            Triple(AudioDeviceInfo.TYPE_BLE_SPEAKER, "Bluetooth LE", false),
            Triple(AudioDeviceInfo.TYPE_HEARING_AID, "Hearing aid", true),
            Triple(AudioDeviceInfo.TYPE_USB_HEADSET, "USB", true),
            Triple(AudioDeviceInfo.TYPE_USB_DEVICE, "USB", true),
            Triple(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, "Wired", true),
            Triple(AudioDeviceInfo.TYPE_WIRED_HEADSET, "Wired", true),
        )
    }
}
