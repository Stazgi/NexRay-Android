package com.nexray.connect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!NexRayStore.getBool(context, "auto_boot", false)) return

        val servers = NexRayStore.loadServers(context)
        val savedId = NexRayStore.getSelectedId(context)
        val srv = servers.find { it.id == savedId } ?: servers.firstOrNull() ?: return
        if (VpnService.prepare(context) != null) return

        val start = Intent(context, NexRayVpnService::class.java).apply {
            action = NexRayVpnService.ACTION_START
            putExtra("vless_url", srv.rawUrl)
        }
        context.startForegroundService(start)
    }
}
