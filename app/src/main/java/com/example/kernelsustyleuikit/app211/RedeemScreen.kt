package com.example.kernelsustyleuikit.app211

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

object RedeemState {
    var open by mutableStateOf(false)
}

@Composable
fun RedeemOverlay(session: SessionData?, onNeedLogin: () -> Unit, onClose: () -> Unit) {
    BackHandler { onClose() }

    var info by remember { mutableStateOf<LotteryInfo?>(null) }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val sky = remember { loadAssetBitmap(ctx, "sky.webp") }
    LightSystemBars()

    LaunchedEffect(session?.token) {
        val t = session?.token ?: return@LaunchedEffect
        runCatching { Api.lottery(t) }.onSuccess { info = it }
    }

    fun submit() {
        val s = session ?: run { onNeedLogin(); return }
        val c = code.trim()
        if (c.isBlank() || loading) return
        loading = true
        message = null
        scope.launch {
            runCatching { Api.lotteryRedeem(s.token, c) }
                .onSuccess { r ->
                    info = info?.copy(points = r.points, tickets = r.tickets)
                    message = "兑换成功，+${r.value} ${if (r.kind == "points") "积分" else "张抽奖券"}"
                    code = ""
                }
                .onFailure { message = it.message }
            loading = false
        }
    }

    // 背景单独一层给玻璃采样（与 MainTabs 同套路：采样层里不要再放 drawBackdrop）
    val bd = rememberLayerBackdrop {
        drawRect(Color(0xFF8CC8F0))
        drawContent()
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(bd)) {
            if (sky != null) {
                Image(sky.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF8CC8F0), Color(0xFFEBC9D8)))))
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.12f), Color.Transparent, Color.White.copy(alpha = 0.18f)),
                    ),
                ),
            )
        }

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.height(40.dp).clip(RoundedCornerShape(999.dp)).clickable { onClose() }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = BlueA, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("返回", color = BlueA, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(28.dp))
                LiquidGlassCard(
                    backdrop = bd,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .shadow(18.dp, RoundedCornerShape(28.dp), clip = false),
                    style = LiquidGlassStyle.Panel,
                    radius = 28.dp,
                    surfaceAlphaOverride = 0.62f,
                ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(58.dp).clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(BlueA, BlueB))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.CardGiftcard, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("兑换码", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "输入开发者发放的卡密，兑换积分或抽奖券",
                        color = Ink2,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RedeemBalance("积分", info?.points ?: 0, Color(0xFFC08A00))
                        RedeemBalance("抽奖券", info?.tickets ?: 0, Color(0xFF2C6FD6))
                    }
                    Spacer(Modifier.height(18.dp))
                    Box(
                        Modifier.fillMaxWidth().height(56.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color(0xFFF2F3F7))
                            .border(1.dp, Color(0xFFE1E4EC), RoundedCornerShape(15.dp))
                            .padding(horizontal = 15.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (code.isEmpty()) {
                            Text("XY-XXXX-XXXX-XXXX", color = Ink.copy(alpha = 0.25f), fontSize = 15.sp)
                        }
                        BasicTextField(
                            value = code,
                            onValueChange = { code = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                            ),
                            cursorBrush = SolidColor(BlueA),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (message != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            message!!,
                            color = if (message!!.startsWith("兑换成功")) Color(0xFF1F8F55) else Color(0xFFD33A4A),
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (loading) "兑换中…" else "立即兑换",
                        color = if (code.isBlank() || loading) Color.White.copy(alpha = 0.55f) else Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassClickable(enabled = code.isNotBlank() && !loading) { submit() }
                            .clip(RoundedCornerShape(17.dp))
                            .background(
                                if (code.isBlank() || loading)
                                    Brush.horizontalGradient(listOf(Color(0xFFB9BEC9), Color(0xFFA8ADB9)))
                                else
                                    Brush.horizontalGradient(listOf(BlueA, BlueB))
                            )
                            .padding(vertical = 15.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "卡密一次性使用，兑换后立即到账",
                        color = Ink.copy(alpha = 0.38f),
                        fontSize = 11.sp,
                    )
                    if (session == null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "请先登录再兑换",
                            color = BlueA,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onNeedLogin() },
                        )
                    }
                }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun RedeemBalance(label: String, value: Int, color: Color) {
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.75f))
            .border(1.dp, Color(0xFFE1E4EC), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Ink2, fontSize = 11.sp)
        Spacer(Modifier.width(6.dp))
        Text(value.toString(), color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
