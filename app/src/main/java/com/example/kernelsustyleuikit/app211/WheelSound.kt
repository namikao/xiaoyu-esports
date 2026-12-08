package com.example.kernelsustyleuikit.app211

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.kernelsustyleuikit.R

/**
 * 转盘/刮刮乐的音效：转盘「哒」、刮擦「嚓」、揭晓「叮叮叮」。
 * SoundPool 低延迟，短音可以叠着放。
 */
object WheelSound {
    private var pool: SoundPool? = null
    private var tickId = 0
    private var scratchId = 0
    private var winId = 0
    private var boxId = 0
    private val loaded = mutableSetOf<Int>()

    fun init(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        p.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) synchronized(loaded) { loaded.add(sampleId) }
        }
        val app = ctx.applicationContext
        tickId = p.load(app, R.raw.wheel_tick, 1)
        scratchId = p.load(app, R.raw.scratch, 1)
        winId = p.load(app, R.raw.win, 1)
        boxId = p.load(app, R.raw.box_open, 1)
        pool = p
    }

    private fun play(id: Int, volume: Float, rate: Float = 1f) {
        val p = pool ?: return
        if (id == 0) return
        val ok = synchronized(loaded) { id in loaded }
        if (!ok) return
        runCatching { p.play(id, volume, volume, 1, 0, rate) }
    }

    /** 转盘每跨一格，speed 0..1 控制音量 */
    fun tick(speed: Float = 1f) = play(tickId, (0.35f + 0.45f * speed.coerceIn(0f, 1f)))

    /** 手指刮涂层，speed 0..1 */
    fun scratch(speed: Float = 1f) = play(scratchId, (0.25f + 0.5f * speed.coerceIn(0f, 1f)), 0.9f + 0.2f * speed.coerceIn(0f, 1f))

    /** 刮开 / 盲盒揭晓 */
    fun win() = play(winId, 0.9f)

    /** 撕开纸盒 */
    fun boxOpen() = play(boxId, 0.95f)

    fun release() {
        runCatching { pool?.release() }
        pool = null
        synchronized(loaded) { loaded.clear() }
        tickId = 0
        scratchId = 0
        winId = 0
        boxId = 0
    }
}
