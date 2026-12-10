package com.example.kernelsustyleuikit.app211

/**
 * 「破晓参数 · 教学」：纯 Compose 原生页，不再用 WebView。
 * 上半是九宫格参数图（点开可双指放大、左右滑、存相册），下半是内置播放器的教程视频。
 * 内容来自 GET /api/v1/tutorial（后台「App 配置」的 tutorial_json），拿不到就用内置默认。
 * 顶栏「网盘」用系统浏览器打开 tutorial_url（参数图/视频原文件）。
 */

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 整屏浮层开关 + 网盘链接（由 MainTabs 拉一次后台 config 写入）。 */
object TutorialState {
    var open by mutableStateOf(false)

    /** 网盘链接：顶栏「网盘」按钮用系统浏览器打开。 */
    var url by mutableStateOf(AppConfig.DEFAULT_TUTORIAL_URL)

    /** 网页版教学页，App 已改原生页面，只用来判断入口是否显示。 */
    var mirrorUrl by mutableStateOf(AppConfig.DEFAULT_TUTORIAL_MIRROR_URL)
}

private val TutorialBg = Color(0xFF0B1020)
private val TutorialAccent = Color(0xFF8EE4CF)

/** 页面上的两个整屏浮层（看图 / 视频全屏），返回键先退它们再退整页。 */
private class TutorialUi {
    var viewer by mutableIntStateOf(-1)
    var fullscreen by mutableIntStateOf(-1)

    /** 退掉一层浮层；都没有返回 false 表示该关整页。 */
    fun back(): Boolean = when {
        fullscreen >= 0 -> { fullscreen = -1; true }
        viewer >= 0 -> { viewer = -1; true }
        else -> false
    }
}

@Composable
internal fun TutorialOverlay(onClose: () -> Unit) {
    val ui = remember { TutorialUi() }
    // 预测返回手势（SDK 33+）/ 返回键（33 以下）由 GamePage 统一处理
    GamePage(onClose = { if (!ui.back()) onClose() }) { close ->
        TutorialPage(ui = ui, onClose = close)
    }
}

@Composable
private fun TutorialPage(ui: TutorialUi, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val haze = rememberHazeState()
    var data by remember { mutableStateOf<TutorialData?>(null) }
    var lastViewer by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var cacheJob by remember { mutableStateOf<Job?>(null) }
    var cacheCancelled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        TutorialCache.init(ctx)
        // 3 秒拿不到就用内置默认，入口不能卡在转圈上
        val remote = withTimeoutOrNull(3000) { Api.tutorial() } ?: TutorialData.Default
        data = remote
        // 首屏先把资源缓存到本地，之后断网也能看
        if (remote.version.isNotBlank() && !TutorialCache.isCached(ctx, remote)) {
            cacheJob = scope.launch { TutorialCache.ensure(ctx, remote) }
        }
    }

    val images = data?.images.orEmpty()
    val videos = data?.videos.orEmpty()
    val bitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    val failed = remember { mutableStateMapOf<String, Boolean>() }

    // 缓存进度变了就重试还没解出来的图：先缓存、后显示，避免重复下载
    val cacheProgress = TutorialCache.progress
    LaunchedEffect(images, cacheProgress?.done) {
        coroutineScope {
            images.forEach { item ->
                if (bitmaps.containsKey(item.url) || failed.containsKey(item.url)) return@forEach
                if (TutorialCache.local(ctx, item.url) == null && cacheProgress != null) return@forEach
                launch {
                    val bmp = withContext(Dispatchers.IO) { loadTutorialBitmap(ctx, item.url) }
                    if (bmp != null) bitmaps[item.url] = bmp else failed[item.url] = true
                }
            }
        }
    }

    // 每个视频一份播放会话：内联 ↔ 全屏换 View 时按进度接着放
    val sessions = remember(videos) { videos.associate { it.url to VideoSession() } }

    Box(Modifier.fillMaxSize().background(TutorialBg)) {
        Box(Modifier.fillMaxSize().hazeSource(haze)) { GlassBackdrop() }

        Column(Modifier.fillMaxSize()) {
            TutorialTopBar(
                haze = haze,
                onClose = onClose,
                netdisk = TutorialState.url.takeIf { it.isNotBlank() },
                onNetdisk = { url -> openInBrowser(ctx, url) },
            )
            if (data == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 26.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CacheStatusCard(
                            ctx = ctx,
                            data = data,
                            progress = cacheProgress,
                            error = TutorialCache.error,
                            cancelled = cacheCancelled,
                            onCancel = {
                                cacheJob?.cancel()
                                TutorialCache.cancel()
                                cacheCancelled = true
                            },
                            onRetry = {
                                val d = data ?: return@CacheStatusCard
                                cacheCancelled = false
                                TutorialCache.clearError()
                                cacheJob = scope.launch { TutorialCache.ensure(ctx, d) }
                            },
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionTitle("参数图", "${images.size} 张 · 点开可放大")
                    }
                    itemsIndexed(images) { i, item ->
                        val enter = rememberLiquidEnter(i, step = 40L)
                        ImageCard(
                            item = item,
                            bitmap = bitmaps[item.url],
                            failed = failed[item.url] == true,
                            modifier = Modifier.liquidEnter(enter, rise = 10.dp),
                            onClick = {
                                lastViewer = i
                                ui.viewer = i
                            },
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Spacer(Modifier.height(4.dp))
                        SectionTitle("视频教程", "内置播放器 · 可全屏")
                    }
                    itemsIndexed(videos, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, item ->
                        Box(Modifier.fillMaxWidth()) {
                            if (ui.fullscreen != i) {
                                TutorialVideo(
                                    item = item,
                                    session = sessions.getValue(item.url),
                                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                                    fullscreen = false,
                                    onToggleFullscreen = { ui.fullscreen = i },
                                )
                            } else {
                                // 全屏时留同尺寸占位，退出后列表不跳
                                Spacer(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                            }
                        }
                    }
                }
            }
        }

        // 参数图全屏查看
        AnimatedVisibility(
            visible = ui.viewer >= 0,
            enter = fadeIn(tween(160)) + scaleIn(
                initialScale = 0.92f,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
            ),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.94f, animationSpec = tween(140)),
        ) {
            key(lastViewer) {
                ImageViewer(
                    images = images,
                    bitmaps = bitmaps,
                    start = lastViewer,
                    onClose = { ui.viewer = -1 },
                    onSave = { item, bmp -> saveTutorialImage(ctx, item, bmp) },
                )
            }
        }

        // 视频全屏：按会话里的进度接着放（播放器换了个 View，进度和播放状态不断）
        if (ui.fullscreen in videos.indices) {
            val item = videos[ui.fullscreen]
            Box(Modifier.fillMaxSize().background(Color.Black).zIndex(2f)) {
                TutorialVideo(
                    item = item,
                    session = sessions.getValue(item.url),
                    modifier = Modifier.fillMaxSize(),
                    fullscreen = true,
                    onToggleFullscreen = { ui.fullscreen = -1 },
                )
            }
        }
    }
}

/* ---------------- 顶栏 ---------------- */

@Composable
private fun TutorialTopBar(
    haze: HazeState,
    onClose: () -> Unit,
    netdisk: String?,
    onNetdisk: (String) -> Unit,
) {
    val enter = rememberLiquidEnter(0, step = 0L)
    HazeGlassBox(
        state = haze,
        modifier = Modifier.fillMaxWidth().liquidEnter(enter, rise = 6.dp),
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        tint = Color.Black.copy(alpha = 0.45f),
    ) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回", onClose)
                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(
                        "破晓参数 · 教学",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "参数图 · 视频教程",
                        color = Color.White.copy(alpha = 0.52f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
                if (netdisk != null) {
                    NetdiskButton { onNetdisk(netdisk) }
                }
            }
        }
    }
}

@Composable
private fun NetdiskButton(onClick: () -> Unit) {
    Row(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
            .glassClickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.CloudDownload,
            contentDescription = null,
            tint = TutorialAccent,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text("网盘", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun BarIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .glassClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SectionTitle(title: String, hint: String) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(hint, color = Color.White.copy(alpha = 0.42f), fontSize = 10.5.sp, modifier = Modifier.padding(bottom = 2.dp))
    }
}

/* ---------------- 缓存状态 ---------------- */

@Composable
private fun CacheStatusCard(
    ctx: Context,
    data: TutorialData?,
    progress: TutorialCache.Progress?,
    error: String?,
    cancelled: Boolean,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    val cached = data != null && TutorialCache.isCached(ctx, data)
    val shape = RoundedCornerShape(14.dp)
    val bg = Color.White.copy(alpha = 0.06f)

    if (progress == null && error == null && (cached || cancelled)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(shape)
                .background(bg)
                .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (cached) Icons.Rounded.CheckCircle else Icons.Rounded.CloudDownload,
                contentDescription = null,
                tint = if (cached) TutorialAccent else Color.White.copy(alpha = 0.6f),
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                if (cached) "已缓存 · 断网也能看" else "缓存已暂停",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 11.5.sp,
                modifier = Modifier.weight(1f),
            )
            if (!cached) {
                Text(
                    "继续缓存",
                    color = TutorialAccent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .glassClickable(onClick = onRetry)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        return
    }
    if (progress == null && error == null) return

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    error != null -> "缓存失败"
                    progress != null -> "正在缓存教学资源"
                    else -> "教学资源未缓存"
                },
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                when {
                    error != null -> "重试"
                    progress != null -> "取消"
                    else -> "缓存"
                },
                color = if (error != null) Color(0xFFFF9E80) else TutorialAccent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .glassClickable(onClick = if (progress != null) onCancel else onRetry)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress.overall },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                color = TutorialAccent,
                trackColor = Color.White.copy(alpha = 0.12f),
                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "${progress.done}/${progress.total} · ${progress.currentName}",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                error ?: "图片和视频会下载到本机，之后断网也能看",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 10.5.sp,
                maxLines = 2,
            )
        }
    }
}

/* ---------------- 参数图卡片 ---------------- */

@Composable
private fun ImageCard(
    item: TutorialItem,
    bitmap: Bitmap?,
    failed: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1.2f)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .glassClickable(onClick = onClick),
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            failed -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Rounded.BrokenImage,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(6.dp))
                Text("图片加载失败", color = Color.White.copy(alpha = 0.45f), fontSize = 10.5.sp)
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = Color.White.copy(alpha = 0.6f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        // 底部渐变遮罩，白字压在图上才看得清
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(46.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))),
        )
        Text(
            item.name,
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 9.dp),
        )
    }
}

/* ---------------- 全屏看图 ---------------- */

@Composable
private fun ImageViewer(
    images: List<TutorialItem>,
    bitmaps: Map<String, Bitmap>,
    start: Int,
    onClose: () -> Unit,
    onSave: (TutorialItem, Bitmap) -> Boolean,
) {
    val pager = rememberPagerState(initialPage = start) { images.size }
    var zoomed by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { zoomed = false }
    val current = images.getOrNull(pager.currentPage)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            pageSpacing = 0.dp,
            // 放大后单指拖动是挪图，不是翻页
            userScrollEnabled = !zoomed,
        ) { page ->
            ZoomableImage(
                bitmap = bitmaps[images[page].url],
                onZoom = { z -> if (page == pager.currentPage) zoomed = z },
            )
        }

        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).glassClickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${pager.currentPage + 1} / ${images.size}",
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 12.sp,
            )
        }

        val bmp = current?.let { bitmaps[it.url] }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Row(
                Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(50))
                    .glassClickable(enabled = bmp != null) {
                        if (current != null && bmp != null) onSave(current, bmp)
                    }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("保存图片", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (pager.currentPage == 0) {
            Text(
                "双指放大 · 双击放大 · 左右滑切换",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 10.5.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 68.dp),
            )
        }
        if (bmp == null) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.Center).size(22.dp),
            )
        }
    }
}

@Composable
private fun ZoomableImage(bitmap: Bitmap?, onZoom: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (bitmap == null) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        } else {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { size = it }
                    // 双指缩放；单指拖动只在已放大时接管（否则留给 Pager 翻页）
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            var pinch = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.count { it.pressed }
                                if (pressed == 0) break
                                if (pressed >= 2) pinch = true
                                if (!pinch && scale <= 1.01f) continue
                                val next = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                                scale = next
                                offset = if (next <= 1.01f) Offset.Zero
                                else clampOffset(offset + event.calculatePan(), next, size)
                                onZoom(next > 1.01f)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scale = if (scale > 1.01f) 1f else 2.5f
                            offset = Offset.Zero
                            onZoom(scale > 1.01f)
                        })
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}

private fun clampOffset(o: Offset, scale: Float, size: IntSize): Offset {
    val maxX = (scale - 1f) * size.width / 2f
    val maxY = (scale - 1f) * size.height / 2f
    return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
}

/* ---------------- 视频 ---------------- */

/** 同一时间只放一个视频：开始播放时把别的停下，免得两路声音叠在一起。 */
private object TutorialVideoBus {
    var active by mutableStateOf<String?>(null)
}

/** 一个视频的播放会话：内联和全屏各是一个 View，靠它交接进度和播放状态。 */
private class VideoSession {
    var position by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
}

@Composable
private fun TutorialVideo(
    item: TutorialItem,
    session: VideoSession,
    modifier: Modifier,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
) {
    var duration by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<VideoView?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    // 显示用进度：只在本 View 里滚，别写回会话，否则新 View 还没准备好就把续播位置清零
    var position by remember { mutableIntStateOf(session.position) }
    var prepared by remember { mutableStateOf(false) }

    // 另一个视频开始播了就把这个停下
    LaunchedEffect(TutorialVideoBus.active) {
        if (TutorialVideoBus.active != item.url && session.playing) {
            runCatching { player?.pause() }
            session.playing = false
        }
    }

    LaunchedEffect(player, session.playing) {
        while (session.playing) {
            player?.let {
                if (prepared) {
                    position = it.currentPosition
                    // 会话随时保留最新进度：换 View 时新播放器直接从这里续播，
                    // 不依赖 onDispose 与 onPrepared 的先后
                    session.position = it.currentPosition
                    if (it.duration > 0) duration = it.duration
                }
            }
            delay(250)
        }
    }

    fun toggle() {
        val v = player ?: return
        if (session.playing) {
            v.pause()
            session.playing = false
        } else {
            TutorialVideoBus.active = item.url
            v.start()
            session.playing = true
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // 换 View（进出全屏）或离开页面：把进度交回会话
            if (prepared) {
                runCatching {
                    player?.let { if (it.currentPosition > 0) session.position = it.currentPosition }
                }
            }
            runCatching { player?.stopPlayback() }
            // 进出全屏时播放中：别清 active，否则新 View 一挂上就被自己暂停
            if (TutorialVideoBus.active == item.url && !session.playing) TutorialVideoBus.active = null
        }
    }

    val localVideo = TutorialCache.local(LocalContext.current, item.url)
    val shape = if (fullscreen) RectangleShape else RoundedCornerShape(16.dp)
    Box(modifier.clip(shape).background(Color.Black)) {
        key(localVideo?.absolutePath) {
        AndroidView(
            factory = { c ->
                VideoView(c).apply {
                    // 不设 MediaController：控件全部由 Compose 叠在上面
                    // 缓存好了就播本地文件，没缓存先流播
                    if (localVideo != null) setVideoPath(localVideo.absolutePath)
                    else setVideoURI(Uri.parse(item.url))
                    setOnPreparedListener { mp ->
                        duration = mp.duration
                        mp.isLooping = false
                        // 从会话接着放（全屏/内联切换时）
                        if (session.position > 0) seekTo(session.position)
                        if (session.playing) start()
                        prepared = true
                    }
                    setOnCompletionListener {
                        session.playing = false
                        session.position = duration
                        position = duration
                    }
                    setOnErrorListener { _, _, _ ->
                        error = "视频打不开，检查网络后重试"
                        session.playing = false
                        true
                    }
                    player = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        }

        // 底部渐变 + 控制条
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                .padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).glassClickable { toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (session.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (session.playing) "暂停" else "播放",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Slider(
                    value = if (dragging) dragPos else position.toFloat(),
                    valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                    onValueChange = {
                        dragging = true
                        dragPos = it
                    },
                    onValueChangeFinished = {
                        val to = dragPos.toInt()
                        player?.seekTo(to)
                        position = to
                        dragging = false
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                Text(
                    "${fmtTime(if (dragging) dragPos.toInt() else position)} / ${fmtTime(duration)}",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 10.5.sp,
                )
                Box(
                    Modifier.size(32.dp).clip(CircleShape).glassClickable(onClick = onToggleFullscreen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (fullscreen) "退出全屏" else "全屏",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        // 大播放按钮：暂停时浮在中间
        if (!session.playing && error == null) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(if (fullscreen) 68.dp else 52.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.38f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .glassClickable { toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "播放",
                    tint = Color.White,
                    modifier = Modifier.size(if (fullscreen) 36.dp else 28.dp),
                )
            }
        }

        if (error != null) {
            Text(
                error ?: "",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
            )
        }

        if (fullscreen) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(item.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
                        .glassClickable(onClick = onToggleFullscreen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "退出全屏", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        } else {
            Text(
                item.name,
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            )
        }
    }
}

private fun fmtTime(ms: Int): String {
    val s = (ms.coerceAtLeast(0) / 1000)
    return "%d:%02d".format(s / 60, s % 60)
}

/* ---------------- 下载 / 保存 ---------------- */

/** 存相册：Android 10+ 走 MediaStore，不申请 WRITE_EXTERNAL_STORAGE。 */
private fun saveTutorialImage(ctx: Context, item: TutorialItem, bmp: Bitmap): Boolean {
    val safe = item.name.replace(Regex("[^\\p{L}\\p{N}-]"), "_").take(24).ifBlank { "破晓参数" }
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "${safe}_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/小雨电竞")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = ctx.contentResolver
    val uri = runCatching { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull()
    if (uri == null) {
        toast(ctx, "保存失败，相册不可写")
        return false
    }
    val ok = runCatching {
        resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            ?: error("no stream")
    }.isSuccess
    values.clear()
    values.put(MediaStore.Images.Media.IS_PENDING, 0)
    runCatching { resolver.update(uri, values, null, null) }
    toast(ctx, if (ok) "已保存到相册：Pictures/小雨电竞" else "保存失败")
    return ok
}

private fun openInBrowser(ctx: Context, url: String) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { toast(ctx, "没有能打开这个链接的应用") }
}

private fun toast(ctx: Context, message: String) {
    Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
}
