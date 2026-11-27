package com.stepan.boostr.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.fmtDb

/** Dlaždice v rychlém nastavení: klepnutím zapne / vypne efekty. */
class BoostrTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        BoostrStore.init(this)
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        BoostrStore.init(this)
        BoostrStore.toggle()
        BoostrStore.persistNow()
        // Kdyby service neběžela (např. po vynucení zastavení), zkusíme ji nahodit.
        BoostrService.start(this)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val s = BoostrStore.state.value
        tile.state = if (s.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Boostr"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (s.enabled) "${s.presetLabel} · ${fmtDb(s.boostDb)} dB" else "Off"
        }
        tile.updateTile()
    }
}
