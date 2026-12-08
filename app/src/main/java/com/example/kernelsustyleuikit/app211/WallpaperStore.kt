package com.example.kernelsustyleuikit.app211

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 对齐反水 matcha_settings：wallpaper_path + wallpapers/ 目录。
 * 自定义图生效时不叠 35% 黑罩；恢复默认后用 bg_iphone / bg_ipad。
 */
object WallpaperStore {
    private const val PREFS = "matcha_settings"
    private const val KEY_PATH = "wallpaper_path"
    private const val DIR = "wallpapers"

    /** 当前自定义壁纸绝对路径；null = 默认 */
    var path by mutableStateOf<String?>(null)
        private set

    /** 变更计数，驱动 Wallpaper 重载 bitmap */
    var revision by mutableIntStateOf(0)
        private set

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PATH, null)
        path = p?.takeIf { File(it).isFile }
        if (p != null && path == null) {
            // 文件丢了，清掉无效记录
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PATH).apply()
        }
        revision++
    }

    suspend fun setFromUri(ctx: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(ctx.filesDir, DIR).also { it.mkdirs() }
            val mime = ctx.contentResolver.getType(uri).orEmpty()
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) }
                ?: "jpg"
            val out = File(dir, "wallpaper_${System.currentTimeMillis()}.$ext")
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            } ?: error("无法读取所选文件")
            // 删掉旧的自定义壁纸（同目录）
            val old = path
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PATH, out.absolutePath)
                .remove("wallpaper_video")
                .apply()
            path = out.absolutePath
            revision++
            if (old != null && old != out.absolutePath && old.startsWith(dir.absolutePath)) {
                runCatching { File(old).delete() }
            }
            out.absolutePath
        }.getOrNull()
    }

    suspend fun restoreDefault(ctx: Context) = withContext(Dispatchers.IO) {
        val old = path
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PATH, null)
            .remove("wallpaper_video")
            .apply()
        path = null
        revision++
        if (old != null) {
            val root = File(ctx.filesDir, DIR).absolutePath
            if (old.startsWith(root)) runCatching { File(old).delete() }
        }
    }
}
