package com.example.kernelsustyleuikit.app211

import android.content.Context
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.blur.Backdrop
import java.io.File

@Composable
fun StartTab(backdrop: Backdrop) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var modules by remember { mutableStateOf<List<StartModule>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<StartModule?>(null) }
    var showSoPicker by remember { mutableStateOf(false) }
    var targetPkg by remember { mutableStateOf(TargetProcess.load(ctx)) }
    var selectedSoName by remember { mutableStateOf(SoStore.selectedName(ctx)) }
    var selectedSoPath by remember { mutableStateOf(SoStore.selectedPath(ctx)) }
    var soTick by remember { mutableIntStateOf(0) }
    val wide = rememberWideScreen()
    val appIcon = remember(targetPkg) { loadAppIcon(ctx, targetPkg) }

    fun refreshSelectedSo() {
        selectedSoPath = SoStore.selectedPath(ctx)
        selectedSoName = selectedSoPath?.let { File(it).name }
        soTick++
    }

    LaunchedEffect(Unit) {
        TargetProcess.save(ctx, TargetProcess.PACKAGE)
        targetPkg = TargetProcess.PACKAGE
        SoStore.ensureDir()
        SoStore.appSoDir(ctx)
        // 若已安装服务器模块包，自动绑定其 SO
        if (ModuleStore.isModuleInstalled(ctx)) {
            ModuleStore.bindSelected(ctx)
        }
        refreshSelectedSo()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && ModuleStore.isModuleInstalled(ctx)) {
                ModuleStore.bindSelected(ctx)
                refreshSelectedSo()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(reload) {
        loading = true
        error = null
        runCatching { Api.startModules() }
            .onSuccess {
                modules = it
                error = null
            }
            .onFailure { error = it.message ?: "加载失败" }
        loading = false
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(18.dp))
            Text(
                "驱动管理",
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "下载安装模块 APK（无 Root）后启动注入",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(14.dp))

            when {
                loading && modules.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = AnnounceAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp),
                    )
                }

                error != null && modules.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error ?: "加载失败", color = Danger, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "点我重试",
                            color = AnnounceAccent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { reload++ },
                        )
                    }
                }

                modules.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "还没有模块，去后台「Start 模块」添加并上传 SO",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (wide) 56.dp else 0.dp)
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 120.dp, top = 2.dp),
                ) {
                    itemsIndexed(modules, key = { _, m -> m.id }) { i, m ->
                        LiquidGlassCard(
                            backdrop = backdrop,
                            index = i,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            radius = 18.dp,
                            blur = false,
                            onClick = { selected = m },
                        ) {
                            StartModuleRow(m)
                        }
                    }
                }
            }
        }

        BoxWithConstraints(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 10.dp),
        ) {
            val panelWidth = maxWidth * 3f / 5f
            Column(Modifier.width(panelWidth)) {
                key(soTick, selectedSoName, selectedSoPath) {
                    TargetProcessMiniCard(
                        backdrop = backdrop,
                        packageName = targetPkg,
                        icon = appIcon,
                        selectedSoName = selectedSoName,
                        onExpandClick = { showSoPicker = true },
                    )
                }
                Spacer(Modifier.height(8.dp))
                LaunchGameMiniButton(
                    backdrop = backdrop,
                    hasSo = selectedSoPath != null,
                    onClick = {
                        val so = selectedSoPath?.let { File(it) }?.takeIf { it.isFile }
                            ?: SoStore.injectSoFile(ctx)
                        if (so == null || !so.isFile) {
                            Toast.makeText(ctx, "先上拉选 .so 并刷入", Toast.LENGTH_SHORT).show()
                            showSoPicker = true
                            return@LaunchGameMiniButton
                        }
                        val err = TargetProcess.bindAndLaunch(ctx)
                        targetPkg = TargetProcess.load(ctx)
                        refreshSelectedSo()
                        Toast.makeText(
                            ctx,
                            err
                                ?: "已注入 ${so.name}。若无悬浮窗，先划掉球球再启动",
                            Toast.LENGTH_LONG,
                        ).show()
                    },
                )
            }
        }
    }

    selected?.let { m ->
        StartModuleSheet(
            backdrop = backdrop,
            module = m,
            onDismiss = { selected = null },
            onDownloaded = {
                refreshSelectedSo()
                Toast.makeText(ctx, "已下载到 Download/小雨电竞", Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (showSoPicker) {
        SoPickerSheet(
            backdrop = backdrop,
            tick = soTick,
            onDismiss = { showSoPicker = false },
            onFlashed = {
                refreshSelectedSo()
                showSoPicker = false
            },
        )
    }
}

@Composable
private fun TargetProcessMiniCard(
    backdrop: Backdrop,
    packageName: String,
    icon: Drawable?,
    selectedSoName: String?,
    onExpandClick: () -> Unit,
) {
    val bmp = remember(icon) {
        icon?.let { runCatching { it.toBitmap(72, 72).asImageBitmap() }.getOrNull() }
    }
    LiquidGlassColumn(
        backdrop = backdrop,
        style = LiquidGlassStyle.Card,
        radius = 20.dp,
        pad = 0.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onExpandClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconShape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .size(34.dp)
                    .clip(iconShape)
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = TargetProcess.LABEL,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        Icons.Rounded.SportsEsports,
                        null,
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    TargetProcess.LABEL,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    selectedSoName?.let { "已刷入 $it" } ?: "未刷入 · 上拉选择 SO",
                    color = if (selectedSoName != null) Good else Color.White.copy(alpha = 0.55f),
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "上拉选 SO",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun LaunchGameMiniButton(backdrop: Backdrop, hasSo: Boolean, onClick: () -> Unit) {
    LiquidGlassBox(
        backdrop = backdrop,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick),
        style = LiquidGlassStyle.Capsule,
        radius = 16.dp,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (hasSo) "启动游戏" else "启动游戏",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun loadAppIcon(ctx: Context, pkg: String): Drawable? =
    runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull()

@Composable
private fun StartModuleRow(module: StartModule) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (module.online) Good else Color.White.copy(alpha = 0.35f)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                module.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                when {
                    module.hasApk -> "可安装模块 · ${module.soName.ifBlank { "module.so" }}"
                    module.hasSo -> "可下载 SO · ${module.soName.ifBlank { "module.so" }}"
                    module.description.isNotBlank() -> module.description
                    else -> "暂无模块"
                },
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            module.badge.toString(),
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun StartModuleSheet(
    backdrop: Backdrop,
    module: StartModule,
    onDismiss: () -> Unit,
    onDownloaded: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop = glassPopProgress(shown)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f * pop))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassColumn(
            backdrop = backdrop,
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .glassPop(pop)
                .clickable(enabled = false) {},
            style = LiquidGlassStyle.Panel,
            radius = 24.dp,
            pad = 20.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (module.online) Good else Color.White.copy(alpha = 0.35f)),
                )
                Spacer(Modifier.width(10.dp))
                Text(module.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(module.badge.toString(), color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                module.description.ifBlank { "暂无更多说明" },
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
            )
            if (module.hasApk || module.hasSo) {
                Spacer(Modifier.height(10.dp))
                Text(
                    buildString {
                        append(module.soName.ifBlank { "module.so" })
                        if (module.hasApk && module.apkSize > 0) {
                            append(" · 安装包 ${module.apkSize / 1024} KB")
                        } else if (module.soSize > 0) {
                            append(" · ${module.soSize / 1024} KB")
                        }
                    },
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
            }
            msg?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = if (it.startsWith("已")) Good else Danger, fontSize = 12.sp)
            }
            Spacer(Modifier.height(18.dp))
            if (module.hasApk || module.hasSo) {
                LiquidGlassBox(
                    backdrop = backdrop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clickable(enabled = !downloading) {
                            if (downloading) return@clickable
                            downloading = true
                            msg = null
                            scope.launch {
                                val name = module.soName.ifBlank { "${module.title}.so" }
                                runCatching {
                                    if (!module.hasApk) {
                                        error("服务器还没生成模块 APK，请后台重新上传该 SO")
                                    }
                                    val apk = ModuleStore.apkCacheFile(ctx, module.id, name)
                                    Api.downloadStartModuleApk(module.id, apk)
                                    ModuleStore.remember(ctx, module.id, name)
                                    val err = ModuleStore.installApk(ctx, apk)
                                    if (err != null) error(err)
                                    "已打开安装器。装完后包内含全部 SO，当前选中 $name"
                                }.onSuccess {
                                    msg = it
                                    onDownloaded()
                                }.onFailure {
                                    msg = it.message ?: "下载失败"
                                }
                                downloading = false
                            }
                        },
                    style = LiquidGlassStyle.Capsule,
                    radius = 14.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (downloading) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Download,
                                    null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (module.hasApk) "下载并安装模块" else "模块 APK 未生成",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            LiquidGlassBox(
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clickable(onClick = onDismiss),
                style = LiquidGlassStyle.Capsule,
                radius = 14.dp,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (module.hasApk || module.hasSo) "关闭" else "知道了",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SoPickerSheet(
    backdrop: Backdrop,
    tick: Int,
    onDismiss: () -> Unit,
    onFlashed: () -> Unit,
) {
    val ctx = LocalContext.current
    var locals by remember(tick) { mutableStateOf(SoStore.listLocal(ctx)) }
    var picking by remember { mutableStateOf(SoStore.selectedPath(ctx)) }
    var msg by remember { mutableStateOf<String?>(null) }
    var hasStorage by remember { mutableStateOf(SoStore.hasAllFilesAccess(ctx)) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop = glassPopProgress(shown)

    LaunchedEffect(tick) {
        withContext(Dispatchers.IO) {
            SoStore.ensureDir()
            SoStore.appSoDir(ctx)
        }
        hasStorage = SoStore.hasAllFilesAccess(ctx)
        locals = SoStore.listLocal(ctx)
        picking = SoStore.selectedPath(ctx)
            ?: locals.firstOrNull { it.label.startsWith("内置/") }?.path
            ?: locals.firstOrNull()?.path
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f * pop))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        LiquidGlassColumn(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .heightIn(max = 520.dp)
                .graphicsLayer {
                    alpha = pop
                    translationY = (1f - pop) * 56.dp.toPx()
                }
                .clickable(enabled = false) {},
            style = LiquidGlassStyle.Panel,
            radius = 24.dp,
            pad = 16.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("本机 SO", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(onClick = onDismiss),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (hasStorage) "选中任意 .so →「刷入」→ 启动游戏"
                else "未开全部文件访问：Download 可能扫不到，内置 *.so 仍可选",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
            if (!hasStorage) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "去开启存储权限",
                    color = Cyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        SoStore.openManageStorageSettings(ctx)
                    },
                )
            }
            Spacer(Modifier.height(12.dp))

            if (locals.isEmpty()) {
                Text(
                    "还没有 SO。先开存储权限，或点模块「下载 SO」。",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    locals.forEach { so ->
                        val active = picking == so.path
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) Color.White.copy(alpha = 0.14f)
                                    else Color.White.copy(alpha = 0.06f),
                                )
                                .clickable { picking = so.path; msg = null }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    so.label,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${so.size / 1024} KB",
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 11.sp,
                                )
                            }
                            if (active) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    null,
                                    tint = Good,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            msg?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Good, fontSize = 12.sp)
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                LiquidGlassBox(
                    backdrop = backdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable {
                            hasStorage = SoStore.hasAllFilesAccess(ctx)
                            locals = SoStore.listLocal(ctx)
                            msg = "已刷新（${locals.size}）"
                        },
                    style = LiquidGlassStyle.Capsule,
                    radius = 14.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("刷新", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(10.dp))
                LiquidGlassBox(
                    backdrop = backdrop,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(44.dp)
                        .clickable {
                            val path = picking
                            if (path.isNullOrBlank() || !File(path).isFile) {
                                msg = null
                                Toast.makeText(ctx, "先选一个 SO", Toast.LENGTH_SHORT).show()
                                return@clickable
                            }
                            val flashed = SoStore.select(ctx, path)
                            if (flashed.isNullOrBlank()) {
                                Toast.makeText(
                                    ctx,
                                    "刷入失败：需要写入本包 lib/arm64（请授权 Root）",
                                    Toast.LENGTH_LONG,
                                ).show()
                                return@clickable
                            }
                            msg = "已刷入 ${File(flashed).name}"
                            Toast.makeText(
                                ctx,
                                "已刷入（球球可读）\n${File(flashed).absolutePath}",
                                Toast.LENGTH_LONG,
                            ).show()
                            onFlashed()
                        },
                    style = LiquidGlassStyle.Capsule,
                    radius = 14.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("刷入", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
