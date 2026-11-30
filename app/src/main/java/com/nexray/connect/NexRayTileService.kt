package com.nexray.connect

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class NexRayTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        if (NexRayVpnService.isRunning) {
            val stop = Intent(this, NexRayVpnService::class.java).apply {
                action = NexRayVpnService.ACTION_STOP
            }
            startService(stop)
            qsTile?.state = Tile.STATE_INACTIVE
            qsTile?.updateTile()
            return
        }

        val servers = NexRayStore.loadServers(this)
        val savedId = NexRayStore.getSelectedId(this)
        val srv = servers.find { it.id == savedId } ?: servers.firstOrNull()
        if (srv == null || VpnService.prepare(this) != null) {
            val openApp = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivityAndCollapse(openApp)
            return
        }

        val start = Intent(this, NexRayVpnService::class.java).apply {
            action = NexRayVpnService.ACTION_START
            putExtra("vless_url", srv.rawUrl)
        }
        startForegroundService(start)
        qsTile?.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            qsTile?.subtitle = srv.name
        }
        qsTile?.updateTile()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val running = NexRayVpnService.isRunning
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val servers = NexRayStore.loadServers(this)
            val savedId = NexRayStore.getSelectedId(this)
            val srv = servers.find { it.id == savedId } ?: servers.firstOrNull()
            tile.subtitle = if (running) (srv?.name ?: "Подключено") else "Отключено"
        }
        tile.updateTile()
    }
}
