package com.example.kernelsustyleuikit.app211

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Paint
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import kotlin.math.cos
import kotlin.math.sin

/** 抽奖页开关，客服页右上角菜单里点开 */
object LotteryState {
    var open by mutableStateOf(false)
}

private val WheelColors = listOf(
    Color(0xFFF86FB6), Color(0xFF8B6CFF), Color(0xFF3FD0FF), Color(0xFFFFB25E),
    Color(0xFFFF6B8A), Color(0xFF57E0B8), Color(0xFF9F7BFF), Color(0xFF49C6FF),
)
private val Golden = Color(0xFFFFD35C)
private val InkBg = Color(0xFF070A12)

@Composable
fun LotteryOverlay(
    session: SessionData?,
    onNeedLogin: () -> Unit,
    onClose: () -> Unit,
    cfg: AppConfig = AppConfig(),
) {
    GamePage(onClose) { close -> LotteryPage(session, onNeedLogin, close, cfg) }
}

@Composable
private fun LotteryPage(
    session: SessionData?,
    onNeedLogin: () -> Unit,
    onClose: () -> Unit,
    cfg: AppConfig,
) {
    var info by remember { mutableStateOf<LotteryInfo?>(null) }
    var mode by remember { mutableStateOf("free") }
    var spinning by remember { mutableStateOf(false) }
    var payOpen by remember { mutableStateOf(false) }
    var tenPayOpen by remember { mutableStateOf(false) }
    var tenItems by remember { mutableStateOf<List<LotteryResult>?>(null) }
    var result by remember { mutableStateOf<LotteryResult?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val rotation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val wide = rememberWideScreen()

    DisposableEffect(Unit) {
        WheelSound.init(ctx)
        onDispose { WheelSound.release() }
    }

    LaunchedEffect(session?.token) {
        val t = session?.token ?: return@LaunchedEffect
        runCatching { Api.lottery(t) }
            .onSuccess { info = it }
            .onFailure { err = it.message }
    }

    val wheel = if (mode == "paid") info?.paid else info?.free

    fun draw(token: String, w: LotteryWheel, pay: String?) {
        scope.launch {
            spinning = true
            err = null
            runCatching { Api.lotteryDraw(token, mode, pay) }
                .onSuccess { r ->
                    val n = w.items.size
                    val sweep = 360f / n
                    val want = ((-(r.index * sweep + sweep / 2f)) % 360f + 360f) % 360f
                    val cur = ((rotation.value % 360f) + 360f) % 360f
                    val delta = ((want - cur) % 360f + 360f) % 360f
                    // 每跨一格响一声「哒」，转慢了自己就稀了
                    val ticker = launch {
                        var lastIdx = -1
                        var lastAngle = rotation.value
                        while (isActive) {
                            withFrameNanos { }
                            val angle = rotation.value
                            val idx = ((((-angle / sweep) % n) + n) % n).toInt()
                            val step = kotlin.math.abs(angle - lastAngle)
                            lastAngle = angle
                            if (lastIdx != -1 && idx != lastIdx) {
                                WheelSound.tick((step / (sweep * 0.5f)).coerceIn(0.15f, 1f))
                            }
                            lastIdx = idx
                        }
                    }
                    rotation.animateTo(
                        rotation.value + 360f * 5 + delta,
                        animationSpec = tween(
                            durationMillis = 4600,
                            easing = CubicBezierEasing(0.06f, 0.78f, 0.08f, 1f),
                        ),
                    )
                    ticker.cancel()
                    result = r
                    info = info?.copy(points = r.points, tickets = r.tickets)
                }
                .onFailure { err = it.message }
            spinning = false
        }
    }

    fun drawTen(token: String, pay: String) {
        scope.launch {
            spinning = true
            err = null
            runCatching { Api.lotteryDrawTen(token, pay) }
                .onSuccess { r ->
                    tenItems = r.items
                    info = info?.copy(points = r.points, tickets = r.tickets)
                }
                .onFailure { err = it.message }
            spinning = false
        }
    }

    fun spin() {
        val s = session ?: run { onNeedLogin(); return }
        val w = wheel ?: return
        if (spinning || w.items.isEmpty()) return
        // 免费盘只扣积分；收费盘先让玩家选券还是积分
        if (mode == "paid") payOpen = true else draw(s.token, w, null)
    }

    fun checkin() {
        val t = session?.token ?: run { onNeedLogin(); return }
        scope.launch {
            runCatching { Api.lotteryCheckin(t) }
                .onSuccess { r ->
                    info = info?.copy(points = r.points, canCheckin = false)
                    err = "签到成功，+${r.reward} 积分"
                }
                .onFailure { err = it.message }
        }
    }

    // 背景层单独给玻璃采样（Layer 里不放 drawBackdrop，避免递归 SIGSEGV）
    val bd = rememberLayerBackdrop {
        drawRect(InkBg)
        drawContent()
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(bd)) {
            GlassBackdrop()
        }

        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            LotteryHeader(
                points = info?.points ?: 0,
                tickets = info?.tickets ?: 0,
                onClose = onClose,
            )

            if (session == null) {
                LoginPrompt(onNeedLogin)
                return@Column
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (wide) 96.dp else 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ModeChip(
                    title = "免费 · 积分",
                    sub = "每次 ${info?.free?.cost ?: 0} 积分",
                    selected = mode == "free",
                    index = 1,
                    backdrop = bd,
                    modifier = Modifier.weight(1f),
                ) { if (!spinning) mode = "free" }
                ModeChip(
                    title = "付费 · 券或积分",
                    sub = "每次 ${info?.paid?.cost ?: 0} 张券 / " +
                        "${(info?.paid?.cost ?: 0) * (info?.pointsPerTicket ?: 1000)} 积分",
                    selected = mode == "paid",
                    index = 2,
                    backdrop = bd,
                    modifier = Modifier.weight(1f),
                ) { if (!spinning) mode = "paid" }
            }

            Spacer(Modifier.height(8.dp))
            WinnerTicker(info?.winners.orEmpty())

            Spacer(Modifier.weight(1f))

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.glassEnter(rememberGlassEnter(3), rise = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Wheel(
                        items = wheel?.items ?: emptyList(),
                        rotation = { rotation.value },
                        spinning = spinning,
                        onSpin = { spin() },
                    )
                    Spacer(Modifier.height(16.dp))
                    if (mode == "free") {
                        val can = info?.canCheckin == true
                        Row(
                            Modifier
                                .glassClickable(enabled = can) { checkin() }
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (can) Brush.horizontalGradient(listOf(Color(0xFF8B6CFF), Color(0xFF3FD0FF)))
                                    else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.06f)))
                                )
                                .border(
                                    1.dp,
                                    if (can) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                                    RoundedCornerShape(999.dp),
                                )
                                .padding(horizontal = 22.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (can) "签到领 ${info?.checkinReward ?: 0} 积分" else "今日已签到",
                                color = if (can) Color.White else Color.White.copy(alpha = 0.45f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    if (mode == "paid" && cfg.lotteryTenEnabled) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier
                                .glassClickable(enabled = !spinning) {
                                    val s = session ?: run { onNeedLogin(); return@glassClickable }
                                    if (info?.paid?.items.isNullOrEmpty()) return@glassClickable
                                    tenPayOpen = true
                                }
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFFFF8A3D), Color(0xFFFF4D9D)),
                                    ),
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 22.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "十连抽 · ${cfg.lotteryTenCost} 张券",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            if (err != null) {
                Text(
                    err!!,
                    color = if (err!!.startsWith("签到成功")) Color(0xFF6BE39B) else Color(0xFFFF8A8A),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                )
            } else {
                Spacer(Modifier.height(30.dp))
            }
        }

        result?.let { r ->
            GlassPrizeSheet(
                backdrop = bd,
                good = r.kind != "none",
                prizeName = r.name,
                cardName = r.cardName,
                code = r.cardContent.ifBlank { r.code },
                project = r.project,
                note = if (r.kind == "physical") "实物奖品，截图找客服领取" else null,
                confirmLabel = "收下",
                onConfirm = { result = null },
            )
        }

        if (tenPayOpen) {
            PaySheet(
                backdrop = bd,
                cost = cfg.lotteryTenCost,
                points = info?.points ?: 0,
                tickets = info?.tickets ?: 0,
                pointsPerTicket = info?.pointsPerTicket ?: 1000,
                onDismiss = { tenPayOpen = false },
                onPick = { pay ->
                    tenPayOpen = false
                    val s = session ?: return@PaySheet
                    drawTen(s.token, pay)
                },
            )
        }

        tenItems?.let { items ->
            TenResultSheet(items = items, onClose = { tenItems = null })
        }

        if (payOpen) {
            PaySheet(
                backdrop = bd,
                cost = info?.paid?.cost ?: 1,
                points = info?.points ?: 0,
                tickets = info?.tickets ?: 0,
                pointsPerTicket = info?.pointsPerTicket ?: 1000,
                onDismiss = { payOpen = false },
                onPick = { pay ->
                    payOpen = false
                    val s = session
                    val w = info?.paid
                    if (s != null && w != null) draw(s.token, w, pay)
                },
            )
        }

    }
}

@Composable
private fun LotteryHeader(points: Int, tickets: Int, onClose: () -> Unit) {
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
        Text("幸运转盘", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(" ✦", color = Golden, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        BalancePill("积分", points, Golden)
        Spacer(Modifier.width(8.dp))
        BalancePill("券", tickets, Color(0xFF9BE7FF))
    }
}

@Composable
internal fun BalancePill(label: String, value: Int, color: Color) {
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = color.copy(alpha = 0.8f), fontSize = 10.5.sp)
        Spacer(Modifier.width(5.dp))
        Text(value.toString(), color = color, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LoginPrompt(onNeedLogin: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("登录后才能抽奖", color = Color.White, fontSize = 15.sp)
        Spacer(Modifier.height(14.dp))
        Text(
            "去登录",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF8B6CFF), Color(0xFF3FD0FF))))
                .glassClickable { onNeedLogin() }
                .padding(horizontal = 24.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ModeChip(
    title: String,
    sub: String,
    selected: Boolean,
    index: Int,
    backdrop: Backdrop,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    LiquidGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        index = index,
        radius = 16.dp,
        surfaceAlphaOverride = if (selected) 0.24f else 0.08f,
        onClick = onClick,
    ) {
        if (selected) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0x558B6CFF), Color(0x443FD0FF)),
                        ),
                    ),
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                sub,
                color = Color.White.copy(alpha = if (selected) 0.9f else 0.45f),
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Wheel(
    items: List<LotteryPrize>,
    rotation: () -> Float,
    spinning: Boolean,
    onSpin: () -> Unit,
) {
    val density = LocalDensity.current
    val labelSize = with(density) { 12.5.sp.toPx() }
    val glow = rememberInfiniteTransition(label = "wheelGlow").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "glow",
    )
    val labelPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            setShadowLayer(4f, 0f, 1.5f, android.graphics.Color.argb(200, 0, 0, 0))
        }
    }

    Box(Modifier.size(330.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f - 26.dp.toPx()
            val n = items.size
            val g = glow.value
            val rot = rotation()

            // 外圈光晕
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x66F86FB6).copy(alpha = 0.25f + 0.25f * g), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r + 40.dp.toPx(),
                ),
                radius = r + 40.dp.toPx(),
                center = Offset(cx, cy),
            )

            // 外圈渐变环
            drawCircle(
                brush = Brush.sweepGradient(listOf(Color(0xFFF86FB6), Color(0xFF8B6CFF), Color(0xFF3FD0FF), Color(0xFFFFB25E), Color(0xFFF86FB6))),
                radius = r + 14.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 10.dp.toPx()),
            )
            drawCircle(color = Color(0xFF0A0F1A), radius = r + 7.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = Color(0xFF141B29), radius = r + 3.dp.toPx(), center = Offset(cx, cy))

            // 灯珠
            for (i in 0 until 16) {
                val a = Math.toRadians((i * 22.5 - 90.0))
                val pr = r + 8.dp.toPx()
                val px = cx + pr * cos(a).toFloat()
                val py = cy + pr * sin(a).toFloat()
                val lit = ((i + (rot / 22.5).toInt()) % 2 == 0)
                drawCircle(
                    color = if (lit) Color(0xFFFFF1B8) else Color(0x66FFFFFF),
                    radius = 2.6.dp.toPx(),
                    center = Offset(px, py),
                )
            }

            if (n > 0) {
                val sweep = 360f / n
                rotate(rot, pivot = Offset(cx, cy)) {
                    for (i in 0 until n) {
                        val start = -90f + i * sweep
                        val base = WheelColors[i % WheelColors.size]
                        drawArc(
                            brush = Brush.linearGradient(
                                colors = listOf(base.copy(alpha = 0.92f), base.copy(alpha = 0.62f)),
                                start = Offset(cx - r, cy - r),
                                end = Offset(cx + r, cy + r),
                            ),
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(cx - r, cy - r),
                            size = Size(r * 2, r * 2),
                        )
                        // 内高光
                        drawArc(
                            color = Color.White.copy(alpha = 0.10f),
                            startAngle = start,
                            sweepAngle = sweep * 0.5f,
                            useCenter = true,
                            topLeft = Offset(cx - r, cy - r),
                            size = Size(r * 2, r * 2),
                        )
                        // 分隔线
                        val rad = Math.toRadians(start.toDouble())
                        drawLine(
                            color = Color.White.copy(alpha = 0.22f),
                            start = Offset(cx, cy),
                            end = Offset(cx + r * cos(rad).toFloat(), cy + r * sin(rad).toFloat()),
                            strokeWidth = 1.2.dp.toPx(),
                        )
                    }
                }

                // 文字永远正着
                drawIntoCanvas { canvas ->
                    labelPaint.textSize = labelSize
                    for (i in 0 until n) {
                        val mid = -90f + i * sweep + sweep / 2f
                        val rad = Math.toRadians((mid + rot).toDouble())
                        val lx = cx + (r * 0.62f) * cos(rad).toFloat()
                        val ly = cy + (r * 0.62f) * sin(rad).toFloat()
                        val raw = items[i].name
                        val label = if (raw.length > 6) raw.take(6) + "…" else raw
                        canvas.nativeCanvas.drawText(label, lx, ly + labelSize * 0.35f, labelPaint)
                    }
                }
            }

            // 指针
            val tipY = cy - r - 6.dp.toPx()
            val p = Path().apply {
                moveTo(cx, tipY + 18.dp.toPx())
                lineTo(cx - 13.dp.toPx(), tipY - 6.dp.toPx())
                lineTo(cx + 13.dp.toPx(), tipY - 6.dp.toPx())
                close()
            }
            drawPath(p, Brush.linearGradient(listOf(Color(0xFFFF9DC4), Color(0xFFFF5C7A))))
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = 3.dp.toPx(),
                center = Offset(cx, tipY + 2.dp.toPx()),
            )
        }

        // 中间按钮
        Box(
            Modifier
                .size(92.dp)
                .glassClickable(enabled = !spinning && items.isNotEmpty()) { onSpin() }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF8B6CFF), Color(0xFF5B47C9), Color(0xFF2E2A6B)),
                    )
                )
                .border(3.dp, Color(0xFF0A0F1A), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (spinning) "抽奖中" else "抽奖",
                    color = Color.White,
                    fontSize = if (spinning) 13.sp else 16.sp,
                    fontWeight = FontWeight.Black,
                )
                if (!spinning) {
                    Text("✦", color = Golden, fontSize = 9.sp)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 共用外壳

internal val GameGold = Color(0xFFFFD35C)

/**
 * 四个玩法页共用的空壳：预测返回手势 + 内容跟着手势缩放/位移。
 * 页面进出的大动画仍由 MainTabs 的 [LotteryOverlayPop] 播，这里只做手势过程。
 */
@Composable
internal fun GamePage(onClose: () -> Unit, content: @Composable (close: () -> Unit) -> Unit) {
    val reduce = rememberReduceMotion()
    var gesture by remember { mutableFloatStateOf(0f) }
    // 手势中直接跟手（弹簧只是抹平进度跳变）；取消时目标回到 0，由它弹回
    val back by animateFloatAsState(
        targetValue = gesture,
        animationSpec = spring(dampingRatio = 1f, stiffness = 420f),
        label = "backProgress",
    )
    PredictiveBackHandler(enabled = true) { progress ->
        var done = false
        try {
            // 手势每帧进度 0..1；完成时 flow 正常结束，取消时这里抛 CancellationException
            progress.collect { gesture = it.progress.coerceIn(0f, 1f) }
            done = true
        } finally {
            // 取消才回弹；完成时保持住，交给退出动画，别先弹回再缩
            if (!done) gesture = 0f
        }
        onClose()
    }
    // Android 13 以下没有预测手势，退回普通返回键；13+ 同时挂会抢走手势事件
    if (Build.VERSION.SDK_INT < 33) BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val v = if (reduce) 0f else back
                alpha = 1f - 0.25f * v
                scaleX = 1f - 0.06f * v
                scaleY = 1f - 0.06f * v
                translationX = 24.dp.toPx() * v
            },
    ) { content(onClose) }
}

/**
 * 玩法页统一背景：深蓝渐变 + 三颗缓慢漂移的径向光斑（左紫 / 右青 / 底金）。
 * 纯绘制，不采样壁纸；漂移放在 graphicsLayer 里读动画值，不触发重组。
 */
@Composable
internal fun GlassBackdrop(modifier: Modifier = Modifier) {
    val reduce = rememberReduceMotion()
    val drift = rememberInfiniteTransition(label = "gameBackdrop")
    val dx by drift.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftX",
    )
    val dy by drift.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(13000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftY",
    )
    // 固定种子，重组不重排；三层值 = x/y 比例 + 亮度权重
    val stars = remember {
        val rnd = kotlin.random.Random(211)
        List(54) { Triple(rnd.nextFloat(), rnd.nextFloat(), 0.35f + rnd.nextFloat() * 0.65f) }
    }
    Box(
        modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF070A12), Color(0xFF0B1020))),
        ),
    ) {
        Canvas(
            Modifier
                .matchParentSize()
                // ±3% / ±2% 屏幅的漂移；在绘制层里读值，不产生重组
                .graphicsLayer {
                    if (!reduce) {
                        translationX = (dx - 0.5f) * 0.06f * size.width
                        translationY = (dy - 0.5f) * 0.04f * size.height
                    }
                },
        ) {
            // 斜向极光带：给纯深蓝底加一层冷色体积感
            drawRect(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF5B3FD6).copy(alpha = 0.16f),
                        Color.Transparent,
                        Color(0xFF1E9BD6).copy(alpha = 0.12f),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height * 0.9f),
                ),
            )
            drawGlow(Color(0xFF7C5CFF), 0.20f, 0.10f, 0.08f, 0.85f)
            drawGlow(Color(0xFF2FD8FF), 0.14f, 0.98f, 0.42f, 0.62f)
            drawGlow(Color(0xFFFFB547), 0.10f, 0.42f, 1.02f, 0.72f)
            // 星点：随机但固定种子，视差只读现有漂移值，不多开动画
            stars.forEachIndexed { i, (sx, sy, sa) ->
                val twinkle = 0.55f + 0.45f * ((dx * 1.7f + i * 0.11f) % 1f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f + 0.26f * sa * twinkle),
                    radius = (0.6f + sa * 1.1f).dp.toPx(),
                    center = Offset(
                        size.width * sx + (dx - 0.5f) * size.width * 0.03f,
                        size.height * sy + (dy - 0.5f) * size.height * 0.02f,
                    ),
                )
            }
            // 展台方向的暖光 + 四周压暗，把视线压到画面中央
            drawGlow(Color(0xFFFFC978), 0.12f, 0.5f, 0.96f, 0.6f)
            drawRect(
                Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0xFF03050B).copy(alpha = 0.55f)),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = size.maxDimension * 0.78f,
                ),
            )
        }
    }
}

/** 一颗径向光斑：cx/cy 是屏幕宽高比例，r 是相对短边的半径 */
private fun DrawScope.drawGlow(color: Color, alpha: Float, cx: Float, cy: Float, r: Float) {
    drawRect(
        Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.42f), Color.Transparent),
            center = Offset(size.width * cx, size.height * cy),
            radius = size.minDimension * r,
        ),
    )
}

/** 结果弹层入场：scale 0.9 → 1 + 淡入 */
internal fun Modifier.resultPop(p: Float): Modifier = this.graphicsLayer {
    val v = p.coerceIn(0f, 1f)
    alpha = v
    val s = 0.9f + 0.1f * v
    scaleX = s
    scaleY = s
}

/**
 * 卡密块：卡名（小字）+ 卡密正文（等宽、可选中）。
 * 后端字段可能为空，任一为空就整段不渲染。
 */
@Composable
internal fun CardSecretBlock(
    cardName: String,
    code: String,
    modifier: Modifier = Modifier,
    onLight: Boolean = false,
) {
    if (cardName.isBlank() && code.isBlank()) return
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (cardName.isNotBlank()) {
            Text(
                cardName,
                color = if (onLight) Color(0xFF8A6A12) else GameGold,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
        }
        if (code.isNotBlank()) {
            SelectionContainer {
                Text(
                    code,
                    color = if (onLight) Color(0xFF1D1D1F) else Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 0.6.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (onLight) Color.White.copy(alpha = 0.55f)
                            else Color.Black.copy(alpha = 0.28f)
                        )
                        .border(
                            1.dp,
                            if (onLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f),
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** 一键复制：按下回弹；成功后变勾 +「已复制」，1.5s 复原 */
@Composable
internal fun CopyCodeButton(code: String, modifier: Modifier = Modifier) {
    if (code.isBlank()) return
    val ctx = LocalContext.current
    var done by remember(code) { mutableStateOf(false) }
    LaunchedEffect(done) {
        if (done) {
            delay(1500)
            done = false
        }
    }
    Row(
        modifier
            .glassClickable {
                runCatching {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("卡密", code))
                }
                done = true
            }
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (done) Brush.horizontalGradient(listOf(Color(0xFF2FBF7A), Color(0xFF1B9E63)))
                else Brush.horizontalGradient(listOf(Color(0xFF8B6CFF), Color(0xFF3FD0FF)))
            )
            .padding(horizontal = 18.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (done) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            if (done) "已复制" else "复制卡密",
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * 结果弹层（转盘 / 盲盒共用）：玻璃面 + 0.9 缩放淡入。
 * 结构：奖品名 → 卡名 + 卡密（等宽可选中）→ 一键复制 → 收下。
 */
@Composable
internal fun GlassPrizeSheet(
    backdrop: Backdrop?,
    good: Boolean,
    prizeName: String,
    cardName: String = "",
    code: String = "",
    project: String = "",
    note: String? = null,
    confirmLabel: String = "收下",
    onConfirm: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop = glassPopProgress(shown)
    // 后端在卡没单独命名时会回奖品名，重了就别重复显示
    val cardLabel = if (cardName == prizeName) "" else cardName

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.66f * pop))
            .clickable { onConfirm() },
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassBox(
            backdrop = backdrop,
            modifier = Modifier
                .padding(26.dp)
                .widthIn(max = 380.dp)
                .resultPop(pop)
                .clickable { },
            style = LiquidGlassStyle.Panel,
            radius = 26.dp,
            surfaceAlphaOverride = 0.14f,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (good) "✦ 恭喜中奖 ✦" else "再接再厉",
                    color = if (good) GameGold else Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (leading != null) {
                    Spacer(Modifier.height(10.dp))
                    leading()
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    prizeName,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                )
                if (project.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(project, color = Color.White.copy(alpha = 0.5f), fontSize = 11.5.sp)
                }
                if (note != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        note,
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                if (cardLabel.isNotBlank() || code.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    CardSecretBlock(cardName = cardLabel, code = code, modifier = Modifier.fillMaxWidth())
                    if (code.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        CopyCodeButton(code, Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    confirmLabel,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .glassClickable { onConfirm() }
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF8B6CFF), Color(0xFF3FD0FF))))
                        .padding(horizontal = 36.dp, vertical = 11.dp),
                )
            }
        }
    }
}

/**
 * 十连抽结果：一次看全 10 条，不弹 10 个窗。
 * 卡密类直接显示卡密正文（和单抽弹窗一致）。
 */
@Composable
private fun TenResultSheet(items: List<LotteryResult>, onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.66f))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF121020).copy(alpha = 0.96f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                .clickable { }
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            Text(
                "十连抽结果",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.forEachIndexed { i, it ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${i + 1}",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 12.sp,
                            modifier = Modifier.width(22.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                it.name,
                                color = if (it.kind == "none") Color.White.copy(alpha = 0.6f) else Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (it.cardContent.isNotBlank()) {
                                Text(
                                    it.cardContent,
                                    color = Golden,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                        Text(
                            when (it.kind) {
                                "card" -> "卡密"
                                "points" -> "积分"
                                "tickets" -> "抽奖券"
                                "physical" -> "实物"
                                else -> "谢谢参与"
                            },
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 11.sp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF8B6CFF), Color(0xFF3FD0FF))))
                    .glassClickable { onClose() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("收下", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
