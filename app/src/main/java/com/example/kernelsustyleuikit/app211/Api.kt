package com.example.kernelsustyleuikit.app211

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Api {
    /** 线上默认；CI 手动发版可用 -PxyApiBase 临时指向测试后端（raw: 前缀 = 未加密的测试地址）。 */
    val BASE: String = com.example.kernelsustyleuikit.BuildConfig.API_BASE
        .let { if (it.startsWith("raw:")) it.substring(4) else Crypt.s(it) }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    // 头像上传是几 MB 的 multipart，25 秒写超时在弱网下会先超时（服务端其实已经收下），
    // 单独放宽，避免「上传成功却提示连不上服务器」。
    private val uploadClient = client.newBuilder()
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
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

    private suspend fun exec(req: Request, http: OkHttpClient = client): String = withContext(Dispatchers.IO) {
        try {
            http.newCall(req).execute().use { resp ->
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
            avatar = u?.optString("avatar").orEmpty(),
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

    /** 拉一次自己的资料：换设备或后台改过昵称/头像时同步本地会话。 */
    suspend fun me(token: String): AuthResult = userOf(exec(get("/api/v1/auth/me", token)), token)

    /** 改昵称：成功后返回新的用户信息（token 不变）。 */
    suspend fun updateNickname(token: String, nick: String): AuthResult {
        val text = exec(
            Request.Builder().url("$BASE/api/v1/profile/nickname")
                .post(obj("nick" to nick).toRequestBody(jsonType))
                .apply { header("Authorization", "Bearer $token") }.build()
        )
        return userOf(text, token)
    }

    /** 从后台配的候选头像里挑一个。 */
    suspend fun updateAvatar(token: String, url: String): AuthResult {
        val text = exec(
            Request.Builder().url("$BASE/api/v1/profile/avatar")
                .post(obj("url" to url).toRequestBody(jsonType))
                .apply { header("Authorization", "Bearer $token") }.build()
        )
        return userOf(text, token)
    }

    /** 自己上传头像：jpg / png / webp，3MB 以内，服务端会再看文件头。 */
    suspend fun uploadAvatar(token: String, bytes: ByteArray, mime: String): AuthResult {
        val ext = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "avatar.$ext", bytes.toRequestBody(mime.toMediaType()))
            .build()
        val text = exec(
            Request.Builder().url("$BASE/api/v1/profile/avatar")
                .post(body)
                .apply { header("Authorization", "Bearer $token") }.build(),
            uploadClient,
        )
        return userOf(text, token)
    }

    private fun flagOn(o: JSONObject, key: String): Boolean {
        if (!o.has(key)) return true
        return when (o.optString(key).trim().lowercase()) {
            "0", "false", "off", "no" -> false
            else -> true
        }
    }

    private fun userOf(text: String, token: String): AuthResult {
        val o = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        val u = o.optJSONObject("user") ?: JSONObject()
        return AuthResult(
            token = token,
            email = u.optString("email"),
            nick = u.optString("nick"),
            avatar = u.optString("avatar"),
        )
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

    /**
     * App 配置（/api/v1/config 是扁平的 k→v 表）。读不到就全用缺省值，
     * 所以「参数 · 教学」入口在断网时也能打开默认链接。
     */
    suspend fun config(): AppConfig {
        val o = runCatching { JSONObject(exec(get("/api/v1/config", null))) }.getOrNull()
            ?: return AppConfig()
        return AppConfig(
            // 键存在且为空 = 后台主动隐藏入口；键不存在（旧后端）= 用默认链接
            tutorialUrl = if (o.has("tutorial_url")) o.optString("tutorial_url").trim()
            else AppConfig.DEFAULT_TUTORIAL_URL,
            tutorialMirrorUrl = if (o.has("tutorial_mirror_url")) o.optString("tutorial_mirror_url").trim()
            else AppConfig.DEFAULT_TUTORIAL_MIRROR_URL,
            afterSaleGroup = if (o.has("poxiao_after_sale_group")) o.optString("poxiao_after_sale_group").trim()
            else AppConfig.DEFAULT_AFTER_SALE_GROUP,
            chatGroup = if (o.has("poxiao_chat_group")) o.optString("poxiao_chat_group").trim()
            else AppConfig.DEFAULT_CHAT_GROUP,
            profileNickEdit = flagOn(o, "profile_nick_edit"),
            profileAvatarEdit = flagOn(o, "profile_avatar_edit"),
            lotteryTenEnabled = flagOn(o, "lottery_ten_enabled"),
            lotteryTenCost = o.optInt("lottery_ten_cost", 10).takeIf { it > 0 } ?: 10,
            avatarPresets = o.optString("avatar_presets")
                .split('\n', ',', ' ')
                .map { it.trim() }
                .filter { it.startsWith("http://") || it.startsWith("https://") },
        )
    }

    /**
     * 破晓参数/教学页内容：9 张参数图 + 2 个视频。
     * 接口拿不到、解析失败或列表为空都用内置默认，页面不会白屏。
     */
    suspend fun tutorial(): TutorialData {
        val text = runCatching { exec(get("/api/v1/tutorial", null)) }.getOrNull()
        return runCatching {
            val o = JSONObject(text ?: "")
            TutorialData(
                version = o.optString("version").trim(),
                images = parseTutorialItems(o.optJSONArray("images")),
                videos = parseTutorialItems(o.optJSONArray("videos")),
            )
        }.getOrNull()?.takeIf { it.images.isNotEmpty() || it.videos.isNotEmpty() }
            ?: TutorialData.Default
    }

    private fun parseTutorialItems(arr: JSONArray?): List<TutorialItem> =
        (0 until (arr?.length() ?: 0)).mapNotNull { i ->
            arr?.optJSONObject(i)?.let { o ->
                val url = o.optString("url").trim()
                url.takeIf { it.isNotBlank() }?.let {
                    TutorialItem(name = o.optString("name").trim().ifBlank { "破晓教学" }, url = it)
                }
            }
        }

    /** 服务器上的最新版本；没配置或解析失败返回 null。 */    suspend fun appVersion(): AppVersion? {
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
            // 老后端还没这字段时按默认 1000 算，弹层价格才不会串
            pointsPerTicket = o.optInt("points_per_ticket", 1000).takeIf { it > 0 } ?: 1000,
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
            pointsPerTicket = o.optInt("points_per_ticket", 1000).takeIf { it > 0 } ?: 1000,
            roundId = r.optInt("id"),
            winners = parseWinners(o.optJSONArray("winners")),
        )
    }

    suspend fun boxOpen(token: String, no: Int, pay: String? = null): BoxOpened {
        val o = JSONObject(
            exec(
                Request.Builder().url("$BASE/api/v1/box/open")
                    .post(obj("no" to no, "pay" to pay).toRequestBody(jsonType))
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

    /** 十连抽：一次扣费、服务端连发 10 次，返回 10 条结果。 */
    suspend fun lotteryDrawTen(token: String, pay: String?): TenDrawResult {
        val o = JSONObject(
            exec(
                Request.Builder().url("$BASE/api/v1/lottery/draw-ten")
                    .post(obj("mode" to "paid", "pay" to pay).toRequestBody(jsonType))
                    .apply { header("Authorization", "Bearer $token") }.build()
            )
        )
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let {
                LotteryResult(
                    index = it.optInt("index"),
                    name = it.optString("name"),
                    kind = it.optString("kind"),
                    value = it.optInt("value"),
                    code = it.optString("code"),
                    points = o.optInt("points"),
                    tickets = o.optInt("tickets"),
                    cardName = it.optString("card_name"),
                    cardContent = it.optString("card_content"),
                    project = it.optString("project"),
                )
            }
        }
        return TenDrawResult(items, o.optInt("points"), o.optInt("tickets"))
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

    suspend fun lotteryScratch(token: String, pay: String? = null): LotteryScratch {
        val o = JSONObject(
            exec(
                Request.Builder().url("$BASE/api/v1/lottery/scratch")
                    .post(obj("pay" to pay).toRequestBody(jsonType))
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

    suspend fun lotteryDraw(token: String, mode: String, pay: String? = null): LotteryResult {
        val o = JSONObject(
            exec(Request.Builder().url("$BASE/api/v1/lottery/draw")
                .post(obj("mode" to mode, "pay" to pay).toRequestBody(jsonType))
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

    /** 我的中奖记录，服务端已按时间倒序。 */
    suspend fun myPrizes(token: String): List<MyPrize> {
        val o = JSONObject(exec(get("/api/v1/lottery/my-prizes", token)))
        val arr = o.optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let {
                MyPrize(
                    id = it.optInt("id"),
                    prizeName = it.optString("prize_name"),
                    kind = it.optString("kind"),
                    cardName = it.optString("card_name"),
                    cardContent = it.optString("card_content"),
                    createdAt = it.optString("created_at"),
                )
            }
        }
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


    // ---------------------------------------------------------------- 注入库 / 游戏版本

    /** 有注入库的项目（小雨电竞 / 破晓 / Aevum …），来自注入库表。 */
    suspend fun injectProjects(): List<String> {
        val text = exec(get("/api/v1/inject/projects", null))
        val arr = runCatching { JSONObject(text).optJSONArray("items") ?: JSONArray() }
            .getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { arr.optString(it).ifBlank { null } }
    }

    /** 某项目下启用中的注入库；project 为空时返回全部。 */
    suspend fun injectLibs(project: String? = null): List<InjectLib> {
        val q = project?.takeIf { it.isNotBlank() }
            ?.let { "?project=" + java.net.URLEncoder.encode(it, "UTF-8") }
            .orEmpty()
        val text = exec(get("/api/v1/inject/libs$q", null))
        val arr = runCatching { JSONObject(text).optJSONArray("items") ?: JSONArray() }
            .getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            InjectLib(
                id = o.optInt("id"),
                project = o.optString("project"),
                name = o.optString("name"),
                version = o.optString("version"),
                versionCode = o.optLong("version_code"),
                abi = o.optString("abi"),
                entry = o.optString("entry"),
                targetPkg = o.optString("target_pkg"),
                fileName = o.optString("file_name"),
                size = o.optLong("size"),
                sha256 = o.optString("sha256"),
                notes = o.optString("notes"),
                url = o.optString("url"),
            ).takeIf { it.id > 0 && it.name.isNotBlank() }
        }
    }

    /** 下载注入库 SO 并校验 sha256；不匹配删文件并抛错。 */
    suspend fun downloadInjectLib(
        lib: InjectLib,
        dest: java.io.File,
        onProgress: (Float) -> Unit = {},
    ): java.io.File = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        downloadFile(dest, if (lib.url.startsWith("http")) lib.url else "$BASE${lib.url}", onProgress)
        if (lib.sha256.isNotBlank()) {
            val sum = sha256Of(dest)
            if (!sum.equals(lib.sha256, ignoreCase = true)) {
                dest.delete()
                throw ApiException(0, "SO 校验失败（sha256 不匹配），已删除下载文件")
            }
        }
        dest
    }

    /** 蓝奏云缓存的版本列表：app=bob 球球大作战，app=poxiao 破晓直装。 */
    suspend fun gameVersions(app: String = "bob"): GameVersions {
        val text = exec(get("/api/v1/game/versions?app=$app", null))
        val o = JSONObject(text)
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            val v = arr.optJSONObject(i) ?: return@mapNotNull null
            GameVersion(
                key = v.optString("key"),
                name = v.optString("name"),
                size = v.optLong("size"),
                source = v.optString("source"),
            ).takeIf { it.key.isNotBlank() }
        }
        return GameVersions(items, o.optString("updated_at"), o.optBoolean("stale"))
    }

    /** 下载某个版本 APK（后端 302 到蓝奏直链，OkHttp 自动跟）。 */
    suspend fun downloadGameApk(
        key: String,
        dest: java.io.File,
        app: String = "bob",
        onProgress: (Float) -> Unit = {},
    ): java.io.File = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        downloadFile(
            dest,
            "$BASE/api/v1/game/apk?key=" + java.net.URLEncoder.encode(key, "UTF-8") + "&app=$app",
            onProgress,
        )
        dest
    }

    private fun downloadFile(dest: java.io.File, url: String, onProgress: (Float) -> Unit) {
        val req = Request.Builder().url(url).get().build()
        try {
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val text = resp.body.string()
                    throw ApiException(resp.code, detailOf(text, resp.code))
                }
                val body = resp.body ?: throw ApiException(0, "空响应")
                val total = body.contentLength()
                var read = 0L
                body.byteStream().use { input ->
                    dest.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if (total > 0 && read < total) {
                    dest.delete()
                    throw ApiException(0, "下载不完整，请重试")
                }
            }
        } catch (e: ApiException) {
            dest.delete()
            throw e
        } catch (e: java.io.IOException) {
            dest.delete()
            throw ApiException(0, "下载失败，检查网络后重试")
        }
    }

    private fun sha256Of(file: java.io.File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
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

data class AuthResult(val token: String, val email: String, val nick: String, val avatar: String = "")

/**
 * App 配置：破晓参数/教学页的链接。
 * tutorialUrl 是网盘（App 顶部「网盘」按钮，系统浏览器打开）；
 * tutorialMirrorUrl 是网页版教学页，仅浏览器兜底，App 已改原生页面不再加载。
 */
data class AppConfig(
    val tutorialUrl: String = DEFAULT_TUTORIAL_URL,
    val tutorialMirrorUrl: String = DEFAULT_TUTORIAL_MIRROR_URL,
    val afterSaleGroup: String = DEFAULT_AFTER_SALE_GROUP,
    val chatGroup: String = DEFAULT_CHAT_GROUP,
    /** 用户能不能自己改昵称 / 头像：后台 app_config 的 profile_* 开关，缺键=允许 */
    val profileNickEdit: Boolean = true,
    val profileAvatarEdit: Boolean = true,
    /** 后台配的候选头像，一行一个 */
    val avatarPresets: List<String> = emptyList(),
    /** 收费盘十连抽：后台开了才显示按钮，cost 是十次共扣多少张券 */
    val lotteryTenEnabled: Boolean = false,
    val lotteryTenCost: Int = 10,
) {
    companion object {
        const val DEFAULT_AFTER_SALE_GROUP = "1137354980"
        const val DEFAULT_CHAT_GROUP = "640609402"

        // Crypt.s("https://share.feijipan.com/s/gUy7qCeY")
        val DEFAULT_TUTORIAL_URL = Crypt.s("FWguk+IVl0t+H6NM/3+OcyLFvEjjACmoEnF1kL5I7R06BoFbww==")

        // Crypt.s("http://189.105.81.196:8081/tutorial.html")
        val DEFAULT_TUTORIAL_MIRROR_URL = Crypt.s("FWguk6sAl1U1TuwPqmTGLnqB5AG0VD/7RS11l+Rb1xZkFq4Q8iWFeg==")
    }
}

/** 破晓教学内容里的一条（参数图或视频）。 */
data class TutorialItem(val name: String, val url: String)

/**
 * 破晓参数/教学页内容。version 是后端内容 hash，用来判断本地缓存要不要重下；
 * Default 与后端 db.DefaultTutorialJSON 一致，断网时也能看（version 为空 = 不触发缓存）。
 */
data class TutorialData(
    val version: String = "",
    val images: List<TutorialItem> = emptyList(),
    val videos: List<TutorialItem> = emptyList(),
) {
    companion object {
        // Crypt.s("https://11123.cn-nb2.rains3.com/xiaoyu/media/tutorial")
        private val CDN = Crypt.s("FWguk+IVl0s8RvMMqX+LeGbBtwqsHGaiE29pzfJA1Ut1HqNR4yTHey7LvFmtGnK/Em4zgv0=")

        val Default = TutorialData(
            images = listOf(
                TutorialItem("点吐 · 合球延迟", "$CDN/img/diantu-delay.jpg"),
                TutorialItem("交旋", "$CDN/img/jiaoxuan.webp"),
                TutorialItem("旋转", "$CDN/img/xuanzhuan.jpg"),
                TutorialItem("蛇手", "$CDN/img/sheshou.jpg"),
                TutorialItem("全局锁", "$CDN/img/quanju-lock.jpg"),
                TutorialItem("锁球", "$CDN/img/suoqiu.jpg"),
                TutorialItem("指挥端的双端", "$CDN/img/zhihui-dual.jpg"),
                TutorialItem("辅助端的双端", "$CDN/img/fuzhu-dual.jpg"),
                TutorialItem("外包", "$CDN/img/waibao.jpg"),
            ),
            videos = listOf(
                TutorialItem("破晓教程", "$CDN/poxiao-tutorial.mp4"),
                TutorialItem("脚本使用教程", "$CDN/script-tutorial.mp4"),
            ),
        )
    }
}

data class Announce(val title: String, val summary: String, val content: String)

data class AppVersion(
    val code: Int,
    val name: String,
    val force: Boolean,
    val url: String,
    val notes: String,
)

/** 后台注入库条目（/api/v1/inject/libs）。 */
data class InjectLib(
    val id: Int,
    val project: String,
    val name: String,
    val version: String,
    val versionCode: Long,
    val abi: String,
    val entry: String,
    val targetPkg: String,
    val fileName: String,
    val size: Long,
    val sha256: String,
    val notes: String,
    val url: String,
)

/** 蓝奏云里的一个安装包（球球大作战或破晓直装）。 */
data class GameVersion(
    val key: String,
    val name: String,
    val size: Long,
    val source: String = "",
)

data class GameVersions(
    val items: List<GameVersion>,
    val updatedAt: String,
    val stale: Boolean,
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
    val pointsPerTicket: Int = 1000,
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

/** 一条中奖记录（/api/v1/lottery/my-prizes）。cardContent 只有卡密类奖品才有。 */
data class MyPrize(
    val id: Int,
    val prizeName: String,
    val kind: String,
    val cardName: String,
    val cardContent: String,
    val createdAt: String,
)

data class LotteryRedeemResult(
    val kind: String,
    val value: Int,
    val points: Int,
    val tickets: Int,
)

data class TenDrawResult(val items: List<LotteryResult>, val points: Int, val tickets: Int)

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
    val pointsPerTicket: Int = 1000,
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
