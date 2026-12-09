package com.example.kernelsustyleuikit.app211

/**
 * 首页：欢迎区（昵称 / 积分 / 抽奖券）+ 福利中心四入口（转盘 / 刮刮乐 / 盲盒 / 兑换码）+ 公告卡。
 * 抽奖页开关沿用 LotteryState / ScratchState / BoxState / RedeemState（首页四宫格唯一入口），
 * overlay 统一挂载在 MainTabs 的 Box 层，见 [LotteryOverlayPop]。
 */

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFeatureSetting
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop

/** 数字用等宽字形，积分/券跳动时不会左右抖 */
private val TabularNums = TextStyle(fontFeatureSettings = listOf(FontFeatureSetting("tnum", 1)))
private val PointGold = Color(0xFFFFD35C)
private val TicketCyan = Color(0xFF9BE7FF)

@Composable
internal fun HomeTab(
    backdrop: Backdrop,
    session: SessionData?,
    announce: Announce?,
    walletTick: Int,
    onOpenAnnounce: () -> Unit,
    onOpenLottery: () -> Unit,
    onOpenScratch: () -> Unit,
    onOpenBox: () -> Unit,
    onOpenRedeem: () -> Unit,
    onNeedLogin: () -> Unit,
) {
    // 余额在首页展示：每次 overlay 关掉（walletTick 变）重新拉一次
    var balance by remember { mutableStateOf<LotteryInfo?>(null) }
    LaunchedEffect(session?.token, walletTick) {
        val t = session?.token ?: return@LaunchedEffect
        balance = runCatching { Api.lottery(t) }.getOrNull()
    }

    val entries = listOf(
        HomeEntry("幸运转盘", "积分 / 抽奖券", Icons.Rounded.CardGiftcard, Color(0xFFF86FB6), onOpenLottery),
        HomeEntry("刮刮乐", "每天免费 1 次", Icons.Rounded.AutoAwesome, Color(0xFFFFB25E), onOpenScratch),
        HomeEntry("潮玩盲盒", "一盒一奖", Icons.Rounded.Inventory2, Color(0xFF3FD0FF), onOpenBox),
        HomeEntry("兑换码", "卡密换积分", Icons.Rounded.Key, Color(0xFFF4C95D), onOpenRedeem),
    )

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
        Spacer(Modifier.height(18.dp))

        HomeHero(
            backdrop = backdrop,
            session = session,
            points = balance?.points ?: 0,
            tickets = balance?.tickets ?: 0,
            onNeedLogin = onNeedLogin,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Spacer(Modifier.height(20.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("福利中心", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("每日有奖", color = Color.White.copy(alpha = 0.45f), fontSize = 11.5.sp)
        }
        Spacer(Modifier.height(12.dp))

        entries.chunked(2).forEachIndexed { rowIndex, row ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEachIndexed { colIndex, entry ->
                    HomeEntryCard(
                        backdrop = backdrop,
                        entry = entry,
                        index = rowIndex * 2 + colIndex,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(8.dp))
        AnnounceCard(backdrop = backdrop, announce = announce, onOpen = onOpenAnnounce)
    }
}

private data class HomeEntry(
    val title: String,
    val sub: String,
    val icon: ImageVector,
    val tint: Color,
    val onOpen: () -> Unit,
)

/* ---------- 欢迎区 ---------- */

@Composable
private fun HomeHero(
    backdrop: Backdrop,
    session: SessionData?,
    points: Int,
    tickets: Int,
    onNeedLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enter = rememberLiquidEnter(0, step = 45L)
    val nick = session?.nick?.takeIf { it.isNotBlank() } ?: session?.email?.substringBefore("@").orEmpty()
    val guestMod = if (session == null) Modifier.glassClickable { onNeedLogin() } else Modifier

    LiquidGlassBox(
        backdrop = backdrop,
        modifier = modifier.fillMaxWidth().liquidEnter(enter, rise = 10.dp).then(guestMod),
        style = LiquidGlassStyle.Panel,
        radius = 26.dp,
        surfaceAlphaOverride = 0.13f,
    ) {
        // 渐变光晕压在玻璃面、内容之下
        Box(
            Modifier.matchParentSize().background(
                Brush.radialGradient(
                    listOf(
                        Color(0xFF8B6CFF).copy(alpha = 0.34f),
                        Color(0xFF3FD0FF).copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                ),
            ),
        )
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f)),
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    val initial = nick.take(1).ifBlank { null }
                    if (session == null || initial == null) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Text(initial, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (session == null) "未登录" else nick,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        if (session == null) "登录后同步余额与福利" else session.email,
                        color = Color.White.copy(alpha = 0.52f),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroStat("积分", points, PointGold, Modifier.weight(1f))
                HeroStat("抽奖券", tickets, TicketCyan, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: Int, tint: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(label, color = Color.White.copy(alpha = 0.52f), fontSize = 11.sp)
        Text(
            value.toString(),
            color = tint,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            style = TabularNums,
            maxLines = 1,
        )
    }
}

/* ---------- 福利入口卡 ---------- */

@Composable
private fun HomeEntryCard(
    backdrop: Backdrop,
    entry: HomeEntry,
    index: Int,
    modifier: Modifier = Modifier,
) {
    val enter = rememberLiquidEnter(index = index + 1, step = 45L)
    val scope = rememberCoroutineScope()
    LiquidGlassBox(
        backdrop = backdrop,
        modifier = modifier
            .height(118.dp)
            .liquidEnter(enter, rise = 8.dp)
            // 先播完按压缩放再开页，80ms 的「按下去」手感
            .glassClickable {
                scope.launch {
                    delay(80)
                    entry.onOpen()
                }
            },
        style = LiquidGlassStyle.Panel,
        radius = 24.dp,
        surfaceAlphaOverride = 0.12f,
    ) {
        Box(Modifier.fillMaxSize().padding(14.dp)) {
            Column(Modifier.fillMaxSize()) {
                GlassIconTile(entry.icon, entry.tint)
                Spacer(Modifier.weight(1f))
                Text(entry.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(
                    entry.sub,
                    color = Color.White.copy(alpha = 0.50f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.42f),
                modifier = Modifier.align(Alignment.BottomEnd).size(18.dp),
            )
        }
    }
}

/** 白色渐变图标块 + 1dp 白描边（与设置页同一套配方） */
@Composable
private fun GlassIconTile(icon: ImageVector, tint: Color, size: Dp = 38.dp) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/* ---------- 公告卡（沿用原样式） ---------- */

@Composable
private fun AnnounceCard(backdrop: Backdrop, announce: Announce?, onOpen: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "announceCardPress",
    )
    val enter = rememberLiquidEnter(6, step = 45L)
    FanshuiPanel(
        backdrop = backdrop,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .liquidEnter(enter, rise = 8.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clickable(interactionSource = press, indication = null) { onOpen() },
        radius = 21.dp,
        pad = 20.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnnounceIconChip {
                Icon(
                    Icons.Rounded.Campaign,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("官方公告", color = AnnounceAccent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Text(
                    announce?.title?.takeIf { it.isNotBlank() } ?: "云端公告",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                "查看 ›",
                color = AnnounceAccent,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            announce?.summary?.takeIf { it.isNotBlank() }
                ?: announce?.content?.takeIf { it.isNotBlank() }
                ?: "暂无新公告",
            color = AnnounceBody,
            fontSize = 14.sp,
            lineHeight = 23.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* ---------- overlay 弹入 ---------- */

/**
 * 抽奖类整屏 overlay 的开关动画：遮罩淡入，内容 0.92/0.94 → 1 缩放 + 12dp 上移 + alpha，
 * spring 0.65 允许过冲；关闭 200ms 反向。visible 变 false 时先播完退出再拆掉内容。
 */
@Composable
internal fun LotteryOverlayPop(
    visible: Boolean,
    onClosed: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val reduce = rememberReduceMotion()
    var mounted by remember { mutableStateOf(visible) }
    val p = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            if (reduce) {
                p.snapTo(1f)
                return@LaunchedEffect
            }
            p.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow))
        } else if (mounted) {
            if (reduce) p.snapTo(0f) else p.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
            mounted = false
            onClosed()
        }
    }
    if (!mounted) return

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = p.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.45f)),
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val v = p.value
                    alpha = v.coerceIn(0f, 1f)
                    scaleX = 0.92f + 0.08f * v
                    scaleY = 0.94f + 0.06f * v
                    translationY = (1f - v.coerceIn(0f, 1f)) * 12.dp.toPx()
                },
        ) {
            content()
        }
    }
}
