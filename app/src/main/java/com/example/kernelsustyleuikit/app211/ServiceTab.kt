package com.example.kernelsustyleuikit.app211

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/** 客服总未读，底栏图标上的红点用 */
object ServiceUnread {
    var total by mutableIntStateOf(0)
    var refreshTick by mutableIntStateOf(0)
    fun markRead() { refreshTick++ }
}

/** 正在看的会话：整屏浮层显示，盖住底栏 */
sealed interface ServiceTarget {
    data class WithAgent(val agent: ServiceAgent) : ServiceTarget
    data class WithThread(val thread: ServiceThread) : ServiceTarget
}

object ServiceChatState {
    var target by mutableStateOf<ServiceTarget?>(null)
}

private val UnreadRed = Color(0xFFFF3B5C)
private val ChatInk = Color(0xFFE7E9EA)

/**
 * 客服页：登录后看到客服头像列表，点进去私信。
 * 客服本人（后台被设为客服的账号）登录后，这个页面变成「我的客服会话」。
 * 两边都有红色未读角标，点进会话读掉就清零。
 */
@Composable
fun ServiceTab(session: SessionData?, onNeedLogin: () -> Unit, backdrop: Backdrop) {
    var agents by remember { mutableStateOf<List<ServiceAgent>>(emptyList()) }
    var meAgent by remember { mutableStateOf(false) }
    var inbox by remember { mutableStateOf<List<ServiceThread>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            runCatching { Api.serviceAgents(session?.token) }
                .onSuccess {
                    agents = it.items
                    meAgent = it.meIsAgent
                    err = null
                }
                .onFailure { err = it.message }
            val s = session
            if (s != null) {
                if (meAgent) {
                    runCatching { Api.serviceInbox(s.token) }.onSuccess {
                        inbox = it
                        ServiceUnread.total = it.sumOf { t -> t.unread }
                    }
                } else {
                    ServiceUnread.total = agents.sumOf { a -> a.unread }
                }
            } else {
                ServiceUnread.total = 0
            }
            loading = false
        }
    }

    LaunchedEffect(session) { refresh() }
    LaunchedEffect(ServiceUnread.refreshTick) { refresh() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3_000)
            if (ServiceChatState.target == null) refresh()
        }
    }

    var menuOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            PageHead(
                title = if (meAgent) "我的会话" else "客服",
                sub = if (meAgent) "用户发给你的私信都在这里" else "有问题直接找客服私信，看到就会回",
                trailing = {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "菜单",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { menuOpen = true }
                            .padding(8.dp),
                    )
                },
            )

            if (session == null) {
                LoginHintCard(backdrop = backdrop, onNeedLogin = onNeedLogin)
            }

            val wide = rememberWideScreen()
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (wide) 56.dp else 0.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
            ) {
                if (meAgent) {
                    item { if (inbox.isEmpty()) EmptyHint("还没有用户找你，先等着吧") }
                    itemsIndexed(inbox, key = { _, t -> t.threadId }) { i, t ->
                        ThreadRow(t, i, backdrop) { ServiceChatState.target = ServiceTarget.WithThread(t) }
                    }
                } else {
                    item {
                        if (loading) EmptyHint("正在加载客服…")
                        else if (agents.isEmpty()) EmptyHint("客服都休息了，晚点再来")
                    }
                    itemsIndexed(agents, key = { _, a -> a.id }) { i, a ->
                        AgentRow(a, i, backdrop) {
                            if (session == null) onNeedLogin()
                            else ServiceChatState.target = ServiceTarget.WithAgent(a)
                        }
                    }
                }
                if (err != null) {
                    item {
                        Text(
                            err!!,
                            color = Color(0xFFFF8A8A),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }

        if (menuOpen) {
            // 点空白关菜单；菜单用液态玻璃，和更新横幅同一套
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { menuOpen = false },
            )
            Box(
                Modifier.fillMaxSize().padding(top = 58.dp, end = 20.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                ServiceMenuCard(
                    backdrop = backdrop,
                    onLottery = {
                        menuOpen = false
                        LotteryState.open = true
                    },
                    onScratch = {
                        menuOpen = false
                        ScratchState.open = true
                    },
                    onBox = {
                        menuOpen = false
                        BoxState.open = true
                    },
                    onRank = {
                        menuOpen = false
                        QiuqiuState.open = true
                    },
                    onRedeem = {
                        menuOpen = false
                        RedeemState.open = true
                    },
                )
            }
        }
    }
}

@Composable
private fun ServiceMenuCard(
    backdrop: Backdrop,
    onLottery: () -> Unit,
    onScratch: () -> Unit,
    onBox: () -> Unit,
    onRank: () -> Unit,
    onRedeem: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.88f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 520f),
        label = "menuIn",
    )
    LiquidGlassBox(
        backdrop = backdrop,
        modifier = Modifier
            .width(200.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = scale.coerceIn(0f, 1f)
            },
        style = LiquidGlassStyle.Panel,
        radius = 20.dp,
    ) {
        // 壁纸再亮，白字也清楚
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.38f)))
        Column(Modifier.padding(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .clickable { onLottery() }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFF86FB6), Color(0xFF8B6CFF)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.CardGiftcard,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("幸运转盘", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("积分 · 抽奖券", color = Color.White.copy(alpha = 0.45f), fontSize = 10.5.sp)
            }
        }
        Box(
            Modifier
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .clickable { onScratch() }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFFFB25E), Color(0xFFFF6FB6)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("刮刮乐", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("每天免费 1 次", color = Color.White.copy(alpha = 0.45f), fontSize = 10.5.sp)
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .clickable { onBox() }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF3FD0FF), Color(0xFF8B6CFF)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Inventory2,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("潮玩盲盒", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("一盒一奖 · 拆到才知道", color = Color.White.copy(alpha = 0.45f), fontSize = 10.5.sp)
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .clickable { onRank() }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF3FD0FF), Color(0xFF57E0B8)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Leaderboard,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("查排名", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("球球号 · 排名 / 批量", color = Color.White.copy(alpha = 0.45f), fontSize = 10.5.sp)
            }
        }
        Box(
            Modifier
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .clickable { onRedeem() }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFF4C95D), Color(0xFF8B6CFF)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Key,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("兑换码", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("输入卡密 · 积分 / 抽奖券", color = Color.White.copy(alpha = 0.45f), fontSize = 10.5.sp)
            }
        }
        }
    }
}

@Composable
private fun PageHead(title: String, sub: String, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(
                sub,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun LoginHintCard(backdrop: Backdrop, onNeedLogin: () -> Unit) {
    LiquidGlassCard(
        backdrop = backdrop,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth(),
        radius = 18.dp,
        onClick = onNeedLogin,
    ) {
        // 保留原来的粉蓝提示色，但压在玻璃里
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.linearGradient(listOf(Color(0x33FF6B9A), Color(0x1A2E6BFF)))),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("还没登录", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "登录后才能私信客服",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            Text(
                "去登录",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun AgentRow(a: ServiceAgent, index: Int, backdrop: Backdrop, onClick: () -> Unit) {
    val unread = a.unread > 0
    LiquidGlassCard(
        backdrop = backdrop,
        index = index,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        radius = 18.dp,
        surfaceAlphaOverride = if (unread) 0.16f else null,
        blur = false,
        onClick = onClick,
    ) {
        if (unread) Box(Modifier.matchParentSize().background(Color(0x14FF3B5C)))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                RemoteAvatar(a.avatar, a.nick, 52.dp)
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (a.online) Color(0xFF35D07F) else Color(0xFF7A8399))
                        .border(2.dp, Color(0xFF0B1220), CircleShape),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    a.nick,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val preview = a.lastMessage.trim()
                Text(
                    if (preview.isNotEmpty()) preview
                    else if (a.online) "在线 · 点这里私信 ta" else "离线 · 可以先留言",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (unread) UnreadBadge(a.unread) else Text("私信 ›", color = Color(0xFF7CD2FF), fontSize = 12.sp)
        }
    }
}

@Composable
private fun ThreadRow(t: ServiceThread, index: Int, backdrop: Backdrop, onClick: () -> Unit) {
    val unread = t.unread > 0
    LiquidGlassCard(
        backdrop = backdrop,
        index = index,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        radius = 18.dp,
        surfaceAlphaOverride = if (unread) 0.16f else null,
        blur = false,
        onClick = onClick,
    ) {
        if (unread) Box(Modifier.matchParentSize().background(Color(0x14FF3B5C)))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RemoteAvatar(t.avatar, t.nick, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t.nick,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    t.lastMessage.ifBlank { "（暂无消息）" },
                    color = if (unread) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (unread) UnreadBadge(t.unread)
        }
    }
}

@Composable
private fun UnreadBadge(count: Int) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(UnreadRed)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
    }
}

/* ---------------------------------------------------------------- 聊天 */

/**
 * 一个会话通道：用户 ↔ 客服两个方向只有接口和身份不同，
 * 所以拉取 / 发送 / 撤回都收进这里，界面只写一份。
 */
private data class ChatChannel(
    val key: Any,
    val token: String,
    val avatar: String,
    val title: String,
    val sub: String,
    val mySender: String,
    val fetch: suspend (after: Int) -> Pair<List<ServiceMessage>, Int>,
    val sendText: suspend (String) -> Unit,
    val sendImage: suspend (String) -> Unit,
    val revoke: suspend (Int) -> Unit,
)

private fun List<ServiceMessage>.withReadUpto(mySender: String, upto: Int): List<ServiceMessage> {
    if (upto <= 0) return this
    return map { m ->
        if (m.sender == mySender && m.id <= upto && !m.read) m.copy(read = true) else m
    }
}

/** 整屏聊天浮层：右侧滑入 + 淡入；返回时反向滑出，动画走完再真正关闭。 */
@Composable
fun ServiceChatOverlay(target: ServiceTarget, token: String, onClose: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { open = true }
    val scope = rememberCoroutineScope()
    val close: () -> Unit = {
        if (open) {
            open = false
            scope.launch {
                delay(220)
                onClose()
            }
        }
    }
    AnimatedContent(
        targetState = open,
        transitionSpec = {
            if (targetState) {
                (
                    slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 380f)) { it / 3 } +
                        fadeIn(tween(200))
                    ).togetherWith(fadeOut(tween(80)))
            } else {
                fadeIn(tween(80)).togetherWith(
                    slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 3 } +
                        fadeOut(tween(180)),
                )
            }
        },
        label = "serviceChat",
    ) { shown ->
        if (shown) {
            BackHandler { close() }
            when (target) {
                is ServiceTarget.WithAgent -> UserChat(target.agent, token, close)
                is ServiceTarget.WithThread -> AgentChat(target.thread, token, close)
            }
        }
    }
}

@Composable
private fun UserChat(agent: ServiceAgent, token: String, onBack: () -> Unit) {
    val channel = remember(agent.id, token) {
        ChatChannel(
            key = "agent-${agent.id}",
            token = token,
            avatar = agent.avatar,
            title = agent.nick,
            sub = if (agent.online) "在线" else "离线，留言也会看到",
            mySender = "user",
            fetch = { after ->
                val r = Api.serviceChat(token, agent.id, after)
                r.items to r.readUpto
            },
            sendText = { text -> Api.serviceSend(token, agent.id, text) },
            sendImage = { url -> ChatNet.sendImage(token, agentId = agent.id, threadId = null, url = url) },
            revoke = { id -> ChatNet.revoke(token, id) },
        )
    }
    ChatScreen(channel, onBack)
}

@Composable
private fun AgentChat(thread: ServiceThread, token: String, onBack: () -> Unit) {
    val channel = remember(thread.threadId, token) {
        ChatChannel(
            key = "thread-${thread.threadId}",
            token = token,
            avatar = thread.avatar,
            title = thread.nick,
            sub = "发消息给你",
            mySender = "agent",
            fetch = { after ->
                val r = Api.serviceInboxMessages(token, thread.threadId, after)
                r.items to r.readUpto
            },
            sendText = { text -> Api.serviceReply(token, thread.threadId, text) },
            sendImage = { url -> ChatNet.sendImage(token, agentId = 0, threadId = thread.threadId, url = url) },
            revoke = { id -> ChatNet.revoke(token, id) },
        )
    }
    ChatScreen(channel, onBack)
}

@Composable
private fun ChatScreen(ch: ChatChannel, onBack: () -> Unit) {
    var messages by remember(ch.key) { mutableStateOf<List<ServiceMessage>>(emptyList()) }
    var loaded by remember(ch.key) { mutableStateOf(false) }
    var draft by remember(ch.key) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var revoked by remember(ch.key) { mutableStateOf<Set<Int>>(emptySet()) }
    var pending by remember(ch.key) { mutableStateOf<PickedImage?>(null) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var uploading by remember { mutableStateOf(false) }
    var uploadFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    suspend fun pullNew() {
        val after = messages.lastOrNull { it.id > 0 }?.id ?: 0
        runCatching { ch.fetch(after) }.onSuccess { (items, upto) ->
            if (items.isNotEmpty()) messages = (messages + items).withReadUpto(ch.mySender, upto)
            else messages = messages.withReadUpto(ch.mySender, upto)
        }
    }

    LaunchedEffect(ch.key) {
        runCatching { ch.fetch(0) }
            .onSuccess { (items, upto) ->
                messages = items.withReadUpto(ch.mySender, upto)
                ServiceUnread.markRead()
            }
            .onFailure { err = it.message }
        loaded = true
        while (true) {
            delay(1200)
            val after = messages.lastOrNull { it.id > 0 }?.id ?: 0
            runCatching { ch.fetch(after) }.onSuccess { (items, upto) ->
                if (items.isNotEmpty()) messages = (messages + items).withReadUpto(ch.mySender, upto)
                else messages = messages.withReadUpto(ch.mySender, upto)
            }
        }
    }

    fun sendText() {
        val body = draft.trim()
        if (body.isEmpty() || sending) return
        sending = true
        scope.launch {
            runCatching { ch.sendText(body) }
                .onSuccess {
                    draft = ""
                    err = null
                    pullNew()
                }
                .onFailure { err = it.message }
            sending = false
        }
    }

    fun uploadPending() {
        val p = pending ?: return
        if (uploading) return
        uploading = true
        uploadFailed = false
        uploadProgress = 0f
        scope.launch {
            runCatching {
                val url = ChatNet.upload(ch.token, p.bytes, p.fileName, p.mime) { f -> uploadProgress = f }
                ch.sendImage(url)
            }.onSuccess {
                pending = null
                err = null
                pullNew()
            }.onFailure {
                uploadFailed = true
                err = it.message
                Toast.makeText(ctx, it.message ?: "图片发送失败", Toast.LENGTH_SHORT).show()
            }
            uploading = false
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { ChatNet.readImage(ctx, uri) }
                .onSuccess {
                    pending = it
                    uploadPending()
                }
                .onFailure { err = it.message }
        }
    }

    fun revoke(m: ServiceMessage) {
        scope.launch {
            runCatching { ch.revoke(m.id) }
                .onSuccess { revoked = revoked + m.id }
                .onFailure { err = it.message }
        }
    }

    ChatScaffold(
        avatar = ch.avatar,
        title = ch.title,
        sub = ch.sub,
        messages = messages,
        mySender = ch.mySender,
        loaded = loaded,
        draft = draft,
        sending = sending,
        err = err,
        revoked = revoked,
        pending = pending,
        uploadProgress = uploadProgress,
        uploading = uploading,
        uploadFailed = uploadFailed,
        onDraft = { draft = it },
        onBack = onBack,
        onSend = { sendText() },
        onPick = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onRetryUpload = { uploadPending() },
        onCancelUpload = {
            if (!uploading) {
                pending = null
                uploadFailed = false
            }
        },
        onRevoke = { revoke(it) },
    )
}

@Composable
private fun ChatScaffold(
    avatar: String,
    title: String,
    sub: String,
    messages: List<ServiceMessage>,
    mySender: String,
    loaded: Boolean,
    draft: String,
    sending: Boolean,
    err: String?,
    revoked: Set<Int>,
    pending: PickedImage?,
    uploadProgress: Float,
    uploading: Boolean,
    uploadFailed: Boolean,
    onDraft: (String) -> Unit,
    onBack: () -> Unit,
    onSend: () -> Unit,
    onPick: () -> Unit,
    onRetryUpload: () -> Unit,
    onCancelUpload: () -> Unit,
    onRevoke: (ServiceMessage) -> Unit,
) {
    val listState = rememberLazyListState()
    val ctx = LocalContext.current
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    LaunchedEffect(messages.size) {
        // 列表首项是加密提示，所以非空时最后一项下标 = messages.size
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size)
    }
    var menuFor by remember { mutableStateOf<ServiceMessage?>(null) }
    var viewerUrl by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = menuFor != null) { menuFor = null }

    val bgPath = RemoteAssets.chatBg
    val bgBmp = remember(bgPath) {
        bgPath?.let { p -> runCatching { BitmapFactory.decodeFile(p) }.getOrNull() }
    }
    val bgAlpha by animateFloatAsState(if (entered) 1f else 0f, tween(320), label = "chatBg")
    val accent = MaterialTheme.colorScheme.primary

    // 聊天背景单独一层给顶栏/输入栏玻璃采样
    val bd = rememberLayerBackdrop {
        drawRect(Color(0xFF0A0D11))
        drawContent()
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(bd)
                .graphicsLayer { alpha = bgAlpha },
        ) {
            if (bgBmp != null) {
                Image(
                    bitmap = bgBmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFF101418), Color(0xFF05070A)))),
                )
            }
        }

        Column(Modifier.fillMaxSize().imePadding()) {
            AnimatedVisibility(
                visible = entered,
                enter = fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 5 },
            ) {
                // 顶栏
                LiquidGlassBox(
                    backdrop = bd,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RectangleShape,
                    surfaceAlphaOverride = 0.08f,
                    sheen = false,
                ) {
                    // 壁纸再亮，白字也清楚
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.26f)))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = Color.White,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { onBack() }
                                .padding(8.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        RemoteAvatar(avatar, title, 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                title,
                                color = ChatInk,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(sub, color = ChatInk.copy(alpha = 0.5f), fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = entered,
                    modifier = Modifier.fillMaxSize(),
                    enter = fadeIn(tween(260, delayMillis = 40)) +
                        slideInVertically(tween(260, delayMillis = 40)) { it / 10 },
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (messages.isNotEmpty()) {
                            item(key = "hint") {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "对话已加密，只对你们双方可见",
                                        color = Color.White.copy(alpha = 0.35f),
                                        fontSize = 10.5.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.Black.copy(alpha = 0.3f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        items(messages, key = { it.id }) { m ->
                            Bubble(
                                m = m,
                                mine = m.sender == mySender,
                                avatarUrl = avatar,
                                nick = title,
                                revoked = m.id in revoked || m.kind == "revoked",
                                onLongPress = { menuFor = m },
                                onOpenImage = { viewerUrl = it },
                            )
                        }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = loaded && messages.isEmpty(),
                    modifier = Modifier.fillMaxSize(),
                    enter = fadeIn(tween(420, delayMillis = 120)),
                    exit = fadeOut(tween(160)),
                ) {
                    ChatEmptyState(
                        title = "还没有消息",
                        sub = if (mySender == "agent") "用户发来的消息会出现在这里"
                        else "发条消息，客服看到就会回你",
                    )
                }
            }

            if (err != null) {
                Text(
                    err,
                    color = Color(0xFFFF8A8A),
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
            }

            AnimatedVisibility(
                visible = entered,
                enter = fadeIn(tween(260, delayMillis = 80)) +
                    slideInVertically(tween(260, delayMillis = 80)) { it / 10 },
            ) {
                // 输入栏
                LiquidGlassBox(
                    backdrop = bd,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RectangleShape,
                    surfaceAlphaOverride = 0.08f,
                    sheen = false,
                ) {
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.26f)))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        val p = pending
                        if (p != null) {
                            PendingImageChip(
                                picked = p,
                                progress = uploadProgress,
                                uploading = uploading,
                                failed = uploadFailed,
                                onRetry = onRetryUpload,
                                onCancel = onCancelUpload,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .glassClickable(enabled = !uploading) { onPick() }
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Image,
                                    contentDescription = "发送图片",
                                    tint = Color.White.copy(alpha = if (uploading) 0.35f else 0.9f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color.White.copy(alpha = 0.07f))
                                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                if (draft.isEmpty()) {
                                    Text("发消息…", color = ChatInk.copy(alpha = 0.4f), fontSize = 14.sp)
                                }
                                BasicTextField(
                                    value = draft,
                                    onValueChange = onDraft,
                                    textStyle = TextStyle(color = ChatInk, fontSize = 14.sp),
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            val active = draft.isNotBlank() && !sending
                            Box(
                                Modifier
                                    .size(46.dp)
                                    .glassClickable(enabled = active) { onSend() }
                                    .clip(CircleShape)
                                    .background(if (active) accent else Color.White.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Send,
                                    contentDescription = "发送",
                                    tint = if (active) Color.White else ChatInk.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        menuFor?.let { m ->
            val image = m.kind == "image" && m.mediaUrl.isNotBlank()
            // 已撤回的消息不弹菜单（数据刷新晚一拍时兜底）
            if (m.id !in revoked && m.kind != "revoked") {
                ChatActionMenu(
                    image = image,
                    mine = m.sender == mySender,
                    onCopy = {
                        copyText(ctx, m.body.ifBlank { m.mediaUrl })
                        menuFor = null
                    },
                    onSave = { saveImageToGallery(ctx, m.mediaUrl) },
                    onRevoke = {
                        menuFor = null
                        onRevoke(m)
                    },
                    onDismiss = { menuFor = null },
                )
            }
        }
        viewerUrl?.let { ChatImageDialog(it) { viewerUrl = null } }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    m: ServiceMessage,
    mine: Boolean,
    avatarUrl: String,
    nick: String,
    revoked: Boolean,
    onLongPress: () -> Unit,
    onOpenImage: (String) -> Unit,
) {
    // 入场：淡入 + 上移 12dp + 从 0.96 弹到 1；弹簧过冲就是「弹一下」
    val enter = remember(m.id) { Animatable(0f) }
    LaunchedEffect(m.id) {
        enter.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 440f))
    }
    val time = m.createdAt.takeIf { it.length >= 16 }?.substring(11, 16)
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val v = enter.value
                alpha = (v * 1.8f).coerceIn(0f, 1f)
                translationY = (1f - v) * 12.dp.toPx()
                val s = 0.96f + 0.04f * v
                scaleX = s
                scaleY = s
            },
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!mine) {
            RemoteAvatar(avatarUrl, nick, 30.dp)
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            AnimatedContent(
                targetState = revoked,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(200)) },
                label = "revoked",
            ) { gone ->
                if (gone) {
                    BubbleShell(mine = false) {
                        Text(
                            if (mine) "你撤回了一条消息" else "对方撤回了一条消息",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    val image = m.kind == "image" && m.mediaUrl.isNotBlank()
                    val press = Modifier.combinedClickable(
                        onClick = { if (image) onOpenImage(m.mediaUrl) },
                        onLongClick = onLongPress,
                    )
                    if (image) {
                        BubbleShell(mine = mine, modifier = press, padH = 4.dp, padV = 4.dp) {
                            ChatThumb(m.mediaUrl)
                        }
                    } else {
                        BubbleShell(mine = mine, modifier = press) {
                            Text(m.body, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }
            if (!revoked) {
                Row(
                    Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (time != null) {
                        Text(time, color = Color.White.copy(alpha = 0.35f), fontSize = 9.5.sp)
                    }
                    if (mine) {
                        if (time != null) Spacer(Modifier.width(5.dp))
                        Text(
                            if (m.read) "已读" else "未读",
                            color = if (m.read) Color.White.copy(alpha = 0.32f) else Color(0xFFFFB25E),
                            fontSize = 9.5.sp,
                            fontWeight = if (m.read) FontWeight.Normal else FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleShell(
    mine: Boolean,
    modifier: Modifier = Modifier,
    padH: Dp = 14.dp,
    padV: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (mine) 18.dp else 5.dp,
        bottomEnd = if (mine) 5.dp else 18.dp,
    )
    LiquidGlassBox(
        backdrop = null,
        modifier = modifier.widthIn(max = 268.dp),
        style = LiquidGlassStyle.Capsule,
        shape = shape,
        surfaceAlphaOverride = 0.10f,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(
                    if (mine) {
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.62f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.46f),
                            ),
                        )
                    } else {
                        Brush.linearGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.36f),
                                Color.Black.copy(alpha = 0.28f),
                            ),
                        )
                    },
                ),
        )
        Box(Modifier.padding(horizontal = padH, vertical = padV), content = content)
    }
}


/* ---------------------------------------------------------------- 头像 */

private val avatarClient = OkHttpClient()
private val avatarCache = object : LruCache<String, Bitmap>(64) {}

@Composable
private fun RemoteAvatar(url: String, nick: String, size: Dp) {
    var bmp by remember(url) {
        mutableStateOf(url.takeIf { it.isNotBlank() }?.let { avatarCache.get(it) })
    }
    LaunchedEffect(url) {
        if (url.isBlank() || bmp != null) return@LaunchedEffect
        val got = withContext(Dispatchers.IO) {
            runCatching {
                avatarClient.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    r.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                }
            }.getOrNull()
        }
        if (got != null) {
            avatarCache.put(url, got)
            bmp = got
        }
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF2FD8FF), Color(0xFF2E6BFF)))),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                nick.take(1).ifBlank { "客" },
                color = Color.White,
                fontSize = (size.value / 2.6f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
