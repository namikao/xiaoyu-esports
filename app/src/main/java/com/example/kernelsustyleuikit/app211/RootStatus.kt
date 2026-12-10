package com.example.kernelsustyleuikit.app211

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Root 状态：只用 ProcessBuilder 探测，不引 libsu。
 * Magisk / APatch / KernelSU 都往 /system/bin/su 放一个 su，所以先看文件在不在，
 * 再用 `su -c` 问一次；拒绝和超时都算 Denied（su 在，但拿不到 root）。
 */
sealed class RootStatus {
    /** su 可用且 `id` 回了 uid=0。version 形如 "Magisk 27.0"，推断不出就 null。 */
    data class Rooted(val version: String?) : RootStatus()

    /** 有 su，但被拒绝、报错或 3 秒超时。 */
    data object Denied : RootStatus()

    /** 没有 su 二进制。 */
    data object NotRooted : RootStatus()
}

object RootChecker {
    private const val SU = "/system/bin/su"
    private const val SP = "app211_root"
    private const val K_KIND = "kind"
    private const val K_VERSION = "version"
    private const val TIMEOUT_MS = 15_000L

    // 一次授权里同时问版本和目录，省掉多次 su 弹窗。
    private const val PROBE =
        "id; echo ---SU---; su -v 2>/dev/null; " +
            "ls -d /data/adb/magisk /data/adb/ap /data/adb/apd /data/adb/ksu /data/adb/ksud 2>/dev/null"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<RootStatus?>(null)

    /** 最近一次 detect 的结果；没跑过是 null。 */
    val state: StateFlow<RootStatus?> = _state

    /** SP 里的缓存，给界面首帧用，不阻塞。 */
    fun cached(ctx: Context): RootStatus? {
        val p = ctx.applicationContext.getSharedPreferences(SP, Context.MODE_PRIVATE)
        return when (p.getString(K_KIND, null)) {
            "rooted" -> RootStatus.Rooted(p.getString(K_VERSION, null))
            "denied" -> RootStatus.Denied
            "none" -> RootStatus.NotRooted
            else -> null
        }
    }

    /** 探测一次并落缓存；调用方放在 IO/协程里，或直接用 [refresh]。 */
    suspend fun detect(ctx: Context): RootStatus = withContext(Dispatchers.IO) {
        val result = probe()
        persist(ctx.applicationContext, result)
        _state.value = result
        result
    }

    /** 后台探测，不阻塞主线程。 */
    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        scope.launch { runCatching { detect(app) } }
    }

    private fun probe(): RootStatus {
        // 不能用 File(SU).exists() 判断：部分 Root 方案（APatch / KernelSU 隐藏功能）
        // 会把 su 做成无标签文件，普通应用 stat 得到 false，但拿到授权后仍可执行。
        val p = runCatching {
            ProcessBuilder(SU, "-c", PROBE).redirectErrorStream(true).start()
        }.getOrNull() ?: return RootStatus.NotRooted
        val out = try {
            if (!p.waitFor(TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly()
                null
            } else {
                p.inputStream.bufferedReader().use { it.readText() }
            }
        } catch (_: Throwable) {
            p.destroyForcibly()
            null
        } ?: return RootStatus.Denied
        if (!UID0.containsMatchIn(out)) return RootStatus.Denied
        return RootStatus.Rooted(parseVersion(out))
    }

    private fun parseVersion(out: String): String? {
        val tail = out.substringAfter("---SU---", "")
        val lines = tail.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // su -v 是绝对路径之外的第一行；不支持的实现会给空，此时第一行是 ls 的路径。
        val suV = lines.firstOrNull { !it.startsWith("/") }
        // 先信 su -v 的自报（APatch 也会带 ksu 目录，别被目录名带偏）
        val manager = when {
            suV?.contains("APATCH", true) == true -> "APatch"
            suV?.contains("MAGISK", true) == true -> "Magisk"
            suV?.contains("KSU", true) == true -> "KernelSU"
            lines.any { it.endsWith("/magisk") } -> "Magisk"
            lines.any { it == "/data/adb/ap" || it == "/data/adb/apd" } -> "APatch"
            lines.any { it == "/data/adb/ksu" || it == "/data/adb/ksud" } -> "KernelSU"
            else -> null
        }
        val number = suV?.let { NUM.find(it)?.value }
        return listOfNotNull(manager, number).joinToString(" ").ifBlank { null }
    }

    private fun persist(ctx: Context, s: RootStatus) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().apply {
            putString(
                K_KIND,
                when (s) {
                    is RootStatus.Rooted -> "rooted"
                    RootStatus.Denied -> "denied"
                    RootStatus.NotRooted -> "none"
                },
            )
            putString(K_VERSION, (s as? RootStatus.Rooted)?.version)
        }.apply()
    }

    private val UID0 = Regex("""uid=0(\s|\()""")
    private val NUM = Regex("""\d+(?:\.\d+)+""")
}
