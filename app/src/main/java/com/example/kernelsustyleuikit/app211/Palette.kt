package com.example.kernelsustyleuikit.app211

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.kernelsustyleuikit.ui.UiMode
import com.example.kernelsustyleuikit.ui.theme.ColorMode
import com.example.kernelsustyleuikit.ui.theme.MiuixTemplateTheme
import com.example.kernelsustyleuikit.ui.theme.TemplateTheme
import com.example.kernelsustyleuikit.ui.theme.ThemeController

/**
 * 211 的界面配色全部取自 KernelSU Style UI Kit 自带的主题（TemplateTheme）。
 * 深浅色、莫奈取色、AMOLED、主题色板都由模板的设置接管，这里只做语义映射。
 */

enum class ThemeMode(val label: String, val value: Int) {
    Follow("跟随系统", 0),
    Light("浅色", 1),
    Dark("深色", 2),
}

private const val PREFS = "settings"
private const val KEY_COLOR_MODE = "color_mode"

/** 固定深色；保留枚举仅兼容旧偏好读写 */
private var modeState by mutableStateOf<ThemeMode?>(null)

val currentThemeMode: ThemeMode
    get() = ThemeMode.Dark

fun setThemeMode(ctx: Context, mode: ThemeMode) {
    modeState = ThemeMode.Dark
    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putInt(KEY_COLOR_MODE, ThemeMode.Dark.value).apply()
}

@Composable
fun App211Theme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    if (modeState == null) {
        // 默认深色；顺带把旧偏好写成深色
        modeState = ThemeMode.Dark
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_COLOR_MODE, ThemeMode.Dark.value).apply()
    }
    val base = ThemeController.getAppSettings(ctx)
    val settings = base.copy(
        colorMode = ColorMode.DARK,
        keyColor = 0, // 不用自定义主题色，走默认
    )
    // 同时提供 Miuix 主题，模板的液态玻璃底栏（FloatingBottomBar）要靠它取色
    MiuixTemplateTheme(appSettings = settings) {
        TemplateTheme(appSettings = settings, uiMode = UiMode.Material, content = content)
    }
}

private val cs: androidx.compose.material3.ColorScheme
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme

/** 是否深色主题（按模板 surface 亮度判断） */
@Composable @ReadOnlyComposable
fun isDark(): Boolean {
    val l = cs.surface.red * 0.299f + cs.surface.green * 0.587f + cs.surface.blue * 0.114f
    return l < 0.5f
}

@Composable @ReadOnlyComposable
fun glassW(alpha: Float): Color = Color.White.copy(alpha = alpha)

val Bg0: Color
    @Composable @ReadOnlyComposable get() = cs.background
val Bg1: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainerLow
val Surface0: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainerLow
val Surface1: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainer

val Stroke: Color
    @Composable @ReadOnlyComposable get() = cs.outlineVariant
val Cyan: Color
    @Composable @ReadOnlyComposable get() = cs.primary
val Blue: Color
    @Composable @ReadOnlyComposable get() = cs.tertiary
val TextMain: Color
    @Composable @ReadOnlyComposable get() = cs.onSurface
val TextSub: Color
    @Composable @ReadOnlyComposable get() = cs.onSurfaceVariant
val Good: Color
    @Composable @ReadOnlyComposable get() = cs.tertiary
val Danger: Color
    @Composable @ReadOnlyComposable get() = cs.error

val OnBrand: Color
    @Composable @ReadOnlyComposable get() = cs.onPrimary

val CardTop: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainerLow
val CardBot: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainerLow
val FieldBg: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainerHighest
val ChipBg: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainerHigh
val TileBg: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainerHigh
val BarBg: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainer
val ShopA: Color
    @Composable @ReadOnlyComposable get() = cs.primaryContainer
val ShopB: Color
    @Composable @ReadOnlyComposable get() = cs.secondaryContainer
val AlertBg: Color
    @Composable @ReadOnlyComposable get() = cs.errorContainer
val Scrim: Color
    @Composable @ReadOnlyComposable get() = cs.scrim.copy(alpha = 0.55f)
val TrackBg: Color
    @Composable @ReadOnlyComposable get() = cs.onSurface.copy(alpha = 0.12f)
val PillBg: Color
    @Composable @ReadOnlyComposable get() = cs.surfaceContainerHighest
val PillBorder: Color
    @Composable @ReadOnlyComposable get() = cs.outlineVariant

val BrandGradient: Brush
    @Composable @ReadOnlyComposable
    get() = Brush.horizontalGradient(listOf(cs.primary, cs.tertiary))

val BgGradient: Brush
    @Composable @ReadOnlyComposable
    get() = Brush.verticalGradient(listOf(cs.background, cs.surfaceContainerLow))

/* 反水公告配色（ti2.a / ti2.b） */
val AnnounceAccent = Color(0xFF9BE7FF)
val AnnounceBody = Color.White.copy(alpha = 0.88f)
val AnnounceTitle = Color(0xFF6EE7FF)
val AnnouncePanelSurface = Color(0x3E252730)
