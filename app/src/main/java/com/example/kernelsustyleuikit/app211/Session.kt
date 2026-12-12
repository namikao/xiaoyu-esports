package com.example.kernelsustyleuikit.app211

import android.content.Context

data class SessionData(val token: String, val email: String, val nick: String, val avatar: String = "")

object Session {
    private const val SP = "app211_session"

    fun load(ctx: Context): SessionData? {
        val p = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
        val token = p.getString("token", null) ?: return null
        if (token.isBlank()) return null
        return SessionData(
            token,
            p.getString("email", "").orEmpty(),
            p.getString("nick", "").orEmpty(),
            p.getString("avatar", "").orEmpty(),
        )
    }

    fun save(ctx: Context, r: AuthResult, fallbackEmail: String) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
            .putString("token", r.token)
            .putString("email", r.email.ifBlank { fallbackEmail })
            .putString("nick", r.nick)
            .putString("avatar", r.avatar)
            .apply()
    }

    /** 改完昵称/头像就地更新，不重新登录。 */
    fun update(ctx: Context, mine: SessionData) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
            .putString("nick", mine.nick)
            .putString("avatar", mine.avatar)
            .apply()
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
