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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material.icons.rounded.Edit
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
import com.example.kernelsustyleuikit.app211.start.GameBridge
import com.example.kernelsustyleuikit.app211.start.Injector
import com.example.kernelsustyleuikit.app211.start.PoxiaoGroups
import com.example.kernelsustyleuikit.app211.start.StartTab
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.State
import androidx.compose.ui.draw.blur
import com.example.kernelsustyleuikit.ui.component.FloatingBottomBar
import com.example.kernelsustyleuikit.ui.component.FloatingBottomBarItem
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kernelsustyleuikit.BuildConfig

// Crypt.s("https://xynb.club/")
private val SHOP_URL = Crypt.s("FWguk+IVl0t1DqxctDKEYymA")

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
fun MainTabs(
    session: SessionData?,
    onLogout: () -> Unit,
    onLoginRequest: () -> Unit,
    onProfileSaved: (SessionData) -> Unit = {},
) {
    var tab by remember { mutableStateOf(Tab.Home) }
    var appCfg by remember { mutableStateOf(AppConfig()) }
    var announce by remember { mutableStateOf<Announce?>(null) }
    var announceOpen by remember { mutableStateOf(false) }
    // 抽奖 overlay 关掉后 +1，首页据此重新拉积分/券余额
    var walletTick by remember { mutableIntStateOf(0) }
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
        // 后台配置只拉一次：参数 · 教学入口的两个链接（读不到就是默认链接）
        val cfg = Api.config()
        appCfg = cfg
        TutorialState.url = cfg.tutorialUrl
        TutorialState.mirrorUrl = cfg.tutorialMirrorUrl
        PoxiaoGroups.afterSale = cfg.afterSaleGroup
        PoxiaoGroups.chat = cfg.chatGroup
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

    // 首页玻璃卡采样壁纸层（haze）；其它 tab 仍用 miuix backdrop
    val hazeState = rememberHazeState()

    // 注意：drawBackdrop(bgBackdrop) 的内容不能再包进同一层 layerBackdrop，
    // 否则 RenderThread 会递归栈溢出（SIGSEGV）。背景采样层与 UI 层分开。
    // 背景对齐反水默认壁纸（bg_iphone / bg_ipad + 35% 黑罩）
    Box(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxSize().layerBackdrop(bgBackdrop)) {
        Wallpaper(Modifier.fillMaxSize().hazeSource(hazeState))
      }
      Box(Modifier.fillMaxSize()) {
        // 购卡页铺满整屏（顶到状态栏、底到菜单下方），其它 tab 的内容画在它上面
        ShopTab(visible = tab == Tab.Shop, onExitShop = { selectTab(Tab.Home) })
        if (tab != Tab.Shop) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Box(Modifier.weight(1f).padding(bottom = 86.dp)) {
                val animMode = tabAnim
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (animMode == "fade") {
                            // 淡入也带缩放：0.9 → 1，弹簧允许一点过冲，不再直线淡入
                            (
                                fadeIn(spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow)) +
                                    scaleIn(
                                        initialScale = 0.9f,
                                        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
                                    )
                                ).togetherWith(
                                fadeOut(tween(160)) + scaleOut(targetScale = 1.02f, animationSpec = tween(160)),
                            )
                        } else {
                            // 序号大的 tab 从右侧进，序号小的从左侧进；进出都用弹簧，出场不加阻尼免得抖
                            val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (
                                slideInHorizontally(
                                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                                ) { it * dir } +
                                    fadeIn(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
                                ).togetherWith(
                                slideOutHorizontally(
                                    animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow),
                                ) { -it * dir } + fadeOut(tween(140)),
                            )
                        }
                    },
                    label = "tabContent",
                ) { t ->
                    when (t) {
                        Tab.Home -> HomeTab(
                            backdrop = bgBackdrop,
                            haze = hazeState,
                            session = session,
                            announce = announce,
                            walletTick = walletTick,
                            onOpenAnnounce = { announceOpen = true },
                            onOpenLottery = { LotteryState.open = true },
                            onOpenScratch = { ScratchState.open = true },
                            onOpenBox = { BoxState.open = true },
                            onOpenRedeem = { RedeemState.open = true },
                            onNeedLogin = onLoginRequest,
                        )
                        Tab.Start -> StartTab(backdrop = bgBackdrop, hazeState = hazeState)
                        Tab.Shop -> Unit
                        Tab.Service -> ServiceTab(
                            session = session,
                            onNeedLogin = onLoginRequest,
                            backdrop = bgBackdrop,
                            hazeState = hazeState,
                        )
                        Tab.Settings -> {
                            val s = session
                            val changeAnim: (String) -> Unit = { v ->
                                tabAnim = v
                                uiPrefs.edit().putString(KEY_TAB_ANIM, v).apply()
                            }
                            if (s == null) {
                                GuestSettings(
                                    backdrop = bgBackdrop,
                                    hazeState = hazeState,
                                    onLogin = onLoginRequest,
                                    tabAnim = tabAnim,
                                    onTabAnimChange = changeAnim,
                                )
                            } else {
                                SettingsTab(
                                    backdrop = bgBackdrop,
                                    hazeState = hazeState,
                                    session = s,
                                    onLogout = onLogout,
                                    tabAnim = tabAnim,
                                    onTabAnimChange = changeAnim,
                                    canEditProfile = appCfg.profileNickEdit || appCfg.profileAvatarEdit,
                                    onEditProfile = { ProfileEditState.open = true },
                                )
                            }
                        }
                    }
                }
            }
        }
        }
      }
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
                        modifier = Modifier.fillMaxSize(),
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
        // 抽奖四个整屏页：弹入/退出动画在 MainTabs 层统一处理，关掉后刷新首页余额
        LotteryOverlayPop(LotteryState.open, onClosed = { walletTick++ }) {
            LotteryOverlay(
                session = session,
                onNeedLogin = onLoginRequest,
                onClose = { LotteryState.open = false },
                cfg = appCfg,
            )
        }
        LotteryOverlayPop(ScratchState.open, onClosed = { walletTick++ }) {
            ScratchOverlay(
                session = session,
                onNeedLogin = onLoginRequest,
                onClose = { ScratchState.open = false },
            )
        }
        LotteryOverlayPop(BoxState.open, onClosed = { walletTick++ }) {
            BoxOverlay(
                session = session,
                onNeedLogin = onLoginRequest,
                onClose = { BoxState.open = false },
            )
        }
        LotteryOverlayPop(RedeemState.open, onClosed = { walletTick++ }) {
            RedeemOverlay(
                session = session,
                onNeedLogin = onLoginRequest,
                onClose = { RedeemState.open = false },
            )
        }
        // 破晓参数 · 教学：整屏内置浏览器
        LotteryOverlayPop(TutorialState.open) {
            TutorialOverlay(onClose = { TutorialState.open = false })
        }
        // 我的中奖记录：设置页入口
        LotteryOverlayPop(MyPrizesState.open) {
            MyPrizesOverlay(session = session, onClose = { MyPrizesState.open = false })
        }
        // 编辑资料：昵称 / 头像，开关与候选头像都来自后台配置
        if (ProfileEditState.open && session != null) {
            ProfileEditOverlay(
                session = session,
                cfg = appCfg,
                onSaved = { onProfileSaved(it) },
                onClose = { ProfileEditState.open = false },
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

/* ---------- 设置页：统一入场 + 液态玻璃分组 ---------- */

/**
 * 页面/分组入场进度（0..1）：弹簧 0.68 / Low，允许轻微过冲。
 * 返回 State，只在绘制阶段读值，动画期间不触发重组。
 */
@Composable
internal fun rememberLiquidEnter(index: Int = 0, step: Long = 50L, maxStagger: Int = 10): State<Float> {
    val reduce = rememberReduceMotion()
    val delayMs = index.coerceIn(0, maxStagger) * step
    val p = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduce) {
            p.snapTo(1f)
            return@LaunchedEffect
        }
        if (delayMs > 0) delay(delayMs)
        p.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow))
    }
    return remember(p) {
        object : State<Float> {
            override val value: Float get() = p.value
        }
    }
}

/** 0.9 → 1 缩放 + alpha + rise 位移；比纯 fade 有体积感。 */
internal fun Modifier.liquidEnter(
    p: State<Float>,
    rise: Dp = 8.dp,
    scaleFrom: Float = 0.90f,
): Modifier = this.graphicsLayer {
    val v = p.value
    val a = v.coerceIn(0f, 1f)
    alpha = a
    val s = scaleFrom + (1f - scaleFrom) * v
    scaleX = s
    scaleY = s
    translationY = (1f - a) * rise.toPx()
}

@Composable
private fun SettingsHeader(subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 4.dp)) {
        Text("设置", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
    }
}

/** 一个玻璃分组：标题 + 玻璃卡，整组 50ms stagger 入场。 */
@Composable
private fun SettingsGroup(
    hazeState: HazeState,
    title: String,
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val enter = rememberLiquidEnter(index, step = 50L)
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp).liquidEnter(enter, rise = 14.dp)) {
        Text(
            title,
            color = Color.White.copy(alpha = 0.66f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 8.dp, bottom = 7.dp),
        )
        HazeGlassBox(
            state = hazeState,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            tint = Color.White.copy(alpha = 0.12f),
        ) {
            Column(content = content)
        }
    }
}

/** 组内行：图标玻璃片 + 标题/说明 + 右侧内容，20ms stagger。 */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    index: Int = 0,
    iconTint: Color = Color.White.copy(alpha = 0.88f),
    titleColor: Color = Color.White,
    floatPhase: State<Float>? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val enter = rememberLiquidEnter(index, step = 20L)
    val clickMod = if (onClick != null) Modifier.glassClickable { onClick() } else Modifier
    Row(
        Modifier
            .fillMaxWidth()
            .liquidEnter(enter, rise = 8.dp, scaleFrom = 1f)
            .then(clickMod)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                // 无限浮动在绘制阶段读值，1dp 幅度，不触发重组
                .graphicsLayer { translationY = -1.dp.toPx() * (floatPhase?.value ?: 0f) }
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.05f)),
                    ),
                )
                .border(0.6.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        Modifier
            .padding(start = 64.dp, end = 16.dp)
            .fillMaxWidth()
            .height(0.6.dp)
            .background(Color.White.copy(alpha = 0.07f)),
    )
}

/** 账号卡：玻璃头像圆 + 昵称/邮箱 + 描边玻璃按钮（退出登录 / 去登录）。 */
@Composable
private fun SettingsAccountCard(
    hazeState: HazeState,
    nick: String,
    mail: String,
    initial: String?,
    actionLabel: String,
    actionIcon: ImageVector,
    accent: Color,
    index: Int,
    onAction: () -> Unit,
    avatarUrl: String = "",
    onEdit: (() -> Unit)? = null,
) {
    val enter = rememberLiquidEnter(index, step = 50L)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp).liquidEnter(enter, rise = 14.dp)) {
        HazeGlassBox(
            state = hazeState,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            tint = Color.White.copy(alpha = 0.12f),
        ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f)),
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarUrl.isNotBlank()) {
                        ProfileAvatar(avatarUrl, 52.dp)
                    } else if (initial == null) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Text(initial, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        nick,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        mail,
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.12f))
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .glassClickable { onAction() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(actionIcon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(actionLabel, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            if (onEdit != null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp))
                        .glassClickable { onEdit() },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("编辑资料", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        }
    }
}

/** 「滑动」预览：三行文字向右滑，右侧箭头。选中时整体滑动 + 首行提亮。 */
@Composable
private fun SlideAnimPreview(active: Boolean) {
    val p by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
        label = "slidePreview",
    )
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.CenterStart)
                .padding(end = 30.dp)
                .graphicsLayer { translationX = -7.dp.toPx() * (1f - p) },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(1f, 0.74f, 0.48f).forEachIndexed { i, w ->
                Box(
                    Modifier
                        .fillMaxWidth(w)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = if (i == 0) 0.34f + 0.26f * p else 0.24f)),
                )
            }
        }
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = AnnounceAccent.copy(alpha = 0.45f + 0.5f * p),
            modifier = Modifier.align(Alignment.CenterEnd).size(18.dp),
        )
    }
}

/** 「淡入」预览：小方块 0.72 → 1 缩放弹开。 */
@Composable
private fun FadeAnimPreview(active: Boolean) {
    val p by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
        label = "fadePreview",
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(26.dp)
                .graphicsLayer {
                    val s = lerp(0.72f, 1f, p)
                    scaleX = s
                    scaleY = s
                }
                .clip(RoundedCornerShape(9.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f)),
                    ),
                )
                .border(
                    0.8.dp,
                    AnnounceAccent.copy(alpha = lerp(0.2f, 0.8f, p)),
                    RoundedCornerShape(9.dp),
                ),
        )
    }
}

/** 选项卡切换动画：两块可视化预览，选中块 1.0 → 1.04 回弹 + 高亮描边。 */
@Composable
private fun TabAnimOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable (Boolean) -> Unit,
) {
    val p by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
        label = "tabAnimOption",
    )
    val shape = RoundedCornerShape(18.dp)
    val t = p.coerceIn(0f, 1f)
    Box(
        modifier
            .graphicsLayer {
                val s = 1f + 0.04f * p
                scaleX = s
                scaleY = s
            }
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.10f + 0.08f * t),
                        Color.White.copy(alpha = 0.03f),
                    ),
                ),
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        AnnounceAccent.copy(alpha = 0.16f + 0.6f * t),
                        Color.White.copy(alpha = 0.10f + 0.22f * t),
                    ),
                ),
                shape,
            )
            .glassClickable { onClick() }
            .padding(12.dp),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(54.dp)) { preview(selected) }
            Spacer(Modifier.height(8.dp))
            Text(
                label,
                color = Color.White.copy(alpha = 0.62f + 0.38f * t),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun AppearanceGroup(
    hazeState: HazeState,
    index: Int,
    tabAnim: String,
    onTabAnimChange: (String) -> Unit,
) {
    SettingsGroup(hazeState, "外观设置", index) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp)) {
            Text("选项卡切换动画", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text("切换底栏页面时的过渡效果", color = Color.White.copy(alpha = 0.55f), fontSize = 11.5.sp)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TabAnimOption(
                label = "滑动",
                selected = tabAnim != "fade",
                onClick = { onTabAnimChange("slide") },
                modifier = Modifier.weight(1f),
            ) { active -> SlideAnimPreview(active) }
            TabAnimOption(
                label = "淡入",
                selected = tabAnim == "fade",
                onClick = { onTabAnimChange("fade") },
                modifier = Modifier.weight(1f),
            ) { active -> FadeAnimPreview(active) }
        }
    }
}

/** 关于：状态 + 版本，行图标 1dp 轻浮动（整页只开一个无限动画，绘制阶段读值）。 */
@Composable
private fun AboutGroup(hazeState: HazeState, index: Int, online: Boolean?, float: State<Float>) {
    SettingsGroup(hazeState, "关于", index) {
        SettingsRow(
            icon = if (online == true) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
            title = "服务器状态",
            subtitle = when (online) {
                true -> "已连接 · 服务正常"
                false -> "连不上服务器，稍后再试"
                null -> "正在检查…"
            },
            index = 0,
            iconTint = if (online == true) Good else Danger,
            floatPhase = float,
        )
        SettingsDivider()
        SettingsRow(
            icon = Icons.Rounded.Info,
            title = "版本",
            subtitle = "小雨电竞 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            index = 1,
            floatPhase = float,
        )
    }
}

/** 个性化分组（壁纸）沿用 WallpaperSettings.kt，外面补一层 stagger。 */
@Composable
private fun WallpaperGroup(backdrop: Backdrop, hazeState: HazeState, index: Int) {
    val enter = rememberLiquidEnter(index, step = 50L)
    Box(Modifier.fillMaxWidth().liquidEnter(enter, rise = 14.dp)) {
        WallpaperPersonalizationSection(backdrop = backdrop, hazeState = hazeState)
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

/** 设置里的注入环境卡：Root 状态 + 版本 + 重新检测。 */
@Composable
private fun RootGroup(hazeState: HazeState, index: Int) {
    val ctx = LocalContext.current
    var root by remember { mutableStateOf(RootChecker.cached(ctx)) }
    var probing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gameInstalled = remember { GameBridge.installed(ctx) }
    val gameVersion = remember { if (gameInstalled) GameBridge.versionName(ctx) else null }

    fun detect() {
        if (probing) return
        probing = true
        scope.launch {
            root = runCatching { RootChecker.detect(ctx) }.getOrElse { RootStatus.Denied }
            probing = false
        }
    }

    val subtitle = when (val r = root) {
        null -> "未检测：点这里授权一次（会弹 Root 管理器）"
        is RootStatus.Rooted -> "已授权" + (r.version?.let { " · $it" } ?: "")
        RootStatus.Denied -> "su 被拒绝或超时；点这里重新授权"
        RootStatus.NotRooted -> "没有可用的 su，注入不可用"
    }

    SettingsGroup(hazeState, "注入环境", index) {
        SettingsRow(
            icon = Icons.Rounded.VerifiedUser,
            title = "Root 状态",
            subtitle = subtitle,
            index = 0,
            trailing = {
                if (probing) {
                    CircularProgressIndicator(
                        color = AnnounceAccent,
                        strokeWidth = 1.6.dp,
                        modifier = Modifier.size(15.dp),
                    )
                } else {
                    Text(
                        if (root == null) "检测" else "重新检测",
                        color = AnnounceAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            onClick = { detect() },
        )
        SettingsDivider()
        SettingsRow(
            icon = Icons.Rounded.SportsEsports,
            title = "注入目标",
            subtitle = if (gameInstalled) {
                "${Injector.GAME_LABEL} 已安装" + (gameVersion?.let { " · $it" } ?: "")
            } else {
                "未安装${Injector.GAME_LABEL}，去 Start 页下载"
            },
            index = 1,
        )
    }
}

@Composable
private fun SettingsTab(
    backdrop: Backdrop,
    hazeState: HazeState,
    session: SessionData,
    onLogout: () -> Unit,
    tabAnim: String,
    onTabAnimChange: (String) -> Unit,
    canEditProfile: Boolean = false,
    onEditProfile: () -> Unit = {},
) {    var online by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { online = Api.health() }
    val nick = session.nick.ifBlank { session.email.substringBefore("@") }
    // 关于行图标浮动：整页只开一个无限动画
    val float = rememberInfiniteTransition(label = "settingsFloat").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "settingsFloatValue",
    )

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsHeader("账号、外观与关于")
        SettingsAccountCard(
            hazeState = hazeState,
            nick = nick,
            mail = session.email,
            initial = nick.take(1).ifBlank { null },
            avatarUrl = session.avatar,
            actionLabel = "退出登录",
            actionIcon = Icons.Rounded.Logout,
            accent = Danger,
            index = 0,
            onAction = onLogout,
            onEdit = if (canEditProfile) onEditProfile else null,
        )
        SettingsGroup(hazeState, "福利", index = 1) {
            SettingsRow(
                icon = Icons.Rounded.Key,
                title = "中奖记录",
                subtitle = "抽中的卡密都在这里，可随时复制",
                index = 0,
                onClick = { MyPrizesState.open = true },
                trailing = {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.42f),
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        }
        WallpaperGroup(backdrop = backdrop, hazeState = hazeState, index = 2)
        AppearanceGroup(
            hazeState = hazeState,
            index = 3,
            tabAnim = tabAnim,
            onTabAnimChange = onTabAnimChange,
        )
        RootGroup(hazeState = hazeState, index = 4)
        AboutGroup(hazeState = hazeState, index = 5, online = online, float = float)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GuestSettings(
    backdrop: Backdrop,
    hazeState: HazeState,
    onLogin: () -> Unit,
    tabAnim: String,
    onTabAnimChange: (String) -> Unit,
) {
    var online by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { online = Api.health() }
    val float = rememberInfiniteTransition(label = "settingsFloatGuest").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "settingsFloatGuestValue",
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsHeader("账号、外观与关于")
        SettingsAccountCard(
            hazeState = hazeState,
            nick = "未登录",
            mail = "登录后同步头像与私信",
            initial = null,
            actionLabel = "登录 / 注册",
            actionIcon = Icons.Rounded.Person,
            accent = Good,
            index = 0,
            onAction = onLogin,
        )
        WallpaperGroup(backdrop = backdrop, hazeState = hazeState, index = 1)
        AppearanceGroup(
            hazeState = hazeState,
            index = 2,
            tabAnim = tabAnim,
            onTabAnimChange = onTabAnimChange,
        )
        RootGroup(hazeState = hazeState, index = 3)
        AboutGroup(hazeState = hazeState, index = 4, online = online, float = float)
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
    // 液态玻璃公告：遮罩淡入 → 卡片被「挤开再回弹」（非等比 + 8dp 模糊消退）→ 头/文/按钮 40ms 错落
    var render by remember { mutableStateOf(false) }
    val scrim = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }   // 0=最小最糊，1=展开（弹簧过冲会略大于 1）
    val cardAlpha = remember { Animatable(0f) }
    val header = remember { Animatable(0f) }
    val body = remember { Animatable(0f) }
    val action = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            render = true
            scrim.snapTo(0f)
            pop.snapTo(0f)
            cardAlpha.snapTo(0f)
            header.snapTo(0f)
            body.snapTo(0f)
            action.snapTo(0f)
            launch { scrim.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
            launch { cardAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing)) }
            launch { pop.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)) }
            delay(40)
            launch { header.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
            delay(40)
            launch { body.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
            delay(40)
            launch { action.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow)) }
        } else if (render) {
            // 反向：按钮先收，再正文、标题；卡片先缩回 0.94 并起雾，最后整卡淡出
            launch { action.animateTo(0f, tween(90, easing = FastOutSlowInEasing)) }
            launch { body.animateTo(0f, tween(80, easing = FastOutSlowInEasing)) }
            launch { header.animateTo(0f, tween(80, easing = FastOutSlowInEasing)) }
            pop.animateTo(0.45f, tween(170, easing = FastOutSlowInEasing))
            cardAlpha.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
            launch { scrim.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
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
        // 展开进度 → 模糊半径：8dp（糊）→ 0（清）；量化到 0.5dp，少几次逐帧重组
        val blurDp = (((1f - pop.value.coerceIn(0f, 1f)) * 16f).toInt() / 2f).dp
        LiquidGlassBox(
            backdrop = backdrop,
            modifier = Modifier
                .padding(horizontal = 22.dp)
                .fillMaxWidth()
                .blur(blurDp)
                .graphicsLayer {
                    val p = pop.value
                    scaleX = lerp(0.78f, 1f, p)
                    scaleY = lerp(0.88f, 1f, p)
                    alpha = cardAlpha.value
                }
                // 吞掉卡片上的点击，只有遮罩点击才关闭
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { },
            style = LiquidGlassStyle.Panel,
            radius = 28.dp,
            surfaceAlphaOverride = 0.12f,
        ) {
            // 顶部高光：白 8% → 透明，叠在玻璃面上、内容之下
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.08f),
                            0.42f to Color.Transparent,
                        ),
                    ),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    // 玻璃白面会把文字压淡，铺一层 20% 黑保证公告正文可读
                    .background(Color.Black.copy(alpha = 0.20f)),
            ) {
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
                            val a = action.value.coerceIn(0f, 1f)
                            alpha = a
                            translationY = lerp(18f, 0f, a)
                            val s = 0.96f + 0.04f * a
                            scaleX = s
                            scaleY = s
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
