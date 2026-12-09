package com.example.kernelsustyleuikit.app211

/**
 * 玻璃动效工具：入场 stagger、按压缩放、系统「减少动画」判断。
 * 只用 Compose 内置动画，不引依赖。
 */

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** 系统动画时长缩放为 0（开发者选项「移除动画」）时，跳过所有入场/弹性动画。 */
@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        runCatching {
            Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE)
        }.getOrDefault(1f) <= 0f
    }
}

/** 平板/横屏：宽度 >= 600dp 的屏幕，用来给内容限宽，免得卡片被拉成长条。 */
@Composable
fun rememberWideScreen(): Boolean {
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    return cfg.smallestScreenWidthDp >= 600 || cfg.screenWidthDp >= 840
}

/**
 * 列表/页面入场进度 0..1：fade + 上移 20dp + 缩到 0.96。
 * 只给前 [maxStagger] 项加延迟，后面的立即出现，避免快速滚动时整屏闪。
 * 返回 State，只在绘制阶段读取，动画期间不触发重组。
 */
@Composable
fun rememberGlassEnter(index: Int = 0, step: Long = 38L, maxStagger: Int = 8): State<Float> {
    val reduce = rememberReduceMotion()
    val startIndex by rememberUpdatedState(index)
    val animate = index in 0 until maxStagger
    val p = remember { Animatable(if (reduce || !animate) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduce || !animate) {
            p.snapTo(1f)
            return@LaunchedEffect
        }
        delay(startIndex * step)
        p.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
    }
    // 包成 State，只在绘制阶段读 value，动画期间不触发重组
    return remember(p) {
        object : State<Float> {
            override val value: Float get() = p.value
        }
    }
}

/** 把入场进度画成位移/缩放/透明度；读值在绘制阶段，不触发重组。 */
fun Modifier.glassEnter(p: State<Float>, rise: Dp = 20.dp): Modifier = this.graphicsLayer {
    val v = p.value.coerceIn(0f, 1f)
    alpha = v
    val s = 0.96f + 0.04f * v
    scaleX = s
    scaleY = s
    translationY = (1f - v) * rise.toPx()
}

/**
 * 玻璃弹层入场：scale 0.92 + fade，spring 阻尼 0.8。
 * 用法：`Modifier.glassPop(visible)`，visible 一开始传 false 再置 true 即可播放入场。
 */
@Composable
fun glassPopProgress(visible: Boolean): Float {
    val reduce = rememberReduceMotion()
    val v by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "glassPop",
    )
    return if (reduce) (if (visible) 1f else 0f) else v
}

/** 弹层用：0.92 → 1 缩放 + 淡入；退出反向。 */
fun Modifier.glassPop(p: Float): Modifier = this.graphicsLayer {
    val v = p.coerceIn(0f, 1f)
    alpha = v
    val s = 0.92f + 0.08f * v
    scaleX = s
    scaleY = s
}

/**
 * 可点击 + 按压缩到 0.96 回弹的 modifier（替代裸 [Modifier.clickable]）。
 * 用缩放代替 ripple，避免在已 clip 的圆角按钮上画出方块水波。
 */
@Composable
fun Modifier.glassClickable(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val reduce = rememberReduceMotion()
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed && enabled && !reduce) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "glassPress",
    )
    return this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .clickable(
            interactionSource = src,
            // 用缩放反馈代替 ripple：调用点通常已 clip，ripple 会画成方块
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}
