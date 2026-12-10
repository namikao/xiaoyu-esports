package com.example.kernelsustyleuikit.app211.start

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kernelsustyleuikit.app211.AnnounceAccent
import com.example.kernelsustyleuikit.app211.Danger
import com.example.kernelsustyleuikit.app211.GameVersion
import com.example.kernelsustyleuikit.app211.LiquidGlassColumn
import com.example.kernelsustyleuikit.app211.LiquidGlassStyle
import com.example.kernelsustyleuikit.app211.SoStore
import com.example.kernelsustyleuikit.app211.glassClickable
import com.example.kernelsustyleuikit.app211.rememberReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.blur.Backdrop

/* ---------------- 弹层外壳 ---------------- */

@Composable
private fun sheetPopProgress(visible: Boolean): Float {
    val reduce = rememberReduceMotion()
    val v by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
        label = "startSheetPop",
    )
    return if (reduce) (if (visible) 1f else 0f) else v
}

/** 底部玻璃弹层：遮罩淡入 + 卡片滑入（scale 0.96 / 160dp），点遮罩关闭。 */
@Composable
internal fun GlassSheet(
    backdrop: Backdrop,
    maxHeight: Dp = 560.dp,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop = sheetPopProgress(shown)

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.55f * pop)) }
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        LiquidGlassColumn(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .heightIn(max = maxHeight)
                .graphicsLayer {
                    alpha = pop
                    translationY = (1f - pop) * 160.dp.toPx()
                    scaleY = 0.96f + 0.04f * pop
                    scaleX = 0.97f + 0.03f * pop
                }
                .clickable(enabled = false) {},
            style = LiquidGlassStyle.Panel,
            radius = 24.dp,
            pad = 16.dp,
            content = content,
        )
    }
}

@Composable
internal fun SheetHeader(title: String, subtitle: String, onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = Color.White.copy(alpha = 0.5f), fontSize = 11.5.sp)
            }
        }
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .glassClickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/* ---------------- 游戏版本（蓝奏云） ---------------- */

@Composable
internal fun VersionsSheet(backdrop: Backdrop, vm: StartViewModel, onDismiss: () -> Unit) {
    GlassSheet(backdrop = backdrop, maxHeight = 620.dp, onDismiss = onDismiss) {
        SheetHeader(
            title = "游戏版本",
            subtitle = "蓝奏云下载 · 装完再回来注入",
            onDismiss = onDismiss,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (vm.gameInstalled) "当前已安装 ${vm.gameVersion ?: "未知版本"}" else "本机未安装${Injector.GAME_LABEL}",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp,
        )
        if (vm.versionsStale) {
            Spacer(Modifier.height(4.dp))
            Text(
                "列表来自蓝奏云缓存，可能不是最新",
                color = StartWarn.copy(alpha = 0.8f),
                fontSize = 10.5.sp,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip(
                text = "球球大作战",
                selected = vm.versionApp == "bob",
                onClick = { vm.switchVersionApp("bob") },
            )
            GlassChip(
                text = "破晓直装",
                selected = vm.versionApp == "poxiao",
                onClick = { vm.switchVersionApp("poxiao") },
            )
        }
        Spacer(Modifier.height(12.dp))

        when {
            vm.versionsLoading && vm.versions.isEmpty() -> Row(
                Modifier.fillMaxWidth().padding(vertical = 26.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(color = AnnounceAccent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }

            vm.versionsError != null && vm.versions.isEmpty() -> Column(
                Modifier.fillMaxWidth().padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(vm.versionsError ?: "版本列表加载失败", color = Danger, fontSize = 12.5.sp)
                Spacer(Modifier.height(10.dp))
                GlassChip(text = "重新加载", onClick = { vm.loadVersions() })
            }

            vm.versions.isEmpty() -> Text(
                if (vm.versionApp == "poxiao") "还没有破晓直装缓存：控制台「版本更新」刷新一次蓝奏云"
                else "还没有版本缓存：控制台「版本更新」点一次刷新蓝奏云",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 18.dp),
            )

            else -> LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(vm.versions, key = { it.key }) { v ->
                    VersionRow(
                        version = v,
                        downloading = vm.installingKey == v.key,
                        pct = if (vm.installingKey == v.key) vm.pct else null,
                        badge = if (vm.versionApp == "poxiao") "破晓" else null,
                        onClick = { vm.installVersion(v) },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            "安装包直接从蓝奏云下载，安装时由系统确认；装完回本页刷新游戏状态。",
            color = Color.White.copy(alpha = 0.4f),
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun VersionRow(
    version: GameVersion,
    downloading: Boolean,
    pct: Float?,
    badge: String? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .glassClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    version.name,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badge != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        badge,
                        color = AnnounceAccent,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(AnnounceAccent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                sizeText(version.size) + if (downloading && pct != null) " · 下载 ${(pct * 100).toInt()}%" else "",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.width(10.dp))
        if (downloading) {
            CircularProgressIndicator(color = AnnounceAccent, strokeWidth = 2.dp, modifier = Modifier.size(17.dp))
        } else {
            Icon(
                Icons.Rounded.Download,
                contentDescription = "下载安装",
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/* ---------------- 本地 SO ---------------- */

@Composable
internal fun LocalSoSheet(backdrop: Backdrop, vm: StartViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<SoStore.LocalSo>>(emptyList()) }
    var hasStorage by remember { mutableStateOf(SoStore.hasAllFilesAccess(ctx)) }
    var scanned by remember { mutableStateOf(false) }

    LaunchedEffect(tick) {
        hasStorage = SoStore.hasAllFilesAccess(ctx)
        list = withContext(Dispatchers.IO) {
            SoStore.ensureDir()
            SoStore.appSoDir(ctx)
            SoStore.listLocal(ctx)
        }
        scanned = true
    }

    GlassSheet(backdrop = backdrop, maxHeight = 560.dp, onDismiss = onDismiss) {
        SheetHeader(
            title = "本地 SO",
            subtitle = "兜底：直接注入本机任意 .so",
            onDismiss = onDismiss,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (hasStorage) "Download/小雨电竞、App 目录与已刷入的 .so 都能选"
            else "未开「全部文件访问」，Download 里可能扫不到",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.5.sp,
        )
        if (!hasStorage) {
            Spacer(Modifier.height(6.dp))
            Text(
                "去开启存储权限",
                color = AnnounceAccent,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { SoStore.openManageStorageSettings(ctx) },
            )
        }
        Spacer(Modifier.height(12.dp))

        if (scanned && list.isEmpty()) {
            Text(
                "没找到 .so：先开存储权限，或把文件放到 Download/小雨电竞/",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.path }) { so ->
                    val active = vm.localSo?.path == so.path
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = if (active) 0.14f else 0.06f))
                            .border(
                                1.dp,
                                Color.White.copy(alpha = if (active) 0.3f else 0.1f),
                                RoundedCornerShape(14.dp),
                            )
                            .glassClickable {
                                vm.pickLocal(so)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                so.label,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(sizeText(so.size), color = Color.White.copy(alpha = 0.5f), fontSize = 10.5.sp)
                        }
                        if (active) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "已选中",
                                tint = StartOn,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassChip(text = "刷新", onClick = { tick++ })
    }
}

/* ---------------- 注入日志 ---------------- */

@Composable
internal fun LogSheet(backdrop: Backdrop, result: Injector.Result, onDismiss: () -> Unit) {
    GlassSheet(backdrop = backdrop, maxHeight = 600.dp, onDismiss = onDismiss) {
        SheetHeader(
            title = "注入日志",
            subtitle = result.title + " · " + result.detail,
            onDismiss = onDismiss,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.35f))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            LogText(result.log)
        }
    }
}
