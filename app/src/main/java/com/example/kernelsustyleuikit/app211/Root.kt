package com.example.kernelsustyleuikit.app211

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
fun App211Root() {
    val ctx = LocalContext.current
    var session by remember { mutableStateOf(Session.load(ctx)) }
    // 0 = Logo 开机动画，1 = 公益宣传，2 = 主界面
    var stage by remember { mutableStateOf(0) }
    var showLogin by remember { mutableStateOf(false) }

    // 后台外观配置（开机图 / 默认背景）：先上缓存，再静默更新
    LaunchedEffect(Unit) { RemoteAssets.refresh(ctx) }

    // 在线心跳：登录且 App 在前台才上报
    Presence.Bind(session?.token)

    if (stage < 2) {
        // Logo 页固定深色；公益页跟随 App 主题（浅色主题下用浅色背景）
        App211Theme(forceDark = stage == 0) {
            if (stage == 0) LogoIntro { stage = 1 } else PublicWelfareSplash { stage = 2 }
        }
    } else {
        App211Theme {
            Box(Modifier.fillMaxSize()) {
                MainTabs(
                    session = session,
                    onLogout = {
                        Session.clear(ctx)
                        session = null
                    },
                    onLoginRequest = { showLogin = true },
                    onProfileSaved = { updated ->
                        Session.update(ctx, updated)
                        session = updated
                    },
                )
                val s = session
                if (showLogin && s == null) {
                    LoginScreen(
                        onAuthed = { r ->
                            Session.save(ctx, r, r.email)
                            session = Session.load(ctx)
                            showLogin = false
                        },
                        onClose = { showLogin = false },
                    )
                }
            }
        }
    }
}
