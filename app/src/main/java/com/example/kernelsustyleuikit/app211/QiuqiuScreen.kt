package com.example.kernelsustyleuikit.app211

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import java.util.concurrent.Executors

object QiuqiuState {
    var open by mutableStateOf(false)
}

/** 球宝工具页面用的桥：页面里的 fetch('/api/..') 直接交给 [QiuqiuApi]。 */
private class QiuqiuBridge(private val web: WebView) {
    private val pool = Executors.newCachedThreadPool()

    @JavascriptInterface
    fun request(id: Int, method: String, path: String, body: String) {
        pool.execute {
            val (code, text) = runCatching { QiuqiuApi.handle(method, path, body) }
                .getOrElse {
                    500 to JSONObject().put("error", it.message ?: "请求失败").toString()
                }
            web.post {
                web.evaluateJavascript(
                    "window.__qbDone($id, $code, ${JSONObject.quote(text)})",
                    null,
                )
            }
        }
    }

    fun shutdown() = pool.shutdownNow()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun QiuqiuOverlay(onClose: () -> Unit) {
    BackHandler { onClose() }
    val ctx = LocalContext.current
    val html = remember {
        runCatching {
            ctx.assets.open("qiuqiu/index.html").bufferedReader().use { it.readText() }
        }.getOrDefault("<html><body style='color:#fff;font-family:sans-serif;padding:24px'>页面资源缺失</body></html>")
    }
    val bridge = remember { mutableStateOf<QiuqiuBridge?>(null) }
    val web = remember {
        WebView(ctx).apply {
            setBackgroundColor(Color.rgb(11, 15, 22))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            QiuqiuBridge(this).also { bridge.value = it }
            addJavascriptInterface(bridge.value!!, "QBTool")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url
                    if (url.host != null && url.host != "xiaoyu.local") {
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        return true
                    }
                    return false
                }
            }
            loadDataWithBaseURL("https://xiaoyu.local/", html, "text/html", "utf-8", null)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            bridge.value?.shutdown()
            web.destroy()
        }
    }

    Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF0B0F16)).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = androidx.compose.ui.graphics.Color.White)
            }
            Text("查排名", color = androidx.compose.ui.graphics.Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(
                "球宝工具",
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.38f),
                fontSize = 11.sp,
            )
        }
        AndroidView(factory = { web }, modifier = Modifier.weight(1f).fillMaxWidth())
    }
}
