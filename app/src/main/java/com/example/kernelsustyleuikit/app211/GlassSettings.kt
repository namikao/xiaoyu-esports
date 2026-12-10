package com.example.kernelsustyleuikit.app211

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kernelsustyleuikit.ui.component.material.SegmentedColumn
import dev.chrisbanes.haze.HazeState
import top.yukonga.miuix.kmp.blur.Backdrop

/** 半透明分段列表：容器透明，外层包液态玻璃，壁纸能透出来 */
@Composable
fun glassItemColors() = ListItemDefaults.segmentedColors().copy(
    containerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    contentColor = Color.White,
    supportingContentColor = Color.White.copy(alpha = 0.55f),
    leadingContentColor = Color.White.copy(alpha = 0.85f),
    trailingContentColor = Color.White.copy(alpha = 0.55f),
)

@Composable
fun GlassSettingsGroup(
    backdrop: Backdrop,
    title: String,
    subtitle: String? = null,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
    content: List<@Composable () -> Unit>,
) {
    val enter = rememberGlassEnter(0)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .glassEnter(enter, rise = 14.dp),
    ) {
        if (title.isNotEmpty()) {
            Text(
                title,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp),
            )
        }
        val body: @Composable () -> Unit = {
            SegmentedColumn(
                title = "",
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
        }
        // 有 haze 就模糊壁纸；没有时退回原来的 miuix backdrop
        if (hazeState != null) {
            HazeGlassBox(
                state = hazeState,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                tint = Color.White.copy(alpha = 0.11f),
            ) {
                body()
            }
        } else {
            LiquidGlassColumn(
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                style = LiquidGlassStyle.Card,
                radius = 18.dp,
                pad = 0.dp,
                surfaceAlphaOverride = 0.11f,
            ) {
                body()
            }
        }
    }
}
