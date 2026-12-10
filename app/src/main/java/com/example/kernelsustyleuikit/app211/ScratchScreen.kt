package com.example.kernelsustyleuikit.app211

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/** 刮刮乐开关，客服页右上角菜单里点开 */
object ScratchState {
    var open by mutableStateOf(false)
}

private const val SCRATCH_COLS = 14
private const val SCRATCH_ROWS = 9
private const val SCRATCH_REVEAL = 0.55f

@Composable
fun ScratchOverlay(session: SessionData?, onNeedLogin: () -> Unit, onClose: () -> Unit) {
    GamePage(onClose) { close -> ScratchPage(session, onNeedLogin, close) }
}

@Composable
private fun ScratchPage(session: SessionData?, onNeedLogin: () -> Unit, onClose: () -> Unit) {
    var info by remember { mutableStateOf<LotteryInfo?>(null) }
    var card by remember { mutableStateOf<LotteryScratch?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var payOpen by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var soundOn by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    DarkSystemBars()
    // 背景层单独给玻璃采样（Layer 里不放 drawBackdrop，避免递归 SIGSEGV）
    val bd = rememberLayerBackdrop {
        drawRect(Color(0xFF080B14))
        drawContent()
    }

    DisposableEffect(Unit) {
        WheelSound.init(ctx)
        onDispose { WheelSound.release() }
    }

    fun load() {
        val t = session?.token ?: return
        scope.launch {
            runCatching { Api.lottery(t) }
                .onSuccess { info = it; err = null }
                .onFailure { err = it.message }
        }
    }

    LaunchedEffect(session?.token) { load() }

    fun scratch(token: String, pay: String?) {
        loading = true
        err = null
        scope.launch {
            runCatching { Api.lotteryScratch(token, pay) }
                .onSuccess { r ->
                    card = r
                    revealed = false
                    runCatching { Api.lottery(token) }.onSuccess { info = it }
                }
                .onFailure { err = it.message }
            loading = false
        }
    }

    fun start() {
        val s = session ?: run { onNeedLogin(); return }
        android.util.Log.i("XYPAY", "scratch start loading=$loading revealed=$revealed free=${info?.scratchFree}")
        if (loading) return
        if (card != null && !revealed) return
        // 每天首次免费，不弹支付；之后先让玩家选券还是积分
        if (info?.scratchFree != true) {
            payOpen = true
            return
        }
        scratch(s.token, null)
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(bd)) {
            GlassBackdrop()
        }

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            AppTopBar(
                soundOn = soundOn,
                onBack = onClose,
                onSound = { soundOn = !soundOn },
                points = info?.points ?: 0,
                tickets = info?.tickets ?: 0,
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(4.dp))
                LiquidGlassBox(
                    backdrop = bd,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .glassEnter(rememberGlassEnter(0)),
                    style = LiquidGlassStyle.Panel,
                    radius = 30.dp,
                    surfaceAlphaOverride = 0.10f,
                ) {
                    Column {
                        ScratchStage(
                            info = info,
                            card = card,
                            revealed = revealed,
                            loading = loading,
                            onStart = {
                                if (soundOn) WheelSound.boxOpen()
                                start()
                            },
                            onReveal = {
                                revealed = true
                                if (soundOn) WheelSound.win()
                            },
                        )
                        ScratchInfo(
                            info = info,
                            loggedIn = session != null,
                            err = err,
                            onLogin = onNeedLogin,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                ScratchDetails(bd, info)
                Spacer(Modifier.height(112.dp))
            }
        }

        ScratchDock(
            info = info,
            card = card,
            revealed = revealed,
            loading = loading,
            loggedIn = session != null,
            onClick = {
                if (session == null) onNeedLogin()
                else if (card == null || revealed) start()
            },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )

        if (payOpen) {
            PaySheet(
                backdrop = bd,
                cost = info?.scratchCost ?: 1,
                points = info?.points ?: 0,
                tickets = info?.tickets ?: 0,
                pointsPerTicket = info?.pointsPerTicket ?: 1000,
                onDismiss = { payOpen = false },
                onPick = { pay ->
                    payOpen = false
                    session?.let { scratch(it.token, pay) }
                },
            )
        }
    }
}

// ------------------------------------------------------------------ 舞台

@Composable
private fun ScratchStage(
    info: LotteryInfo?,
    card: LotteryScratch?,
    revealed: Boolean,
    loading: Boolean,
    onStart: () -> Unit,
    onReveal: () -> Unit,
) {
    val ctx = LocalContext.current
    val frame = remember { loadAssetBitmap(ctx, "scratch-card.webp") }
    val foil = remember { loadAssetBitmap(ctx, "scratch-foil.webp") }
    val items = info?.scratchItems.orEmpty()

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stageH = maxWidth * 1.02f
        Box(Modifier.fillMaxWidth().height(stageH)) {
            // 舞台底：不再铺原站亮底图，跟页面同一套深色
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF141B2E), Color(0xFF0A0E18))),
                ),
            )

            Column(
                Modifier.fillMaxSize().padding(top = stageH * 0.10f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth(0.90f).aspectRatio(1.6f)) {
                    if (frame != null) {
                        Image(frame.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(
                                    start = maxWidth * 0.075f,
                                    end = maxWidth * 0.075f,
                                    top = maxHeight * 0.10f,
                                    bottom = maxHeight * 0.09f,
                                ),
                        ) {
                            ScratchFace(
                                card = card,
                                revealed = revealed,
                                loading = loading,
                                foil = foil,
                                free = info?.scratchFree == true,
                                cost = info?.scratchCost ?: 1,
                                unit = info?.pointsPerTicket ?: 1000,
                                onStart = onStart,
                                onReveal = onReveal,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                PrizeChips(items)
            }
        }
    }
}

/** 金框里的刮奖区 */
@Composable
private fun ScratchFace(
    card: LotteryScratch?,
    revealed: Boolean,
    loading: Boolean,
    foil: Bitmap?,
    free: Boolean,
    cost: Int,
    unit: Int,
    onStart: () -> Unit,
    onReveal: () -> Unit,
) {
    val density = LocalDensity.current
    val brushRadius = with(density) { 16.dp.toPx() }
    var faceSize by remember { mutableStateOf(IntSize.Zero) }
    val paths = remember(card) { mutableListOf<MutableList<Offset>>() }
    var pathsVersion by remember(card) { mutableIntStateOf(0) }
    var hit by remember(card) { mutableIntStateOf(0) }
    val cells = remember(card) { BooleanArray(SCRATCH_COLS * SCRATCH_ROWS) }
    var done by remember(card) { mutableStateOf(false) }
    var faded by remember(card) { mutableStateOf(false) }
    val foilAlpha = remember(card) { Animatable(1f) }
    var lastSound by remember(card) { mutableLongStateOf(0L) }
    var lastPoint by remember(card) { mutableStateOf(Offset.Unspecified) }

    LaunchedEffect(revealed) {
        if (revealed && !faded) {
            faded = true
            foilAlpha.animateTo(0f, tween(520))
        }
    }

    fun finish() {
        if (!done) {
            done = true
            onReveal()
        }
    }

    fun mark(p: Offset) {
        if (faceSize.width == 0 || done || card == null) return
        val cw = faceSize.width / SCRATCH_COLS.toFloat()
        val ch = faceSize.height / SCRATCH_ROWS.toFloat()
        var added = false
        for (gy in 0 until SCRATCH_ROWS) {
            for (gx in 0 until SCRATCH_COLS) {
                val i = gy * SCRATCH_COLS + gx
                if (cells[i]) continue
                val cx = (gx + 0.5f) * cw
                val cy = (gy + 0.5f) * ch
                if (abs(cx - p.x) <= cw * 0.5f + brushRadius && abs(cy - p.y) <= ch * 0.5f + brushRadius) {
                    cells[i] = true
                    hit++
                    added = true
                }
            }
        }
        if (added && hit.toFloat() / (SCRATCH_COLS * SCRATCH_ROWS) >= SCRATCH_REVEAL) finish()
    }

    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFF7F4FB))
            .onSizeChanged { faceSize = it }
            .pointerInput(card, done) {
                detectDragGestures(
                    onDragStart = { p ->
                        if (card == null || done) return@detectDragGestures
                        paths.add(mutableListOf(p))
                        pathsVersion++
                        lastPoint = p
                        mark(p)
                    },
                    onDrag = { change, _ ->
                        if (card == null || done) return@detectDragGestures
                        change.consume()
                        val p = change.position
                        if (paths.isEmpty()) paths.add(mutableListOf())
                        paths.last().add(p)
                        pathsVersion++
                        val prev = lastPoint
                        if (prev != Offset.Unspecified && (p - prev).getDistance() > 6f) {
                            val steps = ((p - prev).getDistance() / 6f).toInt().coerceIn(1, 30)
                            for (s in 1 until steps) {
                                mark(
                                    Offset(
                                        prev.x + (p.x - prev.x) * s / steps,
                                        prev.y + (p.y - prev.y) * s / steps,
                                    ),
                                )
                            }
                        }
                        lastPoint = p
                        mark(p)
                        val now = System.currentTimeMillis()
                        if (now - lastSound > 70) {
                            lastSound = now
                            WheelSound.scratch(0.6f)
                        }
                    },
                    onDragEnd = { lastPoint = Offset.Unspecified },
                    onDragCancel = { lastPoint = Offset.Unspecified },
                )
            },
    ) {
        // 涂层下面的奖品：刮开才出现，scale 0.9 + 淡入
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (card != null) {
                val secret = card.cardContent.ifBlank { card.code }
                val cardLabel = if (card.cardName == card.name) "" else card.cardName
                AnimatedVisibility(
                    visible = revealed,
                    enter = fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.9f),
                    exit = fadeOut(tween(120)),
                ) {
                    Column(
                        Modifier.padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            card.name,
                            color = Ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            when (card.kind) {
                                "physical" -> "实物奖品，截图找客服领取"
                                "none" -> "谢谢参与"
                                else -> "已到账"
                            },
                            color = Ink2,
                            fontSize = 10.5.sp,
                        )
                        if (cardLabel.isNotBlank() || secret.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            CardSecretBlock(
                                cardName = cardLabel,
                                code = secret,
                                modifier = Modifier.fillMaxWidth(),
                                onLight = true,
                            )
                            if (secret.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                CopyCodeButton(secret, Modifier.fillMaxWidth(0.72f))
                            }
                        }
                    }
                }
            } else {
                Text(
                    "幸运刮刮卡",
                    color = Ink.copy(alpha = 0.10f),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }

        // 涂层
        if (foil != null) {
            Canvas(Modifier.fillMaxSize().alpha(foilAlpha.value)) {
                val w = size.width
                val h = size.height
                drawIntoCanvas { c -> c.saveLayer(Rect(0f, 0f, w, h), Paint()) }
                drawImage(
                    foil.asImageBitmap(),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                )
                // 菱形暗纹
                val step = 15.dp.toPx()
                var x = -h
                while (x < w + h) {
                    drawLine(Color.White.copy(alpha = 0.16f), Offset(x, 0f), Offset(x + h, h), 1.dp.toPx())
                    x += step
                }
                x = 0f
                while (x < w + h * 2) {
                    drawLine(Color(0xFF6D6880).copy(alpha = 0.07f), Offset(x, 0f), Offset(x - h, h), 1.dp.toPx())
                    x += step
                }
                // 刮掉
                val r = brushRadius
                for (path in paths) {
                    for (i in path.indices) {
                        drawCircle(Color.Transparent, r, path[i], blendMode = BlendMode.Clear)
                        if (i > 0) {
                            drawLine(
                                Color.Transparent,
                                path[i - 1],
                                path[i],
                                strokeWidth = r * 2f,
                                cap = StrokeCap.Round,
                                blendMode = BlendMode.Clear,
                            )
                        }
                    }
                }
                if (pathsVersion < 0) return@Canvas
                drawIntoCanvas { c -> c.restore() }
            }
        }

        // 起始按钮：只在还没开卡时出现
        if (card == null) {
            Column(
                Modifier.fillMaxSize().padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF121826).copy(alpha = 0.86f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                        .glassClickable(enabled = !loading) { onStart() }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CardGiftcard, null, tint = Color(0xFF9FC4FF), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        if (loading) "正在准备…" else "点这里刮一张",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (free) "免费" else "$cost 张券 / ${cost * unit} 积分",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(BlueA, BlueB)))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun PrizeChips(items: List<LotteryPrize>) {
    if (items.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.take(8).forEach { p ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFC0B4FF)))
                Spacer(Modifier.width(5.dp))
                Text(p.name, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

// ------------------------------------------------------------------ 信息区

@Composable
private fun ScratchInfo(
    info: LotteryInfo?,
    loggedIn: Boolean,
    err: String?,
    onLogin: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.30f),
                    0.5f to Color.Black.copy(alpha = 0.12f),
                    1f to Color.Transparent,
                ),
            )
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LittlePill(Icons.Rounded.CardGiftcard, "刮刮卡")
            LittlePill(Icons.Rounded.AccessTime, "长期有效", green = true)
        }
        Text(
            "幸运刮刮卡",
            color = Color.White,
            fontSize = 27.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        )
        val items = info?.scratchItems.orEmpty()
        if (items.isNotEmpty()) {
            Text("可能中奖", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { p ->
                            Row(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                                    .padding(9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(28.dp).clip(RoundedCornerShape(9.dp))
                                        .background(Color.White.copy(alpha = 0.10f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.CardGiftcard,
                                        null,
                                        tint = Color(0xFFC3B8FF),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Spacer(Modifier.width(7.dp))
                                Column {
                                    Text(
                                        p.name,
                                        color = Color.White,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        when (p.kind) {
                                            "points" -> "积分"
                                            "tickets" -> "抽奖券"
                                            "card" -> "卡密"
                                            "physical" -> "实物"
                                            else -> "谢谢参与"
                                        },
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 9.sp,
                                    )
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (!loggedIn) {
            Text(
                "登录后才能刮奖",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp,
                modifier = Modifier.glassClickable { onLogin() },
            )
        }
        if (err != null) Text(err, color = Color(0xFFFF8A8A), fontSize = 12.5.sp)
    }
}

@Composable
private fun ScratchDetails(backdrop: Backdrop, info: LotteryInfo?) {
    val cost = info?.scratchCost ?: 1
    val unit = info?.pointsPerTicket ?: 1000
    LiquidGlassBox(
        backdrop = backdrop,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .glassEnter(rememberGlassEnter(2), rise = 14.dp),
        style = LiquidGlassStyle.Card,
        radius = 20.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = Color(0xFF9CC6FF), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("活动详情", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("完整规则", color = Color(0xFF9CC6FF), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "每天首次刮卡免费，之后每张消耗 $cost 张抽奖券或 ${cost * unit} 积分（1 张券 = $unit 积分）。\n" +
                    "手指在涂层上涂抹，刮开 55% 自动揭晓。\n" +
                    "抽到卡密请及时复制保存；实物奖品截图找客服领取。\n" +
                    "奖品随机，理性参与。",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 13.5.sp,
                lineHeight = 22.sp,
            )
        }
    }
}

// ------------------------------------------------------------------ 底部按钮

@Composable
private fun ScratchDock(
    info: LotteryInfo?,
    card: LotteryScratch?,
    revealed: Boolean,
    loading: Boolean,
    loggedIn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cost = info?.scratchCost ?: 1
    val tickets = info?.tickets ?: 0
    val unit = info?.pointsPerTicket ?: 1000
    val free = info?.scratchFree == true
    val waiting = card != null && !revealed
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0B1018).copy(alpha = 0.55f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                .padding(5.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .glassClickable(enabled = !loading && !waiting) { onClick() }
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.horizontalGradient(listOf(BlueA, BlueB))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(20.dp))
                Icon(Icons.Rounded.CardGiftcard, null, tint = Color.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        when {
                            !loggedIn -> "登录后刮奖"
                            waiting -> "先刮开这张"
                            loading -> "正在准备…"
                            else -> "刮一张"
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when {
                            !loggedIn -> "登录就能开刮"
                            waiting -> "用手指在涂层上涂抹"
                            free -> "免费"
                            else -> "$cost 张券 或 ${cost * unit} 积分 · 券余 $tickets"
                        },
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(44.dp))
            }
        }
    }
}
