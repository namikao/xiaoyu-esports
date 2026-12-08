package com.example.kernelsustyleuikit.app211

import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import java.io.File

/**
 * 任意 SO（名字不限）：
 * Intent -> UnityPlayerActivity
 * putExtra("unity", "-xrsdk-pre-init-library " + so绝对路径)
 * flags = NEW_TASK only
 * 无需 Root；SO 在本包 nativeLibraryDir 时最稳（与原注入器同理）。
 */
object TargetProcess {
    const val PACKAGE = "com.ztgame.bob"
    const val LABEL = "球球大作战"
    private const val UNITY_ACTIVITY = "com.unity3d.player.UnityPlayerActivity"
    private const val TAG = "BallInject"

    private const val SP = "app211_target"
    private const val KEY_PKG = "package"

    fun load(ctx: Context): String =
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
            .getString(KEY_PKG, PACKAGE)
            .orEmpty()
            .ifBlank { PACKAGE }

    fun save(ctx: Context, pkg: String = PACKAGE) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
            .putString(KEY_PKG, pkg)
            .apply()
    }

    fun isInstalled(ctx: Context): Boolean =
        runCatching {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(PACKAGE, 0)
            true
        }.getOrDefault(false)

    /** @deprecated 用 [SoStore.injectSoFile]；保留给旧调用 */
    fun aevumSoFile(ctx: Context): File? = SoStore.injectSoFile(ctx)

    fun bindAndLaunch(ctx: Context): String? {
        save(ctx, PACKAGE)
        if (!isInstalled(ctx)) return "未安装$LABEL（$PACKAGE）"

        // 优先：已刷入路径 → 已安装的服务器模块包 SO
        val soFile = SoStore.selectedPath(ctx)?.let { File(it) }?.takeIf { it.isFile }
            ?: ModuleStore.resolveInjectSo(ctx)
            ?: return "请先下载安装模块，或上拉刷入 .so"

        val unityExtra = "-xrsdk-pre-init-library ${soFile.absolutePath}"
        Log.i(TAG, "unity extra = $unityExtra")

        val intent = Intent().setClassName(PACKAGE, UNITY_ACTIVITY).apply {
            putExtra("unity", unityExtra)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return if (intent.resolveActivity(ctx.packageManager) != null) {
            runCatching {
                ctx.startActivity(intent)
                Log.i(TAG, "start ok so=${soFile.name} path=${soFile.absolutePath}")
                null
            }.getOrElse { "打不开$LABEL：${it.message ?: "未知错误"}" }
        } else {
            Toast.makeText(ctx, "好像缺点东西，改用默认入口", Toast.LENGTH_SHORT).show()
            launchWithDefaultEntry(ctx, soFile.absolutePath)
        }
    }

    private fun launchWithDefaultEntry(ctx: Context, soAbsPath: String): String? {
        val launch = ctx.packageManager.getLaunchIntentForPackage(PACKAGE)
            ?: return "无法获取启动意图"
        launch.putExtra("unity", "-xrsdk-pre-init-library $soAbsPath")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            ctx.startActivity(launch)
            null
        }.getOrElse { "启动失败：${it.message ?: "未知错误"}" }
    }
}
