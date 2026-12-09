package com.example.kernelsustyleuikit.app211

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Api {
    const val BASE = "http://189.105.81.196:8080"
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    /** 下载安装包用：几十 MB，读超时放宽到 5 分钟。 */
    private val downloadClient = client.newBuilder()
        .readTimeout(5, TimeUnit.MINUTES)
        .build()

    class ApiException(val status: Int, override val message: String) : Exception(message)

    private fun detailOf(text: String, status: Int): String {
        if (text.isBlank()) return "请求失败（HTTP $status）"
        return runCatching {
            val o = JSONObject(text)
            val d = o.optString("detail")
            if (d.isNotBlank()) d else o.optString("message").ifBlank { "请求失败（HTTP $status）" }
        }.getOrElse { "请求失败（HTTP $status）" }
    }

    private suspend fun exec(req: Request): String = withContext(Dispatchers.IO) {
        try {
            client.newCall(req).execute().use { resp ->
                val text = resp.body.string()
                if (!resp.isSuccessful) throw ApiException(resp.code, detailOf(text, resp.code))
                text
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: java.io.IOException) {
            throw ApiException(0, "连不上服务器，检查网络后重试")
        }
    }

    private fun obj(vararg pairs: Pair<String, Any?>): String {
        val o = JSONObject()
        for ((k, v) in pairs) if (v != null) o.put(k, v)
        return o.toString()
    }

    suspend fun health(): Boolean = runCatching {
        exec(Request.Builder().url("$BASE/api/v1/health").build())
        true
    }.getOrDefault(false)

    /** purpose: register（默认）| reset（找回账号） */
    suspend fun sendCode(email: String, purpose: String = "register"): String? {
        val text = exec(
            Request.Builder().url("$BASE/api/v1/auth/send_code")
                .post(obj("email" to email, "purpose" to purpose).toRequestBody(jsonType)).build()
        )
        return runCatching { JSONObject(text).optString("dev_code").ifBlank { null } }.getOrNull()
    }

    suspend fun resetPassword(email: String, password: String, code: String) {
        exec(
            Request.Builder().url("$BASE/api/v1/auth/reset_password")
                .post(
                    obj("email" to email, "password" to password, "code" to code)
                        .toRequestBody(jsonType),
                ).build(),
        )
    }

    private fun authOf(text: String): AuthResult {
        val o = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        val token = o.optString("token").ifBlank {
            o.optJSONObject("data")?.optString("token").orEmpty()
        }
        if (token.isBlank()) throw ApiException(0, "服务器没返回登录凭证")
        val u = o.optJSONObject("user") ?: o.optJSONObject("data")?.optJSONObject("user")
        return AuthResult(
            token = token,
            email = u?.optString("email").orEmpty(),
            nick = u?.optString("nick").orEmpty(),
        )
    }

    suspend fun login(email: String, password: String): AuthResult {
        val text = exec(
            Request.Builder().url("$BASE/api/v1/auth/login")
                .post(obj("email" to email, "password" to password).toRequestBody(jsonType)).build()
        )
        return authOf(text)
    }

    suspend fun register(email: String, password: String, nick: String, code: String): AuthResult {
        val text = exec(
            Request.Builder().url("$BASE/api/v1/auth/register")
                .post(obj("email" to email, "password" to password, "nick" to nick, "code" to code).toRequestBody(jsonType)).build()
        )
        return authOf(text)
    }

    suspend fun announce(): Announce? {
        val text = runCatching { exec(get("/api/v1/announcement/latest", null)) }.getOrNull() ?: return null
        return runCatching {
            val o = JSONObject(text)
            Announce(
                title = o.optString("title").ifBlank { "小雨电竞 · 运营公告" },
                summary = o.optString("summary"),
                content = o.optString("content"),
            )
        }.getOrNull()?.takeIf { it.content.isNotBlank() || it.summary.isNotBlank() }
    }

    /** 服务器上的最新版本；没配置或解析失败返回 null。 */
    suspend fun appVersion(): AppVersion? {
        val text = runCatching { exec(get("/api/v1/version", null)) }.getOrNull() ?: return null
        return runCatching {
            val o = JSONObject(text)
            AppVersion(
                code = o.optInt("version_code"),
                name = o.optString("version_name"),
                force = o.optBoolean("force"),
                url = o.optString("url"),
                notes = o.optString("notes"),
            )
        }.getOrNull()?.takeIf { it.code > 0 && it.url.isNotBlank() }
    }

    suspend fun downloadApk(dest: java.io.File, url: String) = withContext(Dispatchers.IO) {
        downloadTo(dest, url)
    }

    private fun get(path: String, token: String?): Request =
        Request.Builder().url("$BASE$path")
            .apply { if (!token.isNullOrBlank()) header("Authorization", "Bearer $token") }
            .get().build()

    // ---------------------------------------------------------------- 客服
    suspend fun serviceAgents(token: String?): ServiceAgents {
        val text = exec(get("/api/v1/service/agents", token))
        val o = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let {
                ServiceAgent(
                    id = it.optInt("id"),
                    nick = it.optString("nick"),
                    avatar = it.optString("avatar"),
                    online = it.optBoolean("online"),
                    unread = it.optInt("unread"),
                    lastMessage = it.optString("last_message"),
                )
            }
        }
        val meAgent = o.optJSONObject("me")?.optBoolean("is_agent") ?: false
        return ServiceAgents(items, meAgent)
    }

    suspend fun serviceChat(token: String, agentId: Int, afterId: Int = 0): ServiceChat {
        val text = exec(get("/api/v1/service/chat?agent_id=$agentId&after_id=$afterId", token))
        val o = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        return ServiceChat(
            threadId = o.optInt("thread_id"),
            items = parseMessages(o.optJSONArray("items")),
            readUpto = o.optInt("read_upto"),
        )
    }

    suspend fun serviceSend(token: String, agentId: Int, body: String) {
        exec(
            Request.Builder().url("$BASE/api/v1/service/chat")
                .post(obj("agent_id" to agentId, "body" to body).toRequestBody(jsonType))
                .apply { header("Authorization", "Bearer $token") }.build()
        )
    }

    suspend fun serviceInbox(token: String): List<ServiceThread> {
        val text = exec(get("/api/v1/service/inbox", token))
        val arr = runCatching { JSONObject(text).optJSONArray("items") }.getOrNull() ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let {
                ServiceThread(
                    threadId = it.optInt("thread_id"),
                    nick = it.optString("nick"),
                    avatar = it.optString("avatar"),
                    lastMessage = it.optString("last_message"),
                    unread = it.optInt("unread"),
                    updatedAt = it.optString("updated_at"),
                )
            }
        }
    }

    suspend fun serviceInboxMessages(token: String, threadId: Int, afterId: Int = 0): ServiceInboxMessages {
        val text = exec(get("/api/v1/service/inbox/messages?thread_id=$threadId&after_id=$afterId", token))
        val o = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        return ServiceInboxMessages(
            items = parseMessages(o.optJSONArray("items")),
            readUpto = o.optInt("read_upto"),
        )
    }

    suspend fun serviceReply(token: String, threadId: Int, body: String) {
        exec(
            Request.Builder().url("$BASE/api/v1/service/inbox/reply")
                .post(obj("thread_id" to threadId, "body" to body).toRequestBody(jsonType))
                .apply { header("Authorization", "Bearer $token") }.build()
        )
    }

    // ---------------------------------------------------------------- 在线心跳
    /** 前台心跳：只在 App 打开时调用；offline=true 表示切到后台，立即下线。 */
    suspend fun presence(token: String, offline: Boolean = false) {
        exec(
            Request.Builder().url("$BASE/api/v1/presence" + if (offline) "?offline=1" else "")
                .post("".toRequestBody(jsonType))
                .apply { header("Authorization", "Bearer $token") }.build()
        )
    }

    // ---------------------------------------------------------------- 抽奖
    suspend fun lottery(token: String): LotteryInfo {
        val o = runCatching { JSONObject(exec(get("/api/v1/lottery", token))) }.getOrDefault(JSONObject())
        fun wheel(key: String): LotteryWheel {
            val w = o.optJSONObject(key) ?: JSONObject()
            val arr = w.optJSONArray("items") ?: JSONArray()
            val items = (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let {
                    LotteryPrize(it.optInt("id"), it.optString("name"), it.optString("kind"), it.optInt("value"))
                }
            }
            return LotteryWheel(w.optInt("cost"), items)
        }
        val sc = o.optJSONObject("scratch") ?: JSONObject()
        val scArr = sc.optJSONArray("items") ?: JSONArray()
        val scItems = (0 until scArr.length()).mapNotNull { i ->
            scArr.optJSONObject(i)?.let {
                LotteryPrize(it.optInt("id"), it.optString("name"), it.optString("kind"), it.optInt("value"))
            }
        }
        return LotteryInfo(
            points = o.optInt("points"),
            tickets = o.optInt("tickets"),
            canCheckin = o.optBoolean("can_checkin"),
            checkinReward = o.optInt("checkin_reward"),
            free = wheel("free"),
            paid = wheel("paid"),
            scratchCost = sc.optInt("cost", 1),
            scratchFree = sc.optBoolean("free_available"),
            scratchItems = scItems,
            winners = parseWinners(o.optJSONArray("winners")),
        )
    }

    suspend fun lotteryCheckin(token: String): LotteryCheckin {
        val o = runCatching {
            JSONObject(exec(Request.Builder().url("$BASE/api/v1/lottery/checkin").post("".toRequestBody(jsonType))
                .apply { header("Authorization", "Bearer $token") }.build()))
        }.getOrDefault(JSONObject())
        return LotteryCheckin(o.optInt("reward"), o.optInt("points"))
    }

    suspend fun boxInfo(token: String): BoxInfo {
        val o = JSONObject(exec(get("/api/v1/box", token)))
        val r = o.optJSONObject("round") ?: JSONObject()
        val arr = o.optJSONArray("slots") ?: JSONArray()
        val slots = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let {
                BoxSlot(
                    no = it.optInt("no"),
                    opened = it.optInt("opened") == 1 || it.optBoolean("opened"),
                    prize = it.optString("prize"),
                    byMe = it.optBoolean("by_me"),
                    by = it.optString("by"),
                )
            }
        }
        return BoxInfo(
            total = r.optInt("total"),
            opened = r.optInt("opened"),
            hidden = r.optBoolean("hidden"),
            slots = slots,
            cost = o.optInt("cost", 1),
            points = o.optInt("points"),
            tickets = o.optInt("tickets"),
            roundId = r.optInt("id"),
            winners = parseWinners(o.optJSONArray("winners")),
        )
    }

    suspend fun boxOpen(token: String, no: Int): BoxOpened {
        val o = JSONObject(
            exec(
                Request.Builder().url("$BASE/api/v1/box/open")
                    .post(obj("no" to no).toRequestBody(jsonType))
                    .apply { header("Authorization", "Bearer $token") }.build()
            )
        )
        val p = o.optJSONObject("prize") ?: JSONObject()
        return BoxOpened(
            no = o.optInt("no"),
            name = p.optString("name"),
            kind = p.optString("kind"),
            value = p.optInt("value"),
            code = p.optString("code"),
            left = o.optInt("left"),
            hidden = o.optBoolean("hidden"),
            points = o.optInt("points"),
            tickets = o.optInt("tickets"),
            cardName = p.optString("card_name"),
            cardContent = p.optString("card_content"),
            project = p.optString("project"),
        )
    }

    suspend fun lotteryRedeem(token: String, code: String): LotteryRedeemResult {
        val o = JSONObject(
            exec(
                Request.Builder().url("$BASE/api/v1/lottery/redeem")
                    .post(obj("code" to code).toRequestBody(jsonType))
                    .apply { header("Authorization", "Bearer $token") }.build()
            )
        )
        return LotteryRedeemResult(
            kind = o.optString("kind"),
            value = o.optInt("value"),
            points = o.optInt("points"),
            tickets = o.optInt("tickets"),
        )
    }

    suspend fun lotteryScratch(token: String): LotteryScratch {
        val o = JSONObject(
            exec(
                Request.Builder().url("$BASE/api/v1/lottery/scratch")
                    .post("".toRequestBody(jsonType))
                    .apply { header("Authorization", "Bearer $token") }.build()
            )
        )
        val p = o.optJSONObject("prize") ?: JSONObject()
        return LotteryScratch(
            name = p.optString("name"),
            kind = p.optString("kind"),
            value = p.optInt("value"),
            code = p.optString("code"),
            free = o.optBoolean("free"),
            cost = o.optInt("cost"),
            points = o.optInt("points"),
            tickets = o.optInt("tickets"),
            cardName = p.optString("card_name"),
            cardContent = p.optString("card_content"),
            project = p.optString("project"),
        )
    }

    suspend fun lotteryDraw(token: String, mode: String): LotteryResult {
        val o = JSONObject(
            exec(Request.Builder().url("$BASE/api/v1/lottery/draw")
                .post(obj("mode" to mode).toRequestBody(jsonType))
                .apply { header("Authorization", "Bearer $token") }.build())
        )
        val p = o.optJSONObject("prize") ?: JSONObject()
        return LotteryResult(
            index = o.optInt("index"),
            name = p.optString("name"),
            kind = p.optString("kind"),
            value = p.optInt("value"),
            code = p.optString("code"),
            points = o.optInt("points"),
            tickets = o.optInt("tickets"),
            cardName = p.optString("card_name"),
            cardContent = p.optString("card_content"),
            project = p.optString("project"),
        )
    }

    private fun parseWinners(arr: JSONArray?): List<Winner> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let {
                Winner(
                    nick = it.optString("nick"),
                    prize = it.optString("prize"),
                    kind = it.optString("kind"),
                    createdAt = it.optString("created_at"),
                )
            }
        }
    }

    private fun parseMessages(arr: JSONArray?): List<ServiceMessage> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let {
                ServiceMessage(
                    id = it.optInt("id"),
                    sender = it.optString("sender"),
                    body = it.optString("body"),
                    createdAt = it.optString("created_at"),
                    read = it.optInt("read") == 1 || it.optBoolean("read"),
                    kind = it.optString("kind").ifBlank { "text" },
                    mediaUrl = it.optString("media_url"),
                )
            }
        }
    }


    suspend fun startModules(): List<StartModule> {
        val text = exec(get("/api/v1/start/modules", null))
        val arr: JSONArray = runCatching {
            JSONObject(text).optJSONArray("items") ?: JSONArray()
        }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            StartModule(
                id = o.optInt("id"),
                title = o.optString("title"),
                description = o.optString("description"),
                badge = o.optInt("badge"),
                online = o.optBoolean("online", true),
                hasSo = o.optBoolean("has_so"),
                soName = o.optString("so_name"),
                soUrl = o.optString("so_url"),
                soSize = o.optLong("so_size"),
                hasApk = o.optBoolean("has_apk"),
                apkUrl = o.optString("apk_url"),
                apkSize = o.optLong("apk_size"),
                modulePkg = o.optString("module_pkg"),
            ).takeIf { it.title.isNotBlank() }
        }
    }

    /** 下载模块 SO 到本地文件（兼容旧流程）。 */
    suspend fun downloadStartModuleSo(moduleId: Int, dest: java.io.File) = withContext(Dispatchers.IO) {
        downloadTo(dest, "$BASE/api/v1/start/modules/$moduleId/so")
    }

    /** 下载服务器打好的模块 APK（无 Root 安装注入）。 */
    suspend fun downloadStartModuleApk(moduleId: Int, dest: java.io.File) = withContext(Dispatchers.IO) {
        downloadTo(dest, "$BASE/api/v1/start/modules/$moduleId/apk")
    }

    private fun downloadTo(dest: java.io.File, url: String) {
        dest.parentFile?.mkdirs()
        val req = Request.Builder().url(url).get().build()
        try {
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val text = resp.body.string()
                    throw ApiException(resp.code, detailOf(text, resp.code))
                }
                val body = resp.body ?: throw ApiException(0, "空响应")
                dest.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: java.io.IOException) {
            throw ApiException(0, "下载失败，检查网络后重试")
        }
    }
}

data class AuthResult(val token: String, val email: String, val nick: String)

data class Announce(val title: String, val summary: String, val content: String)

data class AppVersion(
    val code: Int,
    val name: String,
    val force: Boolean,
    val url: String,
    val notes: String,
)

data class StartModule(
    val id: Int,
    val title: String,
    val description: String,
    val badge: Int,
    val online: Boolean,
    val hasSo: Boolean = false,
    val soName: String = "",
    val soUrl: String = "",
    val soSize: Long = 0L,
    val hasApk: Boolean = false,
    val apkUrl: String = "",
    val apkSize: Long = 0L,
    val modulePkg: String = "",
)

data class ServiceAgent(
    val id: Int,
    val nick: String,
    val avatar: String,
    val online: Boolean,
    val unread: Int = 0,
    val lastMessage: String = "",
)

data class ServiceAgents(val items: List<ServiceAgent>, val meIsAgent: Boolean)

data class ServiceMessage(
    val id: Int,
    val sender: String,
    val body: String,
    val createdAt: String,
    val read: Boolean = false,
    val kind: String = "text",
    val mediaUrl: String = "",
)

data class ServiceChat(
    val threadId: Int,
    val items: List<ServiceMessage>,
    val readUpto: Int = 0,
)

data class ServiceInboxMessages(
    val items: List<ServiceMessage>,
    val readUpto: Int = 0,
)

data class ServiceThread(
    val threadId: Int,
    val nick: String,
    val avatar: String,
    val lastMessage: String,
    val unread: Int,
    val updatedAt: String,
)

data class LotteryPrize(val id: Int, val name: String, val kind: String, val value: Int)

data class LotteryWheel(val cost: Int, val items: List<LotteryPrize>)

data class LotteryInfo(
    val points: Int,
    val tickets: Int,
    val canCheckin: Boolean,
    val checkinReward: Int,
    val free: LotteryWheel,
    val paid: LotteryWheel,
    val scratchCost: Int = 1,
    val scratchFree: Boolean = false,
    val scratchItems: List<LotteryPrize> = emptyList(),
    val winners: List<Winner> = emptyList(),
)

data class Winner(
    val nick: String,
    val prize: String,
    val kind: String,
    val createdAt: String,
)

data class LotteryScratch(
    val name: String,
    val kind: String,
    val value: Int,
    val code: String = "",
    val free: Boolean,
    val cost: Int,
    val points: Int,
    val tickets: Int,
    // 后端 new：卡名 / 卡密正文 / 归属项目，可能为空
    val cardName: String = "",
    val cardContent: String = "",
    val project: String = "",
)

data class LotteryCheckin(val reward: Int, val points: Int)

data class LotteryRedeemResult(
    val kind: String,
    val value: Int,
    val points: Int,
    val tickets: Int,
)

data class LotteryResult(
    val index: Int,
    val name: String,
    val kind: String,
    val value: Int,
    val code: String = "",
    val points: Int,
    val tickets: Int,
    // 后端 new：卡名 / 卡密正文 / 归属项目，可能为空
    val cardName: String = "",
    val cardContent: String = "",
    val project: String = "",
)

data class BoxSlot(
    val no: Int,
    val opened: Boolean,
    val prize: String,
    val byMe: Boolean,
    val by: String,
)

data class BoxInfo(
    val total: Int,
    val opened: Int,
    val hidden: Boolean,
    val slots: List<BoxSlot>,
    val cost: Int,
    val points: Int,
    val tickets: Int,
    val roundId: Int = 0,
    val winners: List<Winner> = emptyList(),
)

data class BoxOpened(
    val no: Int,
    val name: String,
    val kind: String,
    val value: Int,
    val code: String = "",
    val left: Int,
    val hidden: Boolean,
    val points: Int,
    val tickets: Int,
    // 后端 new：卡名 / 卡密正文 / 归属项目，可能为空
    val cardName: String = "",
    val cardContent: String = "",
    val project: String = "",
)
