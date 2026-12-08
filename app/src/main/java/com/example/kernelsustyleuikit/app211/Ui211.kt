package com.example.kernelsustyleuikit.app211

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.kernelsustyleuikit.R
import top.yukonga.miuix.kmp.blur.Backdrop

/* 沿用 KernelSU 模板的卡片与配色：低饱和 tonal 卡 + 大圆角，无自绘玻璃。 */

val GlassFill: Color
    @Composable @ReadOnlyComposable get() = Surface0
val GlassFillSoft: Color
    @Composable @ReadOnlyComposable get() = Surface0
val GlassStroke: Color
    @Composable @ReadOnlyComposable get() = Stroke
val GlassHi: Color
    @Composable @ReadOnlyComposable get() = Cyan.copy(alpha = 0.14f)

/** 模板风格的 tonal 卡片 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
    pad: Dp = 16.dp,
    elevated: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(radius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
        ),
    ) {
        Column(Modifier.padding(pad), content = content)
    }
}

@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    radius: Dp = 20.dp,
    elevated: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(radius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp),
        ),
    ) {
        Box(content = content)
    }
}

@Composable
fun Modifier.liquidGlass(radius: Dp = 20.dp, elevated: Boolean = true): Modifier =
    this.then(
        Modifier.background(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(radius),
        )
    )

/**
 * 反水内核壁纸：
 * - 有自定义路径 → 显示图片壁纸（不叠黑罩）
 * - 否则竖屏 bg_iphone / 平板横屏 bg_ipad，并叠 35% 黑罩
 */
@Composable
fun Wallpaper(modifier: Modifier = Modifier) {
    val cfg = LocalConfiguration.current
    val isTabletOrLandscape = cfg.smallestScreenWidthDp >= 600 ||
        cfg.orientation != android.content.res.Configuration.ORIENTATION_PORTRAIT
    val resId = if (isTabletOrLandscape) R.drawable.fanshui_bg_ipad else R.drawable.fanshui_bg_iphone
    val customPath = WallpaperStore.path
    val rev = WallpaperStore.revision
    val customBmp = remember(customPath, rev) {
        customPath?.let { p ->
            runCatching {
                android.graphics.BitmapFactory.decodeFile(p)?.asImageBitmap()
            }.getOrNull()
        }
    }
    // 后台配的默认背景（跟方向走），没配再用内置图
    val remotePath = if (isTabletOrLandscape) RemoteAssets.bgTablet else RemoteAssets.bgPortrait
    val remoteBmp = remember(remotePath) {
        remotePath?.let { p ->
            runCatching { android.graphics.BitmapFactory.decodeFile(p)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(modifier.fillMaxSize()) {
        if (customBmp != null) {
            Image(
                bitmap = customBmp,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else if (remoteBmp != null) {
            Image(
                bitmap = remoteBmp,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            // 和内置默认壁纸一样叠 35% 黑罩，保证白字可读
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        } else {
            Image(
                painter = painterResource(resId),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            // 仅默认壁纸叠黑罩（反水 y42）
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        }
    }
}

/** 玻璃面板：半透明渐变 + 顶部高光 + 细描边，叠在页面底色上 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    pad: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(
                Brush.verticalGradient(
                    listOf(
                        cs.surfaceContainerHigh.copy(alpha = 0.95f),
                        cs.surfaceContainerLow.copy(alpha = 0.88f),
                    )
                )
            )
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.75f), RoundedCornerShape(radius))
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, cs.onSurface.copy(alpha = 0.22f), Color.Transparent)
                    )
                )
        )
        Column(Modifier.padding(pad), content = content)
    }
}

/* 与底栏同款的液态玻璃面板：Kyant0 lens + miuix drawBackdrop + BloomStroke 高光 */
@Composable
fun LiquidPanel(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    pad: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    LiquidGlassColumn(
        backdrop = backdrop,
        modifier = modifier,
        style = LiquidGlassStyle.Panel,
        radius = radius,
        pad = pad,
        content = content,
    )
}

/** 公告等面板：同 LiquidGlass Panel 配方 */
@Composable
fun FanshuiPanel(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    radius: Dp = 21.dp,
    pad: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    LiquidGlassColumn(
        backdrop = backdrop,
        modifier = modifier,
        style = LiquidGlassStyle.Panel,
        radius = radius,
        pad = pad,
        content = content,
    )
}

/** 反水公告图标底：42dp、圆角 16、白渐变霜面 + 描边 */
@Composable
fun AnnounceIconChip(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)),
                ),
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.08f)),
                ),
                shape,
            ),
        contentAlignment = androidx.compose.ui.Alignment.Center,
        content = content,
    )
}
