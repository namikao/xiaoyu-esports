package com.example.kernelsustyleuikit.app211

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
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

private val RedeemPurple = Color(0xFF8B6CFF)
private val RedeemCyan = Color(0xFF3FD0FF)
private val RedeemGold = Color(0xFFFFD35C)
private val RedeemIce = Color(0xFF9BE7FF)
private val RedeemBg = Color(0xFF080B14)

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
    DarkSystemBars()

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

    // 背景单独一层给玻璃采样（层里不放 drawBackdrop，避免递归 SIGSEGV）
    val bd = rememberLayerBackdrop {
        drawRect(RedeemBg)
        drawContent()
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(bd)) {
            if (sky != null) {
                Image(sky.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF17233C), Color(0xFF0B0F1B)))))
            }
            // 深色遮罩：把原站那张亮底图压成夜里看的样子
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.62f),
                            Color.Black.copy(alpha = 0.42f),
                            Color.Black.copy(alpha = 0.74f),
                        ),
                    ),
                ),
            )
        }

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = Color.White,
                    modifier = Modifier
                        .glassClickable { onClose() }
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(8.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("兑换码", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(" ✦", color = RedeemGold, fontSize = 14.sp)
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
                Spacer(Modifier.height(20.dp))
                LiquidGlassBox(
                    backdrop = bd,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .glassEnter(rememberGlassEnter(0)),
                    style = LiquidGlassStyle.Panel,
                    radius = 24.dp,
                    surfaceAlphaOverride = 0.10f,
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(58.dp).clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(RedeemPurple, RedeemCyan))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.CardGiftcard, null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("兑换码", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "输入开发者发放的卡密，兑换积分或抽奖券",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RedeemBalance("积分", info?.points ?: 0, RedeemGold)
                            RedeemBalance("抽奖券", info?.tickets ?: 0, RedeemIce)
                        }
                        Spacer(Modifier.height(18.dp))
                        Box(
                            Modifier.fillMaxWidth().height(56.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(Color.White.copy(alpha = 0.07f))
                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(15.dp))
                                .padding(horizontal = 15.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (code.isEmpty()) {
                                Text("XY-XXXX-XXXX-XXXX", color = Color.White.copy(alpha = 0.28f), fontSize = 15.sp)
                            }
                            BasicTextField(
                                value = code,
                                onValueChange = { code = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                ),
                                cursorBrush = SolidColor(RedeemCyan),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (message != null) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                message!!,
                                color = if (message!!.startsWith("兑换成功")) Color(0xFF6BE39B) else Color(0xFFFF8A8A),
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            if (loading) "兑换中…" else "立即兑换",
                            color = if (code.isBlank() || loading) Color.White.copy(alpha = 0.45f) else Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassClickable(enabled = code.isNotBlank() && !loading) { submit() }
                                .clip(RoundedCornerShape(17.dp))
                                .background(
                                    if (code.isBlank() || loading)
                                        Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.06f)))
                                    else
                                        Brush.horizontalGradient(listOf(RedeemPurple, RedeemCyan))
                                )
                                .padding(vertical = 15.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "卡密一次性使用，兑换后立即到账",
                            color = Color.White.copy(alpha = 0.38f),
                            fontSize = 11.sp,
                        )
                        if (session == null) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "请先登录再兑换",
                                color = RedeemIce,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.glassClickable { onNeedLogin() },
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
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = color.copy(alpha = 0.8f), fontSize = 11.sp)
        Spacer(Modifier.width(6.dp))
        Text(value.toString(), color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
