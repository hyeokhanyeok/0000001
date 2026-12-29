package com.vibralab.dsp.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            DspRepository.init(context)
            if (DspRepository.state.value.autoStartOnBoot) {
                runCatching { DspForegroundService.start(context) }
            }
        }
    }
}
