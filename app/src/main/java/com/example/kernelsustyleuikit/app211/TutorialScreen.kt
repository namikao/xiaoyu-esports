package com.example.kernelsustyleuikit.app211

/**
 * 「破晓参数 · 教学」：整屏内置浏览器。
 * 链接来自后台 /api/v1/config 的 tutorial_url（空串 = 入口隐藏，见 [Api.config]）。
 * 玻璃顶栏 + 细进度线 + 断网错误页；视频交给 WebChromeClient 全屏；
 * 网盘里的文件走 DownloadManager 落到 Download/小雨电竞。
 */

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/** 整屏浮层开关 + 当前链接（由 MainTabs 拉一次后台 config 写入）。 */
object TutorialState {
    var open by mutableStateOf(false)
    var url by mutableStateOf(AppConfig.DEFAULT_TUTORIAL_URL)
}

private val TutorialBg = Color(0xFF0B1020)

@Composable
internal fun TutorialOverlay(onClose: () -> Unit) {
    // GamePage 给预测返回手势 + 返回键兜底；页内前进后退用顶栏返回键
    GamePage(onClose = onClose) { TutorialPage() }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TutorialPage() {
    val ctx = LocalContext.current
    val haze = rememberHazeState()
    var progress by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val fullscreen = remember { FullscreenHost(ctx) }

    val web = remember {
        WebView(ctx).apply {
            setBackgroundColor(android.graphics.Color.WHITE)
            overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS
            isNestedScrollingEnabled = true
            isFocusable = true
            setOnTouchListener { v, e ->
                // 手指一落地就让父级放弃拦截，页面才滚得动
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                }
                false
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                loadsImagesAutomatically = true
                loadWithOverviewMode = true
                useWideViewPort = true
                mediaPlaybackRequiresUserGesture = false
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(false)
                builtInZoomControls = false
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                // 默认 UA 本身就是手机样式，只去掉 "wv" 标记：个别网盘会把它当内置浏览器降级
                userAgentString = userAgentString.replace("; wv", "")
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    handleTutorialUrl(view, request.url.toString())

                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                    handleTutorialUrl(view, url)

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    error = null
                }

                override fun onPageFinished(view: WebView, url: String) {
                    progress = 100
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, err: WebResourceError) {
                    if (!request.isForMainFrame) return
                    progress = 100
                    error = err.description?.toString()?.takeIf { it.isNotBlank() } ?: "页面打不开"
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress
                }

                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    fullscreen.show(view, callback)
                }

                override fun onHideCustomView() {
                    fullscreen.hide(null)
                }
            }
            setDownloadListener { url, ua, disposition, mime, _ ->
                startDownload(ctx, url, ua, disposition, mime)
            }
            loadUrl(TutorialState.url)
        }
    }

    DisposableEffect(Unit) {
        // 广色域：WebView 跟随窗口的 colorMode，离开时恢复原值
        val act = ctx.activityOrNull()
        val prevMode = act?.window?.colorMode ?: ActivityInfo.COLOR_MODE_DEFAULT
        act?.window?.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
        onDispose {
            act?.window?.colorMode = prevMode
            fullscreen.hide(null)
            runCatching {
                web.stopLoading()
                (web.parent as? ViewGroup)?.removeView(web)
                web.destroy()
            }
        }
    }

    val loading = error == null && progress < 100

    Box(Modifier.fillMaxSize().background(TutorialBg)) {
        // haze 采样层：WebView 的像素进不了 Compose 图层，玻璃栏模糊的是这层深色底
        Box(Modifier.fillMaxSize().background(TutorialBg).hazeSource(haze))
        // 出错时把 WebView 藏掉，免得系统错误页从玻璃卡后面露出来
        AndroidView(
            factory = { web },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (error == null) 1f else 0f },
        )

        TutorialTopBar(
            haze = haze,
            progress = progress,
            onBack = {
                if (web.canGoBack()) {
                    web.goBack()
                } else {
                    TutorialState.open = false
                }
            },
            onReload = { error = null; web.reload() },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        if (loading) {
            HazeGlassBox(
                state = haze,
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(18.dp),
                tint = Color.Black.copy(alpha = 0.42f),
            ) {
                Row(
                    Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("正在打开…", color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp)
                }
            }
        }

        error?.let { message ->
            HazeGlassBox(
                state = haze,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 32.dp),
                shape = RoundedCornerShape(24.dp),
                tint = Color.Black.copy(alpha = 0.55f),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("页面没能打开", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        message,
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                            .glassClickable { error = null; web.reload() }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text("重试", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TutorialTopBar(
    haze: HazeState,
    progress: Int,
    onBack: () -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enter = rememberLiquidEnter(0, step = 0L)
    HazeGlassBox(
        state = haze,
        modifier = modifier.fillMaxWidth().liquidEnter(enter, rise = 6.dp),
        shape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomEnd = 24.dp, bottomStart = 24.dp),
        tint = Color.Black.copy(alpha = 0.40f),
    ) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回", onBack)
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
                BarIconButton(Icons.Rounded.Refresh, "刷新", onReload)
            }
            // 细进度线：占位常驻，加载时才有亮色，顶栏高度不会跳
            Box(Modifier.fillMaxWidth().height(2.dp)) {
                if (progress in 1..99) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress / 100f)
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF8EE4CF), Color(0xFF6E9BFF)),
                                ),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun BarIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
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

/* ---------------- WebView 回调 ---------------- */

/** 站内 http(s) 交给 WebView 自己开；blob: 只能提示长按，其它 scheme 丢给系统。 */
private fun handleTutorialUrl(view: WebView, url: String): Boolean {
    if (url.startsWith("blob:")) {
        toast(view.context, "这是网页临时文件，请长按文件选择下载")
        return true
    }
    if (url.startsWith("http://") || url.startsWith("https://") ||
        url.startsWith("about:") || url.startsWith("data:")
    ) return false
    return try {
        val intent = if (url.startsWith("intent://")) {
            Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        view.context.startActivity(intent)
        true
    } catch (e: Exception) {
        toast(view.context, "没有能打开这个链接的应用")
        true
    }
}

/** 网盘里的文件：DownloadManager 存到 Download/小雨电竞，失败就提示长按另存。 */
private fun startDownload(
    ctx: Context,
    url: String,
    userAgent: String?,
    contentDisposition: String?,
    mime: String?,
) {
    if (url.startsWith("blob:")) {
        toast(ctx, "这是网页临时文件，请长按文件选择下载")
        return
    }
    val name = URLUtil.guessFileName(url, contentDisposition, mime).ifBlank { "破晓教学" }
    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle(name)
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "小雨电竞/$name")
    if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
    if (!mime.isNullOrBlank()) request.setMimeType(mime)
    // 网盘的直链要带上站内 cookie，否则会下到登录页
    CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }?.let {
        request.addRequestHeader("Cookie", it)
    }
    runCatching { (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request) }
        .onSuccess { toast(ctx, "已开始下载：Download/小雨电竞/$name") }
        .onFailure { toast(ctx, "下载失败，请长按文件另存") }
}

private fun toast(ctx: Context, message: String) {
    Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
}

private tailrec fun Context.activityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activityOrNull()
    else -> null
}

/**
 * 视频全屏：把 WebView 交来的自定义 View 挂到 Activity 的 decor 上并隐藏系统栏，
 * 退出时摘掉并回调 onCustomViewHidden。
 */
private class FullscreenHost(private val ctx: Context) {
    private var host: FrameLayout? = null
    private var callback: WebChromeClient.CustomViewCallback? = null

    fun show(view: View, cb: WebChromeClient.CustomViewCallback) {
        val activity = ctx.activityOrNull() ?: return
        val decor = activity.window.decorView as? ViewGroup ?: return
        hide(activity)
        val box = FrameLayout(ctx).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        decor.addView(box, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        host = box
        callback = cb
        WindowCompat.getInsetsController(activity.window, decor).hide(WindowInsetsCompat.Type.systemBars())
    }

    fun hide(activity: Activity?) {
        val act = activity ?: ctx.activityOrNull() ?: return
        host?.let { box -> (box.parent as? ViewGroup)?.removeView(box) }
        host = null
        callback?.onCustomViewHidden()
        callback = null
        WindowCompat.getInsetsController(act.window, act.window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
    }
}
