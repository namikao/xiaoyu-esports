package com.example.kernelsustyleuikit.app211

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint as APaint
import android.graphics.Path as AndroidPath
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** 盲盒页开关，客服页右上角菜单里点开 */
object BoxState {
    var open by mutableStateOf(false)
}

internal val Ink = Color(0xFF1D1D1F)
internal val Ink2 = Color(0xFF5C5C66)
internal val BlueA = Color(0xFF0A6BDF)
internal val BlueB = Color(0xFF335BCB)

@Composable
fun BoxOverlay(session: SessionData?, onNeedLogin: () -> Unit, onClose: () -> Unit) {
    GamePage(onClose) { close -> BoxPage(session, onNeedLogin, close) }
}

@Composable
private fun BoxPage(session: SessionData?, onNeedLogin: () -> Unit, onClose: () -> Unit) {
    var info by remember { mutableStateOf<BoxInfo?>(null) }
    var stage by remember { mutableStateOf<BoxOpened?>(null) }
    var hiddenNo by remember { mutableIntStateOf(-1) }
    var loading by remember { mutableStateOf(false) }
    var payOpen by remember { mutableStateOf(false) }
    var pendingNo by remember { mutableIntStateOf(-1) }
    var err by remember { mutableStateOf<String?>(null) }
    var soundOn by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    DarkSystemBars()
    // 背景层单独给玻璃采样（Layer 里不放 drawBackdrop，避免递归 SIGSEGV）
    val bd = rememberLayerBackdrop {
        drawRect(Color(0xFF3A1652))
        drawContent()
    }

    DisposableEffect(Unit) {
        WheelSound.init(ctx)
        onDispose { WheelSound.release() }
    }

    fun load() {
        val t = session?.token ?: return
        scope.launch {
            runCatching { Api.boxInfo(t) }
                .onSuccess { info = it; err = null }
                .onFailure { err = it.message }
        }
    }

    LaunchedEffect(session?.token) { load() }

    fun openBox(no: Int) {
        if (session == null) {
            onNeedLogin()
            return
        }
        if (loading) return
        // 先让玩家选券还是积分，选完再请求
        pendingNo = no
        payOpen = true
    }

    fun doOpen(no: Int, pay: String) {
        val s = session ?: run { onNeedLogin(); return }
        loading = true
        err = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (soundOn) WheelSound.boxOpen()
        scope.launch {
            runCatching { Api.boxOpen(s.token, no, pay) }
                .onSuccess { r ->
                    hiddenNo = no
                    stage = r
                    if (soundOn && r.kind != "none") WheelSound.win()
                    runCatching { Api.boxInfo(s.token) }.onSuccess { info = it }
                }
                .onFailure { err = it.message }
            loading = false
        }
    }

    fun randomOpen() {
        val slots = info?.slots.orEmpty().filter { !it.opened }
        if (slots.isEmpty()) {
            err = "本轮盒子都被拆完啦，等下一轮"
            return
        }
        openBox(slots.random().no)
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(bd)) {
            BoxAnimeBackdrop()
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
                        Stage(
                            info = info,
                            hiddenNo = hiddenNo,
                            loading = loading,
                            onPick = { openBox(it) },
                        )
                        BoxWinners(info?.winners.orEmpty())
                        InfoSheet(
                            info = info,
                            loggedIn = session != null,
                            loading = info == null && err == null,
                            err = err,
                            onLogin = onNeedLogin,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                DetailsCard(bd, info)
                Spacer(Modifier.height(112.dp))
            }
        }

        Dock(
            info = info,
            loggedIn = session != null,
            loading = loading,
            onClick = { if (session == null) onNeedLogin() else randomOpen() },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )

        stage?.let { r ->
            ResultOverlay(
                r = r,
                backdrop = bd,
                onDone = {
                    stage = null
                    hiddenNo = -1
                },
            )
        }

        if (payOpen) {
            PaySheet(
                backdrop = bd,
                cost = info?.cost ?: 1,
                points = info?.points ?: 0,
                tickets = info?.tickets ?: 0,
                pointsPerTicket = info?.pointsPerTicket ?: 1000,
                onDismiss = { payOpen = false },
                onPick = { pay ->
                    payOpen = false
                    val no = pendingNo
                    // 盒号由服务端从 0 开始编号，-1 才是「没选盒子」
                    if (no >= 0) doOpen(no, pay)
                },
            )
        }
    }
}

@Composable
internal fun LightSystemBars() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val c = view.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, view) }
        c?.isAppearanceLightStatusBars = true
        c?.isAppearanceLightNavigationBars = true
        onDispose {
            c?.isAppearanceLightStatusBars = false
            c?.isAppearanceLightNavigationBars = false
        }
    }
}

/** 玩法页统一深色背景：状态栏/导航栏图标改白色 */
@Composable
internal fun DarkSystemBars() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val c = view.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, view) }
        c?.isAppearanceLightStatusBars = false
        c?.isAppearanceLightNavigationBars = false
        onDispose {
            c?.isAppearanceLightStatusBars = false
            c?.isAppearanceLightNavigationBars = false
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// ------------------------------------------------------------------ 盲盒页二次元背景

private val PetalPink = Color(0xFFFF8FCF)
private val PetalRose = Color(0xFFFFB6E3)
private val PetalLilac = Color(0xFFD9A6FF)
private val PetalBlue = Color(0xFFA9C4FF)

private data class PetalSpec(
    val x: Float,
    val sway: Float,
    val radiusDp: Float,
    val phase: Float,
    val spin: Float,
    val alpha: Float,
    val tone: Int,
)

private data class StarSpec(
    val x: Float,
    val y: Float,
    val size: Float,
    val phase: Float,
)

/**
 * 盲盒页专属背景（不污染四个抽奖页共用的 GlassBackdrop）：
 * 粉紫→蓝紫对角渐变 + 樱花雨 + 闪烁星星 + 大光晕 + 彩虹弧 + 云朵。
 * 只开一个无限动画（内部三条曲线：花瓣下落、摇摆、星星闪烁）；
 * 「移除动画」时全部静止。
 */
@Composable
private fun BoxAnimeBackdrop(modifier: Modifier = Modifier) {
    val reduce = rememberReduceMotion()
    val anime = rememberInfiniteTransition(label = "boxAnime")
    val fall by anime.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "petalFall",
    )
    val sway by anime.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Reverse),
        label = "petalSway",
    )
    val twinkle by anime.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100, easing = LinearEasing), RepeatMode.Reverse),
        label = "starTwinkle",
    )
    // 固定种子：重组不重排，每次进来花雨位置一致
    val petals = remember {
        val rnd = kotlin.random.Random(1225)
        List(32) { i ->
            PetalSpec(
                x = rnd.nextFloat(),
                sway = 0.02f + rnd.nextFloat() * 0.05f,
                radiusDp = 5f + rnd.nextFloat() * 9f,
                phase = rnd.nextFloat(),
                spin = -1.4f + rnd.nextFloat() * 2.8f,
                alpha = 0.35f + rnd.nextFloat() * 0.5f,
                tone = i % 4,
            )
        }
    }
    val stars = remember {
        val rnd = kotlin.random.Random(77)
        List(46) {
            StarSpec(
                x = rnd.nextFloat(),
                y = rnd.nextFloat(),
                size = 0.5f + rnd.nextFloat() * 1.4f,
                phase = rnd.nextFloat(),
            )
        }
    }
    // 单位尺寸的花瓣路径，用 transform 缩放，避免每帧生成 32 条新 Path
    val petalPath = remember {
        Path().apply {
            moveTo(0f, 1f)
            cubicTo(-0.96f, 0.32f, -0.82f, -1.02f, -0.26f, -0.6f)
            quadraticBezierTo(0f, -0.42f, 0.26f, -0.6f)
            cubicTo(0.82f, -1.02f, 0.96f, 0.32f, 0f, 1f)
            close()
        }
    }

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 1. 对角粉紫 → 蓝紫渐变（比原来的深蓝底亮一个档）
        drawRect(
            Brush.linearGradient(
                listOf(
                    Color(0xFF8A1E77),
                    Color(0xFF6D27A6),
                    Color(0xFF4630B8),
                    Color(0xFF25336F),
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
        )
        // 2. 斜向粉光 + 右下的紫光，制造“二次元天空”的层次
        drawRect(
            Brush.linearGradient(
                listOf(
                    Color(0xFFFF6FBF).copy(alpha = 0.34f),
                    Color.Transparent,
                    Color(0xFF7C5CFF).copy(alpha = 0.24f),
                ),
                start = Offset(w * 0.08f, 0f),
                end = Offset(w * 0.92f, h * 0.8f),
            ),
        )

        // 3. 四团大光晕：粉、紫、青、暖橙
        drawAnimeGlow(Color(0xFFFF64C4), 0.42f, 0.20f, 0.18f, 0.62f)
        drawAnimeGlow(Color(0xFF9B5CFF), 0.38f, 0.88f, 0.10f, 0.55f)
        drawAnimeGlow(Color(0xFF4FD8FF), 0.26f, 0.55f, 1.02f, 0.62f)
        drawAnimeGlow(Color(0xFFFFC46B), 0.16f, 0.08f, 0.62f, 0.40f)

        // 4. 彩虹弧带
        drawArc(
            brush = Brush.sweepGradient(
                listOf(
                    Color(0xFFFF6FB4),
                    Color(0xFFFFB067),
                    Color(0xFFFFF07A),
                    Color(0xFF6EE7C2),
                    Color(0xFF6FD8FF),
                    Color(0xFF9B7BFF),
                    Color(0xFFFF6FB4),
                ),
            ),
            startAngle = -200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.02f, -h * 0.06f),
            size = androidx.compose.ui.geometry.Size(w * 0.96f, w * 0.96f),
            style = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round),
            alpha = 0.22f,
        )

        // 5. 云朵：两小簇 Canvas 椭圆云，不引用图片
        drawAnimeCloud(Offset(w * 0.14f, h * 0.16f), w * 0.15f, Color.White)
        drawAnimeCloud(Offset(w * 0.88f, h * 0.34f), w * 0.11f, Color(0xFFE7D9FF))

        // 6. 星星闪烁（十字星 + 圆点）
        stars.forEach { st ->
            val tw = if (reduce) 0.8f else
                (sin((twinkle * 2f + st.phase) * PI.toFloat()) + 1f) / 2f
            val c = Offset(w * st.x, h * st.y)
            drawCircle(
                color = Color.White.copy(alpha = 0.10f + 0.55f * tw),
                radius = (0.5f + st.size * tw).dp.toPx(),
                center = c,
            )
            if (st.size > 1.0f) {
                val r = (2f + st.size * 2.4f).dp.toPx() * (0.5f + 0.5f * tw)
                val a = Color.White.copy(alpha = 0.22f + 0.4f * tw)
                drawLine(a, c - Offset(r, 0f), c + Offset(r, 0f), strokeWidth = 0.9.dp.toPx(), cap = StrokeCap.Round)
                drawLine(a, c - Offset(0f, r), c + Offset(0f, r), strokeWidth = 0.9.dp.toPx(), cap = StrokeCap.Round)
            }
        }

        // 7. 樱花雨：下落 + 左右摇摆 + 旋转，透明度和大小各不相同
        val fp = if (reduce) 0.42f else fall
        val sw = if (reduce) 0.5f else sway
        petals.forEach { s ->
            // 相位错开即错峰，速度统一 1 圈/周期，循环回绕时不会跳帧
            val prog = (fp + s.phase) % 1f
            val y = prog * (h + 160f) - 80f
            val x = w * s.x +
                sin((prog * 2.4f + s.phase) * PI.toFloat() * 2f) * w * s.sway +
                (sw - 0.5f) * w * 0.015f
            val tone = when (s.tone) {
                0 -> PetalPink
                1 -> PetalRose
                2 -> PetalLilac
                else -> PetalBlue
            }
            val r = s.radiusDp.dp.toPx()
            val rot = s.spin * 360f * prog
            withTransform({
                translate(x, y)
                rotate(rot, pivot = Offset.Zero)
                scale(r, r, pivot = Offset.Zero)
            }) {
                drawPath(
                    petalPath,
                    tone.copy(alpha = s.alpha * (0.72f + 0.28f * sin(prog * PI.toFloat()))),
                )
            }
        }
    }
}

/** 大光晕：cx/cy 为屏幕比例，r 相对短边 */
private fun DrawScope.drawAnimeGlow(color: Color, alpha: Float, cx: Float, cy: Float, r: Float) {
    drawRect(
        Brush.radialGradient(
            listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.45f), Color.Transparent),
            center = Offset(size.width * cx, size.height * cy),
            radius = size.minDimension * r,
        ),
    )
}

/** 软云：几个半透明圆叠出来的云团 */
private fun DrawScope.drawAnimeCloud(center: Offset, radius: Float, tint: Color) {
    val a = 0.10f
    drawCircle(tint.copy(alpha = a), radius * 0.55f, center)
    drawCircle(tint.copy(alpha = a * 0.9f), radius * 0.40f, center + Offset(-radius * 0.62f, radius * 0.12f))
    drawCircle(tint.copy(alpha = a * 0.9f), radius * 0.44f, center + Offset(radius * 0.64f, radius * 0.16f))
    drawCircle(tint.copy(alpha = a * 0.8f), radius * 0.34f, center + Offset(-radius * 0.22f, -radius * 0.34f))
    drawCircle(tint.copy(alpha = a * 0.8f), radius * 0.30f, center + Offset(radius * 0.34f, -radius * 0.26f))
}

@Composable
internal fun AppTopBar(
    soundOn: Boolean,
    onBack: () -> Unit,
    onSound: () -> Unit,
    points: Int? = null,
    tickets: Int? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .height(40.dp)
                .clip(RoundedCornerShape(999.dp))
                .glassClickable { onBack() }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(4.dp))
            Text("返回", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.weight(1f))
        if (points != null && tickets != null) {
            BalancePill("积分", points, GameGold)
            Spacer(Modifier.width(6.dp))
            BalancePill("券", tickets, Color(0xFF9BE7FF))
            Spacer(Modifier.width(6.dp))
        }
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .glassClickable { onSound() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (soundOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                contentDescription = "音效",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ 盒子网格

private data class BoxGeom(
    val no: Int,
    val x: Float,
    val y: Float,
    val size: Float,
) {
    val imgLeft get() = x - size * 0.56f
    val imgTop get() = y - size * 1.22f
    val imgW get() = size * 1.52f
    val imgH get() = size * 1.83f
}

private fun layoutBoxes(count: Int, w: Float, h: Float): List<BoxGeom> {
    if (count <= 0) return emptyList()
    val cols = if (count <= 9) 3 else if (count <= 16) 4 else 5
    val rows = ceil(count.toFloat() / cols).toInt()
    val inset = max(8f, min(w, h) * 0.05f)
    val availW = w - inset * 2
    val availH = h - inset * 2
    val size = min(
        availW / (cols * 1.32f + (cols - 1) * 0.24f),
        availH / (rows * 1.32f + (rows - 1) * 0.24f),
    ).coerceAtMost(150f)
    val step = size * 1.56f
    val gridW = cols * step - size * 0.24f
    val gridH = rows * step - size * 0.24f
    val baseX = inset + (availW - gridW) / 2f + size * 0.66f
    val baseY = inset + (availH - gridH) / 2f + size * 0.66f
    return (0 until count).map { i ->
        val row = i / cols
        val col = i % cols
        val inRow = if (row == rows - 1) count - cols * (rows - 1) else cols
        val rowShift = (cols - inRow) * step / 2f
        BoxGeom(i + 1, baseX + rowShift + col * step, baseY + row * step, size)
    }
}

@Composable
private fun Stage(
    info: BoxInfo?,
    hiddenNo: Int,
    loading: Boolean,
    onPick: (Int) -> Unit,
) {
    val ctx = LocalContext.current
    val slots = info?.slots.orEmpty()
    val arts by produceState<Pair<Bitmap?, Bitmap?>>(Pair(null, null)) {
        value = withContext(Dispatchers.IO) {
            BoxImage.get(ctx, false) to BoxImage.get(ctx, true)
        }
    }
    val closed = arts.first
    val opened = arts.second
    val enter = remember { Animatable(0f) }
    // 按下时给被点的盒子一圈高光，松手即灭
    var focusNo by remember { mutableIntStateOf(-1) }
    LaunchedEffect(slots.size) {
        enter.snapTo(0f)
        enter.animateTo(1f, tween(520))
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stageH = maxWidth * (432f / 358f)
        val emptyTextPx = with(androidx.compose.ui.platform.LocalDensity.current) { 13.dp.toPx() }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(stageH)
                .pointerInput(info, loading) {
                    fun hitAt(off: Offset): Int? {
                        if (loading || info == null) return null
                        val geoms = layoutBoxes(slots.size, size.width.toFloat(), size.height.toFloat())
                        val hit = geoms.firstOrNull {
                            val half = it.size * 0.5f
                            off.x >= it.x - half && off.x <= it.x + half &&
                                off.y >= it.y - it.size * 0.55f && off.y <= it.y + it.size * 0.55f
                        }
                        return hit?.no
                    }
                    detectTapGestures(
                        onPress = { off ->
                            val no = hitAt(off) ?: -1
                            focusNo = no
                            tryAwaitRelease()
                            if (focusNo == no) focusNo = -1
                        },
                        onTap = { off ->
                            val no = hitAt(off) ?: return@detectTapGestures
                            val slot = slots.getOrNull(no - 1)
                            if (slot != null && !slot.opened) onPick(slot.no)
                        },
                    )
                },
        ) {
            // 展台底：粉紫夜色，不再铺原站亮底图
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFF3E1B5E), Color(0xFF26123F), Color(0xFF150C2A)),
                ),
            )
            drawIntoCanvas { composeCanvas ->
                val c = composeCanvas.nativeCanvas
                val w = size.width
                val h = size.height
                val p = enter.value

                // 彩色光柱：粉 / 紫 / 青三束从顶部打下来
                val beamColors = intArrayOf(0x44FF7EC8, 0x38B05CFF, 0x2E54E0FF)
                beamColors.forEachIndexed { i, col ->
                    val cx = w * (0.30f + i * 0.20f)
                    val spread = w * (0.11f + i * 0.07f)
                    val path = AndroidPath().apply {
                        moveTo(cx - w * 0.05f, -h * 0.02f)
                        lineTo(cx + w * 0.05f, -h * 0.02f)
                        lineTo(cx + spread, h)
                        lineTo(cx - spread, h)
                        close()
                    }
                    c.drawPath(path, APaint().apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, h,
                            intArrayOf(col, col and 0x00FFFFFF, 0), null, Shader.TileMode.CLAMP,
                        )
                    })
                }

                val veil = APaint().apply {
                    shader = RadialGradient(
                        w * 0.5f, h * 0.4f, max(w, h) * 0.78f,
                        intArrayOf(0x00000000, 0x24FFFFFF), floatArrayOf(0.5f, 1f), Shader.TileMode.CLAMP,
                    )
                }
                c.drawRect(0f, 0f, w, h, veil)
                val wash = APaint().apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h,
                        intArrayOf(0x0AFFFFFF, 0x00FFFFFF, 0x10FFFFFF), null, Shader.TileMode.CLAMP,
                    )
                }
                c.drawRect(0f, 0f, w, h, wash)
                val foot = APaint().apply {
                    shader = LinearGradient(
                        0f, h * 0.78f, 0f, h,
                        intArrayOf(0x00FFFFFF, 0x30FFFFFF), null, Shader.TileMode.CLAMP,
                    )
                }
                c.drawRect(0f, h * 0.78f, w, h, foot)

                // 顶部追光：粉紫舞台灯，把视线压到盒子上
                val spot = APaint().apply {
                    shader = RadialGradient(
                        w * 0.5f, h * 0.14f, max(w, h) * 0.70f,
                        intArrayOf(0x55FFB3E0, 0x33B05CFF, 0x002A0F45),
                        floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP,
                    )
                }
                c.drawRect(0f, 0f, w, h, spot)

                val geoms = layoutBoxes(slots.size, w, h)
                if (geoms.isEmpty()) {
                    val tp = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                        color = 0xCCB9C2DC.toInt()
                        textSize = emptyTextPx
                        textAlign = APaint.Align.CENTER
                    }
                    c.drawText("正在准备盲盒…", w / 2f, h / 2f, tp)
                    return@drawIntoCanvas
                }

                // 每行的玻璃层板
                val rows = geoms.groupBy { it.y }
                rows.values.forEachIndexed { rowIndex, row ->
                    val s = row.first().size
                    val left = row.minOf { it.x } - s * 0.95f
                    val right = row.maxOf { it.x } + s * 0.95f + s * 0.40f
                    val top = row.first().y + s * 0.55f
                    val ph = s * 0.22f
                    val r = max(2f, ph * 0.22f)

                    // 展台地池：每行底下一团彩色灯光，盒子像摆在灯上
                    val pool = APaint().apply {
                        shader = RadialGradient(
                            (left + right) / 2f, top + ph * 1.3f, s * 2.4f,
                            intArrayOf(
                                if (rowIndex % 2 == 0) 0x55FF7EC8 else 0x4AB05CFF,
                                0x2A54E0FF,
                                0x00000000,
                            ),
                            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
                        )
                    }
                    c.drawRect(left - s * 0.6f, top - s * 0.2f, right + s * 0.6f, top + ph * 2.8f, pool)

                    val shadow = APaint(APaint.ANTI_ALIAS_FLAG).apply { color = 0x1C0A081E }
                    c.drawRoundRect(left, top + ph * 0.55f, right, top + ph * 1.7f, r, r, shadow)

                    // 台面的后半截，制造厚度
                    val depth = s * 0.10f
                    val topPlane = AndroidPath().apply {
                        moveTo(left, top)
                        lineTo(right, top)
                        lineTo(right - depth, top - depth)
                        lineTo(left - depth, top - depth)
                        close()
                    }
                    c.drawPath(topPlane, APaint(APaint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, top - depth, 0f, top,
                            intArrayOf(0x0FFFFFFF, 0x2EFFFFFF), null, Shader.TileMode.CLAMP,
                        )
                    })

                    val bar = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, top, 0f, top + ph,
                            intArrayOf(0x9EFFFFFF.toInt(), 0x47BECDFF, 0x2EFFFFFF, 0xCCFFFFFF.toInt()),
                            floatArrayOf(0f, 0.35f, 0.72f, 1f), Shader.TileMode.CLAMP,
                        )
                    }
                    c.drawRoundRect(left, top, right, top + ph, r, r, bar)

                    val line = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                        color = 0xF2FFFFFF.toInt()
                        strokeWidth = max(1f, ph * 0.14f)
                    }
                    c.drawLine(left + r, top + line.strokeWidth / 2f, right - r, top + line.strokeWidth / 2f, line)
                    val bottomLine = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                        color = 0x99FFFFFF.toInt()
                        strokeWidth = max(1f, ph * 0.10f)
                    }
                    c.drawLine(left + r, top + ph - bottomLine.strokeWidth / 2f, right - r, top + ph - bottomLine.strokeWidth / 2f, bottomLine)
                }

                val numPaint = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                    textAlign = APaint.Align.CENTER
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    color = 0xFF2A2540.toInt()
                }
                val dot = APaint(APaint.ANTI_ALIAS_FLAG).apply { color = 0xF7FFFFFF.toInt() }
                val ring = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                    style = APaint.Style.STROKE
                    color = 0x5A2A2540
                }
                val bmp = smoothPaint()

                geoms.forEachIndexed { index, g ->
                    val slot = slots.getOrNull(index) ?: return@forEachIndexed
                    val shown = (p * 1.35f - index * 0.022f).coerceIn(0f, 1f)
                    if (shown <= 0f) return@forEachIndexed
                    if (slot.no == hiddenNo) return@forEachIndexed

                    // 每盒底下一圈彩色光池（粉 / 紫 / 青轮换）
                    val haloCol = when (index % 3) {
                        0 -> 0x52FF7EC8
                        1 -> 0x46B05CFF
                        else -> 0x3E54E0FF
                    }
                    val hx = g.x
                    val hy = g.y + g.size * 0.55f
                    val hr = g.size * 0.95f
                    val haloAlpha = (shown * 255).toInt()
                    val halo = APaint().apply {
                        alpha = haloAlpha
                        shader = RadialGradient(
                            hx, hy, hr,
                            intArrayOf(haloCol, haloCol and 0x00FFFFFF, 0),
                            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
                        )
                    }
                    c.drawCircle(hx, hy, hr, halo)

                    // 按下选中：盒子背后一圈金色高光
                    val focus = slot.no == focusNo
                    if (focus) {
                        val fcx = g.imgLeft + g.imgW / 2f
                        val fcy = g.imgTop + g.imgH * 0.5f
                        c.drawCircle(fcx, fcy, g.size * 1.05f, APaint().apply {
                            shader = RadialGradient(
                                fcx, fcy, g.size * 1.05f,
                                intArrayOf(0x66FFE38A.toInt(), 0x22FF8FCF, 0x00000000),
                                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
                            )
                        })
                    }

                    bmp.alpha = ((if (loading) 0.85f else 1f) * shown * 255).toInt()
                    val bitmap = if (slot.opened) opened else closed
                    if (bitmap != null) {
                        c.drawBitmap(bitmap, null, RectF(g.imgLeft, g.imgTop, g.imgLeft + g.imgW, g.imgTop + g.imgH), bmp)
                    }
                    bmp.alpha = 255

                    val cx = g.x
                    val cy = g.y + g.size * 0.08f
                    val radius = g.size * 0.18f
                    dot.alpha = (shown * 255).toInt()
                    ring.alpha = (shown * 255).toInt()
                    numPaint.alpha = (shown * 255).toInt()
                    c.drawCircle(cx, cy, radius, dot)
                    ring.strokeWidth = max(1f, g.size * 0.028f)
                    c.drawCircle(cx, cy, radius, ring)
                    numPaint.textSize = radius * 1.12f
                    c.drawText(
                        (slot.no + 1).toString(),
                        cx,
                        cy - (numPaint.ascent() + numPaint.descent()) / 2f,
                        numPaint,
                    )

                    if (focus) {
                        val outline = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                            style = APaint.Style.STROKE
                            strokeWidth = max(1.5f, g.size * 0.032f)
                            color = 0xFFFFE38A.toInt()
                        }
                        c.drawRoundRect(
                            RectF(g.imgLeft, g.imgTop, g.imgLeft + g.imgW, g.imgTop + g.imgH),
                            g.size * 0.18f, g.size * 0.18f, outline,
                        )
                    }
                }
                dot.alpha = 255
                ring.alpha = 255
                numPaint.alpha = 255
            }
        }
    }
}

// ------------------------------------------------------------------ 中奖记录

/**
 * 盲盒页的「刚刚开出」条：金色玻璃 + 呼吸光点 + 3s 轮播一条。
 * 排在 Stage 与 InfoSheet 之间，属于正常布局，不盖住盒子点击区。
 */
@Composable
private fun BoxWinners(winners: List<Winner>) {
    if (winners.isEmpty()) return
    val reduce = rememberReduceMotion()
    var index by remember(winners) { mutableIntStateOf(0) }
    LaunchedEffect(winners) {
        index = 0
        while (winners.size > 1) {
            delay(3000)
            index = (index + 1) % winners.size
        }
    }
    val pulse by rememberInfiniteTransition(label = "boxWinnerPulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse),
        label = "boxWinnerPulse",
    )
    // 金→粉→金的渐变文字，比纯金色更抢眼
    val goldPink = remember {
        Brush.horizontalGradient(
            listOf(Color(0xFFFFE79A), Color(0xFFFF9AD5), Color(0xFFFFD35C)),
        )
    }
    val neon = remember { Shadow(Color(0xFFFF5FBF).copy(alpha = 0.55f), blurRadius = 7f) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFFD35C).copy(alpha = 0.22f),
                        Color(0xFFB056FF).copy(alpha = 0.20f),
                        Color(0xFF1A1026).copy(alpha = 0.55f),
                        Color(0xFFFF8FCF).copy(alpha = 0.16f),
                    ),
                ),
            )
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFFE79A).copy(alpha = 0.55f),
                        Color(0xFFFF8FCF).copy(alpha = 0.40f),
                        Color(0xFFB056FF).copy(alpha = 0.35f),
                    ),
                ),
                RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(9.dp)) {
            drawCircle(
                Color(0xFFFF8FCF).copy(alpha = (if (reduce) 0.5f else 0.35f * pulse)),
                radius = size.minDimension / 2f,
            )
            drawCircle(
                Color(0xFFFFE79A).copy(alpha = if (reduce) 1f else pulse),
                radius = size.minDimension * 0.32f,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "刚刚开出",
            style = TextStyle(brush = goldPink, fontSize = 11.sp, fontWeight = FontWeight.Black, shadow = neon),
        )
        Spacer(Modifier.width(8.dp))
        Crossfade(
            targetState = index.coerceIn(0, winners.lastIndex),
            animationSpec = tween(380),
            label = "boxWinner",
        ) { i ->
            val w = winners[i]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    w.nick,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.42f),
                )
                Text("抽中 ", color = Color.White.copy(alpha = 0.35f), fontSize = 11.sp)
                Text(
                    w.prize,
                    style = TextStyle(
                        brush = goldPink,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Black,
                        shadow = neon,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.58f),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ 信息区

@Composable
private fun InfoSheet(
    info: BoxInfo?,
    loggedIn: Boolean,
    loading: Boolean,
    err: String?,
    onLogin: () -> Unit,
) {
    val total = info?.total ?: 0
    val left = if (info != null) max(0, info.total - info.opened) else 0
    val panelShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(panelShape)
            // 粉紫发光玻璃：顶部透出舞台光，往下压深保证白字可读
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.22f to Color(0xFF4A1E63).copy(alpha = 0.55f),
                    1f to Color(0xFF1C0F2E).copy(alpha = 0.80f),
                ),
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFFF9AD5).copy(alpha = 0.45f),
                        Color(0xFFB05CFF).copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
                ),
                panelShape,
            )
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 顶部内高光：玻璃边缘的一线粉光
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(0xFFFFB6E3).copy(alpha = 0.85f), Color.Transparent),
                    ),
                ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LittlePill(Icons.Rounded.Inventory2, "盲盒")
            LittlePill(Icons.Rounded.AccessTime, "无结束时间", green = true)
        }

        if (info?.hidden == true) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF7C4DFF), Color(0xFFA855F7))))
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text("含隐藏款", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Text(
            "潮玩盲盒",
            color = Color.White,
            fontSize = 27.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        )

        if (loading) {
            Text("正在加载…", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        }

        RoundCard(info = info, total = total, left = left)

        if (!loggedIn) {
            Text(
                "登录后才能拆盲盒",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp,
                modifier = Modifier.glassClickable { onLogin() },
            )
        }

        if (err != null) {
            Text(err, color = Color(0xFFFF8A8A), fontSize = 12.5.sp)
        }
    }
}

@Composable
internal fun LittlePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    green: Boolean = false,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (green) Color(0xFF1B9E63).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.10f))
            .border(
                1.dp,
                if (green) Color(0xFF57D79B).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.16f),
                RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            null,
            tint = if (green) Color(0xFF7BE8B4) else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            color = if (green) Color(0xFF7BE8B4) else Color.White.copy(alpha = 0.85f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun RoundCard(info: BoxInfo?, total: Int, left: Int) {
    val progress = if (total > 0) info!!.opened.toFloat() / total else 0f
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
            .padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 13.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("第 ${info?.roundId?.takeIf { it > 0 } ?: 1} 轮", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("剩 ", color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp)
            Text("$left", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(" / $total 盒", color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp)
        }
        RoundProgress(progress)
        if (info?.hidden == true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFFC4A6FF), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "本轮含隐藏款，拆到才知道是哪一盒",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "本轮剩余内容不公开，概率见活动规则",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
            )
        }
    }
}

@Composable
private fun RoundProgress(progress: Float) {
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        val h = size.height
        val barH = 6.dp.toPx()
        val y = (h - barH) / 2f
        val r = barH / 2f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.16f),
            topLeft = Offset(0f, y),
            size = androidx.compose.ui.geometry.Size(size.width, barH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
        )
        val fillW = (size.width * progress.coerceIn(0f, 1f)).coerceAtLeast(barH)
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(Color(0xFF44A3FF), Color(0xFF146FE8))),
            topLeft = Offset(0f, y),
            size = androidx.compose.ui.geometry.Size(fillW, barH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
        )
        drawCircle(Color.White, radius = 5.5.dp.toPx(), center = Offset(fillW, h / 2f))
        drawCircle(
            color = Color(0xFF146FE8).copy(alpha = 0.25f),
            radius = 5.5.dp.toPx(),
            center = Offset(fillW, h / 2f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
        )
    }
}

@Composable
private fun DetailsCard(backdrop: Backdrop, info: BoxInfo?) {
    val cost = info?.cost ?: 1
    val unit = info?.pointsPerTicket ?: 1000
    val total = info?.total ?: 0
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
                Icon(Icons.Rounded.ChevronRight, null, tint = Color(0xFF9CC6FF), modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "每轮 $total 个盲盒，拆到哪个全看运气。\n" +
                    "每拆 1 盒消耗 $cost 张抽奖券或 ${cost * unit} 积分（1 张券 = $unit 积分），积分和抽奖券直接到账。\n" +
                    "抽到卡密请及时复制保存；实物奖品截图找客服领取。\n" +
                    "盒子拆完自动开下一轮，理性消费，量力而行。",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 13.5.sp,
                lineHeight = 22.sp,
            )
        }
    }
}

// ------------------------------------------------------------------ 底部按钮

@Composable
private fun Dock(
    info: BoxInfo?,
    loggedIn: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cost = info?.cost ?: 1
    val tickets = info?.tickets ?: 0
    val unit = info?.pointsPerTicket ?: 1000
    val left = if (info != null) max(0, info.total - info.opened) else 0
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        // 按钮背后一团粉紫光，让固定栏不像一块贴纸
        Canvas(Modifier.matchParentSize()) {
            drawRect(
                Brush.radialGradient(
                    listOf(
                        Color(0xFFFF4FA8).copy(alpha = 0.36f),
                        Color(0xFF8A5CFF).copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width / 2f, size.height * 0.85f),
                    radius = size.width * 0.62f,
                ),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(
                    20.dp,
                    RoundedCornerShape(24.dp),
                    clip = false,
                    ambientColor = Color(0x66FF4FA8),
                    spotColor = Color(0x66B23BFF),
                )
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF3C1B57).copy(alpha = 0.76f),
                            Color(0xFF170C28).copy(alpha = 0.66f),
                        ),
                    ),
                )
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFFFFB6E3).copy(alpha = 0.42f),
                            Color(0xFFB05CFF).copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.06f),
                        ),
                    ),
                    RoundedCornerShape(24.dp),
                )
                .padding(5.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .glassClickable(enabled = !loading) { onClick() }
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFFF4D9D), Color(0xFFB23BFF), Color(0xFF6C5CFF)),
                        ),
                    )
                    // 内高光：按钮上半段一道白光
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.03f), Color.Transparent),
                        ),
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(20.dp))
                Icon(Icons.Rounded.Inventory2, null, tint = Color.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        when {
                            !loggedIn -> "登录后拆盲盒"
                            left <= 0 -> "本轮已拆完"
                            else -> "随机拆一个盲盒"
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (loggedIn) "$cost 张券 或 ${cost * unit} 积分 · 券余 $tickets" else "登录就能开拆",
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

// ------------------------------------------------------------------ 开盒结果

@Composable
private fun ResultOverlay(r: BoxOpened, backdrop: Backdrop, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val openBmp = remember { BoxImage.get(ctx, true) }
    val inside = remember { loadAssetBitmap(ctx, "box-inside.webp") }
    val good = r.kind != "none"
    GlassPrizeSheet(
        backdrop = backdrop,
        good = good,
        prizeName = r.name,
        cardName = r.cardName,
        code = r.cardContent.ifBlank { r.code },
        project = r.project,
        note = if (r.kind == "physical") "实物奖品，截图找客服领取" else null,
        confirmLabel = if (good) "收下" else "再来一个",
        onConfirm = onDone,
        leading = { BoxReveal(openBmp, inside) },
    )
}

/** 开箱动效：盒子从下往上浮 + 轻微放大，背后一圈金色光晕呼吸 */
@Composable
private fun BoxReveal(openBmp: Bitmap?, inside: Bitmap?) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        rise.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
    }
    val glow by rememberInfiniteTransition(label = "boxGlow").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse),
        label = "glow",
    )
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(200.dp)) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(GameGold.copy(alpha = 0.30f * glow), Color.Transparent),
                    center = center,
                    radius = size.minDimension / 2f,
                ),
                radius = size.minDimension / 2f,
                center = center,
            )
        }
        val bmp = openBmp ?: inside
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(if (openBmp != null) 132.dp else 110.dp)
                    .graphicsLayer {
                        val v = rise.value
                        alpha = v
                        translationY = (1f - v) * 60f
                        val s = 0.86f + 0.14f * v
                        scaleX = s
                        scaleY = s
                    },
            )
        }
    }
}

// ------------------------------------------------------------------ 盒子贴图

private fun smoothPaint(): APaint = APaint(APaint.ANTI_ALIAS_FLAG or APaint.FILTER_BITMAP_FLAG)

internal fun loadAssetBitmap(ctx: Context, name: String): Bitmap? = runCatching {
    ctx.assets.open("box/$name").use { BitmapFactory.decodeStream(it) }
}.getOrNull()

/**
 * 直接复刻活动页的礼盒贴图：
 * 盒身 = box-wrap 的第一格纹理，盒盖 = box-lid 的透视梯形，开盒 = 倾斜盖子。
 */
private object BoxImage {
    private var closed: Bitmap? = null
    private var opened: Bitmap? = null
    private var loaded = false

    fun get(ctx: Context, open: Boolean): Bitmap? {
        ensure(ctx)
        return if (open) opened else closed
    }

    @Synchronized
    private fun ensure(ctx: Context) {
        if (loaded) return
        loaded = true
        val wrapFull = loadAssetBitmap(ctx, "box-wrap.webp") ?: return
        val wrap = Bitmap.createBitmap(wrapFull, 0, 0, wrapFull.width / 4, wrapFull.height)
        wrapFull.recycle()
        val lid = loadAssetBitmap(ctx, "box-lid.webp") ?: return
        val inside = loadAssetBitmap(ctx, "box-inside.webp") ?: return
        closed = render(340f, false, wrap, lid, inside)
        opened = render(340f, true, wrap, lid, inside)
    }

    private fun render(size: Float, open: Boolean, wrap: Bitmap, lid: Bitmap, inside: Bitmap): Bitmap {
        val fw = size
        val fh = size * 1.10f
        val dx = size * 0.40f
        val dy = -size * 0.13f
        val lidH = size * 0.48f
        val m = size * 0.06f
        val w = (fw + dx + m * 2f).roundToInt()
        val ih = (fh - dy + lidH + m * 2f).roundToInt()
        val bmp = Bitmap.createBitmap(w, ih, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val fx = m
        val fy = m - dy + lidH
        val tex = smoothPaint()
        val stroke = APaint(APaint.ANTI_ALIAS_FLAG).apply {
            style = APaint.Style.STROKE
            strokeWidth = max(1f, size * 0.011f)
            color = 0xCCFFFFFF.toInt()
        }

        val topPath = AndroidPath().apply {
            moveTo(fx, fy)
            lineTo(fx + fw, fy)
            lineTo(fx + fw + dx, fy + dy)
            lineTo(fx + dx, fy + dy)
            close()
        }
        val sidePath = AndroidPath().apply {
            moveTo(fx + fw, fy)
            lineTo(fx + fw + dx, fy + dy)
            lineTo(fx + fw + dx, fy + dy + fh)
            lineTo(fx + fw, fy + fh)
            close()
        }
        val frontPath = AndroidPath().apply {
            addRoundRect(RectF(fx, fy, fx + fw, fy + fh), fw * 0.045f, fw * 0.045f, AndroidPath.Direction.CW)
        }

        fun quadPaint(bitmap: Bitmap, dst: FloatArray, alpha: Int = 255): APaint {
            val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val src = floatArrayOf(
                0f, 0f,
                bitmap.width.toFloat(), 0f,
                bitmap.width.toFloat(), bitmap.height.toFloat(),
                0f, bitmap.height.toFloat(),
            )
            val matrix = Matrix()
            matrix.setPolyToPoly(src, 0, dst, 0, 4)
            shader.setLocalMatrix(matrix)
            return APaint(APaint.ANTI_ALIAS_FLAG or APaint.FILTER_BITMAP_FLAG).apply {
                this.shader = shader
                this.alpha = alpha
            }
        }

        if (open) {
            // 掀开的盖子：立在盒子后方
            val backY = fy + dy
            val lidPanel = AndroidPath().apply {
                moveTo(fx + dx, backY)
                lineTo(fx + dx + fw, backY)
                lineTo(fx + dx + fw + fw * 0.06f, backY - lidH)
                lineTo(fx + dx - fw * 0.10f, backY - lidH)
                close()
            }
            c.save()
            c.clipPath(lidPanel)
            val lidPaint = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, backY - lidH, 0f, backY,
                    intArrayOf(0xFFF8F5FF.toInt(), 0xFFE3DDF0.toInt(), 0xFFCFC7E2.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
            }
            c.drawRect(fx, backY - lidH, fx + fw * 2f, backY, lidPaint)
            val lidShade = APaint().apply {
                shader = LinearGradient(
                    0f, backY - lidH * 0.35f, 0f, backY,
                    intArrayOf(0x00000000, 0x2A4A3D66), null, Shader.TileMode.CLAMP,
                )
            }
            c.drawRect(fx, backY - lidH, fx + fw * 2f, backY, lidShade)
            c.restore()
            c.drawPath(lidPanel, stroke)
            // 盖子顶边的一线珍珠光
            val edge = APaint(APaint.ANTI_ALIAS_FLAG).apply {
                color = 0xE6FFFFFF.toInt()
                strokeWidth = max(1f, size * 0.018f)
            }
            c.drawLine(fx + dx - fw * 0.10f, backY - lidH, fx + dx + fw + fw * 0.06f, backY - lidH, edge)
        }

        // 右侧面
        val sideDst = floatArrayOf(
            fx + fw, fy,
            fx + fw + dx, fy + dy,
            fx + fw + dx, fy + dy + fh,
            fx + fw, fy + fh,
        )
        c.drawPath(sidePath, quadPaint(wrap, sideDst))
        c.drawPath(sidePath, APaint().apply { color = 0x141A1430 })
        c.save()
        c.clipPath(sidePath)
        val sideShade = APaint().apply {
            shader = LinearGradient(
                fx + fw, fy, fx + fw + dx, fy,
                intArrayOf(0x0A000000, 0x3A1A1430), null, Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(fx + fw, fy + dy, fx + fw + dx, fy + dy + fh, sideShade)
        c.restore()

        // 顶面（关：大理石盖面；开：黑洞洞的盒口）
        val topDst = floatArrayOf(
            fx, fy,
            fx + fw, fy,
            fx + fw + dx, fy + dy,
            fx + dx, fy + dy,
        )
        if (open) {
            c.drawPath(topPath, APaint().apply { color = 0xFF241E33.toInt() })
            val innerDst = floatArrayOf(
                fx + fw * 0.10f, fy + fh * 0.01f,
                fx + fw * 0.90f, fy + fh * 0.01f,
                fx + fw * 0.90f + dx, fy + dy - fh * 0.01f,
                fx + fw * 0.10f + dx, fy + dy - fh * 0.01f,
            )
            c.save()
            c.clipPath(topPath)
            c.drawRect(fx, fy + dy, fx + fw + dx, fy + fh * 0.05f, APaint().apply {
                shader = LinearGradient(
                    0f, fy + dy, 0f, fy + fh * 0.05f,
                    intArrayOf(0xFF1B1628.toInt(), 0xFF4E4466.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
            })
            c.restore()
            c.drawPath(topPath, quadPaint(inside, innerDst, 110))
            c.save()
            c.clipPath(topPath)
            val innerShade = APaint().apply {
                shader = LinearGradient(
                    0f, fy + dy, 0f, fy + fh * 0.08f,
                    intArrayOf(0x990F0B1E.toInt(), 0x0A0F0B1E), null, Shader.TileMode.CLAMP,
                )
            }
            c.drawRect(fx, fy + dy, fx + fw + dx, fy + fh * 0.08f, innerShade)
            c.restore()
            c.drawPath(topPath, APaint(APaint.ANTI_ALIAS_FLAG).apply {
                style = APaint.Style.STROKE
                strokeWidth = max(1f, size * 0.012f)
                color = 0x99FFFFFF.toInt()
            })
        } else {
            c.drawPath(topPath, quadPaint(lid, topDst))
            c.drawPath(topPath, APaint().apply { color = 0x10FFFFFF })
            c.drawPath(topPath, APaint(APaint.ANTI_ALIAS_FLAG).apply {
                style = APaint.Style.STROKE
                strokeWidth = max(1f, size * 0.010f)
                color = 0x99FFFFFF.toInt()
            })
        }

        // 正面
        c.save()
        c.clipPath(frontPath)
        c.drawBitmap(wrap, Rect(0, 0, wrap.width, wrap.height), RectF(fx, fy, fx + fw, fy + fh), tex)
        val gloss = APaint(APaint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, fy, 0f, fy + fh,
                intArrayOf(0x24FFFFFF, 0x00000000, 0x24281E50),
                floatArrayOf(0f, 0.68f, 1f), Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(fx, fy, fx + fw, fy + fh, gloss)
        // 盖子接缝
        val seam = fy + fh * 0.22f
        c.drawRect(fx, fy, fx + fw, seam, APaint().apply { color = 0x12FFFFFF })
        c.restore()
        c.drawPath(frontPath, stroke)
        val seamLight = APaint(APaint.ANTI_ALIAS_FLAG).apply {
            color = 0xD9FFFFFF.toInt()
            strokeWidth = max(1f, size * 0.008f)
        }
        val seamDark = APaint(APaint.ANTI_ALIAS_FLAG).apply {
            color = 0x38281E50
            strokeWidth = max(1f, size * 0.008f)
        }
        c.drawLine(fx + fw * 0.03f, seam, fx + fw - fw * 0.03f, seam, seamLight)
        c.drawLine(fx + fw * 0.03f, seam + size * 0.012f, fx + fw - fw * 0.03f, seam + size * 0.012f, seamDark)

        // 底部/右侧压暗，增加体积感
        val bottom = APaint(APaint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, fy + fh * 0.72f, 0f, fy + fh,
                intArrayOf(0x00000000, 0x22281E50), null, Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(fx, fy + fh * 0.72f, fx + fw, fy + fh, bottom)

        return bmp
    }
}
