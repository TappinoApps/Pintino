package com.ortic.pintino

import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import kotlin.random.Random

/** Twinkling rainbow stars that drift away and fade: the little reward for painting and finishing. */
class Sparkles {

    private class Sparkle(
        val x: Float, val y: Float, val vx: Float, val vy: Float,
        val size: Float, val color: Int, val born: Long,
    )

    private val sparkles = ArrayList<Sparkle>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Adds a star of about [unit] size; [speed] is in canvas units per second. */
    fun add(x: Float, y: Float, speed: Float, unit: Float, max: Int = MAX) {
        if (sparkles.size >= max) return
        sparkles += Sparkle(
            x, y,
            vx = (Random.nextFloat() - 0.5f) * 2f * speed,
            vy = (Random.nextFloat() - 0.8f) * 2f * speed,
            size = unit * (0.8f + Random.nextFloat() * 1.2f),
            color = StrokeRenderer.rainbow(Random.nextFloat()),
            born = SystemClock.uptimeMillis(),
        )
    }

    /** A big burst of stars, e.g. when a picture or letter is finished. */
    fun burst(x: Float, y: Float, speed: Float, unit: Float, count: Int = 40) {
        repeat(count) { add(x, y, speed, unit * 3f, max = MAX_BURST) }
    }

    /** Draws the living stars; returns true while some are still alive, so the caller keeps animating. */
    fun draw(canvas: Canvas): Boolean {
        if (sparkles.isEmpty()) return false
        val now = SystemClock.uptimeMillis()
        sparkles.removeAll { now - it.born >= LIFE }
        for (s in sparkles) {
            val t = (now - s.born) / 1000f
            val age = (now - s.born) / LIFE.toFloat()
            paint.color = s.color
            paint.alpha = ((1f - age) * 255).toInt()
            canvas.save()
            canvas.translate(s.x + s.vx * t, s.y + s.vy * t)
            canvas.rotate(age * 90f)
            val scale = s.size * (1f - age * 0.5f)
            canvas.scale(scale, scale)
            canvas.drawPath(StrokeRenderer.SPARKLE, paint)
            canvas.restore()
        }
        return sparkles.isNotEmpty()
    }

    private companion object {
        const val MAX = 80
        const val MAX_BURST = 160
        const val LIFE = 700L
    }
}
