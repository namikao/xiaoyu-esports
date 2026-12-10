package com.example.kernelsustyleuikit.app211

/**
 * 抽奖四页共用的「用券还是用积分」支付选择弹层。
 * 1 张券 = [pointsPerTicket] 积分，比例由后端下发；扣费和余额校验都在后端，
 * 这里只负责按本地余额把不可用的选项置灰，并把选择结果（"ticket" / "points"）回给页面。
 */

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.Backdrop

internal const val PAY_TICKET = "ticket"
internal const val PAY_POINTS = "points"

@Composable
internal fun PaySheet(
    backdrop: Backdrop?,
    /** 本次要扣几张券（盲盒/刮刮乐可能 > 1） */
    cost: Int,
    points: Int,
    tickets: Int,
    pointsPerTicket: Int,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val unit = pointsPerTicket.coerceAtLeast(1)
    val needPoints = cost * unit
    val ticketOk = tickets >= cost
    val pointOk = points >= needPoints

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop = glassPopProgress(shown)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f * pop))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassBox(
            backdrop = backdrop,
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 380.dp)
                .glassPop(pop)
                .clickable { },
            style = LiquidGlassStyle.Panel,
            radius = 26.dp,
            surfaceAlphaOverride = 0.14f,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp)) {
                Text(
                    "这次用什么支付",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "1 张券 = $unit 积分",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.5.sp,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BalanceTile(
                        label = "抽奖券",
                        value = tickets,
                        sub = "共 $tickets 张",
                        tint = Color(0xFF9BE7FF),
                        modifier = Modifier.weight(1f),
                    )
                    BalanceTile(
                        label = "积分",
                        value = points,
                        sub = "可抵 ${points / unit} 张券",
                        tint = GameGold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(18.dp))
                PayOption(
                    title = "用 $cost 张券",
                    sub = if (ticketOk) "券余 $tickets 张" else "还差 ${cost - tickets} 张券",
                    enabled = ticketOk,
                    tint = Color(0xFF3FD0FF),
                ) { onPick(PAY_TICKET) }
                Spacer(Modifier.height(10.dp))
                PayOption(
                    title = "用 $needPoints 积分",
                    sub = if (pointOk) "积分余 $points" else "还差 ${needPoints - points} 积分",
                    enabled = pointOk,
                    tint = GameGold,
                ) { onPick(PAY_POINTS) }
                if (!ticketOk && !pointOk) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "券和积分都不够，去签到或兑换码攒一点",
                        color = Color(0xFFFF8A8A),
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "取消",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .glassClickable { onDismiss() }
                        .clip(RoundedCornerShape(999.dp))
                        .padding(horizontal = 26.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun BalanceTile(
    label: String,
    value: Int,
    sub: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
        Text("$value", color = tint, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(sub, color = Color.White.copy(alpha = 0.45f), fontSize = 10.5.sp, maxLines = 1)
    }
}

@Composable
private fun PayOption(
    title: String,
    sub: String,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .glassClickable(enabled = enabled) { onClick() }
            .clip(shape)
            .background(
                if (enabled) {
                    Brush.horizontalGradient(listOf(tint.copy(alpha = 0.30f), tint.copy(alpha = 0.10f)))
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.04f)),
                    )
                },
            )
            .border(
                1.dp,
                if (enabled) tint.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.10f),
                shape,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            title,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.38f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            sub,
            color = if (enabled) Color.White.copy(alpha = 0.66f) else Color.White.copy(alpha = 0.30f),
            fontSize = 11.5.sp,
        )
    }
}
