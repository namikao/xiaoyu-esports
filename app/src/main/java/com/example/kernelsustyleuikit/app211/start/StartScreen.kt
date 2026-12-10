package com.example.kernelsustyleuikit.app211.start

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inventory
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kernelsustyleuikit.app211.AnnounceAccent
import com.example.kernelsustyleuikit.app211.AppConfig
import com.example.kernelsustyleuikit.app211.Danger
import com.example.kernelsustyleuikit.app211.HazeGlassBox
import com.example.kernelsustyleuikit.app211.InjectLib
import com.example.kernelsustyleuikit.app211.LiquidGlassBox
import com.example.kernelsustyleuikit.app211.LiquidGlassStyle
import com.example.kernelsustyleuikit.app211.RootStatus
import com.example.kernelsustyleuikit.app211.TutorialState
import com.example.kernelsustyleuikit.app211.glassClickable
import com.example.kernelsustyleuikit.app211.liquidEnter
import com.example.kernelsustyleuikit.app211.rememberLiquidEnter
import com.example.kernelsustyleuikit.app211.rememberReduceMotion
import com.example.kernelsustyleuikit.app211.rememberWideScreen
import dev.chrisbanes.haze.HazeState
import top.yukonga.miuix.kmp.blur.Backdrop

internal val StartOn = Color(0xFF5FE0A4)
internal val StartWarn = Color(0xFFFFC46B)
internal val StartOff = Color(0xFF9AA6AE)
private val EdgeGradient = listOf(
    Color(0xFF8EE4CF),
    Color(0xFF6E9BFF),
    Color(0xFFC78BFF),
)

/**
 * Start：Root 状态 → 游戏状态 → 项目/注入库 → 启动并注入。
 * 玻璃用 HazeGlassBox（与壁纸同一采样层），列表项只做半透明+描边，不逐个开 blur。
 */
@Composable
fun StartTab(backdrop: Backdrop, hazeState: HazeState) {
    val vm: StartViewModel = viewModel()
    val ctx = LocalContext.current
    val wide = rememberWideScreen()
    val hPad = if (wide) 56.dp else 14.dp
    val breath = rememberBreath()
    var showVersions by remember { mutableStateOf(false) }
    var showSo by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) {
        val m = vm.message ?: return@LaunchedEffect
        Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()
        vm.clearMessage()
    }
    LaunchedEffect(showVersions) {
        if (showVersions && vm.versions.isEmpty()) vm.loadVersions()
    }

    val labels = remember(vm.projects, vm.localSo) {
        vm.projects + "本地 SO"
    }
    val selectedTab = if (vm.localSo != null) labels.lastIndex
    else vm.projects.indexOf(vm.project).coerceAtLeast(0)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(16.dp))
            StartHeader(
                vm = vm,
                hazeState = hazeState,
                breath = breath,
                hPad = hPad,
                onOpenVersions = { showVersions = true },
            )
            Spacer(Modifier.height(12.dp))
            ProjectTabs(
                labels = labels,
                selected = selectedTab,
                modifier = Modifier.padding(horizontal = hPad),
                onSelect = { i ->
                    if (i == labels.lastIndex) showSo = true else vm.selectProject(labels[i])
                },
            )
            Spacer(Modifier.height(10.dp))
            // 破晓参数 · 教学：链接来自后台 config，两个链接都空时整块隐藏
            if (TutorialState.url.isNotBlank() || TutorialState.mirrorUrl.isNotBlank()) {
                TutorialEntry(
                    hazeState = hazeState,
                    modifier = Modifier.padding(horizontal = hPad),
                    onClick = { TutorialState.open = true },
                )
                Spacer(Modifier.height(10.dp))
            }
            // 破晓售后 / 交流群：群号来自后台 config，留空隐藏
            if (PoxiaoGroups.afterSale.isNotBlank()) {
                GroupEntry(
                    hazeState = hazeState,
                    modifier = Modifier.padding(horizontal = hPad),
                    title = "破晓售后群",
                    subtitle = "进售后群，一定要拿好自己的卡密输入进来，管理员才会同意",
                    group = PoxiaoGroups.afterSale,
                )
                Spacer(Modifier.height(10.dp))
            }
            if (PoxiaoGroups.chat.isNotBlank()) {
                GroupEntry(
                    hazeState = hazeState,
                    modifier = Modifier.padding(horizontal = hPad),
                    title = "破晓交流群",
                    subtitle = "破晓用户交流",
                    group = PoxiaoGroups.chat,
                )
                Spacer(Modifier.height(10.dp))
            }
            LibList(
                vm = vm,
                hPad = hPad,
                onPickLocal = { showSo = true },
                modifier = Modifier.weight(1f),
            )
        }

        StartBottom(
            vm = vm,
            backdrop = backdrop,
            breath = breath,
            hPad = hPad,
            onLog = { showLog = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (showVersions) {
        VersionsSheet(backdrop = backdrop, vm = vm, onDismiss = { showVersions = false })
    }
    if (showSo) {
        LocalSoSheet(backdrop = backdrop, vm = vm, onDismiss = { showSo = false })
    }
    if (showLog) {
        vm.result?.let { LogSheet(backdrop = backdrop, result = it, onDismiss = { showLog = false }) }
    }
}

/* ---------------- 顶部 ---------------- */

@Composable
private fun StartHeader(
    vm: StartViewModel,
    hazeState: HazeState,
    breath: State<Float>,
    hPad: androidx.compose.ui.unit.Dp,
    onOpenVersions: () -> Unit,
) {
    val enter = rememberLiquidEnter(0)
    val ctx = LocalContext.current
    val icon = remember {
        runCatching { ctx.packageManager.getApplicationIcon(Injector.GAME_PKG) }.getOrNull()
    }
    val bmp = remember(icon) {
        icon?.let { runCatching { it.toBitmap(72, 72).asImageBitmap() }.getOrNull() }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = hPad)
            .liquidEnter(enter, rise = 8.dp),
    ) {
        Text("注入控制台", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(
            "Root 注入 · 选库版本 · 启动游戏",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 12.5.sp,
        )
        Spacer(Modifier.height(12.dp))
        HazeGlassBox(
            state = hazeState,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            tint = Color.White.copy(alpha = 0.10f),
        ) {
            Column(Modifier.fillMaxWidth()) {
                RootRow(vm = vm, breath = breath)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp)
                        .height(0.7.dp)
                        .background(Color.White.copy(alpha = 0.09f)),
                )
                GameRow(vm = vm, bmp = bmp, onOpenVersions = onOpenVersions)
            }
        }
    }
}

@Composable
private fun RootRow(vm: StartViewModel, breath: State<Float>) {
    val on = vm.root is RootStatus.Rooted
    val dotColor = when {
        on -> StartOn
        vm.root == null || vm.rootProbing -> StartWarn
        else -> StartOff
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(on = on, breath = breath, color = dotColor, dotSize = 9.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Root 环境",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                rootText(vm.root),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        GlassChip(
            text = if (on) "重新检测" else "检测授权",
            busy = vm.rootProbing,
            onClick = { vm.probeRoot() },
        )
    }
}

private fun rootText(root: RootStatus?): String = when (root) {
    null -> "未检测：点右侧按钮授权一次"
    is RootStatus.Rooted -> "已授权" + (root.version?.let { " · $it" } ?: "")
    RootStatus.Denied -> "su 被拒绝或超时，注入不可用"
    RootStatus.NotRooted -> "没有可用的 su（未 Root 或被 Root 管理器隐藏）"
}

@Composable
private fun GameRow(
    vm: StartViewModel,
    bmp: androidx.compose.ui.graphics.ImageBitmap?,
    onOpenVersions: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                androidx.compose.foundation.Image(
                    bitmap = bmp,
                    contentDescription = Injector.GAME_LABEL,
                    modifier = Modifier.fillMaxSize().padding(3.dp),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                Injector.GAME_LABEL,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                gameText(vm),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        GlassChip(text = "游戏版本", onClick = onOpenVersions)
    }
}

private fun gameText(vm: StartViewModel): String = when {
    !vm.gameInstalled -> "未安装 · 可在版本页下载安装"
    vm.gamePid != null -> "已安装 ${vm.gameVersion ?: ""} · 运行中 PID ${vm.gamePid}"
    else -> "已安装 ${vm.gameVersion ?: ""} · 未运行（启动后注入）"
}

/* ---------------- 项目切换 ---------------- */

@Composable
private fun ProjectTabs(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    if (labels.isEmpty()) return
    val shape = RoundedCornerShape(21.dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape),
    ) {
        val cell = maxWidth / labels.size
        val x by animateDpAsState(
            targetValue = cell * selected.coerceIn(0, labels.lastIndex).toFloat(),
            animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
            label = "projectIndicator",
        )
        Box(
            Modifier
                .offset(x = x)
                .width(cell)
                .fillMaxHeight()
                .padding(4.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Color.White.copy(alpha = 0.16f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(17.dp)),
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .glassClickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (i == selected) Color.White else Color.White.copy(alpha = 0.6f),
                        fontSize = 12.5.sp,
                        fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

/* ---------------- 参数 · 教学入口 ---------------- */

@Composable
private fun TutorialEntry(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val enter = rememberLiquidEnter(0, step = 0L)
    HazeGlassBox(
        state = hazeState,
        modifier = modifier
            .fillMaxWidth()
            .liquidEnter(enter, rise = 8.dp)
            .glassClickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        tint = Color.White.copy(alpha = 0.10f),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MenuBook,
                    contentDescription = null,
                    tint = Color(0xFF8EE4CF),
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "参数 · 教学",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "破晓参数图 · 视频教程",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.42f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/* ---------------- 破晓售后 / 交流群 ---------------- */

/** 两个群号由后台 config 下发（poxiao_after_sale_group / poxiao_chat_group）。 */
internal object PoxiaoGroups {
    var afterSale by mutableStateOf(AppConfig.DEFAULT_AFTER_SALE_GROUP)
    var chat by mutableStateOf(AppConfig.DEFAULT_CHAT_GROUP)
}

/** 拉起 QQ 群名片；没装 QQ 就退到 qm.qq.com 加群页，再不行提示。 */
private fun joinQqGroup(ctx: Context, uin: String) {
    fun open(url: String): Boolean = runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
    val scheme = "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$uin" +
        "&card_type=group&source=qrcode"
    if (!open(scheme) && !open("https://qm.qq.com/q/$uin")) {
        Toast.makeText(ctx, "请先安装 QQ", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun GroupEntry(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    group: String,
) {
    val enter = rememberLiquidEnter(0, step = 0L)
    val ctx = LocalContext.current
    HazeGlassBox(
        state = hazeState,
        modifier = modifier
            .fillMaxWidth()
            .liquidEnter(enter, rise = 8.dp)
            .glassClickable { joinQqGroup(ctx, group) },
        shape = RoundedCornerShape(18.dp),
        tint = Color.White.copy(alpha = 0.10f),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = Color(0xFF6EE7FF),
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("加入 ›", color = Color(0xFF6EE7FF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/* ---------------- 注入库列表 ---------------- */

@Composable
private fun LibList(
    vm: StartViewModel,
    hPad: androidx.compose.ui.unit.Dp,
    onPickLocal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth()) {
        when {
            vm.libsLoading && vm.libs.isEmpty() -> CenterBox {
                CircularProgressIndicator(color = AnnounceAccent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }

            vm.libsError != null && vm.libs.isEmpty() -> CenterBox {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(vm.libsError ?: "加载失败", color = Danger, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    GlassChip(text = "重新加载", onClick = { vm.loadProjects() })
                }
            }

            vm.libs.isEmpty() -> CenterBox {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.Inventory,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("这个项目还没有注入库", color = Color.White.copy(alpha = 0.75f), fontSize = 13.5.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "去控制台「注入库」上传，或先用本地 SO",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 11.5.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassChip(text = "选本地 SO", onClick = onPickLocal)
                }
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = hPad, end = hPad, top = 2.dp, bottom = 168.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                items(vm.libs, key = { it.id }) { lib ->
                    val selected = vm.selectedId == lib.id
                    LibRow(
                        lib = lib,
                        selected = selected,
                        pct = if (vm.selectedId == lib.id) vm.pct else null,
                        onClick = { vm.selectLib(lib) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibRow(lib: InjectLib, selected: Boolean, pct: Float?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = if (selected) 0.13f else 0.055f))
            .border(1.dp, Color.White.copy(alpha = if (selected) 0.30f else 0.10f), shape)
            .glassClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = if (selected) StartOn else Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    lib.name,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "v${lib.version}",
                    color = AnnounceAccent.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                buildString {
                    append("code ${lib.versionCode} · ${sizeText(lib.size)}")
                    if (lib.sha256.length >= 8) append(" · sha ${lib.sha256.take(8)}")
                },
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (lib.notes.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    lib.notes,
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (pct != null) {
            Text("${(pct * 100).toInt()}%", color = AnnounceAccent, fontSize = 11.sp)
        } else if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "已选中", tint = StartOn, modifier = Modifier.size(20.dp))
        }
    }
}

internal fun sizeText(bytes: Long): String = when {
    bytes <= 0 -> "大小未知"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / 1024f / 1024f)
}

/* ---------------- 底部：结果 / 进度 / 按钮 ---------------- */

@Composable
private fun StartBottom(
    vm: StartViewModel,
    backdrop: Backdrop,
    breath: State<Float>,
    hPad: androidx.compose.ui.unit.Dp,
    onLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = hPad, end = hPad, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        vm.result?.let { ResultCard(result = it, onLog = onLog) }
        if (vm.busy != null) {
            BusyCard(text = vm.busy ?: "", pct = vm.pct, breath = breath)
        }
        InjectButton(vm = vm, backdrop = backdrop, breath = breath)
    }
}

@Composable
private fun ResultCard(result: Injector.Result, onLog: () -> Unit) {
    val tone = if (result.ok) StartOn else Danger
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tone.copy(alpha = 0.10f))
            .border(1.dp, tone.copy(alpha = 0.55f), shape)
            .glassClickable(onClick = onLog)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(tone.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (result.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                contentDescription = null,
                tint = tone,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(result.title, color = tone, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(
                result.detail,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text("日志", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
    }
}

@Composable
private fun BusyCard(text: String, pct: Float?, breath: State<Float>) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(on = true, breath = breath, color = AnnounceAccent, dotSize = 7.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (pct != null) {
                Text("${(pct * 100).toInt()}%", color = AnnounceAccent, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(7.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.10f)),
        ) {
            val w = pct ?: (0.18f + 0.42f * breath.value)
            Box(
                Modifier
                    .fillMaxWidth(w.coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .background(AnnounceAccent.copy(alpha = if (pct != null) 0.95f else 0.7f)),
            )
        }
    }
}

@Composable
private fun InjectButton(vm: StartViewModel, backdrop: Backdrop, breath: State<Float>) {
    val rooted = vm.root is RootStatus.Rooted
    val ready = rooted && vm.gameInstalled && vm.selectionLabel != null && !vm.injecting
    val label = buttonLabel(vm, rooted)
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
            .border(
                1.5.dp,
                Brush.linearGradient(if (ready) EdgeGradient else EdgeGradient.map { it.copy(alpha = 0.35f) }),
                shape,
            ),
    ) {
        LiquidGlassBox(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxSize()
                .glassClickable {
                    when {
                        vm.root == null || vm.root is RootStatus.Denied -> vm.probeRoot()
                        vm.gameInstalled && vm.selectionLabel != null -> vm.injectNow()
                        !vm.gameInstalled -> vm.tell("未安装${Injector.GAME_LABEL}，去「游戏版本」下载")
                        else -> vm.tell("先选一个注入库")
                    }
                },
            style = LiquidGlassStyle.Panel,
            radius = 22.dp,
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (vm.injecting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (ready) 1f else 0.6f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(9.dp))
                Text(
                    label,
                    color = Color.White.copy(alpha = if (ready) 1f else 0.75f),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    vm.selectedLib()?.let { "v${it.version}" }
                        ?: vm.localSo?.let { "本地" }
                        ?: if (rooted) "未选库" else "需要 Root",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 96.dp),
                )
            }
        }
    }
}

private fun buttonLabel(vm: StartViewModel, rooted: Boolean): String = when {
    vm.injecting -> "正在注入…"
    !rooted -> "需要 Root 才能注入"
    !vm.gameInstalled -> "未安装${Injector.GAME_LABEL}"
    vm.selectionLabel == null -> "先选一个注入库"
    vm.gamePid != null -> "注入到运行中的游戏"
    else -> "启动并注入"
}

/* ---------------- 小组件 ---------------- */

@Composable
internal fun GlassChip(text: String, busy: Boolean = false, selected: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .height(28.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (selected) 0.20f else 0.10f))
            .border(1.dp, Color.White.copy(alpha = if (selected) 0.42f else 0.18f), shape)
            .glassClickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 1.5.dp, modifier = Modifier.size(13.dp))
        } else {
            Text(
                text,
                color = Color.White.copy(alpha = if (selected) 0.95f else 0.85f),
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

@Composable
internal fun StatusDot(on: Boolean, breath: State<Float>, color: Color, dotSize: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .size(dotSize * 2.6f)
            .drawBehind {
                if (!on) return@drawBehind
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = 0.10f + 0.22f * breath.value), Color.Transparent),
                    ),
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
                .background(if (on) color else color.copy(alpha = 0.55f)),
        )
    }
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

/** 全页唯一的无限动画：呼吸 0.25..0.85。 */
@Composable
internal fun rememberBreath(): State<Float> {
    val reduce = rememberReduceMotion()
    if (reduce) return remember { mutableStateOf(0.5f) }
    val t = rememberInfiniteTransition(label = "startBreath")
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

@Composable
internal fun LogText(text: String) {
    Text(
        text.ifBlank { "（注入器没有输出）" },
        color = Color.White.copy(alpha = 0.8f),
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontFamily = FontFamily.Monospace,
    )
}
