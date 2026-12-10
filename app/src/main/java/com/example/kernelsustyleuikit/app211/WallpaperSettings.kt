package com.example.kernelsustyleuikit.app211

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.kernelsustyleuikit.ui.component.material.SegmentedListItem
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop

/** 反水「个性化 · 设置图片壁纸」：半透明液态玻璃分组 */
@Composable
fun WallpaperPersonalizationSection(backdrop: Backdrop, hazeState: HazeState? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val custom = WallpaperStore.path
    var busy by remember { mutableStateOf(false) }
    val colors = glassItemColors()

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val ok = WallpaperStore.setFromUri(ctx, uri) != null
            busy = false
            Toast.makeText(
                ctx,
                if (ok) "壁纸已更新" else "设置失败，请换一张图试试",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    GlassSettingsGroup(
        backdrop = backdrop,
        hazeState = hazeState,
        title = "个性化",
        subtitle = "设置图片壁纸",
        content = buildList {
            add {
                SegmentedListItem(
                    colors = colors,
                    headlineContent = {
                        Text("当前壁纸", color = Color.White, fontWeight = FontWeight.SemiBold)
                    },
                    supportingContent = {
                        Text(
                            if (custom == null) "使用默认壁纸" else "图片壁纸",
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    },
                    leadingContent = {
                        Icon(Icons.Rounded.Palette, null, tint = Color.White.copy(alpha = 0.85f))
                    },
                    trailingContent = {
                        if (custom != null) {
                            Text(
                                "已设置",
                                color = AnnounceAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    },
                )
            }
            add {
                SegmentedListItem(
                    colors = colors,
                    onClick = { if (!busy) picker.launch("image/*") },
                    headlineContent = {
                        Text(
                            if (busy) "处理中…" else "选择图片",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    supportingContent = {
                        Text("从相册选取一张图作为背景", color = Color.White.copy(alpha = 0.55f))
                    },
                    leadingContent = {
                        Icon(Icons.Rounded.Image, null, tint = Color.White.copy(alpha = 0.85f))
                    },
                )
            }
            if (custom != null) {
                add {
                    SegmentedListItem(
                        colors = colors,
                        onClick = {
                            if (busy) return@SegmentedListItem
                            scope.launch {
                                busy = true
                                WallpaperStore.restoreDefault(ctx)
                                busy = false
                                Toast.makeText(ctx, "已恢复默认壁纸", Toast.LENGTH_SHORT).show()
                            }
                        },
                        headlineContent = {
                            Text(
                                "恢复默认壁纸",
                                color = Color(0xFFFF6B6B),
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        supportingContent = {
                            Text("清除自定义图片，回到反水默认背景", color = Color.White.copy(alpha = 0.55f))
                        },
                    )
                }
            }
        },
    )
}
