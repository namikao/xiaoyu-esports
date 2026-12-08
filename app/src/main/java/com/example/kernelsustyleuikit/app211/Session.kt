package com.example.kernelsustyleuikit.app211

import android.content.Context

data class SessionData(val token: String, val email: String, val nick: String)

object Session {
    private const val SP = "app211_session"

    fun load(ctx: Context): SessionData? {
        val p = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
        val token = p.getString("token", null) ?: return null
        if (token.isBlank()) return null
        return SessionData(token, p.getString("email", "").orEmpty(), p.getString("nick", "").orEmpty())
    }

    fun save(ctx: Context, r: AuthResult, fallbackEmail: String) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
            .putString("token", r.token)
            .putString("email", r.email.ifBlank { fallbackEmail })
            .putString("nick", r.nick)
            .apply()
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
