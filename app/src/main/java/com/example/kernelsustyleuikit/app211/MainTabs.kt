package com.example.kernelsustyleuikit.app211

import android.content.Intent
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.DisposableEffect
import android.view.ViewGroup
import android.annotation.SuppressLint
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.LinearProgressIndicator
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import android.webkit.WebChromeClient
import androidx.compose.runtime.mutableStateOf
import android.webkit.WebSettings
import androidx.compose.runtime.remember
import android.webkit.WebView
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.webkit.WebViewClient
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.FlexibleBottomAppBar
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.MaterialTheme
import com.example.kernelsustyleuikit.ui.component.FloatingBottomBar
import com.example.kernelsustyleuikit.ui.component.FloatingBottomBarItem
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.example.kernelsustyleuikit.ui.component.material.SegmentedColumn
import com.example.kernelsustyleuikit.ui.component.material.SegmentedListItem
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kernelsustyleuikit.BuildConfig

private const val SHOP_URL = "https://xynb.club/"

/** UI 偏好：只放本地显示设置，和账号无关。 */
private const val UI_PREFS = "xiaoyu_ui"
private const val KEY_TAB_ANIM = "tab_anim" // "slide" | "fade"

/**
 * 购卡站自带浅色背景图；WebView 跟随系统深色时会切成深色壳，这里强制回浅色主题。
 * 同时解锁文档滚动：站点主题样式给 body 挂了 `overflow-x: clip !important`，在 Android WebView 里
 * 文档滚动条会一起被裁掉（页面能显示、拖不动）；bootstrap/layui 弹层也会给 body 写 overflow:hidden 不回收。
 * 末尾的 padding-bottom 让正文不被底部悬浮栏压住。
 */
private const val SHOP_LIGHT_JS = """
(function(){
  try { localStorage.setItem('uc-theme', 'light'); } catch (e) {}
  var h = document.documentElement, b = document.body;
  var fallback = 'https://xynb.club/assets/cache/general/image/6f0da9a2edbeb7970800859c8af17ca7.jpg';
  var cached = '';
  function bgUrl() {
    if (cached) return cached;
    var raw = (b.getAttribute('style') || '') + ' ' + (b.style && b.style.backgroundImage || '');
    var m = raw.match(/url\(['"]?([^'")]+)['"]?\)/);
    cached = m ? m[1] : fallback;
    return cached;
  }
  function force() {
    try {
      if (h.getAttribute('data-theme') !== 'light') h.setAttribute('data-theme', 'light');
      var layer = document.getElementById('xy-shop-bg');
      if (!layer) {
        layer = document.createElement('div');
        layer.id = 'xy-shop-bg';
        layer.style.cssText = 'position:fixed;inset:0;z-index:-1;pointer-events:none;background-position:center;background-size:cover;background-repeat:no-repeat;';
        document.body.insertBefore(layer, document.body.firstChild);
      }
      layer.style.backgroundImage = 'url("' + bgUrl() + '")';
      b.style.setProperty('background-color', 'transparent', 'important');
      b.style.setProperty('background-image', 'none', 'important');
    } catch (e) {}
  }
  function unfreeze() {
    try {
      // 站点主题给 body 挂了 overflow-x:clip!important（会把文档滚动一起裁掉），弹层还会留 overflow:hidden。
      // 这里把滚动交给 html，body 保持 visible —— 否则 body 变成滚动容器，.uc-topbar 的 sticky 会失效。
      h.style.setProperty('overflow-x', 'hidden', 'important');
      h.style.setProperty('overflow-y', 'auto', 'important');
      b.style.setProperty('overflow-x', 'visible', 'important');
      b.style.setProperty('overflow-y', 'visible', 'important');
      b.style.setProperty('touch-action', 'pan-x pan-y', 'important');
      // 底部悬浮栏压住的末段内容给回来
      b.style.setProperty('padding-bottom', '96px', 'important');
    } catch (e) {}
  }
  force();
  unfreeze();
  setTimeout(function () { force(); unfreeze(); }, 300);
  setTimeout(function () { force(); unfreeze(); }, 1200);
  setTimeout(function () { force(); unfreeze(); }, 3000);
})();
"""

private enum class Tab(
    val label: String,
    val icon: ImageVector,
    val iconOn: ImageVector,
) {
    Home("主页", Icons.Outlined.Home, Icons.Filled.Home),
    Start("Start", Icons.Outlined.StarBorder, Icons.Filled.Star),
    Shop("购卡", Icons.Outlined.Storefront, Icons.Filled.Storefront),
    Service("客服", Icons.Outlined.SupportAgent, Icons.Filled.SupportAgent),
    Settings("设置", Icons.Outlined.Settings, Icons.Filled.Settings),
}

@Composable
fun MainTabs(session: SessionData?, onLogout: () -> Unit, onLoginRequest: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.Home) }
    var announce by remember { mutableStateOf<Announce?>(null) }
    var announceOpen by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<AppVersion?>(null) }
    var updating by remember { mutableStateOf(false) }
    var updateError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val appCtx = LocalContext.current

    // 选项卡切换动画：偏好存本地，切换后立即生效
    val uiPrefs = remember { appCtx.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE) }
    var tabAnim by remember { mutableStateOf(uiPrefs.getString(KEY_TAB_ANIM, "slide") ?: "slide") }

    LaunchedEffect(Unit) {
        update = runCatching { AppUpdate.check(appCtx) }.getOrNull()
    }

    fun startUpdate() {
        val v = update ?: return
        if (updating) return
        updating = true
        updateError = null
        scope.launch {
            val res = runCatching { AppUpdate.download(appCtx, v) }
            updating = false
            val apk = res.getOrNull()
            if (apk == null) {
                updateError = res.exceptionOrNull()?.message ?: "下载失败，检查网络后重试"
                return@launch
            }
            val err = ModuleStore.installApk(appCtx, apk)
            if (err != null) updateError = err
        }
    }

    val wallpaperCtx = LocalContext.current
    LaunchedEffect(Unit) {
        val a = runCatching { Api.announce() }.getOrNull()
        announce = a
        // 进入 App 默认弹出最新公告；没有公告时 announce 为 null，不会弹。
        if (a != null) announceOpen = true
        WallpaperStore.load(wallpaperCtx)
    }

    val surfaceColor = MaterialTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
    fun selectTab(target: Tab) {
        tab = target
    }

    val bgBackdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }

    // 注意：drawBackdrop(bgBackdrop) 的内容不能再包进同一层 layerBackdrop，
    // 否则 RenderThread 会递归栈溢出（SIGSEGV）。背景采样层与 UI 层分开。
    // 背景对齐反水默认壁纸（bg_iphone / bg_ipad + 35% 黑罩）
    Box(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxSize().layerBackdrop(bgBackdrop)) {
        Wallpaper(Modifier.fillMaxSize())
      }
      Box(Modifier.fillMaxSize()) {
        // 购卡页铺满整屏（顶到状态栏、底到菜单下方），其它 tab 的内容画在它上面
        ShopTab(visible = tab == Tab.Shop, onExitShop = { selectTab(Tab.Home) })
        if (tab != Tab.Shop) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            AnimatedVisibility(
                visible = session == null && tab == Tab.Settings,
                enter = fadeIn(tween(200)) + expandVertically(tween(240)),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(200)),
            ) {
                GuestBanner(backdrop = bgBackdrop, onLogin = onLoginRequest)
            }
            Box(Modifier.weight(1f).padding(bottom = 86.dp)) {
                val animMode = tabAnim
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (animMode == "fade") {
                            (fadeIn(tween(200)) + scaleIn(initialScale = 0.98f, animationSpec = tween(200)))
                                .togetherWith(fadeOut(tween(150)))
                        } else {
                            // 序号大的 tab 从右侧进，序号小的从左侧进
                            val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (
                                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it * dir } +
                                    fadeIn(tween(200))
                                ).togetherWith(
                                slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it * dir },
                            )
                        }
                    },
                    label = "tabContent",
                ) { t ->
                    when (t) {
                        Tab.Home -> HomeTab(
                            backdrop = bgBackdrop,
                            session = session,
                            announce = announce,
                            onOpenAnnounce = { announceOpen = true },
                        )
                        Tab.Start -> StartTab(backdrop = bgBackdrop)
                        Tab.Shop -> Unit
                        Tab.Service -> ServiceTab(session = session, onNeedLogin = onLoginRequest, backdrop = bgBackdrop)
                        Tab.Settings -> {
                            val s = session
                            if (s == null) GuestSettings(backdrop = bgBackdrop, onLogin = onLoginRequest)
                            else SettingsTab(
                                backdrop = bgBackdrop,
                                session = s,
                                onLogout = onLogout,
                                tabAnim = tabAnim,
                                onTabAnimChange = { v ->
                                    tabAnim = v
                                    uiPrefs.edit().putString(KEY_TAB_ANIM, v).apply()
                                },
                            )
                        }
                    }
                }
            }
        }
        }
      }
        val tabPresses = remember { List(Tab.entries.size) { mutableStateOf(false) } }
        FloatingBottomBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            selectedIndex = { tab.ordinal },
            onSelected = { idx -> selectTab(Tab.entries[idx]) },
            backdrop = bgBackdrop,
            tabsCount = Tab.entries.size,
            isBlurEnabled = true,
        ) {
            Tab.entries.forEach { t ->
                val selected = tab == t
                // 按压状态提到 MainTabs 作用域：FloatingBottomBar 会把 content 组合两遍（可见行 + 采样用 alpha=0 行），
                // 触摸实际落在采样行上，只有共享状态才能让可见行跟着缩
                val press = tabPresses[t.ordinal]
                // 按压缩到 0.94 再弹簧回弹（只观察手势、不消费事件，点击仍归 FloatingBottomBarItem）
                val pressScale by animateFloatAsState(
                    targetValue = if (press.value) 0.94f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                    label = "tabPress",
                )
                // 选中项图标轻微放大 + 上移
                val selProgress by animateFloatAsState(
                    targetValue = if (selected) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
                    label = "tabSelected",
                )
                FloatingBottomBarItem(
                    onClick = { selectTab(t) },
                    modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    press.value = true
                                    waitForUpOrCancellation()
                                    press.value = false
                                }
                            }
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            },
                        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                t.iconOn,
                                contentDescription = t.label,
                                tint = if (selected) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .size(26.dp)
                                    .graphicsLayer {
                                        val s = 1f + 0.08f * selProgress
                                        scaleX = s
                                        scaleY = s
                                        translationY = -1.5.dp.toPx() * selProgress
                                    },
                            )
                            // 客服总未读红点
                            if (t == Tab.Service && ServiceUnread.total > 0) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF3B5C))
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        if (ServiceUnread.total > 99) "99+" else ServiceUnread.total.toString(),
                                        color = Color.White,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            t.label,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (selected) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        // 客服私信：整屏浮层，压住底栏
        val chatTarget = ServiceChatState.target
        val chatToken = session?.token
        if (chatTarget != null && chatToken != null) {
            ServiceChatOverlay(target = chatTarget, token = chatToken, onClose = { ServiceChatState.target = null })
        }
        if (LotteryState.open) {
            LotteryOverlay(
                session = session,
                onNeedLogin = onLoginRequest,
                onClose = { LotteryState.open = false },
            )
        }
        if (ScratchState.open) {
            ScratchOverlay(
                session = session,
                onNeedLogin = onLoginRequest,
                onClose = { ScratchState.open = false },
            )
        }
        if (BoxState.open) {
            BoxOverlay(
                session = session,
                onNeedLogin = onLoginRequest,
                onClose = { BoxState.open = false },
            )
        }
        if (QiuqiuState.open) {
            QiuqiuOverlay(onClose = { QiuqiuState.open = false })
        }
        if (RedeemState.open) {
            RedeemOverlay(
                session = session,
                onNeedLogin = onLoginRequest,
                onClose = { RedeemState.open = false },
            )
        }
        AnnounceSheet(
            visible = announceOpen,
            announce = announce,
            backdrop = bgBackdrop,
            onDismiss = { announceOpen = false },
        )

        // 内置更新：强制浮层不可关，非强制是顶部液态玻璃横幅
        val uv = update
        if (uv != null) {
            if (uv.force) {
                BackHandler {}
                ForceUpdateOverlay(bgBackdrop, uv, updating, updateError) { startUpdate() }
            } else if (!announceOpen) {
                // 公告弹层开着时先不叠横幅，免得两卡片压在一起
                UpdateBanner(bgBackdrop, uv, updating, updateError, { startUpdate() }) {
                    AppUpdate.skip(appCtx, uv.code)
                    update = null
                }
            }
        }
    }
}

@Composable
private fun PageHeader(title: String, subtitle: String? = null) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)) {
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                color = Color.White.copy(alpha = 0.55f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun CardBox(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    LiquidGlassColumn(
        backdrop = backdrop,
        modifier = modifier.fillMaxWidth(),
        style = LiquidGlassStyle.Card,
        radius = 22.dp,
        pad = 16.dp,
        surfaceAlphaOverride = 0.12f,
        content = content,
    )
}

@Composable
private fun HomeTab(
    backdrop: Backdrop,
    session: SessionData?,
    announce: Announce?,
    onOpenAnnounce: () -> Unit,
) {
    // 对齐反水 ti2.c：液态玻璃公告卡（图标霜面 + 官方公告 + 标题 + 查看 › + 摘要）
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "announceCardPress",
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
        Spacer(Modifier.height(18.dp))
        FanshuiPanel(
            backdrop = backdrop,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .clickable(
                    interactionSource = press,
                    indication = null,
                ) { onOpenAnnounce() },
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
                    Text(
                        "官方公告",
                        color = AnnounceAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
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
}

@Composable
private fun QuickCard(title: String, sub: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(GlassFill, GlassFillSoft)))
            .border(1.dp, GlassStroke, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Cyan, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = TextSub, fontSize = 11.sp)
    }
}

@Composable
private fun ShopStatusBarIcons(visible: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(visible) {
        val c = view.context.activityOrNull()?.window?.let {
            androidx.core.view.WindowCompat.getInsetsController(it, view)
        }
        if (c != null) c.isAppearanceLightStatusBars = visible
        onDispose { if (c != null) c.isAppearanceLightStatusBars = false }
    }
}

private tailrec fun android.content.Context.activityOrNull(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.activityOrNull()
    else -> null
}

@Composable
private fun ShopTab(visible: Boolean, onExitShop: () -> Unit) {
    val ctx = LocalContext.current
    // 购卡是浅色网页，铺满后状态栏图标要换成深色，否则白底白图标看不见
    ShopStatusBarIcons(visible)
    var progress by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    val web = remember {
        WebView(ctx).apply {
            setBackgroundColor(android.graphics.Color.WHITE)
            overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS
            // 页面靠 WebView 自己滚；显式打开嵌套滚动，免得被任何 Compose/ViewGroup 父级拦成死页
            isNestedScrollingEnabled = true
            isFocusable = true
            setOnTouchListener { v, e ->
                // 手指一落地就让父级放弃拦截（返回 false，事件照样交给 WebView 自己滚动）
                if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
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
                cacheMode = WebSettings.LOAD_DEFAULT
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(false)
                builtInZoomControls = false
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    handleShopUrl(view, request.url.toString())

                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                    handleShopUrl(view, url)

                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript(SHOP_LIGHT_JS, null)
                    loading = false
                }

                // 分类切换是 history.pushState（不会重新 onPageFinished），这里补一次注入
                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    view.evaluateJavascript(SHOP_LIGHT_JS, null)
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) loading = false
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress
                    if (newProgress >= 100) loading = false
                }
            }
            loadUrl(SHOP_URL)
        }
    }
    // 始终拦截：canGoBack 不算状态，按下时现查（组合期求值会读到旧值，导致返回直接退到桌面）
    BackHandler(enabled = visible) {
        if (web.canGoBack()) web.goBack() else onExitShop()
    }
    LaunchedEffect(visible) {
        if (visible) web.onResume() else web.onPause()
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                web.stopLoading()
                (web.parent as? ViewGroup)?.removeView(web)
                web.destroy()
            }
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .alpha(if (visible) 1f else 0f),
    ) {
        AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
        if (visible && loading) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.TopCenter)
                    .background(Color.White.copy(alpha = 0.25f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((progress.coerceIn(0, 100) / 100f).coerceAtLeast(0.02f))
                        .height(2.dp)
                        .background(Color(0xFF2F80ED)),
                )
            }
        }
    }
}

/** 微信/支付宝等外部 scheme 交给系统 App，http(s) 继续在 WebView 里。 */
private fun handleShopUrl(view: WebView, url: String): Boolean {
    if (url.startsWith("http://") || url.startsWith("https://") ||
        url.startsWith("about:") || url.startsWith("javascript:") || url.startsWith("data:")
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
        android.widget.Toast.makeText(view.context, "没有找到能打开这个链接的应用", android.widget.Toast.LENGTH_SHORT).show()
        true
    }
}

@Composable
private fun SettingsTab(
    backdrop: Backdrop,
    session: SessionData,
    onLogout: () -> Unit,
    tabAnim: String,
    onTabAnimChange: (String) -> Unit,
) {
    var online by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { online = Api.health() }
    val nick = session.nick.ifBlank { session.email.substringBefore("@") }
    val colors = glassItemColors()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("设置")
        GlassSettingsGroup(
            backdrop = backdrop,
            title = "账号",
            content = listOf(
                {
                    SegmentedListItem(
                        colors = colors,
                        headlineContent = {
                            Text(nick, color = Color.White, fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = {
                            Text(session.email, color = Color.White.copy(alpha = 0.55f))
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.Person, null, tint = Color.White.copy(alpha = 0.85f))
                        },
                    )
                },
                {
                    SegmentedListItem(
                        colors = colors,
                        onClick = onLogout,
                        headlineContent = { Text("退出登录", color = Danger) },
                        supportingContent = {
                            Text("退出后大厅依旧可以逛", color = Color.White.copy(alpha = 0.55f))
                        },
                        leadingContent = { Icon(Icons.Rounded.Logout, null, tint = Danger) },
                    )
                },
            ),
        )
        WallpaperPersonalizationSection(backdrop = backdrop)
        GlassSettingsGroup(
            backdrop = backdrop,
            title = "外观设置",
            content = listOf(
                {
                    SegmentedListItem(
                        colors = colors,
                        onClick = { onTabAnimChange(if (tabAnim == "slide") "fade" else "slide") },
                        headlineContent = {
                            Text("选项卡切换动画", color = Color.White, fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = {
                            Text("点击切换：滑动 / 淡入", color = Color.White.copy(alpha = 0.55f))
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.Palette, null, tint = Color.White.copy(alpha = 0.85f))
                        },
                        trailingContent = {
                            Text(
                                if (tabAnim == "slide") "滑动" else "淡入",
                                color = AnnounceAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                    )
                },
            ),
        )
        GlassSettingsGroup(
            backdrop = backdrop,
            title = "关于",
            content = listOf(
                {
                    SegmentedListItem(
                        colors = colors,
                        headlineContent = {
                            Text("服务器状态", color = Color.White, fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = {
                            Text(
                                when (online) {
                                    true -> "已连接 · 服务正常"
                                    false -> "连不上服务器，稍后再试"
                                    null -> "正在检查…"
                                },
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        },
                        leadingContent = {
                            Icon(
                                if (online == true) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                null,
                                tint = if (online == true) Good else Danger,
                            )
                        },
                    )
                },
                {
                    SegmentedListItem(
                        colors = colors,
                        headlineContent = {
                            Text("版本", color = Color.White, fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = {
                            Text(
                                "小雨电竞 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.Info, null, tint = Color.White.copy(alpha = 0.85f))
                        },
                    )
                },
            ),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GuestBanner(backdrop: Backdrop, onLogin: () -> Unit) {
    LiquidPanel(
        backdrop = backdrop,
        radius = 26.dp,
        pad = 13.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Good))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("尚未登录", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(
                    "登录后私信客服、领购卡福利",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(15.dp))
                    .background(Good.copy(alpha = 0.14f))
                    .border(1.dp, Good.copy(alpha = 0.55f), RoundedCornerShape(15.dp))
                    .clickable { onLogin() }
                    .padding(horizontal = 15.dp, vertical = 8.dp)
            ) {
                Text("去登录", color = Good, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun GuestSettings(backdrop: Backdrop, onLogin: () -> Unit) {
    var online by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { online = Api.health() }
    val colors = glassItemColors()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("设置")
        GlassSettingsGroup(
            backdrop = backdrop,
            title = "账号",
            content = listOf(
                {
                    SegmentedListItem(
                        colors = colors,
                        onClick = onLogin,
                        headlineContent = {
                            Text("登录 / 注册", color = Color.White, fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = {
                            Text("QQ 邮箱一键登录，自动带出头像", color = Color.White.copy(alpha = 0.55f))
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.Person, null, tint = Color.White.copy(alpha = 0.85f))
                        },
                        trailingContent = {
                            Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = 0.55f))
                        },
                    )
                },
            ),
        )
        WallpaperPersonalizationSection(backdrop = backdrop)
        GlassSettingsGroup(
            backdrop = backdrop,
            title = "关于",
            content = listOf(
                {
                    SegmentedListItem(
                        colors = colors,
                        headlineContent = {
                            Text("服务器状态", color = Color.White, fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = {
                            Text(
                                when (online) {
                                    true -> "已连接 · 服务正常"
                                    false -> "连不上服务器，稍后再试"
                                    null -> "正在检查…"
                                },
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        },
                        leadingContent = {
                            Icon(
                                if (online == true) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                null,
                                tint = if (online == true) Good else Danger,
                            )
                        },
                    )
                },
                {
                    SegmentedListItem(
                        colors = colors,
                        headlineContent = {
                            Text("版本", color = Color.White, fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = {
                            Text(
                                "小雨电竞 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.Info, null, tint = Color.White.copy(alpha = 0.85f))
                        },
                    )
                },
            ),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AnnounceSheet(
    visible: Boolean,
    announce: Announce?,
    backdrop: Backdrop,
    onDismiss: () -> Unit,
) {
    // 液态玻璃公告：遮罩淡入 → 卡片非等比弹开（1 → 0.72 阻尼弹簧）→ 头/文/按钮 30ms 错落淡入上移
    var render by remember { mutableStateOf(false) }
    val scrim = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }
    val header = remember { Animatable(0f) }
    val body = remember { Animatable(0f) }
    val action = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            render = true
            scrim.snapTo(0f)
            pop.snapTo(0f)
            header.snapTo(0f)
            body.snapTo(0f)
            action.snapTo(0f)
            launch { scrim.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
            launch {
                pop.animateTo(
                    1f,
                    spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
                )
            }
            delay(30)
            launch { header.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
            delay(30)
            launch { body.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
            delay(30)
            launch { action.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
        } else if (render) {
            // 反向：按钮先收，再正文、标题，最后卡片合上
            action.animateTo(0f, tween(80, easing = FastOutSlowInEasing))
            body.animateTo(0f, tween(90, easing = FastOutSlowInEasing))
            header.animateTo(0f, tween(90, easing = FastOutSlowInEasing))
            launch { scrim.animateTo(0f, tween(190, easing = FastOutSlowInEasing)) }
            pop.animateTo(0f, tween(170, easing = FastOutSlowInEasing))
            render = false
        }
    }

    if (!render) return

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = scrim.value }
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassBox(
            backdrop = backdrop,
            modifier = Modifier
                .padding(horizontal = 22.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val p = pop.value.coerceIn(0f, 1f)
                    scaleX = lerp(0.94f, 1f, p)
                    scaleY = lerp(0.86f, 1f, p)
                    alpha = p
                }
                // 吞掉卡片上的点击，只有遮罩点击才关闭
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { },
            style = LiquidGlassStyle.Panel,
            radius = 28.dp,
            surfaceAlphaOverride = 0.16f,
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = header.value
                            translationY = lerp(16f, 0f, header.value)
                        }
                        .padding(start = 22.dp, end = 12.dp, top = 20.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnnounceIconChip(size = 54.dp) {
                        Icon(
                            Icons.Rounded.Campaign,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "官方公告",
                            color = AnnounceAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp,
                        )
                        Text(
                            announce?.title?.takeIf { it.isNotBlank() } ?: "云端公告",
                            color = AnnounceTitle,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 28.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "重要消息，与你分享",
                            color = AnnounceBody,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .glassClickable { onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.07f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = Color.White.copy(alpha = 0.75f),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = body.value
                            translationY = lerp(20f, 0f, body.value)
                        }
                        .heightIn(max = 340.dp)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 22.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        announce?.content?.takeIf { it.isNotBlank() }
                            ?: announce?.summary?.takeIf { it.isNotBlank() }
                            ?: "暂无公告",
                        color = AnnounceBody,
                        fontSize = 14.sp,
                        lineHeight = 23.sp,
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = action.value
                            translationY = lerp(24f, 0f, action.value)
                        }
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 20.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.16f),
                                    Color.White.copy(alpha = 0.08f),
                                ),
                            ),
                        )
                        .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                        // 按压缩放 0.96 + 弹簧回弹，替代生硬 ripple
                        .glassClickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("我知道了", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
