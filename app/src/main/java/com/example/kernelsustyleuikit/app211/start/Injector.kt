package com.example.kernelsustyleuikit.app211.start

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 真注入：把 assets 里的 AndKittyInjector 和选中的 SO 推到 /data/local/tmp/.xy，
 * 用 su 执行（--memfd），注入后到 /proc/<pid>/maps 二次确认。
 * assets 里的可执行文件不能直接 exec，/data/local/tmp 对 root 可读、SELinux 最省心。
 */
object Injector {
    const val GAME_PKG = "com.ztgame.bob"
    const val GAME_LABEL = "球球大作战"
    private const val SU = "/system/bin/su"
    private const val ASSET = "injector/arm64-v8a/andkittyinjector"
    private const val WORK_DIR = "/data/local/tmp/.xy"
    private const val BIN = "$WORK_DIR/andkittyinjector"

    /** 一次 su 执行的结果；合并了 stdout/stderr。 */
    data class Exec(val code: Int, val out: String, val timedOut: Boolean) {
        val ok: Boolean get() = !timedOut && code == 0
    }

    data class Result(
        val ok: Boolean,
        val title: String,
        val detail: String,
        val log: String,
        val pid: Int? = null,
        val verified: Boolean = false,
    )

    fun rootAvailable(): Boolean = File(SU).exists()

    /** su 执行一条命令，超时强杀并返回已读到的输出。 */
    fun exec(cmd: String, timeoutMs: Long): Exec {
        val p = runCatching {
            ProcessBuilder(SU, "-c", cmd).redirectErrorStream(true).start()
        }.getOrNull() ?: return Exec(-1, "无法执行 su", false)

        val out = StringBuilder()
        val reader = Thread {
            runCatching {
                p.inputStream.bufferedReader().forEachLine { line ->
                    synchronized(out) { out.append(line).append('\n') }
                }
            }
        }.apply { isDaemon = true }
        reader.start()

        val done = runCatching { p.waitFor(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        if (!done) {
            p.destroy()
            runCatching { p.waitFor(1, TimeUnit.SECONDS) }
            p.destroyForcibly()
        }
        reader.join(800)
        val text = synchronized(out) { out.toString() }.trim()
        val code = if (done) runCatching { p.exitValue() }.getOrDefault(-1) else -1
        return Exec(code, text, !done)
    }

    /** 球球的 pid；没运行或没 root 返回 null。 */
    fun pidOf(): Int? = exec("pidof $GAME_PKG", 4000).out
        .lineSequence()
        .map { it.trim() }
        .firstOrNull { it.toIntOrNull() != null }
        ?.toIntOrNull()

    fun safeName(name: String): String =
        name.filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
            .ifBlank { "xy_local.so" }

    /** 复制注入器 + SO 到 /data/local/tmp/.xy；返回 null 表示成功，否则是可读原因。 */
    fun stage(ctx: Context, so: File): String? {
        val local = File(ctx.filesDir, "injector/andkittyinjector")
        try {
            local.parentFile?.mkdirs()
            ctx.assets.open(ASSET).use { input ->
                local.outputStream().use { input.copyTo(it) }
            }
        } catch (_: Exception) {
            return "安装包缺少注入器（assets/injector/…）：正式包由 CI 生成"
        }
        val name = safeName(so.name)
        // 上一次的注入器可能还在执行，覆盖写会 ETXTBSY。rm 是 unlink，正在跑的 ELF 也能删掉
        // （inode 保留，旧进程照跑但不再占住路径）；pkill 只是顺手收掉残留的 watch 注入器，
        // 锚定绝对路径是为了不匹配到本条 su 命令行自己（否则 pkill 会杀掉自己的 shell）。
        val cleanup = "pkill -f '^$WORK_DIR/andkittyinjecto[r]' 2>/dev/null; sleep 0.3; rm -f '$BIN'"
        val r = exec(
            "mkdir -p '$WORK_DIR'" +
                " && $cleanup" +
                " && cp '${local.absolutePath}' '$BIN' && chmod 755 '$BIN'" +
                " && cp '${so.absolutePath}' '$WORK_DIR/$name' && chmod 644 '$WORK_DIR/$name'" +
                " && echo XY_OK",
            15_000,
        )
        if (r.timedOut) return "推送注入器超时：Root 没响应（su 是否被拒绝？）"
        if (!r.out.contains("XY_OK")) {
            if (r.out.contains("Text file busy", true)) return "注入器正在运行，请重试"
            return "推送失败：${firstLine(r.out) ?: "su 退出码 ${r.code}"}"
        }
        return null
    }

    /**
     * [launch] = true：游戏没在跑，由注入器自己 `--launch --delay 1000000` 拉起并早期注入
     * （libly 要赶在 Unity/JNI 初始化前 hook，`--watch` 挂不上）；
     * false：直接 attach 已经在跑的进程。
     */
    suspend fun inject(
        ctx: Context,
        so: File,
        launch: Boolean,
        phase: (String) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        if (!rootAvailable()) {
            return@withContext fail("需要 Root", "设备上没有 /system/bin/su，未 Root 不能注入")
        }
        phase("推送注入器与 SO")
        val prep = stage(ctx, so)
        if (prep != null) return@withContext fail("准备失败", prep)

        val target = if (launch) null else pidOf()
        if (!launch && target == null) {
            return@withContext fail("注入失败", "没找到${GAME_LABEL}的进程，请重试")
        }
        val name = safeName(so.name)
        // 唯一 memfd 名：同设备上别的工具可能已经注入同名 SO，靠名字区分这次注入
        val tag = "xy" + System.currentTimeMillis() % 1_000_000L + "-" + name.take(28)
        phase(if (launch) "正在启动游戏并注入（冷启动可能要 30–60 秒）" else "attach 到运行中的游戏")
        val base = "'$BIN' " + (if (launch) "--package $GAME_PKG" else "--pid $target") +
            " --libs '$WORK_DIR/$name' --memfd --memfd-name '$tag'"
        var cmd = base + if (launch) " --launch --delay 1000000 --timeout 60000" else " --timeout 5000"
        var r = exec(cmd, if (launch) 70_000 else 25_000)
        var log = "\$ su -c $cmd\n" + r.out
        var pid = target
        var fellBack = false

        // 冷启动可能超过注入器的 60 秒等待：它退出时游戏往往已经起来了，
        // 这时直接热注入，不让用户再手点一次。
        if (launch && (r.timedOut || r.code != 0 || r.out.contains("Injection failed", ignoreCase = true))) {
            val hot = pidOf()
            if (hot != null) {
                fellBack = true
                pid = hot
                val line = "启动注入超时，游戏已启动，改为热注入"
                log += "\n$line\n"
                phase(line)
                cmd = "'$BIN' --pid $hot --libs '$WORK_DIR/$name' --memfd --memfd-name '$tag' --timeout 15000"
                r = exec(cmd, 25_000)
                log += "\$ su -c $cmd\n" + r.out
            }
        }

        if (r.timedOut) {
            return@withContext fail(
                "注入超时",
                when {
                    fellBack -> "热注入 25 秒没返回"
                    launch -> "启动并注入 70 秒仍未返回"
                    else -> "attach 25 秒没返回"
                },
                log,
                pidOf(),
            )
        }

        phase("核对 /proc/<pid>/maps")
        // --launch 是注入器自己拉起进程，游戏要几百毫秒才出现；等到了再查 maps
        if (launch && pid == null) pid = waitForPid(12_000)
        val verified = pid != null && mapsHas(pid, tag)

        if (r.code == 0 && !r.out.contains("Injection failed", ignoreCase = true)) {
            Result(
                ok = true,
                title = "注入成功",
                detail = if (verified) {
                    "已在 PID $pid 的 maps 里确认这次注入（$tag）"
                } else {
                    "注入器报告成功；进程可能已退出，无法二次确认"
                },
                log = log,
                pid = pid,
                verified = verified,
            )
        } else {
            fail("注入失败", reason(r.out, r.code), log, pid)
        }
    }

    /** 注入器拉起游戏后，等进程真正出现（最多 [timeoutMs]）。 */
    private fun waitForPid(timeoutMs: Long): Int? {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            val pid = pidOf()
            if (pid != null) return pid
            Thread.sleep(300)
        }
        return null
    }

    private fun mapsHas(pid: Int, name: String): Boolean {
        val r = exec("grep -c -- '/memfd:$name' /proc/$pid/maps", 4000)
        return (r.out.trim().toIntOrNull() ?: 0) > 0
    }

    private fun reason(out: String, code: Int): String = when {
        out.contains("Permission denied", true) || out.contains("Operation not permitted", true) ->
            "attach 被拒绝：Root 未授权，或游戏有反调试保护"
        out.contains("Couldn't find process ID", true) ->
            "没找到游戏进程，请先启动$GAME_LABEL"
        out.contains("Failed to monitor", true) ->
            "进程监控失败：注入器需要 root 才能接收系统进程事件"
        out.contains("memfd_create failed", true) ->
            "设备内核不支持 memfd，换一台设备或用 --free 模式"
        out.contains("Unknown argument", true) ->
            "注入器版本不匹配（不支持 --memfd-name），请更新 APK"
        else -> "注入器退出码 $code"
    }

    private fun firstLine(text: String): String? =
        text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.take(120)

    private fun fail(title: String, detail: String, log: String = "", pid: Int? = null) =
        Result(false, title, detail, log, pid)
}

/** 球球的安装/版本/启动。 */
object GameBridge {
    fun installed(ctx: Context): Boolean {
        val pm = ctx.packageManager
        // 三种查法兜底：个别 ROM 上 getApplicationInfo 会被包可见性/隐藏策略挡掉
        return runCatching { pm.getPackageInfo(Injector.GAME_PKG, 0) }.isSuccess ||
            runCatching { pm.getApplicationInfo(Injector.GAME_PKG, 0) }.isSuccess ||
            pm.getLaunchIntentForPackage(Injector.GAME_PKG) != null
    }

    fun versionName(ctx: Context): String? =
        runCatching { ctx.packageManager.getPackageInfo(Injector.GAME_PKG, 0).versionName }.getOrNull()

    fun launch(ctx: Context): Boolean {
        val pm = ctx.packageManager
        val intent = pm.getLaunchIntentForPackage(Injector.GAME_PKG)
            ?: Intent().setClassName(Injector.GAME_PKG, "com.ztgame.bob.policy.PolicyActivity")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { ctx.startActivity(intent); true }.getOrDefault(false)
    }
}

/** 下载下来的 APK 交给系统安装器（FileProvider 暴露 files/ 下的文件）。 */
object GameInstaller {
    fun dir(ctx: Context): File = File(ctx.filesDir, "game").apply { mkdirs() }

    /** 返回错误文本；null 表示已拉起安装器。 */
    fun install(ctx: Context, apk: File): String? = runCatching {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        null
    }.getOrElse { it.message ?: "打不开系统安装器" }
}
