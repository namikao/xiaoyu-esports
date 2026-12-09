package com.example.kernelsustyleuikit.app211

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 在线心跳：只有 App 在前台（STARTED）才上报，切后台立刻停发并补发一次 offline。
 * 服务端按 last_seen_at 距今 < 90 秒判定在线，所以「真正打开 App」才在线。
 */
object Presence {
    const val INTERVAL_MS = 45_000L

    @Composable
    fun Bind(token: String?) {
        val scope = rememberCoroutineScope()
        LifecycleStartEffect(token) {
            val t = token?.takeIf { it.isNotBlank() }
            val job = t?.let {
                scope.launch {
                    while (isActive) {
                        runCatching { Api.presence(it) }
                        delay(INTERVAL_MS)
                    }
                }
            }
            onStopOrDispose {
                job?.cancel()
                if (t != null) scope.launch { runCatching { Api.presence(t, offline = true) } }
            }
        }
    }
}
