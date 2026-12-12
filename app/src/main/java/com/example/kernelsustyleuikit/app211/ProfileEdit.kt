package com.example.kernelsustyleuikit.app211

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 编辑资料浮层开关，设置页的「编辑资料」入口打开它。 */
object ProfileEditState {
    var open by mutableStateOf(false)
}

/**
 * 个人资料编辑：昵称 + 头像。
 * 开关和候选头像都来自 /api/v1/config（AppConfig），这里不写死任何列表。
 */
@Composable
fun ProfileEditOverlay(
    session: SessionData,
    cfg: AppConfig,
    onSaved: (SessionData) -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var nick by remember(session.nick) {
        mutableStateOf(session.nick.ifBlank { session.email.substringBefore("@") })
    }
    var avatar by remember(session.avatar) { mutableStateOf(session.avatar) }
    var savedNick by remember(session.nick) { mutableStateOf(session.nick) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            err = null
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                err = "读不到这张图"
                busy = false
                return@launch
            }
            if (bytes.size > 3 * 1024 * 1024) {
                err = "头像太大了，3MB 以内"
                busy = false
                return@launch
            }
            val mime = when {
                bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() -> "image/png"
                bytes.size > 12 && String(bytes, 0, 4) == "RIFF" -> "image/webp"
                else -> "image/jpeg"
            }
            runCatching { Api.uploadAvatar(session.token, bytes, mime) }
                .onSuccess { r ->
                    avatar = r.avatar
                    toast = "头像已更新"
                    onSaved(session.copy(nick = r.nick, avatar = r.avatar))
                }
                .onFailure { err = it.message ?: "上传失败" }
            busy = false
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).glassClickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF15121F).copy(alpha = 0.94f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
                .glassClickable { }
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("编辑资料", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))

            ProfileAvatar(avatar, 76.dp)
            Spacer(Modifier.height(10.dp))

            if (cfg.avatarPresets.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    cfg.avatarPresets.forEach { url ->
                        val picked = url == avatar
                        Box(
                            Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .border(
                                    if (picked) 2.dp else 1.dp,
                                    if (picked) Color(0xFF6EE7FF) else Color.White.copy(alpha = 0.22f),
                                    CircleShape,
                                )
                                .glassClickable(enabled = !busy) {
                                    scope.launch {
                                        busy = true
                                        err = null
                                        runCatching { Api.updateAvatar(session.token, url) }
                                            .onSuccess { r ->
                                                avatar = r.avatar
                                                onSaved(session.copy(nick = r.nick, avatar = r.avatar))
                                            }
                                            .onFailure { err = it.message ?: "保存失败" }
                                        busy = false
                                    }
                                },
                        ) { ProfileAvatar(url, 52.dp) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        .glassClickable(enabled = !busy) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("从相册选择", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = nick,
                onValueChange = { if (it.length <= 16) nick = it },
                singleLine = true,
                label = { Text("昵称", color = Color.White.copy(alpha = 0.6f)) },
                enabled = cfg.profileNickEdit && !busy,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF6EE7FF),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                    cursorColor = Color(0xFF6EE7FF),
                ),
            )
            if (!cfg.profileNickEdit) {
                Text("后台已关闭自助改昵称", color = Color.White.copy(alpha = 0.5f), fontSize = 11.5.sp)
            }

            err?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Color(0xFFFF8A8A), fontSize = 12.sp)
                }
            toast?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Color(0xFF6BE39B), fontSize = 12.sp)
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .glassClickable { onClose() }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("完成", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                }
                Box(
                    Modifier
                        .weight(1.3f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF2FD8FF).copy(alpha = 0.22f))
                        .border(1.dp, Color(0xFF2FD8FF).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .glassClickable(enabled = cfg.profileNickEdit && !busy && nick.trim() != savedNick) {
                            scope.launch {
                                busy = true
                                err = null
                                runCatching { Api.updateNickname(session.token, nick.trim()) }
                                    .onSuccess { r ->
                                        savedNick = r.nick
                                        toast = "昵称已保存"
                                        onSaved(session.copy(nick = r.nick, avatar = r.avatar))
                                    }
                                    .onFailure { err = it.message ?: "保存失败" }
                                busy = false
                            }
                        }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (busy) "保存中…" else "保存昵称",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private val profileAvatarClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(8, TimeUnit.SECONDS)
    .build()

/** 头像预览：加载失败就退化成首字母方块，不阻塞页面。 */
@Composable
internal fun ProfileAvatar(url: String, size: Dp) {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isBlank()) return@LaunchedEffect
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                profileAvatarClient.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    r.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                }
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}
