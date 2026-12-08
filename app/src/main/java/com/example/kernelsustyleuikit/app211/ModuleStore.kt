package com.example.kernelsustyleuikit.app211

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

/**
 * 服务器下发的模块 APK（package = [MODULE_PACKAGE]）。
 * 安装后 SO 在其 nativeLibraryDir，球球可无 Root dlopen。
 */
object ModuleStore {
    const val MODULE_PACKAGE = "com.debuggc.module"
    private const val SP = "app211_module"
    private const val KEY_SO_NAME = "so_name"
    private const val KEY_MODULE_ID = "module_id"
    private const val TAG = "ModuleStore"

    fun apkCacheFile(ctx: Context, moduleId: Int, soName: String): File {
        val safe = soName.trim().ifBlank { "module.so" }
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .removeSuffix(".so").removeSuffix(".SO")
        val dir = File(ctx.cacheDir, "module_apk").also { it.mkdirs() }
        return File(dir, "m${moduleId}_$safe.apk")
    }

    fun isModuleInstalled(ctx: Context): Boolean =
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.packageManager.getPackageInfo(MODULE_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(MODULE_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)

    fun canRequestInstall(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openUnknownAppSourcesSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${ctx.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        }
    }

    /** 安装模块 APK（系统安装器）。 */
    fun installApk(ctx: Context, apk: File): String? {
        if (!apk.isFile || apk.length() < 1000L) return "APK 无效"
        if (!canRequestInstall(ctx)) {
            openUnknownAppSourcesSettings(ctx)
            return "请先允许「安装未知应用」，再点一次下载安装"
        }
        val uri = FileProvider.getUriForFile(
            ctx,
            "${ctx.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            ctx.startActivity(intent)
            null
        }.getOrElse { "无法打开安装器：${it.message}" }
    }

    fun remember(ctx: Context, moduleId: Int, soName: String) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
            .putInt(KEY_MODULE_ID, moduleId)
            .putString(KEY_SO_NAME, soName)
            .apply()
    }

    fun rememberedSoName(ctx: Context): String? =
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
            .getString(KEY_SO_NAME, null)
            ?.takeIf { it.isNotBlank() }

    fun moduleLibDir(ctx: Context): File? {
        if (!isModuleInstalled(ctx)) return null
        return runCatching {
            ctx.packageManager.getApplicationInfo(MODULE_PACKAGE, 0).nativeLibraryDir
        }.getOrNull()?.let { File(it) }?.takeIf { it.isDirectory }
    }

    /** 已安装模块包里的全部 SO（一份 APK 可含多个）。 */
    fun listInstalledSos(ctx: Context): List<File> {
        val dir = moduleLibDir(ctx) ?: return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".so", true) }
            ?.sortedByDescending { it.length() }
            .orEmpty()
    }

    /**
     * 已安装模块包里的 SO 绝对路径（任意文件名）。
     * 优先匹配 rememberedSoName，否则取 lib 目录下最大的 .so。
     */
    fun resolveInjectSo(ctx: Context, preferredName: String? = null): File? {
        val files = listInstalledSos(ctx)
        if (files.isEmpty()) return null
        val want = (preferredName ?: rememberedSoName(ctx)).orEmpty()
        if (want.isNotBlank()) {
            files.firstOrNull { it.name.equals(want, true) }?.let { return it }
            files.firstOrNull { it.name.equals(File(want).name, true) }?.let { return it }
        }
        return files.maxByOrNull { it.length() }
    }

    /** 刷入：把模块包里的 SO 路径记到 SoStore，供启动注入（无需 Root）。 */
    fun bindSelected(ctx: Context, preferredName: String? = null): String? {
        val so = resolveInjectSo(ctx, preferredName) ?: return null
        // 直接记模块包路径，不要拷贝
        return SoStore.select(ctx, so.absolutePath).also {
            Log.i(TAG, "bound module so -> ${so.absolutePath}")
        } ?: so.absolutePath.also { path ->
            ctx.getSharedPreferences("app211_so", Context.MODE_PRIVATE).edit()
                .putString("selected_path", path)
                .apply()
        }
    }
}
