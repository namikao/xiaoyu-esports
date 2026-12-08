package com.example.kernelsustyleuikit.app211

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import com.example.kernelsustyleuikit.BuildConfig
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 开机 Logo 动效：先出品牌标，再淡出接公益页。
 * 参考反水内核启动页：深色底、居中圆角 Logo、品牌行、大字标、字距拉开的副标。
 */
@Composable
fun LogoIntro(onDone: () -> Unit) {
    val bgTop = Color(0xFF0A0F1A)
    val bgBot = Color(0xFF03050A)
    val brandA = Color(0xFF2FD8FF)
    val brandB = Color(0xFF2E6BFF)

    val logoScale = remember { Animatable(0.80f) }
    val logoAlpha = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val kickerA = remember { Animatable(0f) }
    val markA = remember { Animatable(0f) }
    val subA = remember { Animatable(0f) }
    val lineF = remember { Animatable(0f) }
    val screenA = remember { Animatable(1f) }

    // 后台可换的开机图；没配就用下面画的渐变方块
    val bootBmp = remember(RemoteAssets.bootLogo) {
        RemoteAssets.bootLogo?.let { p ->
            runCatching { android.graphics.BitmapFactory.decodeFile(p)?.asImageBitmap() }.getOrNull()
        }
    }

    LaunchedEffect(Unit) {
        val t0 = System.currentTimeMillis()
        launch { logoAlpha.animateTo(1f, tween(240)) }
        logoScale.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 340f))
        launch { glow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        delay(150)
        launch { kickerA.animateTo(1f, tween(380)) }
        delay(140)
        launch { markA.animateTo(1f, tween(460)) }
        delay(160)
        launch { subA.animateTo(1f, tween(420)) }
        delay(120)
        lineF.animateTo(1f, tween(760, easing = FastOutSlowInEasing))
        delay(320)
        // 后台配的停留时长：动画跑完还差就补上，已经超过就不等
        val remain = RemoteAssets.bootDurationMs - (System.currentTimeMillis() - t0)
        if (remain > 0) delay(remain)
        screenA.animateTo(0f, tween(300))
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBot))),
        contentAlignment = Alignment.Center,
    ) {
      Box(Modifier.fillMaxSize().alpha(screenA.value), contentAlignment = Alignment.Center) {
        // 背后光晕
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.42f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(brandB.copy(alpha = 0.22f * glow.value), Color.Transparent),
                    center = c,
                    radius = size.width * (0.42f + 0.12f * glow.value),
                ),
                radius = size.width * (0.42f + 0.12f * glow.value),
                center = c,
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Logo：后台传了图就显示图，否则画默认的渐变方块
            Box(contentAlignment = Alignment.Center) {
                if (bootBmp != null) {
                    Image(
                        bitmap = bootBmp,
                        contentDescription = null,
                        contentScale = if (RemoteAssets.bootFit == "cover") ContentScale.Crop else ContentScale.Fit,
                        modifier = if (RemoteAssets.bootFit == "cover") {
                            Modifier.size(150.dp)
                        } else {
                            Modifier.widthIn(max = 240.dp).heightIn(max = 160.dp)
                        }
                            .scale(logoScale.value)
                            .alpha(logoAlpha.value)
                            .clip(RoundedCornerShape(24.dp)),
                    )
                } else {
                Box(
                    Modifier
                        .size(118.dp)
                        .scale(logoScale.value)
                        .alpha(logoAlpha.value)
                        .clip(RoundedCornerShape(30.dp))
                        .background(Brush.linearGradient(listOf(brandA, brandB)))
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.18f), Color.Transparent)
                                )
                            )
                    )
                    Text(
                        "211",
                        color = Color.White,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                }
            }

            // 品牌行：小雨电竞 × 官方客户端（后台可关）
            if (RemoteAssets.bootShowText) {
            Spacer(Modifier.height(26.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.alpha(kickerA.value),
            ) {
                Text("小雨电竞", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text("×", color = Color.White.copy(alpha = 0.45f), fontSize = 15.sp)
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("官方客户端", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            }

            Spacer(Modifier.height(22.dp))

            // 大字标
            Text(
                "ESPORTS",
                color = Color.White,
                fontSize = 42.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp,
                modifier = Modifier.alpha(markA.value).scale(0.96f + 0.04f * markA.value),
            )

            Spacer(Modifier.height(10.dp))

            Text(
                "KAIHEI  LOBBY  /  ${BuildConfig.VERSION_NAME}",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.sp,
                letterSpacing = 3.2.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(subA.value),
            )
        }

        // 底部进度线
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 86.dp)
                .width(132.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(lineF.value)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(brandA, brandB)))
            )
        }

        Text(
            "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            color = Color.White.copy(alpha = 0.32f),
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp),
        )
    }
    }
}
