package com.adveriumlab.replify.capture

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.adveriumlab.replify.Replify

/** Quick Settings tile: one tap pauses or resumes all capture (notifications, screen and the icon). */
class CaptureTileService : TileService() {

    override fun onCreate() {
        super.onCreate()
        Replify.init(this)
    }

    override fun onStartListening() {
        super.onStartListening()
        update()
    }

    override fun onClick() {
        super.onClick()
        Replify.capture.paused = !Replify.capture.paused
        update()
    }

    private fun update() {
        val tile = qsTile ?: return
        val paused = Replify.capture.paused
        tile.state = if (paused) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.label = "Replify"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (paused) "Paused" else "Capturing"
        }
        tile.updateTile()
    }
}
