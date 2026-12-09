package com.example.kernelsustyleuikit.app211

import android.content.Context
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Inventory
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.blur.Backdrop
import java.io.File

/** 页面统一弹簧：允许一点过冲，收尾干脆。 */
private val StartSpring = spring<Float>(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow)

private val StatusOn = Color(0xFF5FE0A4)
private val StatusOff = Color(0xFF9AA6AE)
private val EdgeGradient = listOf(
    Color(0xFF8EE4CF),
    Color(0xFF6E9BFF),
    Color(0xFFC78BFF),
)

@Composable
fun StartTab(backdrop: Backdrop) {
    val ctx = LocalContext.current
    var modules by remember { mutableStateOf<List<StartModule>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<StartModule?>(null) }
    var showSoPicker by remember { mutableStateOf(false) }
    var targetPkg by remember { mutableStateOf(TargetProcess.load(ctx)) }
    var selectedSoName by remember { mutableStateOf(SoStore.selectedName(ctx)) }
    var selectedSoPath by remember { mutableStateOf(SoStore.selectedPath(ctx)) }
    var soTick by remember { mutableIntStateOf(0) }
    val wide = rememberWideScreen()
    val appIcon = remember(targetPkg) { loadAppIcon(ctx, targetPkg) }
    val breath = rememberBreath()

    fun refreshSelectedSo() {
        selectedSoPath = SoStore.selectedPath(ctx)
        selectedSoName = selectedSoPath?.let { File(it).name }
        soTick++
    }

    LaunchedEffect(Unit) {
        TargetProcess.save(ctx, TargetProcess.PACKAGE)
        targetPkg = TargetProcess.PACKAGE
        SoStore.ensureDir()
        SoStore.appSoDir(ctx)
        // 若已安装服务器模块包，自动绑定其 SO
        if (ModuleStore.isModuleInstalled(ctx)) {
            ModuleStore.bindSelected(ctx)
        }
        refreshSelectedSo()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && ModuleStore.isModuleInstalled(ctx)) {
                ModuleStore.bindSelected(ctx)
                refreshSelectedSo()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(reload) {
        loading = true
        error = null
        runCatching { Api.startModules() }
            .onSuccess {
                modules = it
                error = null
            }
            .onFailure { error = it.message ?: "加载失败" }
        loading = false
    }

    val injected = selectedSoPath != null
    val hPad = if (wide) 56.dp else 16.dp

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(18.dp))
            Header(
                enter = rememberStartEnter(0),
                modifier = Modifier.padding(horizontal = hPad),
            )
            Spacer(Modifier.height(14.dp))
            DriverStatusCard(
                backdrop = backdrop,
                injected = injected,
                moduleName = selectedSoName,
                soPath = selectedSoPath,
                moduleInstalled = remember(soTick) { ModuleStore.isModuleInstalled(ctx) },
                breath = breath,
                modifier = Modifier.padding(horizontal = hPad),
                enter = rememberStartEnter(1),
            )
            Spacer(Modifier.height(12.dp))

            when {
                loading && modules.isEmpty() -> StateBox(Modifier.weight(1f)) {
                    CircularProgressIndicator(
                        color = AnnounceAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp),
                    )
                }

                error != null && modules.isEmpty() -> StateBox(Modifier.weight(1f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.4f),
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(error ?: "加载失败", color = Danger, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        LiquidGlassBox(
                            backdrop = backdrop,
                            modifier = Modifier
                                .height(38.dp)
                                .glassClickable { reload++ },
                            style = LiquidGlassStyle.Capsule,
                            radius = 19.dp,
                        ) {
                            Box(Modifier.height(38.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    "重新加载",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                modules.isEmpty() -> StateBox(Modifier.weight(1f)) {
                    EmptyModules()
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(
                        start = hPad,
                        end = hPad,
                        top = 2.dp,
                        bottom = 140.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(modules, key = { _, m -> m.id }) { i, m ->
                        // 该行是否就是当前注入的那个模块（文件名对得上，或模块没报 SO 名）
                        val rowInjected = injected &&
                            (m.soName.isBlank() || m.soName.equals(selectedSoName, ignoreCase = true))
                        StartModuleRow(
                            module = m,
                            injected = rowInjected,
                            breath = breath,
                            index = 2 + i,
                            onClick = { selected = m },
                        )
                    }
                }
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = hPad, end = hPad, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            key(soTick, selectedSoName, selectedSoPath) {
                FloatingModuleCard(
                    backdrop = backdrop,
                    icon = appIcon,
                    selectedSoName = selectedSoName,
                    breath = breath,
                    onExpandClick = { showSoPicker = true },
                )
            }
            LaunchButton(
                backdrop = backdrop,
                breath = breath,
                ready = injected,
                onClick = {
                    val so = selectedSoPath?.let { File(it) }?.takeIf { it.isFile }
                        ?: SoStore.injectSoFile(ctx)
                    if (so == null || !so.isFile) {
                        Toast.makeText(ctx, "先上拉选 .so 并刷入", Toast.LENGTH_SHORT).show()
                        showSoPicker = true
                        return@LaunchButton
                    }
                    val err = TargetProcess.bindAndLaunch(ctx)
                    targetPkg = TargetProcess.load(ctx)
                    refreshSelectedSo()
                    Toast.makeText(
                        ctx,
                        err
                            ?: "已注入 ${so.name}。若无悬浮窗，先划掉球球再启动",
                        Toast.LENGTH_LONG,
                    ).show()
                },
            )
        }
    }

    selected?.let { m ->
        StartModuleSheet(
            backdrop = backdrop,
            module = m,
            breath = breath,
            onDismiss = { selected = null },
            onDownloaded = {
                refreshSelectedSo()
                Toast.makeText(ctx, "已下载到 Download/小雨电竞", Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (showSoPicker) {
        SoPickerSheet(
            backdrop = backdrop,
            tick = soTick,
            onDismiss = { showSoPicker = false },
            onFlashed = {
                refreshSelectedSo()
                showSoPicker = false
            },
        )
    }
}

/* ---------------- 动效工具 ---------------- */

/**
 * 入场 0..1：alpha + 0.92→1 缩放 + 12dp 上移，45ms stagger（前 12 项）。
 * 只在绘制阶段读值，动画期间不触发重组。
 */
@Composable
private fun rememberStartEnter(index: Int): State<Float> {
    val reduce = rememberReduceMotion()
    val animate = index < 12
    val p = remember { Animatable(if (reduce || !animate) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduce || !animate) {
            p.snapTo(1f)
            return@LaunchedEffect
        }
        if (index > 0) delay(index * 45L)
        p.animateTo(1f, StartSpring)
    }
    return remember(p) {
        object : State<Float> {
            override val value: Float get() = p.value
        }
    }
}

private fun Modifier.startEnter(p: State<Float>): Modifier = this.graphicsLayer {
    val v = p.value.coerceIn(0f, 1f)
    alpha = v
    val s = 0.92f + 0.08f * v
    scaleX = s
    scaleY = s
    translationY = (1f - v) * 12.dp.toPx()
}

/**
 * 全屏唯一的无限动画：呼吸 0.25..0.85。
 * 状态圆点、按钮光晕、浮动卡共用同一个值，所以「只有一个无限动画」。
 */
@Composable
private fun rememberBreath(): State<Float> {
    val reduce = rememberReduceMotion()
    if (reduce) return remember { mutableStateOf(0.5f) }
    val t = rememberInfiniteTransition(label = "driverBreath")
    return t.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )
}

/** 弹层入场进度：底部滑入 + scaleY 0.96，spring 阻尼 0.68。 */
@Composable
private fun rememberSheetProgress(visible: Boolean): State<Float> {
    val reduce = rememberReduceMotion()
    val v = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = StartSpring,
        label = "sheetProgress",
    )
    // 关掉动画时必须跟随 visible 更新，否则 remember 会永远停在初始 0
    return if (reduce) rememberUpdatedState(if (visible) 1f else 0f) else v
}

/* ---------------- 顶部 ---------------- */

@Composable
private fun Header(enter: State<Float>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().startEnter(enter)) {
        Text(
            "驱动管理",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "装模块 · 选 SO · 一键注入启动",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
        )
    }
}

@Composable
private fun DriverStatusCard(
    backdrop: Backdrop,
    injected: Boolean,
    moduleName: String?,
    soPath: String?,
    moduleInstalled: Boolean,
    breath: State<Float>,
    enter: State<Float>,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val chevron = animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = StartSpring,
        label = "chevron",
    )
    LiquidGlassBox(
        backdrop = backdrop,
        modifier = modifier
            .fillMaxWidth()
            .startEnter(enter)
            // animateContentSize 要 IntSize 的 spec，不能复用 StartSpring(Float)
            .animateContentSize(spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow)),
        style = LiquidGlassStyle.Panel,
        radius = 24.dp,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .glassClickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 15.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(on = injected, breath = breath, dotSize = 9.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (injected) "已注入" else "未注入",
                        color = if (injected) StatusOn else Color.White.copy(alpha = 0.8f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        moduleName ?: "还没有选择模块",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = if (expanded) "收起详情" else "展开详情",
                    tint = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevron.value },
                )
            }

            if (expanded) {
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.10f)),
                )
                Spacer(Modifier.height(10.dp))
                InfoLine("注入路径", soPath ?: "未写入，启动前会自动选择")
                Spacer(Modifier.height(7.dp))
                InfoLine(
                    "模块包",
                    if (moduleInstalled) "已安装 ${ModuleStore.MODULE_PACKAGE}" else "未安装",
                )
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            label,
            color = Color.White.copy(alpha = 0.45f),
            fontSize = 11.5.sp,
            modifier = Modifier.width(62.dp),
        )
        Text(
            value,
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 状态圆点：在线绿色带呼吸光晕，离线灰色。 */
@Composable
private fun StatusDot(on: Boolean, breath: State<Float>, dotSize: Dp = 8.dp) {
    Box(
        Modifier
            .size(dotSize * 2.6f)
            .drawBehind {
                if (!on) return@drawBehind
                val b = breath.value
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            StatusOn.copy(alpha = 0.10f + 0.22f * b),
                            Color.Transparent,
                        ),
                    ),
                    // 用绘制区的尺寸，别读外层 Dp 参数 size（会被 DrawScope.size 遮挡）
                    radius = size.minDimension * 0.46f,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(dotSize)
                .graphicsLayer {
                    if (on) {
                        val b = breath.value
                        alpha = 0.78f + 0.22f * b
                        scaleX = 1f + 0.07f * b
                        scaleY = scaleX
                    }
                }
                .clip(CircleShape)
                .background(if (on) StatusOn else StatusOff.copy(alpha = 0.6f)),
        )
    }
}

@Composable
private fun StateBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val enter = rememberStartEnter(1)
    Box(modifier.fillMaxWidth().startEnter(enter), contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
private fun EmptyModules() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Inventory,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "还没有可用模块",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            "去后台「Start 模块」添加并上传 SO",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp,
        )
    }
}

/* ---------------- 模块列表 ---------------- */

private fun moduleSubtitle(module: StartModule): String {
    val so = module.soName.ifBlank { "module.so" }
    return when {
        module.hasApk -> "可安装模块 · $so"
        module.hasSo -> "可下载 SO · $so"
        module.description.isNotBlank() -> module.description
        else -> "暂无模块"
    }
}

@Composable
private fun StartModuleRow(
    module: StartModule,
    injected: Boolean,
    breath: State<Float>,
    index: Int,
    onClick: () -> Unit,
) {
    val enter = rememberStartEnter(index)
    LiquidGlassBox(
        // 列表项不单独开 blur，靠半透明 + 高光 + 描边保持玻璃感
        backdrop = null,
        modifier = Modifier
            .fillMaxWidth()
            .startEnter(enter)
            .glassClickable(onClick = onClick),
        style = LiquidGlassStyle.Card,
        radius = 18.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Inventory,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(on = injected, breath = breath, dotSize = 6.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        module.title,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    moduleSubtitle(module),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                module.badge.toString(),
                color = if (injected) StatusOn else Color.White.copy(alpha = 0.45f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/* ---------------- 底部 ---------------- */

/** 按钮上方的浮动模块卡：1~2dp 轻浮，数据来自当前注入的 SO。 */
@Composable
private fun FloatingModuleCard(
    backdrop: Backdrop,
    icon: Drawable?,
    selectedSoName: String?,
    breath: State<Float>,
    onExpandClick: () -> Unit,
) {
    val bmp = remember(icon) {
        icon?.let { runCatching { it.toBitmap(72, 72).asImageBitmap() }.getOrNull() }
    }
    LiquidGlassColumn(
        backdrop = backdrop,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = -1.5.dp.toPx() * breath.value }
            .glassClickable(onClick = onExpandClick),
        style = LiquidGlassStyle.Card,
        radius = 18.dp,
        pad = 0.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconShape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .size(34.dp)
                    .clip(iconShape)
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = TargetProcess.LABEL,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        Icons.Rounded.SportsEsports,
                        null,
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    TargetProcess.LABEL,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    selectedSoName?.let { "已注入 $it" } ?: "未注入 · 上拉选择 SO",
                    color = if (selectedSoName != null) StatusOn else Color.White.copy(alpha = 0.55f),
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Rounded.KeyboardArrowUp,
                contentDescription = "上拉选 SO",
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 主按钮：玻璃 + 渐变描边 + 呼吸光晕（共用唯一无限动画）+ 按压缩放回弹。 */
@Composable
private fun LaunchButton(
    backdrop: Backdrop,
    breath: State<Float>,
    ready: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .drawBehind {
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF6EE7C8).copy(alpha = 0.10f + 0.16f * breath.value),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.maxDimension * 0.7f,
                    ),
                    topLeft = Offset(-14.dp.toPx(), -14.dp.toPx()),
                    size = Size(size.width + 28.dp.toPx(), size.height + 28.dp.toPx()),
                    cornerRadius = CornerRadius(30.dp.toPx()),
                )
            }
            .border(1.5.dp, Brush.linearGradient(EdgeGradient), shape),
    ) {
        LiquidGlassBox(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxSize()
                .glassClickable(onClick = onClick),
            style = LiquidGlassStyle.Panel,
            radius = 22.dp,
        ) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    "启动游戏",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (ready) "已就绪" else "先选 SO",
                    color = if (ready) StatusOn else Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

private fun loadAppIcon(ctx: Context, pkg: String): Drawable? =
    runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull()

/* ---------------- 模块详情弹层 ---------------- */

@Composable
private fun StartModuleSheet(
    backdrop: Backdrop,
    module: StartModule,
    breath: State<Float>,
    onDismiss: () -> Unit,
    onDownloaded: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop = rememberSheetProgress(shown)
    val installed = remember(module.id) { ModuleStore.isModuleInstalled(ctx) }

    val onInstall: () -> Unit = {
        if (!downloading) {
            downloading = true
            msg = null
            scope.launch {
                val name = module.soName.ifBlank { "${module.title}.so" }
                runCatching {
                    if (!module.hasApk) {
                        error("服务器还没生成模块 APK，请后台重新上传该 SO")
                    }
                    val apk = ModuleStore.apkCacheFile(ctx, module.id, name)
                    Api.downloadStartModuleApk(module.id, apk)
                    ModuleStore.remember(ctx, module.id, name)
                    val err = ModuleStore.installApk(ctx, apk)
                    if (err != null) error(err)
                    "已打开安装器。装完后包内含全部 SO，当前选中 $name"
                }.onSuccess {
                    msg = it
                    onDownloaded()
                }.onFailure {
                    msg = it.message ?: "下载失败"
                }
                downloading = false
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.55f * pop.value)) }
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        LiquidGlassColumn(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .heightIn(max = 560.dp)
                .graphicsLayer {
                    val p = pop.value
                    alpha = p
                    translationY = (1f - p) * 160.dp.toPx()
                    scaleY = 0.96f + 0.04f * p
                    scaleX = 0.97f + 0.03f * p
                }
                .clickable(enabled = false) {},
            style = LiquidGlassStyle.Panel,
            radius = 24.dp,
            pad = 18.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(on = installed, breath = breath, dotSize = 8.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    module.title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    module.badge.toString(),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 14.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                module.description.ifBlank { "暂无更多说明" },
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(12.dp))
            val so = module.soName.ifBlank { "module.so" }
            InfoLine("模块文件", so)
            if (module.hasApk && module.apkSize > 0) {
                Spacer(Modifier.height(6.dp))
                InfoLine("安装包", "${module.apkSize / 1024} KB")
            } else if (module.soSize > 0) {
                Spacer(Modifier.height(6.dp))
                InfoLine("SO 大小", "${module.soSize / 1024} KB")
            }
            if (module.modulePkg.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                InfoLine("模块包名", module.modulePkg)
            }
            msg?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = if (it.startsWith("已")) StatusOn else Danger, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            if (module.hasApk || module.hasSo) {
                LiquidGlassBox(
                    backdrop = backdrop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .glassClickable(enabled = !downloading, onClick = onInstall),
                    style = LiquidGlassStyle.Capsule,
                    radius = 14.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (downloading) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Download,
                                    null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (module.hasApk) "下载并安装模块" else "模块 APK 未生成",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            LiquidGlassBox(
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .glassClickable(onClick = onDismiss),
                style = LiquidGlassStyle.Capsule,
                radius = 14.dp,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (module.hasApk || module.hasSo) "关闭" else "知道了",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/* ---------------- 本机 SO 选择 ---------------- */

@Composable
private fun SoPickerSheet(
    backdrop: Backdrop,
    tick: Int,
    onDismiss: () -> Unit,
    onFlashed: () -> Unit,
) {
    val ctx = LocalContext.current
    var locals by remember(tick) { mutableStateOf(SoStore.listLocal(ctx)) }
    var picking by remember { mutableStateOf(SoStore.selectedPath(ctx)) }
    var msg by remember { mutableStateOf<String?>(null) }
    var hasStorage by remember { mutableStateOf(SoStore.hasAllFilesAccess(ctx)) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop = rememberSheetProgress(shown)

    LaunchedEffect(tick) {
        withContext(Dispatchers.IO) {
            SoStore.ensureDir()
            SoStore.appSoDir(ctx)
        }
        hasStorage = SoStore.hasAllFilesAccess(ctx)
        locals = SoStore.listLocal(ctx)
        picking = SoStore.selectedPath(ctx)
            ?: locals.firstOrNull { it.label.startsWith("内置/") }?.path
            ?: locals.firstOrNull()?.path
    }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.55f * pop.value)) }
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        LiquidGlassColumn(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .heightIn(max = 520.dp)
                .graphicsLayer {
                    val p = pop.value
                    alpha = p
                    translationY = (1f - p) * 160.dp.toPx()
                    scaleY = 0.96f + 0.04f * p
                    scaleX = 0.97f + 0.03f * p
                }
                .clickable(enabled = false) {},
            style = LiquidGlassStyle.Panel,
            radius = 24.dp,
            pad = 16.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("本机 SO", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .glassClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (hasStorage) "选中任意 .so →「刷入」→ 启动游戏"
                else "未开全部文件访问：Download 可能扫不到，内置 *.so 仍可选",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
            if (!hasStorage) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "去开启存储权限",
                    color = Cyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        SoStore.openManageStorageSettings(ctx)
                    },
                )
            }
            Spacer(Modifier.height(12.dp))

            if (locals.isEmpty()) {
                Text(
                    "还没有 SO。先开存储权限，或点模块「下载 SO」。",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    locals.forEach { so ->
                        val active = picking == so.path
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) Color.White.copy(alpha = 0.14f)
                                    else Color.White.copy(alpha = 0.06f),
                                )
                                .glassClickable { picking = so.path; msg = null }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    so.label,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${so.size / 1024} KB",
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 11.sp,
                                )
                            }
                            if (active) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    null,
                                    tint = StatusOn,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            msg?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = StatusOn, fontSize = 12.sp)
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                LiquidGlassBox(
                    backdrop = backdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .glassClickable {
                            hasStorage = SoStore.hasAllFilesAccess(ctx)
                            locals = SoStore.listLocal(ctx)
                            msg = "已刷新（${locals.size}）"
                        },
                    style = LiquidGlassStyle.Capsule,
                    radius = 14.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Refresh,
                                null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("刷新", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                LiquidGlassBox(
                    backdrop = backdrop,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(44.dp)
                        .glassClickable {
                            val path = picking
                            if (path.isNullOrBlank() || !File(path).isFile) {
                                msg = null
                                Toast.makeText(ctx, "先选一个 SO", Toast.LENGTH_SHORT).show()
                                return@glassClickable
                            }
                            val flashed = SoStore.select(ctx, path)
                            if (flashed.isNullOrBlank()) {
                                Toast.makeText(
                                    ctx,
                                    "刷入失败：需要写入本包 lib/arm64（请授权 Root）",
                                    Toast.LENGTH_LONG,
                                ).show()
                                return@glassClickable
                            }
                            msg = "已刷入 ${File(flashed).name}"
                            Toast.makeText(
                                ctx,
                                "已刷入（球球可读）\n${File(flashed).absolutePath}",
                                Toast.LENGTH_LONG,
                            ).show()
                            onFlashed()
                        },
                    style = LiquidGlassStyle.Capsule,
                    radius = 14.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("刷入", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
