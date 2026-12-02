package com.ortic.maliapp

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * A wallpaper paints a pattern instead of a plain color. The pattern is fixed to the canvas
 * like a real wallpaper: wherever and however it is painted, the same spot shows the same
 * piece of the pattern, so areas fit together evenly.
 *
 * Each pattern is one seamless square tile, designed in a 100×100 box.
 */
enum class Wallpaper(val title: Int) {
    RAINBOW(R.string.wallpaper_rainbow),
    GLITTER(R.string.wallpaper_glitter),
    GRASS(R.string.wallpaper_grass),
    GIFT(R.string.wallpaper_gift),
    HEARTS(R.string.wallpaper_hearts),
    WATER(R.string.wallpaper_water),
    NIGHT_SKY(R.string.wallpaper_night_sky),
    LEOPARD(R.string.wallpaper_leopard),
    BRICKS(R.string.wallpaper_bricks);

    /** The tile in [size]×[size] pixels. */
    fun tile(size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(size / 100f, size / 100f)
        TilePainter(canvas).paint(this)
        return bitmap
    }

    /** A shader repeating the tile; [size] is the tile's size on the canvas it is used with. */
    fun shader(size: Int): Shader = BitmapShader(tile(size), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
}

private class TilePainter(private val canvas: Canvas) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val random = Random(11)

    fun paint(wallpaper: Wallpaper) = when (wallpaper) {
        Wallpaper.RAINBOW -> rainbow()
        Wallpaper.GLITTER -> glitter()
        Wallpaper.GRASS -> grass()
        Wallpaper.GIFT -> gift()
        Wallpaper.HEARTS -> hearts()
        Wallpaper.WATER -> water()
        Wallpaper.NIGHT_SKY -> nightSky()
        Wallpaper.LEOPARD -> leopard()
        Wallpaper.BRICKS -> bricks()
    }

    /** Diagonal stripes in the seven rainbow colors. */
    private fun rainbow() {
        val bands = intArrayOf(
            0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(),
            0xFF1E88E5.toInt(), 0xFF3949AB.toInt(), 0xFF8E24AA.toInt(),
        )
        val colors = IntArray(bands.size * 2) { bands[it / 2] }
        val stops = FloatArray(bands.size * 2) { ((it + 1) / 2).toFloat() / bands.size }
        // The gradient repeats every 100 units along x + y, so the tile fits seamlessly.
        paint.shader = LinearGradient(0f, 0f, 50f, 50f, colors, stops, Shader.TileMode.REPEAT)
        canvas.drawRect(0f, 0f, 100f, 100f, paint)
        paint.shader = null
    }

    private fun glitter() {
        canvas.drawColor(0xFFAB47BC.toInt())
        val colors = intArrayOf(0xFFFFE082.toInt(), Color.WHITE, 0xFFF8BBD0.toInt(), 0xFF80DEEA.toInt(), 0xFFFFD54F.toInt())
        repeat(140) {
            paint.color = colors[random.nextInt(colors.size)]
            paint.alpha = 150 + random.nextInt(106)
            val x = random.nextFloat() * 100f
            val y = random.nextFloat() * 100f
            val r = 0.6f + random.nextFloat() * 1.4f
            wrapped(x, y, r) { cx, cy -> canvas.drawCircle(cx, cy, r, paint) }
        }
        paint.alpha = 255
        repeat(14) {
            paint.color = if (it % 2 == 0) Color.WHITE else 0xFFFFE082.toInt()
            val x = random.nextFloat() * 100f
            val y = random.nextFloat() * 100f
            val r = 2.5f + random.nextFloat() * 2.5f
            wrapped(x, y, r) { cx, cy -> shape(SPARKLE, cx, cy, r, 0f) }
        }
    }

    private fun grass() {
        canvas.drawColor(0xFF66BB6A.toInt())
        val colors = intArrayOf(0xFF2E7D32.toInt(), 0xFF388E3C.toInt(), 0xFF81C784.toInt(), 0xFF9CCC65.toInt(), 0xFF43A047.toInt())
        val blade = Path()
        repeat(220) {
            paint.color = colors[random.nextInt(colors.size)]
            val x = random.nextFloat() * 100f
            val y = random.nextFloat() * 100f
            val height = 7f + random.nextFloat() * 9f
            val lean = (random.nextFloat() - 0.5f) * 8f
            val half = 0.9f + random.nextFloat() * 0.8f
            wrapped(x, y, height + 4f) { bx, by ->
                blade.rewind()
                blade.moveTo(bx - half, by)
                blade.quadTo(bx - half * 0.3f + lean * 0.4f, by - height * 0.6f, bx + lean, by - height)
                blade.quadTo(bx + half * 0.3f + lean * 0.4f, by - height * 0.6f, bx + half, by)
                blade.close()
                canvas.drawPath(blade, paint)
            }
        }
    }

    /** Red paper with golden stars and white dots. */
    private fun gift() {
        canvas.drawColor(0xFFD32F2F.toInt())
        paint.color = 0xFFFFD54F.toInt()
        for ((x, y) in listOf(25f to 25f, 75f to 75f)) wrapped(x, y, 12f) { cx, cy -> shape(STAR, cx, cy, 11f, 0f) }
        paint.color = Color.WHITE
        for ((x, y) in listOf(75f to 25f, 25f to 75f)) wrapped(x, y, 6f) { cx, cy -> canvas.drawCircle(cx, cy, 5f, paint) }
        paint.color = 0xFFFFECB3.toInt()
        for ((x, y) in listOf(0f to 50f, 50f to 0f, 50f to 50f, 0f to 0f)) {
            wrapped(x, y, 3f) { cx, cy -> canvas.drawCircle(cx, cy, 2f, paint) }
        }
    }

    private fun hearts() {
        canvas.drawColor(0xFFF8BBD0.toInt())
        paint.color = 0xFFE53935.toInt()
        for ((x, y) in listOf(25f to 25f, 75f to 75f)) wrapped(x, y, 12f) { cx, cy -> shape(HEART, cx, cy, 11f, -10f) }
        paint.color = Color.WHITE
        for ((x, y) in listOf(75f to 25f, 25f to 75f)) wrapped(x, y, 10f) { cx, cy -> shape(HEART, cx, cy, 8f, 12f) }
    }

    /** Light and dark waves on blue. */
    private fun water() {
        canvas.drawColor(0xFF29B6F6.toInt())
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 3.5f
        val wave = Path()
        for (row in 0 until 4) {
            val y = 12.5f + row * 25f
            val shift = if (row % 2 == 0) 0f else 12.5f
            wave.rewind()
            var x = -10f
            wave.moveTo(x, y + 4f * sin((x + shift) / 50f * 2f * PI.toFloat()))
            while (x < 110f) {
                x += 1f
                wave.lineTo(x, y + 4f * sin((x + shift) / 50f * 2f * PI.toFloat()))
            }
            paint.color = if (row % 2 == 0) 0xCCFFFFFF.toInt() else 0xFF0288D1.toInt()
            canvas.drawPath(wave, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun nightSky() {
        canvas.drawColor(0xFF1A237E.toInt())
        paint.color = Color.WHITE
        repeat(40) {
            paint.alpha = 120 + random.nextInt(136)
            val x = random.nextFloat() * 100f
            val y = random.nextFloat() * 100f
            val r = 0.5f + random.nextFloat() * 0.8f
            wrapped(x, y, r) { cx, cy -> canvas.drawCircle(cx, cy, r, paint) }
        }
        paint.color = 0xFFFFEB3B.toInt()
        val spots = listOf(20f to 18f, 68f to 10f, 45f to 47f, 88f to 55f, 14f to 72f, 62f to 85f)
        spots.forEachIndexed { i, (x, y) ->
            val r = if (i % 2 == 0) 7f else 5f
            wrapped(x, y, r) { cx, cy -> shape(STAR, cx, cy, r, i * 13f) }
        }
        paint.color = 0xFFFFF59D.toInt()
        wrapped(88f, 22f, 9f) { cx, cy ->
            val moon = Path().apply {
                addCircle(cx, cy, 8f, Path.Direction.CW)
                op(Path().apply { addCircle(cx + 4f, cy - 3f, 7f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            }
            canvas.drawPath(moon, paint)
        }
    }

    /** Yellow fur with rosettes: a brown center in a broken dark ring. */
    private fun leopard() {
        canvas.drawColor(0xFFF2C05C.toInt())
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            strokeCap = Paint.Cap.ROUND
            color = 0xFF4E342E.toInt()
        }
        for (i in 0 until 3) for (j in 0 until 3) {
            val x = (i + 0.5f) * 33.3f + (random.nextFloat() - 0.5f) * 12f + (if (j % 2 == 1) 8f else 0f)
            val y = (j + 0.5f) * 33.3f + (random.nextFloat() - 0.5f) * 10f
            val rx = 7f + random.nextFloat() * 3f
            val ry = 6f + random.nextFloat() * 2.5f
            val turn = random.nextFloat() * 360f
            wrapped(x, y, rx + 3f) { cx, cy ->
                paint.color = 0xFFC9863A.toInt()
                canvas.drawOval(cx - rx * 0.8f, cy - ry * 0.8f, cx + rx * 0.8f, cy + ry * 0.8f, paint)
                val box = RectF(cx - rx, cy - ry, cx + rx, cy + ry)
                for (k in 0 until 3) canvas.drawArc(box, turn + k * 120f, 85f, false, ring)
            }
        }
    }

    private fun bricks() {
        canvas.drawColor(0xFFE8DCCB.toInt())
        val colors = intArrayOf(0xFFC0582E.toInt(), 0xFFB34E28.toInt(), 0xFFCD6A3C.toInt(), 0xFFA84A26.toInt())
        val gap = 1.4f
        for (row in 0 until 8) {
            val top = row * 12.5f
            val shift = if (row % 2 == 0) 0f else 12.5f
            for (col in -1 until 4) {
                val left = col * 25f + shift
                paint.color = colors[random.nextInt(colors.size)]
                canvas.drawRoundRect(left + gap / 2, top + gap / 2, left + 25f - gap / 2, top + 12.5f - gap / 2, 1.2f, 1.2f, paint)
            }
        }
    }

    /** Draws something near the tile edge again on the opposite side, so the tile stays seamless. */
    private inline fun wrapped(x: Float, y: Float, reach: Float, draw: (Float, Float) -> Unit) {
        for (dx in intArrayOf(-100, 0, 100)) for (dy in intArrayOf(-100, 0, 100)) {
            val cx = x + dx
            val cy = y + dy
            if (cx + reach >= 0f && cx - reach <= 100f && cy + reach >= 0f && cy - reach <= 100f) draw(cx, cy)
        }
    }

    private fun shape(path: Path, x: Float, y: Float, size: Float, angle: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(angle)
        canvas.scale(size, size)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    private companion object {
        val STAR: Path get() = Stamp.STAR.shape
        val HEART: Path get() = Stamp.HEART.shape
        val SPARKLE: Path get() = StrokeRenderer.SPARKLE
    }
}
