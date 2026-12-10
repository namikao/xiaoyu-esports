package com.example.kernelsustyleuikit.app211

/**
 * haze（dev.chrisbanes.haze）版毛玻璃：真实采样背景层做高斯模糊，
 * 比手绘 [LiquidGlassBox] 的 lens 折射更接近系统级液体玻璃。
 * 首页先用；其它页面仍走 LiquidGlass。
 */

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

@Composable
fun rememberHazeState(): HazeState = dev.chrisbanes.haze.rememberHazeState()

/**
 * 玻璃卡：模糊 [state] 里登记的背景源，叠 [tint] 薄膜 + 1dp 白描边 + 顶部高光。
 * 高光画在内容之下，不压文字。
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun HazeGlassBox(
    state: HazeState,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = Color.White.copy(alpha = 0.06f),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        // clip 在 hazeEffect 之前：先裁圆角，模糊面才不会露出直角
        modifier
            .clip(shape)
            .hazeEffect(state, style = HazeMaterials.ultraThin(tint)) {
                // ultraThin 会把 tint 抬到 0.35/0.55，这里按传入 alpha 压回去，壁纸才透得出来
                tints = listOf(HazeTint(tint))
            }
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
    ) {
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.14f),
                    0.34f to Color.White.copy(alpha = 0.02f),
                    1f to Color.Transparent,
                ),
            ),
        )
        content()
    }
}
