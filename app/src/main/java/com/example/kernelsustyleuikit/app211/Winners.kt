package com.example.kernelsustyleuikit.app211

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** 玩法页统一底图：后台配了就用图，没配就渐变 */
@Composable
fun GameBg(path: String?, top: Color, bottom: Color) {
    val bmp = remember(path) {
        path?.let { p -> runCatching { BitmapFactory.decodeFile(p) }.getOrNull() }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.74f), Color.Black.copy(alpha = 0.56f)),
                ),
            ),
        )
    } else {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))))
    }
}

/** 中奖名单：一次一条自动轮播，不再横向滚到天边 */
@Composable
fun WinnerTicker(winners: List<Winner>, modifier: Modifier = Modifier) {
    if (winners.isEmpty()) return
    var index by remember(winners) { mutableIntStateOf(0) }
    LaunchedEffect(winners) {
        index = 0
        while (winners.size > 1) {
            delay(2600)
            index = (index + 1) % winners.size
        }
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("最近中奖", color = Color.White.copy(alpha = 0.4f), fontSize = 10.5.sp)
        Text("  ", fontSize = 10.5.sp)
        Crossfade(targetState = index, animationSpec = tween(320), label = "winner") { i ->
            val w = winners[i]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    w.nick,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(" 抽中 ", color = Color.White.copy(alpha = 0.3f), fontSize = 10.5.sp)
                Text(
                    w.prize,
                    color = Color(0xFFFFD35C),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 卡密：点一下复制 */
@Composable
fun CodeChip(code: String, modifier: Modifier = Modifier) {
    if (code.isBlank()) return
    val ctx = LocalContext.current
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .clickable {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("卡密", code))
                Toast.makeText(ctx, "卡密已复制", Toast.LENGTH_SHORT).show()
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            code,
            color = Color.White,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text("  复制", color = Color(0xFF7CD2FF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
