package com.jarvis.assistant

import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

// Botão da Etit no painel rápido do Android (Android 7+).
class EtitTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        update()
    }

    override fun onClick() {
        super.onClick()
        ListenService.toggle(this)
        Handler(Looper.getMainLooper()).postDelayed({ update() }, 900L)
    }

    private fun update() {
        val t = qsTile ?: return
        val on = ListenService.instance?.isOn ?: false
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "Etit"
        t.updateTile()
    }
}
