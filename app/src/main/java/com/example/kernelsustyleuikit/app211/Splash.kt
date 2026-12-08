package com.example.kernelsustyleuikit.app211

import android.net.Uri
import android.widget.VideoView
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.kernelsustyleuikit.R
import kotlinx.coroutines.delay

private data class WelfareStat(val value: Int, val unit: String, val label: String)

private data class WelfarePage(
    val badge: String,
    val kicker: String,
    val kickerSub: String,
    val tag: String,
    val headline: String,
    val sub: String,
    val body: String,
    val punch: String,
    val foot: String,
    val stats: List<WelfareStat> = emptyList(),
    @DrawableRes val art: Int = 0,
    val video: Boolean = false,
)

private val PAGES = listOf(
    WelfarePage(
        badge = "守", kicker = "公益影像", kickerSub = "反诈篇 · 守护你我", tag = "守护你我",
        headline = "别让血汗钱\n流进骗子的口袋",
        sub = "他叫你「家人」，盯的却是你的钱包。",
        body = "你多想一秒，骗子就少一次机会。\n96110 来电，请一定接听。",
        punch = "不轻信 · 不透露 · 不转账",
        foot = "全民反诈 · 你我同行",
        art = R.drawable.gy_fan_zha,
    ),
    WelfarePage(
        badge = "爱", kicker = "公益影像", kickerSub = "FAMILY Ⅰ 亲情篇", tag = "让爱团圆",
        headline = "关爱儿童\n我们共同的责任",
        sub = "寻亲帮助全部免费，不收任何费用。",
        body = "宝贝回家不会以任何理由向家属收取费用。\n看到走失线索，请拨打 110。",
        punch = "家寻宝贝 · 宝贝寻家",
        foot = "一份善意，一点改变。",
        stats = listOf(
            WelfareStat(17518, "个", "家庭已团圆"),
            WelfareStat(408094, "名", "志愿者在行动"),
        ),
        art = R.drawable.gy_xun_qin,
    ),
    WelfarePage(
        badge = "善", kicker = "让善意发生", kickerSub = "公益宣传 · 健康上网", tag = "向光而行",
        headline = "你有多久，\n没抬头看看天空了",
        sub = "屏幕里的世界很大，屏幕外的世界更真实。",
        body = "适度游戏益脑，沉迷网络伤身。\n把今天的一小时，留给真实的人。",
        punch = "健康上网 · 从心开始",
        foot = "一份善意，一点改变。",
        art = R.drawable.gy_huan_bao,
    ),
    WelfarePage(
        badge = "安", kicker = "公益影像", kickerSub = "消防篇 · 防患未然", tag = "生命通道",
        headline = "一根烟头\n能烧掉一个家",
        sub = "楼道不堆物，电动车不进楼。",
        body = "火灾里最要命的是烟，不是火。\n发现火情先逃生，再拨 119。",
        punch = "消防安全 · 人人有责",
        foot = "一份善意，一点改变。",
        art = R.drawable.gy_xiao_fang,
    ),
    WelfarePage(
        badge = "孝", kicker = "公益影像", kickerSub = "陪伴篇 · 常回家看看", tag = "常回家看看",
        headline = "他们等的不是礼物\n是你这个人",
        sub = "一通电话、一次陪伴，比什么都暖。",
        body = "老人最怕的不是穷，是没人说话。\n今天给家里打个电话吧。",
        punch = "敬老爱老 · 从今天开始",
        foot = "一份善意，一点改变。",
        art = R.drawable.gy_jing_lao,
    ),
    WelfarePage(
        badge = "影", kicker = "公益短片", kickerSub = "FAMILY Ⅰ 亲情篇", tag = "一部关于爱与成长的短片",
        headline = "爱的表达式",
        sub = "从被爱，到学会去爱。",
        body = "小时候，爸爸是家里的顶梁柱。\n长大后，才懂他也是被人疼着的。",
        punch = "有爱就有责任",
        foot = "把爱，表达在每一天。",
        video = true,
    ),
)

private const val HOLD_MS = 7000
private const val REVEAL_STEP_MS = 210L

/** 公益开机页：每次随机一条（图片或短片），图片 5 秒后自动进主页，短片等用户看完或点跳过。 */
@Composable
fun PublicWelfareSplash(onDone: () -> Unit) {
    var index by remember { mutableIntStateOf(PAGES.indices.random()) }
    var reveal by remember { mutableIntStateOf(0) }
    var leftMs by remember { mutableIntStateOf(HOLD_MS) }
    val page = PAGES[index]

    val ctx = LocalContext.current
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var videoDur by remember { mutableIntStateOf(40_300) }
    var videoPos by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var tagShown by remember(index) { mutableStateOf(true) }

    // 小标签：显示 2 秒后收起
    LaunchedEffect(index) {
        tagShown = true
        delay(2000)
        tagShown = false
    }
    val pillA by animateFloatAsState(
        targetValue = if (tagShown) 1f else 0f,
        animationSpec = tween(if (tagShown) 220 else 300),
        label = "pillA",
    )

    LaunchedEffect(index) {
        reveal = 0
        while (reveal < 9) {
            delay(REVEAL_STEP_MS)
            reveal += 1
        }
    }

    // 图片页：5 秒倒计时后自动进主页
    LaunchedEffect(index) {
        if (page.video) return@LaunchedEffect
        val start = System.currentTimeMillis()
        leftMs = HOLD_MS
        while (true) {
            val spent = (System.currentTimeMillis() - start).toInt()
            leftMs = (HOLD_MS - spent).coerceAtLeast(0)
            if (leftMs <= 0) break
            delay(120)
        }
        onDone()
    }

    // 短片页：跟着播放进度走，播完自动进主页
    LaunchedEffect(page.video) {
        if (!page.video) return@LaunchedEffect
        while (!finished) {
            videoView?.let { vv ->
                if (vv.duration > 0) videoDur = vv.duration
                videoPos = vv.currentPosition
            }
            delay(180)
        }
    }

    val exit = { if (!finished) { finished = true; videoView?.stopPlayback(); onDone() } }

    Box(Modifier.fillMaxSize().background(BgGradient)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // 顶部：徽标 + 栏目 + 跳过（图片页带居中数字倒计时，短片页只有「跳过」）
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x262FD8FF))
                        .border(1.dp, Cyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) { Text(page.badge, color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(page.kicker, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(page.kickerSub, color = TextSub, fontSize = 11.sp, letterSpacing = 0.6.sp)
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(PillBg)
                        .border(1.dp, PillBorder, RoundedCornerShape(20.dp))
                        .clickable { exit() }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("跳过", color = TextMain.copy(alpha = 0.92f), fontSize = 13.sp)
                    if (!page.video) {
                        Spacer(Modifier.width(7.dp))
                        Box(
                            Modifier
                                .size(19.dp)
                                .clip(CircleShape)
                                .border(1.dp, Color(0x3DFFFFFF), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${(leftMs / 1000) + 1}",
                                color = TextMain.copy(alpha = 0.85f),
                                fontSize = 11.5.sp,
                                lineHeight = 12.sp,
                            )
                        }
                    }
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(top = 8.dp),
            ) {
                Reveal(reveal, 1) {
                    Text(page.headline, color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp)
                }
                Spacer(Modifier.height(8.dp))
                Reveal(reveal, 2) { Text(page.sub, color = TextSub, fontSize = 14.sp, lineHeight = 22.sp) }
                Spacer(Modifier.height(14.dp))

                Reveal(reveal, 3) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF060A12))
                    ) {
                        if (page.video) {
                            AndroidView(
                                factory = { c ->
                                    VideoView(c).apply {
                                        setVideoURI(Uri.parse("android.resource://${c.packageName}/${R.raw.gy_video}"))
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = false
                                            mp.setVolume(0f, 0f)
                                            videoDur = mp.duration
                                            start()
                                        }
                                        setOnCompletionListener {
                                            videoView = this
                                            if (!finished) { finished = true; onDone() }
                                        }
                                        videoView = this
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Image(painterResource(page.art), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Box(
                            Modifier
                                .align(Alignment.TopEnd).padding(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (page.video) Color(0xB32E6BFF) else Color(0xB3E8452C))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) { Text(if (page.video) "公益短片" else "公益广告", color = Color.White, fontSize = 8.5.sp) }
                        Row(
                            Modifier
                                .align(Alignment.BottomStart).padding(10.dp)
                                .alpha(pillA)
                                .graphicsLayer {
                                    scaleX = 0.35f + 0.65f * pillA
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xB30A101B))
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(5.dp).clip(CircleShape).background(Cyan.copy(alpha = 0.85f)))
                            Spacer(Modifier.width(6.dp))
                            Text(page.tag, color = Color(0xE6EFF4FF), fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Reveal(reveal, 4) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Surface1)
                            .border(1.dp, Stroke.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 17.dp, vertical = 15.dp),
                    ) {
                        Reveal(reveal, 5) {
                            Text(page.body, color = TextMain.copy(alpha = 0.92f), fontSize = 14.sp, lineHeight = 23.sp)
                        }
                        if (page.stats.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Reveal(reveal, 6) {
                                Row(Modifier.fillMaxWidth()) {
                                    page.stats.forEach { st ->
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.Bottom) {
                                                CountUp(st.value, active = reveal > 6)
                                                Text(
                                                    " ${st.unit}",
                                                    color = Cyan,
                                                    fontSize = 13.sp,
                                                    modifier = Modifier.padding(bottom = 3.dp),
                                                )
                                            }
                                            Text(st.label, color = TextSub, fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Stroke.copy(alpha = 0.6f)))
                        Spacer(Modifier.height(10.dp))
                        Reveal(reveal, 7) {
                            Text(page.punch, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(3.dp))
                        Reveal(reveal, 8) { Text(page.foot, color = TextSub, fontSize = 12.sp) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            // 底部：图片页＝左文案 + 右下小倒计时条；短片页＝整条进度 + 时间
            if (page.video) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .padding(top = 4.dp, bottom = 10.dp)
                        .navigationBarsPadding()
                ) {
                    Box(Modifier.fillMaxWidth().height(2.5.dp).clip(RoundedCornerShape(2.dp)).background(TrackBg)) {
                        Box(
                            Modifier
                                .fillMaxWidth((videoPos.toFloat() / videoDur).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(Cyan, Blue)))
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(page.foot, color = TextSub, fontSize = 11.5.sp)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${fmt(videoPos)} / ${fmt(videoDur)}",
                            color = TextSub,
                            fontSize = 11.5.sp,
                        )
                    }
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .padding(top = 6.dp, bottom = 10.dp)
                        .navigationBarsPadding(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(page.foot, color = TextSub, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.width(84.dp).height(2.dp).clip(RoundedCornerShape(2.dp)).background(TrackBg)) {
                        Box(
                            Modifier
                                .fillMaxWidth((leftMs.toFloat() / HOLD_MS).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(Cyan, Blue)))
                        )
                    }
                }
            }
        }
    }
}

private fun fmt(ms: Int): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "00:" + if (s < 10) "0$s" else "$s"
}

@Composable
private fun CountUp(target: Int, active: Boolean) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(active, target) {
        if (active) {
            anim.snapTo(maxOf(0, target / 6).toFloat())
            anim.animateTo(target.toFloat(), animationSpec = tween(1500))
        }
    }
    Text(
        formatInt(anim.value.toInt()),
        color = Cyan,
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
    )
}

private fun formatInt(v: Int): String {
    val s = v.toString()
    if (s.length <= 3) return s
    val sb = StringBuilder()
    for ((i, ch) in s.withIndex()) {
        if (i > 0 && (s.length - i) % 3 == 0) sb.append(',')
        sb.append(ch)
    }
    return sb.toString()
}

@Composable
private fun Reveal(step: Int, at: Int, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(if (step > at) 1f else 0f, animationSpec = tween(420), label = "rv$at")
    val shift by animateFloatAsState(if (step > at) 0f else 16f, animationSpec = tween(420), label = "rs$at")
    Box(Modifier.graphicsLayer { this.alpha = alpha; translationY = shift }) { content() }
}
