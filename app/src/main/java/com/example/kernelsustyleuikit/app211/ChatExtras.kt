package com.example.kernelsustyleuikit.app211

/**
 * 客服聊天的图片能力：上传 / 撤回接口、图片加载、气泡菜单、全屏看图。
 * 独立于 Api.kt，避免和别处的接口改动撞车；Base 地址仍复用 [Api.BASE]。
 *
 * 依赖后端约定：
 *  - POST /api/v1/service/upload  multipart `file` → {"url": "..."}
 *  - DELETE /api/v1/service/chat/{id} → {"ok": true}
 *  - 发图片消息：POST /api/v1/service/chat（用户）或 /inbox/reply（客服），
 *    body 里带 kind="image" + media_url
 */

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import okio.buffer
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 从相册选出来、准备发出去的图片 */
internal data class PickedImage(
    val bitmap: Bitmap,
    val bytes: ByteArray,
    val fileName: String,
    val mime: String,
)

internal object ChatNet {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    /** 上传聊天图片，返回服务器上的 URL；onProgress 在 IO 线程回调 0..1 */
    suspend fun upload(
        token: String,
        bytes: ByteArray,
        fileName: String,
        mime: String,
        onProgress: (Float) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val file = ProgressBody(bytes.toRequestBody(mime.toMediaType()), onProgress)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, file)
            .build()
        val req = Request.Builder()
            .url("${Api.BASE}/api/v1/service/upload")
            .post(body)
            .header("Authorization", "Bearer $token")
            .build()
        client.newCall(req).execute().use { r ->
            val text = r.body.string()
            if (!r.isSuccessful) throw failOf(r.code, text)
            JSONObject(text).optString("url").ifBlank {
                throw Api.ApiException(0, "服务器没返回图片地址")
            }
        }
    }

    /** 发一条图片消息；threadId 非空走客服回复接口，否则走用户接口 */
    suspend fun sendImage(token: String, agentId: Int, threadId: Int?, url: String) {
        val json = JSONObject().apply {
            if (threadId != null) put("thread_id", threadId) else put("agent_id", agentId)
            put("kind", "image")
            put("media_url", url)
            put("text", "")
            put("body", "")
        }.toString()
        val path = if (threadId != null) "/api/v1/service/inbox/reply" else "/api/v1/service/chat"
        exec(
            Request.Builder()
                .url(Api.BASE + path)
                .post(json.toRequestBody(jsonType))
                .header("Authorization", "Bearer $token")
                .build(),
        )
    }

    suspend fun revoke(token: String, messageId: Int) {
        exec(
            Request.Builder()
                .url("${Api.BASE}/api/v1/service/chat/$messageId")
                .delete()
                .header("Authorization", "Bearer $token")
                .build(),
        )
    }

    /** 从相册 Uri 读字节并解码出预览图（长边约 1024） */
    suspend fun readImage(ctx: Context, uri: Uri): PickedImage = withContext(Dispatchers.IO) {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw Api.ApiException(0, "读不到这张图片")
        // 后端 serviceUpload 只收 png/jpg/webp、上限 8MB，先在这里拦一下省得白传
        if (bytes.size > 8 * 1024 * 1024) throw Api.ApiException(0, "图片太大了，8MB 以内")
        val declared = ctx.contentResolver.getType(uri).orEmpty().lowercase()
        val (mime, ext) = when {
            declared == "image/png" -> "image/png" to "png"
            declared == "image/webp" -> "image/webp" to "webp"
            declared == "image/jpeg" || declared == "image/jpg" -> "image/jpeg" to "jpg"
            // 有些相册只回 image/*，按文件头再判断一次
            else -> sniffImage(bytes) ?: throw Api.ApiException(0, "只支持 PNG / JPG / WEBP 图片")
        }
        val bmp = decodeSampled(bytes, 1024) ?: throw Api.ApiException(0, "这张图片格式不支持")
        PickedImage(bmp, bytes, "chat_${System.currentTimeMillis()}.$ext", mime)
    }

    private suspend fun exec(req: Request): String = withContext(Dispatchers.IO) {
        try {
            client.newCall(req).execute().use { r ->
                val text = r.body.string()
                if (!r.isSuccessful) throw failOf(r.code, text)
                text
            }
        } catch (e: Api.ApiException) {
            throw e
        } catch (e: java.io.IOException) {
            throw Api.ApiException(0, "连不上服务器，检查网络后重试")
        }
    }

    private fun failOf(code: Int, text: String): Api.ApiException {
        val detail = runCatching { JSONObject(text).optString("detail") }.getOrNull().orEmpty()
        return Api.ApiException(code, detail.ifBlank { "请求失败（HTTP $code）" })
    }
}

/** 复制文字到剪贴板（用系统 API，不依赖已废弃的 Compose ClipboardManager） */
internal fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return
    cm.setPrimaryClip(android.content.ClipData.newPlainText("客服消息", text))
}

/** 保存聊天图片到相册并弹结果 Toast；成功返回 true */
internal suspend fun saveImageToGallery(ctx: Context, url: String): Boolean {
    val ok = downloadToGallery(ctx, url)
    Toast.makeText(ctx, if (ok) "已保存到相册" else "保存失败", Toast.LENGTH_SHORT).show()
    return ok
}

/**
 * 下载图片并写进相册 Pictures/小雨电竞/。
 * Android 10+ 走 MediaStore，不需要存储权限；IS_PENDING 保证写入完成前相册看不到半张图。
 */
internal suspend fun downloadToGallery(ctx: Context, url: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val bytes = fetchBytes(url) ?: return@runCatching false
        val (mime, ext) = sniffImage(bytes) ?: ("image/jpeg" to "jpg")
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "xiaoyu_${System.currentTimeMillis()}.$ext")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/小雨电竞")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@runCatching false
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("openOutputStream 返回 null")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // 留半张坏图比失败更糟
            throw e
        }
    }.getOrDefault(false)
}

/** 相册 mime 缺失时按文件头认 png / jpg / webp */
private fun sniffImage(b: ByteArray): Pair<String, String>? {
    if (b.size < 12) return null
    return when {
        b[0] == 0x89.toByte() && b[1] == 0x50.toByte() &&
            b[2] == 0x4E.toByte() && b[3] == 0x47.toByte() -> "image/png" to "png"
        b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "image/jpeg" to "jpg"
        b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() &&
            b[8] == 'W'.code.toByte() && b[9] == 'E'.code.toByte() -> "image/webp" to "webp"
        else -> null
    }
}

/** 统计写入字节，给上传进度环用 */
private class ProgressBody(
    private val delegate: RequestBody,
    private val onProgress: (Float) -> Unit,
) : RequestBody() {
    override fun contentType() = delegate.contentType()

    override fun contentLength() = delegate.contentLength()

    override fun writeTo(sink: BufferedSink) {
        val total = contentLength().coerceAtLeast(1L)
        val counting = object : ForwardingSink(sink) {
            private var written = 0L

            override fun write(source: Buffer, byteCount: Long) {
                super.write(source, byteCount)
                written += byteCount
                onProgress((written.toFloat() / total).coerceIn(0f, 1f))
            }
        }
        val buffered = counting.buffer()
        delegate.writeTo(buffered)
        buffered.flush()
    }
}

/* ---------------------------------------------------------------- 图片解码 */

private val imageClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .build()

// 按「url@目标尺寸」缓存，缩略图和全屏各取所需
private val imageCache = object : LruCache<String, Bitmap>(16) {}

private fun decodeSampled(bytes: ByteArray, maxPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

private fun absoluteUrl(url: String): String = if (url.startsWith("/")) Api.BASE + url else url

private fun fetchBytes(url: String): ByteArray? = runCatching {
    imageClient.newCall(Request.Builder().url(absoluteUrl(url)).build()).execute().use { r ->
        if (r.isSuccessful) r.body.bytes() else null
    }
}.getOrNull()

private fun fetchBitmap(url: String, maxPx: Int): Bitmap? =
    fetchBytes(url)?.let { decodeSampled(it, maxPx) }

@Composable
private fun rememberChatImage(url: String, maxPx: Int): Bitmap? {
    val key = "$url@$maxPx"
    var bmp by remember(key) { mutableStateOf(imageCache.get(key)) }
    LaunchedEffect(key) {
        if (bmp == null && url.isNotBlank()) {
            val got = withContext(Dispatchers.IO) { fetchBitmap(url, maxPx) }
            if (got != null) {
                imageCache.put(key, got)
                bmp = got
            }
        }
    }
    return bmp
}

/** 消息里的圆角缩略图，最大 220dp 宽 */
@Composable
internal fun ChatThumb(url: String, modifier: Modifier = Modifier) {
    val bmp = rememberChatImage(url, 720)
    val ratio = bmp?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: 1.25f
    Box(
        modifier
            .widthIn(max = 220.dp)
            .aspectRatio(ratio.coerceIn(0.7f, 1.7f))
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f)),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "图片消息",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Color.White.copy(alpha = 0.7f),
                strokeWidth = 2.dp,
            )
        }
    }
}

/** 全屏看图：双指缩放 + 拖动；长按弹「保存图片」 */
@Composable
internal fun ChatImageDialog(url: String, onDismiss: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var menu by remember { mutableStateOf(false) }
    val bmp = rememberChatImage(url, 1800)
    val ctx = LocalContext.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(Unit) { detectTapGestures(onLongPress = { menu = true }) }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                        offset = if (scale > 1f) offset + pan else Offset.Zero
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "查看大图",
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    contentScale = ContentScale.Fit,
                )
            } else {
                CircularProgressIndicator(color = Color.White)
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 40.dp, end = 16.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            if (menu) {
                ChatActionMenu(
                    image = true,
                    mine = false,
                    onCopy = {},
                    onSave = { saveImageToGallery(ctx, url) },
                    onRevoke = {},
                    onDismiss = { menu = false },
                )
            }
        }
    }
}

/* ---------------------------------------------------------------- 长按菜单 */

/**
 * 玻璃长按菜单：
 *  - 文字消息：复制 / 撤回（自己的）/ 取消
 *  - 图片消息：保存图片 / 撤回（自己的）/ 取消
 * 保存时行内显示进度，成功后打勾并 300ms 关闭。
 */
@Composable
internal fun ChatActionMenu(
    image: Boolean,
    mine: Boolean,
    onCopy: () -> Unit,
    onSave: suspend () -> Boolean,
    onRevoke: () -> Unit,
    onDismiss: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.9f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "chatMenuScale",
    )
    val fade by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(140),
        label = "chatMenuFade",
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f * fade))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassBox(
            backdrop = null,
            modifier = Modifier
                .width(212.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = fade
                },
            style = LiquidGlassStyle.Panel,
            radius = 22.dp,
        ) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.58f)))
            // 吃掉玻璃空白处的点击，免得顺手关掉菜单
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {},
            )
            Column(Modifier.padding(vertical = 6.dp)) {
                if (image) {
                    MenuRow(
                        icon = if (saved) Icons.Rounded.Check else Icons.Rounded.Save,
                        label = when {
                            saved -> "已保存"
                            saving -> "保存中…"
                            else -> "保存图片"
                        },
                        tint = if (saved) Color(0xFF7CE0A0) else Color.White.copy(alpha = 0.85f),
                        enabled = !saving && !saved,
                        busy = saving,
                    ) {
                        // 保存中重复点不叠加任务
                        if (!saving && !saved) {
                            scope.launch {
                                saving = true
                                val ok = onSave()
                                saving = false
                                if (ok) {
                                    saved = true
                                    delay(300)
                                    onDismiss()
                                }
                            }
                        }
                    }
                } else {
                    MenuRow(Icons.Rounded.ContentCopy, "复制") { onCopy() }
                }
                if (mine) MenuRow(Icons.Rounded.Undo, "撤回") { onRevoke() }
                Box(
                    Modifier
                        .padding(horizontal = 14.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.10f)),
                )
                MenuRow(Icons.Rounded.Close, "取消") { onDismiss() }
            }
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White.copy(alpha = 0.85f),
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .glassClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(label, color = Color.White.copy(alpha = if (enabled) 1f else 0.55f), fontSize = 14.sp)
        if (busy) {
            Spacer(Modifier.width(8.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 1.5.dp,
            )
        }
    }
}

/* ---------------------------------------------------------------- 输入栏预览 */

/** 选中图片后、上传完成前的本地预览（带进度环 / 失败重试） */
@Composable
internal fun PendingImageChip(
    picked: PickedImage,
    progress: Float,
    uploading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))) {
            Image(
                bitmap = picked.bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (uploading) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.44f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                        trackColor = Color.White.copy(alpha = 0.25f),
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    failed -> "图片发送失败"
                    uploading -> "正在发送 ${(progress * 100).toInt()}%"
                    else -> "准备发送"
                },
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (failed) "点右边的重试再发一次" else "图片消息",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 10.5.sp,
            )
        }
        if (failed) {
            Box(
                Modifier.size(34.dp).glassClickable { onRetry() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "重试",
                    tint = Color(0xFF7CD2FF),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Box(
            Modifier.size(34.dp).glassClickable(enabled = !uploading) { onCancel() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "取消",
                tint = Color.White.copy(alpha = if (uploading) 0.25f else 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/* ---------------------------------------------------------------- 空会话 */

@Composable
internal fun ChatEmptyState(title: String, sub: String) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 300f))
    }
    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = appear.value.coerceIn(0f, 1f)
                translationY = (1f - appear.value) * 16.dp.toPx()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f),
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Forum,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(sub, color = Color.White.copy(alpha = 0.5f), fontSize = 12.5.sp)
    }
}
