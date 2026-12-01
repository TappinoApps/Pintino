package com.ortic.maliapp

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

enum class Pattern { SOLID, RAINBOW, DOTS, STARS, HEARTS }

/**
 * Draws one stroke piece by piece, so the caller can extend it with every touch event.
 * A solid stroke is a smooth curve; the patterns are made of stamps placed along the way.
 * Also used by the pattern buttons to draw their preview.
 */
class StrokeRenderer {
    var pattern = Pattern.SOLID
    var color = Color.BLACK
    var width = 10f

    /** Stroke length over which the rainbow runs through all colors once. */
    var rainbowLength = 500f

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val piece = Path()

    private var lastX = 0f
    private var lastY = 0f
    private var midX = 0f
    private var midY = 0f
    private var distance = 0f
    private var nextStamp = 0f
    private var stamps = 0

    fun begin(x: Float, y: Float) {
        lastX = x
        lastY = y
        midX = x
        midY = y
        distance = 0f
        nextStamp = 0f
        stamps = 0
    }

    fun lineTo(canvas: Canvas, x: Float, y: Float) {
        if (pattern == Pattern.SOLID) {
            // Curve through the midpoints for a smooth line instead of visible corners.
            val mx = (x + lastX) / 2f
            val my = (y + lastY) / 2f
            piece.rewind()
            piece.moveTo(midX, midY)
            piece.quadTo(lastX, lastY, mx, my)
            drawPiece(canvas)
            midX = mx
            midY = my
        } else {
            val dx = x - lastX
            val dy = y - lastY
            val length = hypot(dx, dy)
            while (nextStamp <= distance + length) {
                val t = if (length > 0f) (nextStamp - distance) / length else 0f
                stamp(canvas, lastX + dx * t, lastY + dy * t, nextStamp)
                nextStamp += spacing()
            }
            distance += length
        }
        lastX = x
        lastY = y
    }

    fun end(canvas: Canvas) {
        if (pattern == Pattern.SOLID) {
            piece.rewind()
            piece.moveTo(midX, midY)
            // The tiny offset makes a plain tap leave a dot.
            piece.lineTo(lastX + 0.1f, lastY)
            drawPiece(canvas)
        } else if (stamps == 0) {
            stamp(canvas, lastX, lastY, 0f)
        }
    }

    /** Covers the rectangle with the pattern, for the fill bucket. */
    fun fillArea(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        when (pattern) {
            Pattern.SOLID -> {
                stampPaint.color = color
                canvas.drawRect(left, top, right, bottom, stampPaint)
            }
            Pattern.RAINBOW -> {
                val colors = IntArray(7) { rainbow(it / 6f) }
                stampPaint.shader = LinearGradient(left, top, right, bottom, colors, null, Shader.TileMode.CLAMP)
                canvas.drawRect(left, top, right, bottom, stampPaint)
                stampPaint.shader = null
            }
            else -> {
                val step = spacing() * 1.1f
                val rowStep = step * 0.87f
                stamps = 0
                var row = 0
                var y = top
                while (y <= bottom + rowStep) {
                    var x = left + if (row % 2 == 1) step / 2f else 0f
                    while (x <= right + step) {
                        stamp(canvas, x, y, 0f)
                        x += step
                    }
                    y += rowStep
                    row++
                }
            }
        }
    }

    private fun drawPiece(canvas: Canvas) {
        linePaint.color = color
        linePaint.strokeWidth = width
        canvas.drawPath(piece, linePaint)
    }

    private fun spacing(): Float = when (pattern) {
        Pattern.SOLID -> width
        Pattern.RAINBOW -> max(1f, width / 6f)
        Pattern.DOTS -> width * 2f
        Pattern.STARS, Pattern.HEARTS -> width * 2.4f
    }

    private fun stamp(canvas: Canvas, x: Float, y: Float, at: Float) {
        stamps++
        stampPaint.color = color
        when (pattern) {
            Pattern.SOLID -> canvas.drawCircle(x, y, width / 2f, stampPaint)
            Pattern.RAINBOW -> {
                stampPaint.color = rainbow(at / rainbowLength)
                canvas.drawCircle(x, y, width / 2f, stampPaint)
            }
            Pattern.DOTS -> canvas.drawCircle(x, y, width * 0.55f, stampPaint)
            // A little turn from stamp to stamp makes the shapes look scattered by hand.
            Pattern.STARS -> drawShape(canvas, STAR, x, y, width * 1.15f, (stamps * 47 % 72).toFloat())
            Pattern.HEARTS -> drawShape(canvas, HEART, x, y, width * 1.05f, (stamps % 5 - 2) * 9f)
        }
    }

    private fun drawShape(canvas: Canvas, shape: Path, x: Float, y: Float, size: Float, angle: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(angle)
        canvas.scale(size, size)
        canvas.drawPath(shape, stampPaint)
        canvas.restore()
    }

    companion object {
        /** A bright color from the rainbow; the fraction wraps around. */
        fun rainbow(fraction: Float): Int {
            val hue = ((fraction % 1f) + 1f) % 1f * 360f
            return Color.HSVToColor(floatArrayOf(hue, 0.85f, 0.95f))
        }

        /** Five-pointed star with radius 1 around the origin. */
        val STAR = Path().apply {
            for (i in 0 until 10) {
                val radius = if (i % 2 == 0) 1f else 0.45f
                val angle = Math.PI * (i / 5.0 - 0.5)
                val x = (radius * cos(angle)).toFloat()
                val y = (radius * sin(angle)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }

        /** Heart about 2 wide around the origin. */
        val HEART = Path().apply {
            moveTo(0f, 0.95f)
            cubicTo(-1.25f, 0.1f, -1.1f, -1.05f, 0f, -0.45f)
            cubicTo(1.1f, -1.05f, 1.25f, 0.1f, 0f, 0.95f)
            close()
        }

        /** Four-pointed sparkle with radius 1, used for the twinkling while painting. */
        val SPARKLE = Path().apply {
            moveTo(0f, -1f)
            quadTo(0f, 0f, 1f, 0f)
            quadTo(0f, 0f, 0f, 1f)
            quadTo(0f, 0f, -1f, 0f)
            quadTo(0f, 0f, 0f, -1f)
            close()
        }
    }
}
