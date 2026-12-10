package com.example.myvpn

import android.os.Build
import java.net.HttpURLConnection
import java.net.URL

class Sub(val body: String, val info: String)

fun fetchSub(url: String, ua: String, hwid: String?): Sub {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 15000
    c.setRequestProperty("User-Agent", ua)
    if (hwid != null) {
        c.setRequestProperty("x-hwid", hwid)
        c.setRequestProperty("x-device-os", "Android")
        c.setRequestProperty("x-ver-os", Build.VERSION.RELEASE)
        c.setRequestProperty("x-device-model", Build.MODEL)
    }
    val body = c.inputStream.bufferedReader().use { it.readText() }
    val raw = c.getHeaderField("profile-title") ?: ""
    val title = (if (raw.startsWith("base64:")) decode64(raw.removePrefix("base64:")) else raw).replace("|", " ")
    val kv = (c.getHeaderField("subscription-userinfo") ?: "").split(";")
        .map { it.trim().split("=") }.filter { it.size == 2 }
        .associate { it[0] to (it[1].toLongOrNull() ?: 0L) }
    val used = (kv["upload"] ?: 0L) + (kv["download"] ?: 0L)
    return Sub(body, "$title|$used|${kv["total"] ?: 0L}|${kv["expire"] ?: 0L}")
}
