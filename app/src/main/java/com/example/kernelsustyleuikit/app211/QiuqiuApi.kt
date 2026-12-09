package com.example.kernelsustyleuikit.app211

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 「查排名」的本地转发层：原版是电脑上跑代理脚本绕 CORS，
 * 这里改成 App 内直接请求，Cookie / CSRF / Origin / Referer 照原逻辑处理。
 * 页面通过 QBTool 桥调用 [handle]。
 */
object QiuqiuApi {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val RANK_BASE = "https://yexinma.xyz/rank"
    private const val RANK_ORIGIN = "https://yexinma.xyz"
    private const val ACCESS_BASE = "https://mayexin.xyz/access"
    private const val ACCESS_ORIGIN = "https://mayexin.xyz"
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private class Jar : CookieJar {
        private val store = ConcurrentHashMap<String, List<Cookie>>()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            store[url.host] = cookies
        }
        override fun loadForRequest(url: HttpUrl): List<Cookie> = store[url.host].orEmpty()
    }

    private fun newClient(): OkHttpClient = OkHttpClient.Builder()
        .cookieJar(Jar())
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val rankClient = newClient()
    private val accessClient = newClient()

    @Volatile private var rankCsrf: String? = null
    @Volatile private var accessCsrf: String? = null
    @Volatile private var presenceCsrf: String? = null
    private val pageId = "xiaoyu" + System.currentTimeMillis() / 1000

    private fun builder(url: String, origin: String, referer: String): Request.Builder =
        Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .header("Origin", origin)
            .header("Referer", referer)

    private fun bodyText(client: OkHttpClient, req: Request): Pair<Int, String> =
        client.newCall(req).execute().use { r -> r.code to (r.body?.string().orEmpty()) }

    // ---------------------------------------------------------------- 排名

    private fun rankSession(): String? {
        val (_, text) = bodyText(rankClient, builder("$RANK_BASE/api/session", RANK_ORIGIN, "$RANK_BASE/").get().build())
        val csrf = runCatching { JSONObject(text).optString("csrf") }.getOrNull()
        if (!csrf.isNullOrBlank()) rankCsrf = csrf
        return rankCsrf
    }

    private fun rankQuery(value: String, mode: String): JSONObject {
        fun post(csrf: String?): Pair<Int, JSONObject> {
            val body = JSONObject().put("input", value).put("mode", mode).toString()
            val req = builder("$RANK_BASE/api/query", RANK_ORIGIN, "$RANK_BASE/")
                .header("X-QB-CSRF", csrf ?: "")
                .post(body.toRequestBody(jsonType))
                .build()
            val (code, text) = bodyText(rankClient, req)
            return code to runCatching { JSONObject(text) }.getOrElse { JSONObject() }
        }
        var csrf = rankCsrf ?: rankSession()
        var result = post(csrf)
        if (result.first >= 400 && result.second.toString().lowercase().contains("csrf")) {
            rankCsrf = null
            csrf = rankSession()
            result = post(csrf)
        }
        return result.second
    }

    private fun rankJob(id: String): JSONObject {
        val (_, text) = bodyText(
            rankClient,
            builder("$RANK_BASE/api/jobs/$id", RANK_ORIGIN, "$RANK_BASE/").get().build(),
        )
        return runCatching { JSONObject(text) }.getOrElse { JSONObject() }
    }

    private fun rankFull(value: String, mode: String): JSONObject {
        val q = rankQuery(value, mode)
        val id = q.optString("id")
        if (id.isBlank()) {
            return JSONObject().put("ok", false)
                .put("error", q.optString("error").ifBlank { "提交失败" })
                .put("raw", q)
        }
        val started = System.currentTimeMillis()
        while (System.currentTimeMillis() - started < 90_000) {
            val j = rankJob(id)
            when (j.optString("status")) {
                "succeeded" -> return JSONObject().put("ok", true)
                    .put("result", j.optJSONObject("result") ?: JSONObject())
                    .put("raw", j)
                "failed" -> return JSONObject().put("ok", false)
                    .put("error", j.optString("error").ifBlank { "查询失败" })
                    .put("raw", j)
            }
            try {
                Thread.sleep(1000)
            } catch (_: InterruptedException) {
                break
            }
        }
        return JSONObject().put("ok", false).put("error", "轮询超时")
            .put("raw", JSONObject().put("id", id))
    }

    // ---------------------------------------------------------------- 访问任务

    private val csrfRe = Regex("name=\"csrf\"\\s+value=\"([^\"]+)\"")
    private val presenceRe = Regex("data-presence-csrf=\"([^\"]+)\"")

    private fun accessHome(): String {
        val (_, html) = bodyText(accessClient, builder("$ACCESS_BASE/", ACCESS_ORIGIN, "$ACCESS_BASE/").get().build())
        csrfRe.find(html)?.let { accessCsrf = it.groupValues[1] }
        presenceRe.find(html)?.let {
            presenceCsrf = it.groupValues[1]
            if (accessCsrf.isNullOrBlank()) accessCsrf = it.groupValues[1]
        }
        return html
    }

    private fun accessAvailability(): JSONObject {
        val (_, text) = bodyText(
            accessClient,
            builder("$ACCESS_BASE/availability/", ACCESS_ORIGIN, "$ACCESS_BASE/").get().build(),
        )
        return runCatching { JSONObject(text) }.getOrElse { JSONObject() }
    }

    private fun strip(s: String): String = s.replace(Regex("<[^>]+>"), " ")
        .replace(Regex("\\s+"), " ").trim()

    private fun accessTasks(): List<JSONObject> {
        val html = accessHome()
        val out = ArrayList<JSONObject>()
        Regex("<article class=\"card task\">([\\s\\S]*?)</article>").findAll(html).forEach { m ->
            val block = m.groupValues[1]
            val target = Regex("<p class=\"task-target\">([\\s\\S]*?)</p>").find(block)?.let { strip(it.groupValues[1]) }.orEmpty()
            val status = Regex("<span class=\"pill[^\"]*\">([\\s\\S]*?)</span>").find(block)?.let { strip(it.groupValues[1]) }.orEmpty()
            val counts = Regex("<div class=\"task-counts\">([\\s\\S]*?)</div>").find(block)?.let { strip(it.groupValues[1]) }.orEmpty()
            var done = 0
            var total = 0
            Regex("(\\d+)\\s*/\\s*(\\d+)\\s*已处理").find(counts)?.let {
                done = it.groupValues[1].toIntOrNull() ?: 0
                total = it.groupValues[2].toIntOrNull() ?: 0
            }
            var ok = 0
            var fail = 0
            var skip = 0
            Regex("成功\\s*(\\d+)\\s*·\\s*失败\\s*(\\d+)\\s*·\\s*未执行\\s*(\\d+)").find(counts)?.let {
                ok = it.groupValues[1].toIntOrNull() ?: 0
                fail = it.groupValues[2].toIntOrNull() ?: 0
                skip = it.groupValues[3].toIntOrNull() ?: 0
            }
            out.add(
                JSONObject().put("target", target).put("status", status).put("done", done)
                    .put("total", total).put("ok", ok).put("fail", fail).put("skip", skip),
            )
        }
        return out
    }

    private fun accessState(): JSONObject {
        val html = accessHome()
        var assigned = 0
        var quota = 0
        Regex("已分配\\s*<b>(\\d+)/(\\d+)</b>").find(html)?.let {
            assigned = it.groupValues[1].toIntOrNull() ?: 0
            quota = it.groupValues[2].toIntOrNull() ?: 0
        }
        val available = html.contains("data-available")
        val av = accessAvailability()
        return JSONObject()
            .put("csrf", accessCsrf ?: "")
            .put("assigned", assigned)
            .put("quota", quota)
            .put("available", available)
            .put("count", av.optInt("count", -1))
            .put("tasks", org.json.JSONArray(accessTasks()))
    }

    private fun accessPresence(active: Boolean): JSONObject {
        if (accessCsrf.isNullOrBlank()) accessHome()
        val form = FormBody.Builder()
            .add("csrf", accessCsrf ?: "")
            .add("page", pageId)
            .add("active", if (active) "1" else "0")
            .build()
        val (code, text) = bodyText(
            accessClient,
            builder("$ACCESS_BASE/presence/", ACCESS_ORIGIN, "$ACCESS_BASE/").post(form).build(),
        )
        return runCatching { JSONObject(text) }.getOrElse {
            JSONObject().put("error", text.take(200)).put("status", code)
        }
    }

    private fun accessSubmit(mode: String, target: String, strategy: String, names: String): JSONObject {
        if (accessCsrf.isNullOrBlank()) accessHome()
        val form = FormBody.Builder()
            .add("csrf", accessCsrf ?: "")
            .add("mode", mode)
            .add("target", target)
            .add("strategy", strategy)
        if (names.isNotBlank()) form.add("names", names)
        val req = builder("$ACCESS_BASE/", ACCESS_ORIGIN, "$ACCESS_BASE/")
            .header("Accept", "text/html,application/xhtml+xml")
            .post(form.build())
            .build()
        val (code, _) = bodyText(accessClient, req)
        val ok = code in 200..399
        return JSONObject().put("ok", ok).put("status", code)
            .put("location", "")
            .put("message", if (ok) "任务已提交" else "提交被拒（HTTP $code）")
    }

    // ---------------------------------------------------------------- 路由

    /** 页面通过 QBTool 桥调用；返回 (HTTP 状态码, JSON 文本)。 */
    fun handle(method: String, path: String, body: String): Pair<Int, String> {
        val uri = runCatching { java.net.URI("https://xiaoyu.local$path") }.getOrNull()
            ?: return 400 to """{"error":"bad path"}"""
        val p = uri.path.orEmpty()
        val query = HashMap<String, String>()
        uri.rawQuery?.split("&")?.forEach { kv ->
            if (kv.isNotBlank()) {
                val i = kv.indexOf('=')
                if (i > 0) {
                    query[URLDecoder.decode(kv.substring(0, i), "UTF-8")] =
                        URLDecoder.decode(kv.substring(i + 1), "UTF-8")
                }
            }
        }
        val bodyJson = runCatching { if (body.isBlank()) JSONObject() else JSONObject(body) }
            .getOrElse { JSONObject() }

        val payload: JSONObject = runCatching {
            when {
                p == "/api/ping" -> JSONObject().put("ok", true).put("uptime", 0)

                p.startsWith("/api/rank/jobs/") ->
                    rankJob(URLDecoder.decode(p.removePrefix("/api/rank/jobs/"), "UTF-8"))

                p == "/api/rank/session" -> {
                    val csrf = rankSession()
                    JSONObject().put("csrf", csrf ?: "").put("authenticated", csrf != null)
                }

                p == "/api/rank/full" -> {
                    val value = query["input"].orEmpty().trim()
                    val mode = query["mode"].orEmpty().ifBlank { "forward" }
                    if (value.isBlank()) JSONObject().put("ok", false).put("error", "缺少 input")
                    else rankFull(value, mode)
                }

                p == "/api/access/state" -> accessState()
                p == "/api/access/availability" -> accessAvailability()
                p == "/api/access/tasks" -> JSONObject().put("tasks", org.json.JSONArray(accessTasks()))
                p == "/api/access/presence" ->
                    accessPresence(bodyJson.optString("active", "1") != "0")
                p == "/api/access/submit" -> {
                    val target = bodyJson.optString("target").trim()
                    if (target.isBlank()) JSONObject().put("ok", false).put("error", "缺少 target")
                    else accessSubmit(
                        mode = bodyJson.optString("mode").ifBlank { "number" },
                        target = target,
                        strategy = bodyJson.optString("strategy").ifBlank { "profile" },
                        names = bodyJson.optString("names"),
                    )
                }

                method == "POST" && p == "/api/rank/query" -> {
                    val value = bodyJson.optString("input").trim()
                    if (value.isBlank()) JSONObject().put("error", "缺少 input")
                    else rankQuery(value, bodyJson.optString("mode").ifBlank { "forward" })
                }

                else -> return 404 to JSONObject().put("error", "not found").put("path", p).toString()
            }
        }.getOrElse {
            JSONObject().put("error", "${it.javaClass.simpleName}: ${it.message}")
        }
        return 200 to payload.toString()
    }
}
