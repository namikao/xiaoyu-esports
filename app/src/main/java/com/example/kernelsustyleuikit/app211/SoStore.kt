package com.example.kernelsustyleuikit.app211

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File

/**
 * 下载的 SO 必须刷进本包 lib/arm64（世界可读可执行），球球才能 dlopen。
 * Android/data、Download 路径球球加载不了 —— 这就是「SO 本身没问题但没 UI」的原因。
 */
object SoStore {
    const val FOLDER_NAME = "小雨电竞"
    const val INJECT_SO_NAME = "askua.so"
    private const val SP = "app211_so"
    private const val KEY_SELECTED = "selected_path"
    private const val TAG = "SoStore"

    data class LocalSo(
        val name: String,
        val path: String,
        val size: Long,
        val updatedAt: Long,
        val label: String = name,
    )

    fun dir(): File {
        val download = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(download, FOLDER_NAME)
    }

    fun appSoDir(ctx: Context): File {
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        return File(base, "so").also { if (!it.exists()) it.mkdirs() }
    }

    fun nativeLibDir(ctx: Context): File? =
        ctx.applicationInfo.nativeLibraryDir?.let { File(it) }?.takeIf { it.isDirectory }

    /**
     * 本包可注入目录：优先 nativeLibraryDir；没有内置 so 时用 codePath/lib/arm64。
     * 与原注入器同一类路径，球球可跨 uid dlopen。
     */
    fun injectLibDir(ctx: Context): File {
        nativeLibDir(ctx)?.let { return it }
        val apk = ctx.applicationInfo.sourceDir?.let { File(it) }
        val parent = apk?.parentFile
        return File(parent ?: ctx.filesDir, "lib/arm64")
    }

    fun ensureDir(): File {
        val d = dir()
        runCatching { if (!d.exists()) d.mkdirs() }
        return d
    }

    fun hasAllFilesAccess(ctx: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun openManageStorageSettings(ctx: Context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${ctx.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(intent)
            } else {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${ctx.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(intent)
            }
        }
    }

    private fun collectFrom(dir: File?, labelPrefix: String?): List<LocalSo> {
        if (dir == null || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".so", ignoreCase = true) }
            ?.map {
                LocalSo(
                    name = it.name,
                    path = it.absolutePath,
                    size = it.length(),
                    updatedAt = it.lastModified(),
                    label = if (labelPrefix != null) "$labelPrefix/${it.name}" else it.name,
                )
            }
            .orEmpty()
    }

    fun listNativeLibs(ctx: Context): List<LocalSo> {
        val out = LinkedHashMap<String, LocalSo>()
        collectFrom(nativeLibDir(ctx), "内置").forEach { out[it.path] = it }
        // 可能无内置 so，但刷入后 lib/arm64 里有文件
        val inj = injectLibDir(ctx)
        if (inj.absolutePath != nativeLibDir(ctx)?.absolutePath) {
            // 目录可能对本进程不可见，用 su ls
            val names = suLines("ls '${inj.absolutePath}' 2>/dev/null").orEmpty()
            for (n in names) {
                if (!n.endsWith(".so", true)) continue
                val f = File(inj, n)
                out[f.absolutePath] = LocalSo(
                    name = n,
                    path = f.absolutePath,
                    size = suStatSize(f.absolutePath) ?: 0L,
                    updatedAt = 0L,
                    label = "已刷入/$n",
                )
            }
        } else {
            collectFrom(inj, "已刷入").forEach { out[it.path] = it }
        }
        return out.values.toList()
    }

    fun listLocal(ctx: Context): List<LocalSo> {
        val merged = LinkedHashMap<String, LocalSo>()
        fun put(so: LocalSo) {
            merged[so.path] = so
        }
        listNativeLibs(ctx).forEach(::put)
        ModuleStore.listInstalledSos(ctx).forEach { f ->
            put(
                LocalSo(
                    name = f.name,
                    path = f.absolutePath,
                    size = f.length(),
                    updatedAt = f.lastModified(),
                    label = "模块/${f.name}",
                ),
            )
        }
        collectFrom(appSoDir(ctx), "App").forEach(::put)
        collectFrom(dir(), "Download").forEach(::put)
        return merged.values.sortedWith(
            compareByDescending<LocalSo> {
                it.label.startsWith("模块/") || it.label.startsWith("已刷入/") || it.label.startsWith("内置/")
            }
                .thenByDescending { it.size }
                .thenByDescending { it.updatedAt },
        )
    }

    fun selectedPath(ctx: Context): String? {
        val p = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        if (File(p).isFile) return p
        // lib 目录可能对本 App 不可列举，但文件在
        if (pathExists(p)) return p
        return null
    }

    fun selectedName(ctx: Context): String? =
        selectedPath(ctx)?.let { File(it).name }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
            .putString(KEY_SELECTED, "")
            .apply()
    }

    fun injectSoFile(ctx: Context): File? =
        selectedPath(ctx)?.let { File(it) }

    fun targetFile(ctx: Context, preferredName: String): File {
        val safe = preferredName.trim().ifBlank { "module.so" }
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .let { if (it.endsWith(".so", true)) it else "$it.so" }
        return File(appSoDir(ctx), safe)
    }

    fun mirrorToPublicDownload(ctx: Context, file: File) {
        if (!hasAllFilesAccess(ctx)) return
        runCatching {
            val dest = File(ensureDir(), file.name)
            file.copyTo(dest, overwrite = true)
            dest.setReadable(true, false)
        }
    }

    private fun shell(vararg cmd: String): Boolean =
        runCatching {
            val p = Runtime.getRuntime().exec(cmd)
            p.waitFor() == 0
        }.getOrDefault(false)

    private fun su(cmd: String): Boolean =
        shell("su", "-c", cmd) || shell("su", "0", "sh", "-c", cmd)

    private fun suLines(cmd: String): List<String>? =
        runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val lines = p.inputStream.bufferedReader().readLines()
            p.waitFor()
            lines.map { it.trim() }.filter { it.isNotEmpty() }
        }.getOrNull()

    private fun suStatSize(path: String): Long? =
        suLines("stat -c %s '$path' 2>/dev/null")?.firstOrNull()?.toLongOrNull()

    private fun pathExists(path: String): Boolean {
        if (File(path).isFile) return true
        return su("[ -f '$path' ]")
    }

    private fun copyFile(src: File, dest: File): Boolean =
        runCatching {
            dest.parentFile?.mkdirs()
            src.copyTo(dest, overwrite = true)
            dest.setReadable(true, false)
            dest.setExecutable(true, false)
            shell("chmod", "755", dest.absolutePath)
            dest.isFile && dest.length() > 0L
        }.getOrDefault(false)

    /**
     * 刷入：把任意名字的 SO 拷进本包 lib/arm64，再记路径。
     * 这是悬浮窗能出来的关键 —— 不能停在 Android/data。
     */
    fun select(ctx: Context, sourcePath: String?): String? {
        if (sourcePath.isNullOrBlank()) {
            clear(ctx)
            return null
        }
        val src = File(sourcePath)
        if (!src.isFile || !src.name.endsWith(".so", ignoreCase = true)) return null

        // 已在任意 /data/app/.../lib/ 下（含服务器模块包 com.debuggc.module）——直接记路径，无需拷贝/Root
        val abs = src.absolutePath
        if (abs.contains("/data/app/") && abs.contains("/lib/") && src.isFile) {
            remember(ctx, abs)
            Log.i(TAG, "use installed lib so -> $abs")
            return abs
        }

        val libDir = injectLibDir(ctx)
        val dest = File(libDir, src.name)

        // 已在目标目录
        if (src.absolutePath == dest.absolutePath && pathExists(dest.absolutePath)) {
            remember(ctx, dest.absolutePath)
            return dest.absolutePath
        }

        val ok = copyFile(src, dest) || su(
            "mkdir -p '${libDir.absolutePath}' && " +
                "cp '${src.absolutePath}' '${dest.absolutePath}' && " +
                "chmod 755 '${libDir.absolutePath}' '${dest.absolutePath}' && " +
                "chown system:system '${dest.absolutePath}' 2>/dev/null; " +
                "[ -f '${dest.absolutePath}' ]",
        )

        if (!ok && !pathExists(dest.absolutePath)) {
            Log.e(TAG, "刷入失败：无法写入 ${dest.absolutePath}（下载 SO 需要能写本包 lib/arm64）")
            return null
        }

        remember(ctx, dest.absolutePath)
        Log.i(TAG, "flashed ok -> ${dest.absolutePath} size=${suStatSize(dest.absolutePath) ?: dest.length()}")
        return dest.absolutePath
    }

    private fun remember(ctx: Context, path: String) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
            .putString(KEY_SELECTED, path)
            .apply()
    }
}
