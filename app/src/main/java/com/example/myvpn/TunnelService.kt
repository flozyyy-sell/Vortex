package com.example.myvpn

import android.app.*
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray

class TunnelService : VpnService() {
    companion object {
        var connected = false
        var error: String? = null
        var proxyPort = 0
        var since = 0L
        var onChange: (() -> Unit)? = null
    }
    private var tun: ParcelFileDescriptor? = null
    private var core: CoreController? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val link = intent?.getStringExtra("link")
        if (link == null) { shutdown(); return START_NOT_STICKY }
        close()
        error = null
        try {
            notifyForeground()
            val server = parseLink(link) ?: error("Неверный ключ")
            go.Seq.setContext(applicationContext)
            Libv2ray.initCoreEnv(filesDir.absolutePath, "")
            val builder = Builder().setSession("Vortex").setMtu(1500)
                .addAddress("10.10.0.2", 30).addRoute("0.0.0.0", 0)
                .addAddress("fd00::2", 126).addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .addDisallowedApplication(packageName) // иначе трафик ядра зациклится
            val bypass = getSharedPreferences("app", MODE_PRIVATE).getStringSet("bypass_apps", emptySet()) ?: emptySet()
            bypass.forEach { app -> runCatching { builder.addDisallowedApplication(app) } }
            tun = builder.establish() ?: error("Нет разрешения на VPN")
            core = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun startup() = 0L
                override fun shutdown() = 0L
                override fun onEmitStatus(p0: Long, p1: String?) = 0L
            }).also { proxyPort = (20000..60000).random(); it.startLoop(xrayConfig(server, proxyPort, intent?.getBooleanExtra("frag", false) == true), tun!!.fd) }
            connected = true
            since = System.currentTimeMillis()
            onChange?.invoke()
            VortexTileService.requestUpdate(this)
        } catch (e: Exception) {
            error = e.message
            shutdown()
        }
        return START_NOT_STICKY
    }

    private fun notifyForeground() {
        val b = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel("vpn", "VPN", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, "vpn")
        } else Notification.Builder(this)
        startForeground(1, b.setContentTitle("Vortex работает").setSmallIcon(android.R.drawable.ic_lock_lock).build())
    }

    private fun close() {
        runCatching { core?.stopLoop() }
        runCatching { tun?.close() }
        core = null; tun = null; connected = false
    }

    private fun shutdown() {
        close()
        stopForeground(true)
        stopSelf()
        onChange?.invoke()
        VortexTileService.requestUpdate(this)
    }

    override fun onRevoke() = shutdown()
    override fun onDestroy() { close(); onChange?.invoke(); VortexTileService.requestUpdate(this) }
}
