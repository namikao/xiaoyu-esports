package com.example.kernelsustyleuikit.app211

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kernelsustyleuikit.BuildConfig
import top.yukonga.miuix.kmp.blur.Backdrop
import java.io.File

/**
 * App 内置更新：启动时比对 /api/v1/version，下载 APK 交给系统安装器。
 * 强制更新（force=1）不给跳过，关浮层就退出 App。
 */
object AppUpdate {
    private const val SP = "app211_update"
    private const val KEY_SKIP = "skip_code"

    fun skip(ctx: Context, code: Int) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().putInt(KEY_SKIP, code).apply()
    }

    private fun skipped(ctx: Context): Int =
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).getInt(KEY_SKIP, 0)

    /** 只有服务器版本比本机新、且（非强制时）没被用户跳过，才返回更新信息。 */
    suspend fun check(ctx: Context): AppVersion? {
        val v = runCatching { Api.appVersion() }.getOrNull() ?: return null
        if (v.code <= BuildConfig.VERSION_CODE) return null
        if (!v.force && v.code <= skipped(ctx)) return null
        return v
    }

    suspend fun download(ctx: Context, v: AppVersion): File {
        val dir = File(ctx.cacheDir, "update").also { it.mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val apk = File(dir, "xiaoyu_${v.code}.apk")
        Api.downloadApk(apk, v.url)
        return apk
    }

    fun exit(ctx: Context) {
        (ctx as? Activity)?.finishAffinity()
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

private val AccentA = Color(0xFF2FD8FF)
private val AccentB = Color(0xFF2E6BFF)
private val InkDeep = Color(0xFF06101F)
private val accentBrush = Brush.linearGradient(listOf(AccentA, AccentB))
private val frostBrush = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f)),
)
private val frostStroke = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.10f)),
)

/** 霜面图标底，同公告卡 */
@Composable
private fun GlassIconChip(size: Int, iconSize: Int, tint: Color = Color.White) {
    val shape = RoundedCornerShape((size / 3).dp)
    Box(
        Modifier
            .size(size.dp)
            .clip(shape)
            .background(frostBrush)
            .border(1.dp, frostStroke, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Download,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize.dp),
        )
    }
}

/** 非强制更新：贴在顶部的液态玻璃横幅，用户可以关掉（关掉后这个版本不再提示）。 */
@Composable
fun UpdateBanner(
    backdrop: Backdrop,
    version: AppVersion,
    busy: Boolean,
    error: String?,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 条子高度 = 状态栏 + 上下各一份留白，内容在整条里垂直居中
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    LiquidGlassBox(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        style = LiquidGlassStyle.Card,
        radius = 20.dp,
        // 贴死屏幕顶：只圆下面两个角，上面直接顶到边
        shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
    ) {
        // 压一层淡黑，壁纸再亮白字也清楚
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.36f)))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = topInset + 60.dp)
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconChip(size = 36, iconSize = 19, tint = AccentA)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "发现新版本",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                    )
                    Text(
                        " v${version.name}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                val sub = error ?: version.notes
                if (sub.isNotBlank()) {
                    Text(
                        sub,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(accentBrush)
                    .clickable(enabled = !busy) { onUpdate() }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (busy) "更新中…" else "立即更新",
                    color = InkDeep,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

/** 强制更新：整屏浮层 + 液态玻璃卡，关不掉，点 X 退出 App。 */
@Composable
fun ForceUpdateOverlay(
    backdrop: Backdrop,
    version: AppVersion,
    busy: Boolean,
    error: String?,
    onUpdate: () -> Unit,
) {
    val ctx = LocalContext.current
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(interactionSource = press, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassBox(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            style = LiquidGlassStyle.Panel,
            radius = 26.dp,
        ) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.42f)))
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconChip(size = 46, iconSize = 24, tint = AccentA)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "发现新版本",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        )
                        Text(
                            "v${version.name}",
                            color = Color.White,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(AccentA.copy(alpha = 0.16f))
                            .border(1.dp, AccentA.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("必须更新", color = AccentA, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(2.dp))
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { AppUpdate.exit(ctx) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "退出",
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        "更新内容",
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        version.notes.ifBlank { "本次更新优化了使用体验，请更新后继续使用。" },
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                    )
                    if (!error.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = Color(0xFFFF8A9B), fontSize = 12.sp)
                    }
                }

                Spacer(Modifier.height(16.dp))

                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(CircleShape)
                        .background(accentBrush)
                        .clickable(enabled = !busy) { onUpdate() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (busy) "正在下载…" else "立即更新",
                        color = InkDeep,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "更新完成后会自动安装，安装前请保持网络畅通",
                    color = Color.White.copy(alpha = 0.42f),
                    fontSize = 10.5.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
