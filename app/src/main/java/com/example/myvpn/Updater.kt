package com.example.myvpn

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.URL
import kotlin.concurrent.thread

private fun Activity.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

fun Activity.checkUpdate(manual: Boolean) {
    if (BuildConfig.REPO.isEmpty()) { if (manual) toast("Репозиторий неизвестен: соберите приложение через GitHub Actions"); return }
    thread {
        val rel = runCatching { JSONObject(URL("https://api.github.com/repos/${BuildConfig.REPO}/releases/latest").readText()) }.getOrNull()
        val n = rel?.optString("tag_name")?.removePrefix("build-")?.toIntOrNull()
        val apk = rel?.optJSONArray("assets")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") } }
            ?.getString("browser_download_url")
        runOnUiThread {
            if (n == null || apk == null) { if (manual) toast("Не удалось проверить обновления (репозиторий должен быть публичным)"); return@runOnUiThread }
            if (n <= BuildConfig.VERSION_CODE) { if (manual) toast("У вас последняя версия"); return@runOnUiThread }
            AlertDialog.Builder(this).setTitle("Доступна сборка #$n").setMessage("Скачать и установить поверх текущей?")
                .setPositiveButton("Обновить") { _, _ -> install(apk) }.setNegativeButton("Позже", null).show()
        }
    }
}

private fun Activity.install(url: String) {
    if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
        toast("Разрешите установку из этого приложения и нажмите «Обновить» снова")
        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
        return
    }
    toast("Скачиваю обновление…")
    thread {
        val f = File(getExternalFilesDir(null), "update.apk")
        val ok = runCatching { URL(url).openStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } } }.isSuccess
        runOnUiThread {
            if (!ok) { toast("Не удалось скачать"); return@runOnUiThread }
            val uri = FileProvider.getUriForFile(this, "$packageName.fp", f)
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
