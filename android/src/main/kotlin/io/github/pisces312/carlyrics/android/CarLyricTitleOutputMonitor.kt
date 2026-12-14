// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.pisces312.carlyrics.android

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * Detects Bluetooth A2DP output devices and calls [onRouteChanged] when audio devices change.
 * [isActive] queries the current device list on each call.
 */
class CarLyricTitleOutputMonitor(
    private val audioManager: AudioManager,
    private val isOutputForced: () -> Boolean = { false },
    private val onRouteChanged: () -> Unit
) {

    private var callback: AudioDeviceCallback? = null

    fun start() {
        if (callback != null) return
        val deviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                onRouteChanged()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                onRouteChanged()
            }
        }
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        callback = deviceCallback
    }

    fun stop() {
        callback?.let { deviceCallback ->
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        }
        callback = null
    }

    /**
     * Whether Android reports a Bluetooth A2DP output device.
     *
     * [isOutputForced] lets the host exercise the feature on devices without A2DP.
     */
    fun isActive(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP } || isOutputForced()
}
