package com.example.kernelsustyleuikit.app211

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URL

private enum class AuthMode { Login, Register, Recover }

private data class LoginState(
    val mode: AuthMode = AuthMode.Login,
    val email: String = "",
    val password: String = "",
    val code: String = "",
    val nick: String = "",
    val showPwd: Boolean = false,
    val loading: Boolean = false,
    val sending: Boolean = false,
    val countdown: Int = 0,
    val error: String? = null,
    val toast: String? = null,
)

private fun normEmail(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty()) return t
    return if (t.contains("@")) t else "$t@qq.com"
}

private val QQ_MAIL = Regex("""^\d{5,12}@qq\.com$""")

@Composable
fun LoginScreen(onAuthed: (AuthResult) -> Unit, onClose: (() -> Unit)? = null) {
    var s by remember { mutableStateOf(LoginState()) }
    val scope = rememberCoroutineScope()
    val qq = normEmail(s.email).substringBefore("@").takeIf { it.length >= 5 && it.all { c -> c.isDigit() } }
    val avatar = rememberQqAvatar(qq)

    val scrim = remember { Animatable(0f) }
    val panel = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { scrim.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
        panel.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 360f))
    }

    fun dismiss() {
        if (onClose == null) return
        scope.launch {
            launch { panel.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
            scrim.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
            onClose()
        }
    }

    LaunchedEffect(s.countdown) {
        if (s.countdown > 0) {
            delay(1000)
            s = s.copy(countdown = s.countdown - 1)
        }
    }

    fun fail(msg: String) {
        s = s.copy(error = msg, loading = false, sending = false)
    }

    fun validate(needCode: Boolean): String? {
        val mail = normEmail(s.email)
        if (!QQ_MAIL.matches(mail)) return "QQ 邮箱要写成 123456@qq.com 这样"
        if (s.password.length < 6) return "密码至少 6 位"
        if (needCode && s.code.length < 6) return "验证码至少 6 位，按邮件里的数字填"
        return null
    }

    fun sendCode() {
        if (s.sending || s.countdown > 0) return
        val mail = normEmail(s.email)
        if (!QQ_MAIL.matches(mail)) {
            fail("先填对 QQ 邮箱，比如 123456@qq.com")
            return
        }
        val purpose = if (s.mode == AuthMode.Recover) "reset" else "register"
        s = s.copy(sending = true, error = null, toast = null)
        scope.launch {
            runCatching { Api.sendCode(mail, purpose) }
                .onSuccess { dev ->
                    s = s.copy(
                        sending = false,
                        countdown = 60,
                        error = null,
                        toast = if (dev.isNullOrBlank()) "验证码已发到你的 QQ 邮箱，5 分钟内有效"
                        else "验证码已发送（测试码 $dev）",
                    )
                }
                .onFailure { fail(it.message ?: "发送失败，稍后再试") }
        }
    }

    fun submit() {
        if (s.loading) return
        val needCode = s.mode != AuthMode.Login
        val err = validate(needCode)
        if (err != null) {
            fail(err)
            return
        }
        val mail = normEmail(s.email)
        s = s.copy(loading = true, error = null, toast = null)
        scope.launch {
            when (s.mode) {
                AuthMode.Login -> runCatching { Api.login(mail, s.password) }
                    .onSuccess {
                        s = s.copy(loading = false)
                        onAuthed(it)
                    }
                    .onFailure { fail(it.message ?: "出错了，稍后再试") }

                AuthMode.Register -> runCatching {
                    Api.register(
                        mail,
                        s.password,
                        s.nick.trim().ifBlank { mail.substringBefore("@") },
                        s.code,
                    )
                }
                    .onSuccess {
                        s = s.copy(loading = false)
                        onAuthed(it)
                    }
                    .onFailure { fail(it.message ?: "出错了，稍后再试") }

                AuthMode.Recover -> runCatching {
                    Api.resetPassword(mail, s.password, s.code)
                }
                    .onSuccess {
                        s = s.copy(
                            loading = false,
                            mode = AuthMode.Login,
                            code = "",
                            password = "",
                            error = null,
                            toast = "密码已重置，请用新密码登录",
                            countdown = 0,
                        )
                    }
                    .onFailure { fail(it.message ?: "重置失败，稍后再试") }
            }
        }
    }

    fun setMode(mode: AuthMode) {
        s = s.copy(
            mode = mode,
            error = null,
            toast = null,
            code = "",
            countdown = 0,
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrim.value }
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { dismiss() },
        )

        val shape = RoundedCornerShape(28.dp)
        val p = panel.value
        Column(
            Modifier
                .padding(horizontal = 22.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val scale = lerp(0.92f, 1f, p)
                    scaleX = scale
                    scaleY = scale
                    alpha = p.coerceIn(0f, 1f)
                    translationY = lerp(24f, 0f, p)
                }
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xF01A1D24),
                            Color(0xF012141A),
                        ),
                    ),
                )
                .border(0.6.dp, Color.White.copy(alpha = 0.22f), shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { }
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BrandGradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("小雨", color = OnBrand, fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (s.mode) {
                            AuthMode.Login -> "登录账号"
                            AuthMode.Register -> "注册账号"
                            AuthMode.Recover -> "找回账号"
                        },
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when (s.mode) {
                            AuthMode.Login -> "客服 · 有问题直接私信"
                            AuthMode.Register -> "QQ 邮箱一键开户"
                            AuthMode.Recover -> "验证码重置密码"
                        },
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                    )
                }
                if (onClose != null) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .clickable { dismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            if (s.mode != AuthMode.Recover) {
                AuthSegmented(
                    register = s.mode == AuthMode.Register,
                    onChange = { reg -> setMode(if (reg) AuthMode.Register else AuthMode.Login) },
                )
                Spacer(Modifier.height(14.dp))
            } else {
                Text(
                    "用注册时的 QQ 邮箱收取验证码，设置新密码后即可登录。",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
            }

            AvatarBlock(avatar)
            Spacer(Modifier.height(12.dp))

            AnimatedContent(
                targetState = s.mode,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                },
                label = "authFields",
            ) { mode ->
                Column {
                    FieldLabel("QQ 邮箱")
                    LoginField(
                        value = s.email,
                        onValue = { v ->
                            s = s.copy(
                                email = v.filter { it.isDigit() || it == '@' || it == '.' || it.isLetter() },
                                error = null,
                            )
                        },
                        hint = "123456@qq.com",
                        icon = Icons.Rounded.Email,
                        keyboard = KeyboardType.Email,
                    )
                    Spacer(Modifier.height(10.dp))

                    FieldLabel(if (mode == AuthMode.Recover) "新密码" else "密码")
                    LoginField(
                        value = s.password,
                        onValue = { v -> s = s.copy(password = v, error = null) },
                        hint = "至少 6 位",
                        icon = Icons.Rounded.Lock,
                        keyboard = KeyboardType.Password,
                        visual = if (s.showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                        trailing = {
                            Icon(
                                if (s.showPwd) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "显示密码",
                                tint = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.clickable { s = s.copy(showPwd = !s.showPwd) }.size(22.dp),
                            )
                        },
                    )

                    if (mode == AuthMode.Register || mode == AuthMode.Recover) {
                        Spacer(Modifier.height(10.dp))
                        FieldLabel("验证码")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                LoginField(
                                    value = s.code,
                                    onValue = { v ->
                                        s = s.copy(code = v.filter { c -> c.isDigit() }.take(8), error = null)
                                    },
                                    hint = "邮件里的数字",
                                    icon = Icons.Rounded.VpnKey,
                                    keyboard = KeyboardType.NumberPassword,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            CodeButton(
                                countdown = s.countdown,
                                sending = s.sending,
                                onClick = { sendCode() },
                            )
                        }
                    }

                    if (mode == AuthMode.Register) {
                        Spacer(Modifier.height(10.dp))
                        FieldLabel("昵称")
                        LoginField(
                            value = s.nick,
                            onValue = { v -> s = s.copy(nick = v.take(16), error = null) },
                            hint = "不填就用 QQ 号",
                            icon = Icons.Rounded.Person,
                            keyboard = KeyboardType.Text,
                        )
                    }
                }
            }

            s.error?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Danger, fontSize = 12.sp, lineHeight = 17.sp)
            }
            s.toast?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Good, fontSize = 12.sp, lineHeight = 17.sp)
            }

            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = when (s.mode) {
                    AuthMode.Login -> "登录"
                    AuthMode.Register -> "注册并登录"
                    AuthMode.Recover -> "重置密码"
                },
                loading = s.loading,
                onClick = { submit() },
            )

            Spacer(Modifier.height(10.dp))
            when (s.mode) {
                AuthMode.Login -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "找回账号",
                            color = Cyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { setMode(AuthMode.Recover) }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                        Text(
                            "还没有账号？去注册",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { setMode(AuthMode.Register) }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                    }
                }
                AuthMode.Register -> {
                    Text(
                        "已有账号？去登录",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { setMode(AuthMode.Login) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
                AuthMode.Recover -> {
                    Text(
                        "想起密码了？返回登录",
                        color = Cyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { setMode(AuthMode.Login) }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                "仅支持 QQ 邮箱 · 账号由 小雨电竞服务器管理",
                color = Color.White.copy(alpha = 0.42f),
                fontSize = 10.5.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AuthSegmented(register: Boolean, onChange: (Boolean) -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
    ) {
        val half = maxWidth / 2
        val shift by animateDpAsState(if (register) half else 0.dp, label = "seg")
        Box(
            Modifier
                .offset(x = shift)
                .width(half)
                .fillMaxHeight()
                .padding(3.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Cyan.copy(alpha = 0.28f), Blue.copy(alpha = 0.28f)),
                    ),
                )
                .border(1.dp, Cyan.copy(alpha = 0.45f), RoundedCornerShape(11.dp)),
        )
        Row(Modifier.fillMaxSize()) {
            SegItem("登录", !register, Modifier.weight(1f)) { onChange(false) }
            SegItem("注册", register, Modifier.weight(1f)) { onChange(true) }
        }
    }
}

@Composable
private fun SegItem(text: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight().glassClickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (active) Color.White else Color.White.copy(alpha = 0.55f),
            fontSize = 13.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun AvatarBlock(avatar: androidx.compose.ui.graphics.ImageBitmap?) {
    Box(
        Modifier
            .fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(
                    1.5.dp,
                    if (avatar != null) Cyan.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (avatar != null) {
                Image(avatar, contentDescription = "QQ 头像", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.55f),
        fontSize = 11.sp,
        modifier = Modifier.padding(bottom = 5.dp),
    )
}

@Composable
private fun LoginField(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    icon: ImageVector,
    keyboard: KeyboardType,
    visual: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        placeholder = { Text(hint, color = Color.White.copy(alpha = 0.35f), fontSize = 13.sp) },
        leadingIcon = {
            Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(19.dp))
        },
        trailingIcon = trailing,
        visualTransformation = visual,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White.copy(alpha = 0.10f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.07f),
            focusedBorderColor = Cyan.copy(alpha = 0.75f),
            unfocusedBorderColor = Color.White.copy(alpha = 0.20f),
            cursorColor = Cyan,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
        ),
    )
}

@Composable
private fun CodeButton(countdown: Int, sending: Boolean, onClick: () -> Unit) {
    val enabled = countdown == 0 && !sending
    Box(
        Modifier
            .height(56.dp)
            .width(108.dp)
            .glassClickable(enabled = enabled) { onClick() }
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (enabled) Brush.horizontalGradient(listOf(Cyan.copy(alpha = 0.26f), Blue.copy(alpha = 0.26f)))
                else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.06f))),
            )
            .border(
                1.dp,
                if (enabled) Cyan.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(14.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            sending -> CircularProgressIndicator(Modifier.size(18.dp), color = Cyan, strokeWidth = 2.dp)
            countdown > 0 -> Text("${countdown}s", color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            else -> Text("获取验证码", color = Cyan, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PrimaryButton(text: String, loading: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(15.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .glassClickable(enabled = !loading) { onClick() }
            .clip(shape)
            .background(
                if (loading) Brush.horizontalGradient(listOf(Blue.copy(alpha = 0.7f), Blue.copy(alpha = 0.7f)))
                else BrandGradient,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = OnBrand, strokeWidth = 2.dp)
        } else {
            Text(text, color = OnBrand, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun rememberQqAvatar(qq: String?): androidx.compose.ui.graphics.ImageBitmap? {
    var bmp by remember(qq) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(qq) {
        if (qq == null) return@LaunchedEffect
        bmp = runCatching {
            val url = URL("https://q1.qlogo.cn/g?b=qq&nk=$qq&s=640")
            val bytes = url.openStream().use { it.readBytes() }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    return bmp
}
