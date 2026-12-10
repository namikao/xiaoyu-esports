package com.example.kernelsustyleuikit.app211

/**
 * 破晓教学资源本地缓存：9 张参数图 + 2 个视频按 URL 文件名存到 filesDir/tutorial/。
 * 用接口的 version（内容 hash）判断要不要重下；全部下完才写版本，失败保留旧缓存。
 */

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

object TutorialCache {
    private const val PREFS = "xiaoyu_tutorial"
    private const val KEY_VERSION = "version"
    private const val DIR = "tutorial"

    /** 已缓存内容的版本；空 = 没缓存过。 */
    var version by mutableStateOf("")
        private set

    /** 缓存进度；null = 空闲或已完成。 */
    var progress by mutableStateOf<Progress?>(null)
        private set

    /** 上次缓存失败的原因（保留旧缓存）。 */
    var error by mutableStateOf<String?>(null)
        private set

    data class Progress(
        val done: Int,
        val total: Int,
        val currentName: String,
        val currentFraction: Float,
    ) {
        /** 0..1：已完成文件 + 当前文件的比例 */
        val overall: Float
            get() = ((done + currentFraction) / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun init(ctx: Context) {
        version = prefs(ctx).getString(KEY_VERSION, "") ?: ""
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dir(ctx: Context): File = File(ctx.filesDir, DIR).also { it.mkdirs() }

    /** 本地缓存文件；没有返回 null。 */
    fun local(ctx: Context, url: String): File? =
        File(dir(ctx), nameOf(url)).takeIf { it.isFile && it.length() > 0 }

    private fun nameOf(url: String): String =
        url.substringAfterLast('/').substringBefore('?').ifBlank { "file" }

    /** 版本一致且文件齐全就是已缓存。 */
    fun isCached(ctx: Context, data: TutorialData): Boolean {
        if (data.version.isBlank() || version != data.version) return false
        val urls = (data.images + data.videos).map { it.url }.filter { it.isNotBlank() }
        return urls.isNotEmpty() && urls.all { local(ctx, it) != null }
    }

    fun cancel() {
        progress = null
    }

    fun clearError() {
        error = null
    }

    /** 拉一张图（没缓存时用），失败返回 null。 */
    internal fun fetchBytes(url: String): ByteArray? = runCatching {
        client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body.bytes()
        }
    }.getOrNull()

    /**
     * 下载缺失的资源。版本相同且文件齐全时直接返回。
     * 取消时抛 CancellationException（调用方 cancel 了协程），进度由 [cancel] 清掉。
     */
    suspend fun ensure(ctx: Context, data: TutorialData) = withContext(Dispatchers.IO) {
        val urls = (data.images + data.videos).map { it.url }.filter { it.isNotBlank() }.distinct()
        if (urls.isEmpty() || data.version.isBlank()) return@withContext
        if (isCached(ctx, data)) {
            progress = null
            error = null
            return@withContext
        }
        error = null
        val total = urls.size
        var done = 0
        progress = Progress(0, total, nameOf(urls.first()), 0f)
        try {
            for (url in urls) {
                val name = nameOf(url)
                if (local(ctx, url) == null) {
                    download(url, File(dir(ctx), name)) { frac ->
                        progress = Progress(done, total, name, frac)
                    }
                }
                done++
                progress = Progress(done, total, name, 1f)
            }
            prefs(ctx).edit().putString(KEY_VERSION, data.version).apply()
            version = data.version
            progress = null
        } catch (e: IOException) {
            error = "下载失败，继续用上次缓存"
            progress = null
        }
    }

    private suspend fun download(url: String, dest: File, onFraction: (Float) -> Unit) {
        val tmp = File(dest.parentFile, dest.name + ".tmp")
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                val body = resp.body
                val total = body.contentLength()
                var read = 0L
                tmp.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) onFraction((read.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (tmp.length() <= 0) throw IOException("空文件")
            dest.delete()
            if (!tmp.renameTo(dest)) throw IOException("重命名失败")
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
    }
}

/** 图片优先读缓存文件，没有再从网络拉（拉完顺手不落盘，缓存由 [TutorialCache] 负责）。 */
internal fun loadTutorialBitmap(ctx: Context, url: String): Bitmap? {
    TutorialCache.local(ctx, url)?.let { return decodeTutorialFile(it) }
    return TutorialCache.fetchBytes(url)?.let { decodeTutorialBytes(it) }
}

private fun decodeTutorialFile(file: File): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
        inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight)
    })
}.getOrNull()

private fun decodeTutorialBytes(bytes: ByteArray): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
        inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight)
    })
}.getOrNull()

/** 长边压到 1600px 内：九张原图全尺寸会吃掉几十 MB。 */
private fun sampleFor(w: Int, h: Int): Int {
    var sample = 1
    while (maxOf(w, h) / (sample * 2) >= 1600) sample *= 2
    return sample
}
