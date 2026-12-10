package com.example.kernelsustyleuikit.app211

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

object MyPrizesState {
    var open by mutableStateOf(false)
}

private val PrizeCyan = Color(0xFF6EE7FF)

/** 我的中奖记录：整屏浮层，设置页入口。 */
@Composable
fun MyPrizesOverlay(session: SessionData?, onClose: () -> Unit) {
    GamePage(onClose) { close -> MyPrizesPage(session, close) }
}

@Composable
private fun MyPrizesPage(session: SessionData?, onClose: () -> Unit) {
    var list by remember { mutableStateOf<List<MyPrize>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    DarkSystemBars()

    LaunchedEffect(session?.token, reload) {
        val t = session?.token ?: return@LaunchedEffect
        error = null
        runCatching { Api.myPrizes(t) }
            .onSuccess { list = it }
            .onFailure { error = it.message }
    }

    // 背景单独一层给玻璃采样（层里不放 drawBackdrop，避免递归 SIGSEGV）
    val bd = rememberLayerBackdrop {
        drawRect(Color(0xFF070A12))
        drawContent()
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(bd)) {
            GlassBackdrop()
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
                Text("中奖记录", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                val n = list?.size
                if (n != null) {
                    Text("$n 条", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
                }
            }

            when {
                session == null -> CenterHint("登录后查看中奖记录")
                error != null && list == null -> Column(
                    Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(error ?: "加载失败", color = Color(0xFFFF8A8A), fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier
                            .glassClickable { reload++ }
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 20.dp, vertical = 9.dp),
                    ) {
                        Text("重新加载", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrizeCyan, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
                list!!.isEmpty() -> CenterHint("还没有中奖记录")
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(list!!, key = { it.id }) { p -> PrizeRecordCard(p, bd) }
                }
            }
        }
    }
}

@Composable
private fun CenterHint(text: String) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.EmojiEvents,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.30f),
            modifier = Modifier.size(42.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(text, color = Color.White.copy(alpha = 0.60f), fontSize = 14.sp)
    }
}

private fun kindLabel(kind: String): String = when (kind) {
    "card" -> "卡密"
    "points" -> "积分"
    "tickets" -> "抽奖券"
    "physical" -> "实物"
    else -> "奖品"
}

@Composable
private fun PrizeRecordCard(p: MyPrize, backdrop: Backdrop) {
    LiquidGlassBox(
        backdrop = backdrop,
        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        style = LiquidGlassStyle.Panel,
        radius = 20.dp,
        surfaceAlphaOverride = 0.10f,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    p.prizeName,
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    kindLabel(p.kind),
                    color = PrizeCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PrizeCyan.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                p.createdAt.take(16),
                color = Color.White.copy(alpha = 0.60f),
                fontSize = 11.5.sp,
            )
            if (p.cardContent.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                CardSecretBlock(
                    cardName = p.cardName,
                    code = p.cardContent,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                CopyCodeButton(p.cardContent, Modifier.fillMaxWidth())
            }
        }
    }
}
