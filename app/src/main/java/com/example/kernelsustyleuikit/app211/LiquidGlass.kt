package com.example.kernelsustyleuikit.app211

/**
 * Start / 设置 / 公告等共用液态玻璃。
 * Kyant0/AndroidLiquidGlass（Lens.kt）+ miuix-blur drawBackdrop。
 * 表面刻意压低透明度，避免挡住自定义壁纸。
 */

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.kernelsustyleuikit.ui.component.liquid.lens
import com.example.kernelsustyleuikit.ui.component.liquid.vibrancy
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.highlight.BloomStroke
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.highlight.LightPosition
import top.yukonga.miuix.kmp.blur.highlight.LightSource

// lazy：Highlight/BloomStroke 里引用 RenderEffect，老系统上别在类初始化时就碰
val LiquidGlassHighlight: Highlight by lazy {
    Highlight(
        width = 1.dp,
        alpha = 1f,
        style = BloomStroke(
            color = Color.White.copy(alpha = 0.16f),
            innerBlurRadius = 2.dp,
            primaryLight = LightSource(
                position = LightPosition(0.5f, -0.3f, -0.05f),
                color = Color.White,
                intensity = 1f,
            ),
            secondaryLight = LightSource(
                position = LightPosition(0.5f, 0.8f, -0.5f),
                color = Color.White,
                intensity = 0.4f,
            ),
            dualPeak = true,
        ),
    )
}

enum class LiquidGlassStyle {
    Panel,
    Card,
    Capsule,
}

/**
 * miuix 的 drawBackdrop 走 RenderEffect，只有 API 31+ 画得出来。
 * 低版本退回半透明底（`backdrop == null` 那条分支），别让玻璃面直接崩。
 */
internal val liquidGlassBlurSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun LiquidGlassBox(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    style: LiquidGlassStyle = LiquidGlassStyle.Card,
    radius: Dp = when (style) {
        LiquidGlassStyle.Panel -> 26.dp
        LiquidGlassStyle.Card -> 18.dp
        LiquidGlassStyle.Capsule -> 16.dp
    },
    /** 自定义外形（比如只圆下角的顶部横幅）；null 用 radius 四角圆 */
    shape: Shape? = null,
    /** 额外压低/抬高表面透明度，默认用 style 配方 */
    surfaceAlphaOverride: Float? = null,
    /** 顶部镜面高光 + 底部反光；关掉只剩模糊本体 */
    sheen: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val glassShape = shape ?: RoundedCornerShape(radius)
    // 半透明白叠色，透出壁纸；别用实色 surfaceContainer
    val surfaceBase = Color.White
    val (blurDp, lensH, lensA, surfaceAlpha, highlightAlpha) = when (style) {
        LiquidGlassStyle.Panel -> GlassParams(10.dp, 26.dp, 32.dp, 0.10f, 0.65f)
        LiquidGlassStyle.Card -> GlassParams(8.dp, 20.dp, 26.dp, 0.12f, 0.72f)
        LiquidGlassStyle.Capsule -> GlassParams(6.dp, 16.dp, 22.dp, 0.10f, 0.78f)
    }
    val alpha = surfaceAlphaOverride ?: surfaceAlpha
    val highlight = remember { LiquidGlassHighlight }

    // backdrop 为 null 时不采样（弹窗背后没有独立背景层），退化成半透明白霜面
    val glass = if (backdrop != null && liquidGlassBlurSupported) {
        modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { glassShape },
            effects = {
                vibrancy()
                blur(blurDp.toPx(), blurDp.toPx())
                lens(
                    refractionHeight = lensH.toPx(),
                    refractionAmount = lensA.toPx(),
                    depthEffect = style != LiquidGlassStyle.Capsule,
                    chromaticAberration = if (style == LiquidGlassStyle.Panel) 0.12f else 0f,
                )
            },
            highlight = { highlight.copy(alpha = highlightAlpha) },
            onDrawSurface = {
                drawRect(surfaceBase.copy(alpha = alpha))
                // 镜面高光画在表面层（内容之前），不会盖住文字
                if (sheen) {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.16f * highlightAlpha),
                            0.30f to Color.White.copy(alpha = 0.03f * highlightAlpha),
                            0.62f to Color.Transparent,
                            1f to Color.White.copy(alpha = 0.05f * highlightAlpha),
                        ),
                    )
                }
            },
        )
    } else {
        modifier
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = (alpha + 0.07f).coerceAtMost(0.9f)),
                        Color.White.copy(alpha = alpha * 0.82f),
                    ),
                ),
                glassShape,
            )
            // 没有模糊时靠细描边 + 顶部高光保持玻璃感
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f)),
                ),
                glassShape,
            )
    }

    Box(
        glass.clip(glassShape),
        content = content,
    )
}

@Composable
fun LiquidGlassColumn(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    style: LiquidGlassStyle = LiquidGlassStyle.Card,
    radius: Dp = when (style) {
        LiquidGlassStyle.Panel -> 26.dp
        LiquidGlassStyle.Card -> 18.dp
        LiquidGlassStyle.Capsule -> 16.dp
    },
    pad: Dp = 0.dp,
    surfaceAlphaOverride: Float? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    LiquidGlassBox(
        backdrop = backdrop,
        modifier = modifier,
        style = style,
        radius = radius,
        surfaceAlphaOverride = surfaceAlphaOverride,
    ) {
        Column(Modifier.padding(pad), content = content)
    }
}

private data class GlassParams(
    val blur: Dp,
    val lensHeight: Dp,
    val lensAmount: Dp,
    val surfaceAlpha: Float,
    val highlightAlpha: Float,
)

/**
 * 带入场 + 按压缩放的玻璃卡，页面里的卡片统一走这个。
 * [index] 用来做 30~40ms 的列表 stagger（前 8 项生效）。
 */
@Composable
fun LiquidGlassCard(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    index: Int = 0,
    style: LiquidGlassStyle = LiquidGlassStyle.Card,
    radius: Dp = when (style) {
        LiquidGlassStyle.Panel -> 26.dp
        LiquidGlassStyle.Card -> 18.dp
        LiquidGlassStyle.Capsule -> 16.dp
    },
    surfaceAlphaOverride: Float? = null,
    /** 列表 item 用 false：只做半透明 + 高光 + 描边，不给每个 item 单独开 blur */
    blur: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val enter = rememberGlassEnter(index)
    val click = onClick
    val clickMod = if (click != null) Modifier.glassClickable { click() } else Modifier
    LiquidGlassBox(
        backdrop = if (blur) backdrop else null,
        modifier = modifier.glassEnter(enter).then(clickMod),
        style = style,
        radius = radius,
        surfaceAlphaOverride = surfaceAlphaOverride,
        content = content,
    )
}
