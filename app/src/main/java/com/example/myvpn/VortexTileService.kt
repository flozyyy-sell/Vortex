package com.example.myvpn

import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile for controlling the existing Vortex VPN tunnel. */
class VortexTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        if (TunnelService.connected) {
            stopService(Intent(this, TunnelService::class.java))
            qsTile?.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) qsTile?.subtitle = "Отключение…"
            qsTile?.updateTile()
            return
        }

        val prefs = getSharedPreferences("app", MODE_PRIVATE)
        val links = prefs.getString("links", "").orEmpty().lines().filter { it.isNotBlank() }
        val selected = prefs.getInt("selected", 0)
        if (selected !in links.indices) {
            openAppForConnection()
            return
        }

        // The VPN permission dialog must be shown by an Activity, never by a tile service.
        if (VpnService.prepare(this) != null) {
            openAppForConnection()
            return
        }

        val service = Intent(this, TunnelService::class.java)
            .putExtra("link", links[selected])
            .putExtra("frag", prefs.getBoolean("frag", false))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service)
        else startService(service)
        qsTile?.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) qsTile?.subtitle = "Подключение…"
        qsTile?.updateTile()
    }

    private fun openAppForConnection() {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(this, MainActivity::class.java)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        launch.putExtra("quick_connect", true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(android.app.PendingIntent.getActivity(
                this, 7001, launch,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            ))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launch)
        }
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        tile.label = "Vortex VPN"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.contentDescription = "Быстрое управление VPN Vortex"
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_vortex)
        tile.state = if (TunnelService.connected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (TunnelService.connected) "Подключён" else "Отключён"
        }
        tile.updateTile()
    }

    companion object {
        fun requestUpdate(context: android.content.Context) {
            runCatching {
                requestListeningState(context, ComponentName(context, VortexTileService::class.java))
            }
        }
    }
}
