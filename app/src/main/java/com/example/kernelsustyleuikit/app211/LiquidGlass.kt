package com.example.kernelsustyleuikit.app211

/**
 * Start / 设置 / 公告等共用液态玻璃。
 * Kyant0/AndroidLiquidGlass（Lens.kt）+ miuix-blur drawBackdrop。
 * 表面刻意压低透明度，避免挡住自定义壁纸。
 */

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

val LiquidGlassHighlight: Highlight = Highlight(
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

enum class LiquidGlassStyle {
    Panel,
    Card,
    Capsule,
}

@Composable
fun LiquidGlassBox(
    backdrop: Backdrop,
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

    Box(
        modifier
            .drawBackdrop(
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
                onDrawSurface = { drawRect(surfaceBase.copy(alpha = alpha)) },
            )
            .clip(glassShape),
        content = content,
    )
}

@Composable
fun LiquidGlassColumn(
    backdrop: Backdrop,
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
