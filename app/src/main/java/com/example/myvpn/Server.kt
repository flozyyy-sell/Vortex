package com.example.myvpn

import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

class Server(val name: String, val host: String, val port: Int, val outbound: JSONObject)

fun decode64(s: String): String {
    val t = s.trim().replace('-', '+').replace('_', '/').replace("\n", "").replace("\r", "")
    return String(Base64.decode(t + "=".repeat((4 - t.length % 4) % 4), Base64.DEFAULT))
}

private fun obj(vararg p: Pair<String, Any>) = JSONObject().apply { p.forEach { put(it.first, it.second) } }
private fun arr(v: Any) = JSONArray().put(v)

private fun stream(q: (String) -> String?): JSONObject {
    val net = q("type") ?: "tcp"
    val sec = q("security") ?: "none"
    val sni = q("sni") ?: q("host") ?: ""
    val fp = q("fp") ?: "chrome"
    val path = q("path") ?: "/"
    val host = q("host") ?: ""
    val s = obj("network" to net, "security" to sec)
    if (sec == "tls") s.put("tlsSettings", obj("serverName" to sni, "fingerprint" to fp))
    if (sec == "reality") s.put("realitySettings", obj("serverName" to sni, "fingerprint" to fp,
        "publicKey" to (q("pbk") ?: ""), "shortId" to (q("sid") ?: ""), "spiderX" to (q("spx") ?: "")))
    when (net) {
        "ws" -> s.put("wsSettings", obj("path" to path, "host" to host))
        "grpc" -> s.put("grpcSettings", obj("serviceName" to (q("serviceName") ?: "")))
        "xhttp" -> s.put("xhttpSettings", obj("path" to path, "host" to host, "mode" to (q("mode") ?: "auto")))
    }
    return s
}

private fun server(name: String, host: String, port: Int, proto: String, settings: JSONObject, stream: JSONObject? = null): Server {
    val out = obj("tag" to "proxy", "protocol" to proto, "settings" to settings)
    stream?.let { out.put("streamSettings", it) }
    return Server(name.ifBlank { host }, host, port, out)
}

fun parseLink(link: String): Server? = runCatching {
    val scheme = link.substringBefore("://")
    if (scheme == "vmess") {
        val j = JSONObject(decode64(link.substringAfter("://")))
        val host = j.getString("add")
        val port = j.getString("port").toInt()
        val user = obj("id" to j.getString("id"), "security" to j.optString("scy", "auto"))
        val map = mapOf("type" to j.optString("net", "tcp"), "security" to j.optString("tls").ifBlank { "none" },
            "sni" to j.optString("sni").ifBlank { j.optString("host") }, "host" to j.optString("host"),
            "path" to j.optString("path"), "serviceName" to j.optString("path"))
        return@runCatching server(j.optString("ps"), host, port, "vmess",
            obj("vnext" to arr(obj("address" to host, "port" to port, "users" to arr(user)))), stream { map[it] })
    }
    var u = Uri.parse(link)
    if (scheme == "ss" && u.encodedUserInfo == null) {
        u = Uri.parse("ss://" + decode64(link.substringAfter("://").substringBefore("#")) + "#" + (u.encodedFragment ?: ""))
    }
    val host = u.host!!.removeSurrounding("[", "]")
    val port = u.port.also { require(it > 0) }
    val secret = u.userInfo!!
    val name = u.fragment ?: ""
    when (scheme) {
        "vless" -> server(name, host, port, "vless", obj("vnext" to arr(obj("address" to host, "port" to port,
            "users" to arr(obj("id" to secret, "encryption" to (u.getQueryParameter("encryption") ?: "none"),
                "flow" to (u.getQueryParameter("flow") ?: "")))))), stream { u.getQueryParameter(it) })
        "trojan" -> server(name, host, port, "trojan",
            obj("servers" to arr(obj("address" to host, "port" to port, "password" to secret))),
            stream { u.getQueryParameter(it) ?: if (it == "security") "tls" else null })
        "ss" -> {
            val c = if (':' in secret) secret else decode64(secret)
            server(name, host, port, "shadowsocks", obj("servers" to arr(obj("address" to host, "port" to port,
                "method" to c.substringBefore(':'), "password" to c.substringAfter(':')))))
        }
        else -> null
    }
}.getOrNull()

fun xrayConfig(s: Server, proxyPort: Int, frag: Boolean = false): String {
    val outs = arr(s.outbound)
    if (frag) {
        val ss = s.outbound.optJSONObject("streamSettings") ?: JSONObject().also { s.outbound.put("streamSettings", it) }
        ss.put("sockopt", obj("dialerProxy" to "fragment"))
        outs.put(obj("tag" to "fragment", "protocol" to "freedom",
            "settings" to obj("fragment" to obj("packets" to "tlshello", "length" to "100-200", "interval" to "10-20"))))
    }
    return obj(
        "log" to obj("loglevel" to "warning"),
        "inbounds" to JSONArray()
            .put(obj("tag" to "tun", "protocol" to "tun", "settings" to obj("name" to "xray0", "MTU" to 1500),
                "sniffing" to obj("enabled" to true, "destOverride" to JSONArray(listOf("http", "tls", "quic")))))
            .put(obj("tag" to "web", "listen" to "127.0.0.1", "port" to proxyPort, "protocol" to "http", "settings" to obj())),
        "outbounds" to outs
    ).toString()
}
