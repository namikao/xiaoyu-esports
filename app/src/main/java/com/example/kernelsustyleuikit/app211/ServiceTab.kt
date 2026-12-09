package com.example.kernelsustyleuikit.app211

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RectangleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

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

private val AccentBlue = Color(0xFF1D9BF0)
private val UnreadRed = Color(0xFFFF3B5C)
private val BubbleIn = Color(0xFF2F3336)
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

/** 整屏聊天浮层：盖住状态栏和底栏 */
@Composable
fun ServiceChatOverlay(target: ServiceTarget, token: String, onClose: () -> Unit) {
    BackHandler { onClose() }
    when (target) {
        is ServiceTarget.WithAgent -> UserChat(target.agent, token, onClose)
        is ServiceTarget.WithThread -> AgentChat(target.thread, token, onClose)
    }
}

private fun List<ServiceMessage>.withReadUpto(mySender: String, upto: Int): List<ServiceMessage> {
    if (upto <= 0) return this
    return map { m ->
        if (m.sender == mySender && m.id <= upto && !m.read) m.copy(read = true) else m
    }
}

@Composable
private fun UserChat(agent: ServiceAgent, token: String, onBack: () -> Unit) {
    var messages by remember(agent.id) { mutableStateOf<List<ServiceMessage>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(agent.id) {
        runCatching { Api.serviceChat(token, agent.id, 0) }
            .onSuccess {
                messages = it.items.withReadUpto("user", it.readUpto)
                ServiceUnread.markRead()
            }
            .onFailure { err = it.message }
        while (true) {
            delay(1200)
            val after = messages.lastOrNull()?.id ?: 0
            runCatching { Api.serviceChat(token, agent.id, after) }
                .onSuccess {
                    if (it.items.isNotEmpty()) {
                        messages = (messages + it.items).withReadUpto("user", it.readUpto)
                    } else {
                        messages = messages.withReadUpto("user", it.readUpto)
                    }
                }
        }
    }

    fun send() {
        val body = draft.trim()
        if (body.isEmpty() || sending) return
        sending = true
        scope.launch {
            runCatching { Api.serviceSend(token, agent.id, body) }
                .onSuccess {
                    draft = ""
                    runCatching { Api.serviceChat(token, agent.id, messages.lastOrNull()?.id ?: 0) }
                        .onSuccess { messages = (messages + it.items).withReadUpto("user", it.readUpto) }
                }
                .onFailure { err = it.message }
            sending = false
        }
    }

    ChatScaffold(
        url = agent.avatar,
        title = agent.nick,
        sub = if (agent.online) "在线" else "离线，留言也会看到",
        messages = messages,
        mySender = "user",
        draft = draft,
        sending = sending,
        err = err,
        onDraft = { draft = it },
        onBack = onBack,
        onSend = { send() },
    )
}

@Composable
private fun AgentChat(thread: ServiceThread, token: String, onBack: () -> Unit) {
    var messages by remember(thread.threadId) { mutableStateOf<List<ServiceMessage>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(thread.threadId) {
        runCatching { Api.serviceInboxMessages(token, thread.threadId, 0) }
            .onSuccess {
                messages = it.items.withReadUpto("agent", it.readUpto)
                ServiceUnread.markRead()
            }
            .onFailure { err = it.message }
        while (true) {
            delay(1200)
            val after = messages.lastOrNull()?.id ?: 0
            runCatching { Api.serviceInboxMessages(token, thread.threadId, after) }
                .onSuccess {
                    if (it.items.isNotEmpty()) {
                        messages = (messages + it.items).withReadUpto("agent", it.readUpto)
                    } else {
                        messages = messages.withReadUpto("agent", it.readUpto)
                    }
                }
        }
    }

    fun send() {
        val body = draft.trim()
        if (body.isEmpty() || sending) return
        sending = true
        scope.launch {
            runCatching { Api.serviceReply(token, thread.threadId, body) }
                .onSuccess {
                    draft = ""
                    runCatching { Api.serviceInboxMessages(token, thread.threadId, messages.lastOrNull()?.id ?: 0) }
                        .onSuccess { messages = (messages + it.items).withReadUpto("agent", it.readUpto) }
                }
                .onFailure { err = it.message }
            sending = false
        }
    }

    ChatScaffold(
        url = thread.avatar,
        title = thread.nick,
        sub = "发消息给你",
        messages = messages,
        mySender = "agent",
        draft = draft,
        sending = sending,
        err = err,
        onDraft = { draft = it },
        onBack = onBack,
        onSend = { send() },
    )
}

@Composable
private fun ChatScaffold(
    url: String,
    title: String,
    sub: String,
    messages: List<ServiceMessage>,
    mySender: String,
    draft: String,
    sending: Boolean,
    err: String?,
    onDraft: (String) -> Unit,
    onBack: () -> Unit,
    onSend: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    val bgPath = RemoteAssets.chatBg
    val bgBmp = remember(bgPath) {
        bgPath?.let { p ->
            runCatching { BitmapFactory.decodeFile(p) }.getOrNull()
        }
    }

    // 聊天背景单独一层给顶栏/输入栏玻璃采样
    val bd = rememberLayerBackdrop {
        drawRect(Color(0xFF0A0D11))
        drawContent()
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(bd)) {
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
                RemoteAvatar(url, title, 38.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = ChatInk, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sub, color = ChatInk.copy(alpha = 0.5f), fontSize = 11.sp, maxLines = 1)
                }
            }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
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
                items(messages, key = { it.id }) { m ->
                    Bubble(m, mine = m.sender == mySender, avatarUrl = url, nick = title)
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

            LiquidGlassBox(
                backdrop = bd,
                modifier = Modifier.fillMaxWidth(),
                shape = RectangleShape,
                surfaceAlphaOverride = 0.08f,
                sheen = false,
            ) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.26f)))
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF16181C))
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
                Box(
                    Modifier
                        .size(46.dp)
                        .glassClickable(enabled = draft.isNotBlank() && !sending) { onSend() }
                        .clip(CircleShape)
                        .background(if (draft.isBlank() || sending) Color(0xFF2A2E33) else AccentBlue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Send,
                        contentDescription = "发送",
                        tint = if (draft.isBlank() || sending) ChatInk.copy(alpha = 0.35f) else Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun Bubble(m: ServiceMessage, mine: Boolean, avatarUrl: String, nick: String) {
    val time = m.createdAt.takeIf { it.length >= 16 }?.substring(11, 16)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!mine) {
            RemoteAvatar(avatarUrl, nick, 30.dp)
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            Box(
                Modifier
                    .widthIn(max = 268.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (mine) 18.dp else 4.dp,
                            bottomEnd = if (mine) 4.dp else 18.dp,
                        )
                    )
                    .background(if (mine) AccentBlue else BubbleIn)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(m.body, color = if (mine) Color.White else ChatInk, fontSize = 14.sp, lineHeight = 20.sp)
            }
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
