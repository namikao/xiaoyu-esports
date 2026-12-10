package com.example.kernelsustyleuikit.app211.start

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.kernelsustyleuikit.app211.Api
import com.example.kernelsustyleuikit.app211.GameVersion
import com.example.kernelsustyleuikit.app211.InjectLib
import com.example.kernelsustyleuikit.app211.RootChecker
import com.example.kernelsustyleuikit.app211.RootStatus
import com.example.kernelsustyleuikit.app211.SoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * Start 页的全部状态：Root、游戏、项目/库列表、下载与注入流程。
 * 挂在 Activity 的 ViewModelStore 上，切 tab 不会丢注入日志。
 */
class StartViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    var root by mutableStateOf<RootStatus?>(RootChecker.cached(ctx))
        private set
    var rootProbing by mutableStateOf(false)
        private set

    var gameInstalled by mutableStateOf(false)
        private set
    var gameVersion by mutableStateOf<String?>(null)
        private set
    var gamePid by mutableStateOf<Int?>(null)
        private set

    var projects by mutableStateOf<List<String>>(emptyList())
        private set
    var project by mutableStateOf("")
        private set
    var libs by mutableStateOf<List<InjectLib>>(emptyList())
        private set
    var libsLoading by mutableStateOf(false)
        private set
    var libsError by mutableStateOf<String?>(null)
        private set

    var selectedId by mutableStateOf<Int?>(null)
        private set
    var localSo by mutableStateOf<SoStore.LocalSo?>(null)
        private set

    /** 注入/下载过程中的阶段文案；null 表示空闲。 */
    var busy by mutableStateOf<String?>(null)
        private set
    // 下载进度可能从 IO 线程回调，先落到 Flow，再在主线程写进 Compose 状态
    private val pctFlow = MutableStateFlow<Float?>(null)
    var pct by mutableStateOf<Float?>(null)
        private set
    var injecting by mutableStateOf(false)
        private set
    var result by mutableStateOf<Injector.Result?>(null)
        private set
    /** 一次性提示（选中/失败），界面消费后调 [clearMessage]。 */
    var message by mutableStateOf<String?>(null)
        private set

    var versions by mutableStateOf<List<GameVersion>>(emptyList())
        private set
    var versionsStale by mutableStateOf(false)
        private set
    var versionsLoading by mutableStateOf(false)
        private set
    var versionsError by mutableStateOf<String?>(null)
        private set
    var installing by mutableStateOf(false)
        private set
    var installingKey by mutableStateOf<String?>(null)
        private set
    /** 版本抽屉当前分组：bob=球球大作战，poxiao=破晓直装。 */
    var versionApp by mutableStateOf("bob")
        private set
    private val versionsByApp = mutableMapOf<String, List<GameVersion>>()
    private val loadingApps = mutableSetOf<String>()

    init {
        viewModelScope.launch { pctFlow.collect { pct = it } }
        refreshGame()
        loadProjects()
        if (root == null) probeRoot()
    }

    private fun updatePct(v: Float?) {
        pctFlow.value = v
    }

    /** IO 线程上的阶段回调，切回主线程再写状态。 */
    private fun postBusy(text: String?) {
        viewModelScope.launch(Dispatchers.Main.immediate) { busy = text }
    }

    fun clearMessage() {
        message = null
    }

    /** 界面上的轻提示（Toast 语义）。 */
    fun tell(text: String) {
        message = text
    }

    /** 触发一次 su 探测（会弹 Magisk 授权）。 */
    fun probeRoot() {
        if (rootProbing) return
        rootProbing = true
        viewModelScope.launch {
            root = runCatching { RootChecker.detect(ctx) }.getOrElse { RootStatus.Denied }
            rootProbing = false
            refreshGame()
        }
    }

    fun refreshGame() {
        // 注意：Compose 状态统一在主线程写，IO 只负责查询
        viewModelScope.launch {
            val installed = withContext(Dispatchers.IO) { GameBridge.installed(ctx) }
            val version = withContext(Dispatchers.IO) {
                if (installed) GameBridge.versionName(ctx) else null
            }
            val pid = if (installed && root is RootStatus.Rooted) {
                withContext(Dispatchers.IO) { Injector.pidOf() }
            } else null
            gameInstalled = installed
            gameVersion = version
            gamePid = pid
        }
    }

    fun loadProjects() {
        viewModelScope.launch {
            runCatching { Api.injectProjects() }
                .onSuccess { list ->
                    projects = list.filter { it.isNotBlank() }
                    if (project.isBlank() || project !in projects) {
                        project = projects.firstOrNull().orEmpty()
                    }
                    loadLibs()
                }
                .onFailure {
                    projects = emptyList()
                    libs = emptyList()
                    libsError = it.message ?: "注入库加载失败"
                }
        }
    }

    fun selectProject(p: String) {
        if (p == project) return
        project = p
        selectedId = null
        localSo = null
        loadLibs()
    }

    fun loadLibs() {
        viewModelScope.launch {
            libsLoading = true
            libsError = null
            runCatching { Api.injectLibs(project.takeIf { it.isNotBlank() }) }
                .onSuccess { list ->
                    libs = list
                    if (selectedId != null && list.none { it.id == selectedId }) selectedId = null
                    if (selectedId == null && localSo == null) selectedId = list.firstOrNull()?.id
                }
                .onFailure {
                    libs = emptyList()
                    libsError = it.message ?: "注入库加载失败"
                }
            libsLoading = false
        }
    }

    fun selectLib(lib: InjectLib) {
        selectedId = lib.id
        localSo = null
        result = null
    }

    fun pickLocal(so: SoStore.LocalSo) {
        localSo = so
        selectedId = null
        result = null
    }

    fun selectedLib(): InjectLib? = libs.firstOrNull { it.id == selectedId }

    /** 当前选中的 SO 来源描述。 */
    val selectionLabel: String?
        get() = localSo?.name ?: selectedLib()?.let { "${it.name} ${it.version}" }

    fun injectNow() {
        if (injecting) return
        viewModelScope.launch {
            val lib = selectedLib()
            val local = localSo
            if (local == null && lib == null) {
                message = "先选一个注入库"
                return@launch
            }
            if (root !is RootStatus.Rooted) {
                message = "需要 Root 才能注入，点上方「检测 Root」授权"
                return@launch
            }
            if (!gameInstalled) {
                message = "未安装${Injector.GAME_LABEL}"
                return@launch
            }

            injecting = true
            result = null
            updatePct(null)
            try {
                val so = if (local != null) File(local.path) else downloadLib(lib!!)
                val running = withContext(Dispatchers.IO) { Injector.pidOf() } != null
                // 没在跑就由 App 自己拉起游戏，进程出现 2 秒后热注入（不再用注入器的 --launch 等 60 秒）
                result = Injector.inject(ctx, so, launch = !running) { postBusy(it) }
                refreshGame()
            } catch (e: Exception) {
                result = Injector.Result(false, "注入失败", e.message ?: "未知错误", "")
            } finally {
                injecting = false
                busy = null
                updatePct(null)
            }
        }
    }

    private suspend fun downloadLib(lib: InjectLib): File {
        val dir = File(ctx.filesDir, "inject").apply { mkdirs() }
        val dest = File(dir, "lib_${lib.id}_${Injector.safeName(lib.version)}.so")
        if (dest.isFile && lib.size > 0 && dest.length() == lib.size) return dest
        dest.delete()
        busy = "下载 ${lib.name} ${lib.version}"
        updatePct(0f)
        return try {
            Api.downloadInjectLib(lib, dest) { updatePct(it) }
        } finally {
            updatePct(null)
        }
    }

    fun loadVersions(app: String = versionApp) {
        if (!loadingApps.add(app)) return
        versionsLoading = versionApp in loadingApps
        viewModelScope.launch {
            if (app == versionApp) versionsError = null
            runCatching { Api.gameVersions(app) }
                .onSuccess {
                    versionsByApp[app] = it.items
                    if (app == versionApp) {
                        versions = it.items
                        versionsStale = it.stale
                    }
                }
                .onFailure { if (app == versionApp) versionsError = it.message ?: "版本列表加载失败" }
            loadingApps.remove(app)
            versionsLoading = versionApp in loadingApps
        }
    }

    /** 切分组：本地有缓存直接显示，没有就懒加载。 */
    fun switchVersionApp(app: String) {
        if (app == versionApp) return
        versionApp = app
        versions = versionsByApp[app] ?: emptyList()
        versionsStale = false
        versionsError = null
        versionsLoading = app in loadingApps
        if (versionsByApp[app] == null) loadVersions(app)
    }

    fun installVersion(v: GameVersion) {
        if (installing) return
        viewModelScope.launch {
            installing = true
            installingKey = v.key
            updatePct(0f)
            message = null
            try {
                val name = Injector.safeName(v.name).let { if (it.endsWith(".apk", true)) it else "$it.apk" }
                val dest = File(GameInstaller.dir(ctx), name)
                dest.delete()
                Api.downloadGameApk(v.key, dest, versionApp) { updatePct(it) }
                updatePct(null)
                val err = GameInstaller.install(ctx, dest)
                message = err ?: "已打开系统安装器：确认安装「${v.name}」"
            } catch (e: Exception) {
                message = e.message ?: "下载失败"
            } finally {
                installing = false
                installingKey = null
                updatePct(null)
            }
        }
    }
}
