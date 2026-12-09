package com.example.kernelsustyleuikit.app211

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 后台可换的开机 Logo / 默认背景。
 * 启动时拉一次 /api/v1/appearance，版本号变了才重新下载图片；没网就用上次缓存，没缓存就用内置。
 */
object RemoteAssets {
    private const val API = "http://189.105.81.196:8081/api/v1/appearance?app_name=xiaoyu"
    private const val PREFS = "xiaoyu_remote"
    private const val DIR = "remote"

    /** 后台版本号，-1 = 还没加载过 */
    var ver by mutableIntStateOf(-1)
        private set
    var bootLogo by mutableStateOf<String?>(null)
        private set
    var bootFit by mutableStateOf("contain")
        private set
    var bootDurationMs by mutableIntStateOf(2600)
        private set
    var bootShowText by mutableStateOf(true)
        private set
    var bgPortrait by mutableStateOf<String?>(null)
        private set
    var bgTablet by mutableStateOf<String?>(null)
        private set
    var chatBg by mutableStateOf<String?>(null)
        private set
    var wheelBg by mutableStateOf<String?>(null)
        private set
    var scratchBg by mutableStateOf<String?>(null)
        private set
    var boxBg by mutableStateOf<String?>(null)
        private set
    var boxTheme by mutableStateOf("glass")
        private set

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun dir(ctx: Context) = File(ctx.filesDir, DIR).also { it.mkdirs() }

    private fun fileOf(ctx: Context, slot: String, ver: Int) = File(dir(ctx), "${slot}_$ver")

    private fun applyParams(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        ver = p.getInt("ver", -1)
        bootFit = p.getString("fit", "contain") ?: "contain"
        bootDurationMs = p.getInt("duration", 2600)
        bootShowText = p.getBoolean("show_text", true)
        bootLogo = fileOf(ctx, "logo", ver).takeIf { ver >= 0 && it.isFile }?.path
        bgPortrait = fileOf(ctx, "portrait", ver).takeIf { ver >= 0 && it.isFile }?.path
        bgTablet = fileOf(ctx, "tablet", ver).takeIf { ver >= 0 && it.isFile }?.path
        chatBg = fileOf(ctx, "chat", ver).takeIf { ver >= 0 && it.isFile }?.path
        wheelBg = fileOf(ctx, "wheelbg", ver).takeIf { ver >= 0 && it.isFile }?.path
        scratchBg = fileOf(ctx, "scratchbg", ver).takeIf { ver >= 0 && it.isFile }?.path
        boxBg = fileOf(ctx, "boxbg", ver).takeIf { ver >= 0 && it.isFile }?.path
        boxTheme = p.getString("box_theme", "glass") ?: "glass"
    }

    /** 先用上次的缓存，再尝试更新；任何失败都静默回退。 */
    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        if (ver < 0) applyParams(ctx)
        val json = runCatching { fetch() }.getOrNull() ?: return@withContext
        val newVer = json.optInt("ver", 0)
        val boot = json.optJSONObject("boot") ?: JSONObject()
        val bg = json.optJSONObject("bg") ?: JSONObject()
        val chat = json.optJSONObject("chat") ?: JSONObject()
        val game = json.optJSONObject("game") ?: JSONObject()
        val fit = boot.optString("logo_fit", "contain").ifBlank { "contain" }
        val duration = boot.optInt("duration_ms", 2600).coerceIn(600, 15000)
        val showText = boot.optBoolean("show_text", true)

        val logoUrl = boot.optString("logo_url")
        val portraitUrl = bg.optString("portrait_url")
        val tabletUrl = bg.optString("tablet_url")
        val chatUrl = chat.optString("bg_url")
        val wheelUrl = game.optString("wheel_bg_url")
        val scratchUrl = game.optString("scratch_bg_url")
        val boxUrl = game.optString("box_bg_url")
        val theme = game.optString("box_theme", "glass").ifBlank { "glass" }
        // 上次下载失败（有地址但没文件）也算没齐，这次补上
        val complete = newVer == ver &&
            (logoUrl.isBlank() || bootLogo != null) &&
            (portraitUrl.isBlank() || bgPortrait != null) &&
            (tabletUrl.isBlank() || bgTablet != null) &&
            (chatUrl.isBlank() || chatBg != null) &&
            (wheelUrl.isBlank() || wheelBg != null) &&
            (scratchUrl.isBlank() || scratchBg != null) &&
            (boxUrl.isBlank() || boxBg != null)

        if (complete) {
            bootFit = fit
            bootDurationMs = duration
            bootShowText = showText
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("fit", fit).putInt("duration", duration).putBoolean("show_text", showText).apply()
            return@withContext
        }

        val logo = download(ctx, logoUrl, "logo", newVer)
        val portrait = download(ctx, portraitUrl, "portrait", newVer)
        val tablet = download(ctx, tabletUrl, "tablet", newVer)
        val chatFile = download(ctx, chatUrl, "chat", newVer)
        val wheelFile = download(ctx, wheelUrl, "wheelbg", newVer)
        val scratchFile = download(ctx, scratchUrl, "scratchbg", newVer)
        val boxFile = download(ctx, boxUrl, "boxbg", newVer)
        // 清掉旧版本留下的图片
        dir(ctx).listFiles()?.forEach { f ->
            if (!f.name.endsWith("_$newVer") && !f.name.endsWith(".tmp")) f.delete()
        }

        ver = newVer
        bootLogo = logo
        bgPortrait = portrait
        bgTablet = tablet
        chatBg = chatFile
        wheelBg = wheelFile
        scratchBg = scratchFile
        boxBg = boxFile
        boxTheme = theme
        bootFit = fit
        bootDurationMs = duration
        bootShowText = showText
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("ver", newVer)
            .putString("box_theme", theme)
            .putString("fit", fit)
            .putInt("duration", duration)
            .putBoolean("show_text", showText)
            .apply()
    }

    private fun fetch(): JSONObject? {
        client.newCall(Request.Builder().url(API).build()).execute().use { r ->
            if (!r.isSuccessful) return null
            val text = r.body?.string().orEmpty()
            if (text.isBlank()) return null
            return JSONObject(text)
        }
    }

    private fun download(ctx: Context, url: String, slot: String, ver: Int): String? {
        if (url.isBlank()) return null
        return runCatching {
            val tmp = File(dir(ctx), "$slot.tmp")
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                val body = r.body ?: error("空响应")
                tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            val out = fileOf(ctx, slot, ver)
            if (out.exists()) out.delete()
            tmp.renameTo(out).also { if (!it) error("落盘失败") }
            out.path
        }.getOrNull()
    }
}
