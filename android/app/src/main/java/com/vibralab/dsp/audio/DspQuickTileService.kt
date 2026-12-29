package com.vibralab.dsp.audio

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Native Android Quick Settings tile so users can toggle VibraLab DSP on/off
 * straight from the notification shade over any music app without opening the UI.
 */
class DspQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        DspRepository.init(this)
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        DspRepository.init(this)
        val willEnable = DspRepository.state.value.bypassed
        DspRepository.updateState { it.copy(bypassed = !willEnable) }
        if (willEnable) {
            DspForegroundService.start(this)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val active = !DspRepository.state.value.bypassed
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "VibraLab DSP"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (active) "Activo" else "Bypass"
        }
        tile.updateTile()
    }
}
