package com.ortic.pintino

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/**
 * Draws one stroke piece by piece, so the caller can extend it with every touch event,
 * and places stamps. Both use a plain color or, with [shader], a wallpaper.
 */
class StrokeRenderer {
    var color = Color.BLACK
    var shader: Shader? = null
    var width = 10f

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val piece = Path()

    private var lastX = 0f
    private var lastY = 0f
    private var midX = 0f
    private var midY = 0f

    fun begin(x: Float, y: Float) {
        lastX = x
        lastY = y
        midX = x
        midY = y
    }

    fun lineTo(canvas: Canvas, x: Float, y: Float) {
        // Curve through the midpoints for a smooth line instead of visible corners.
        val mx = (x + lastX) / 2f
        val my = (y + lastY) / 2f
        piece.rewind()
        piece.moveTo(midX, midY)
        piece.quadTo(lastX, lastY, mx, my)
        drawPiece(canvas)
        midX = mx
        midY = my
        lastX = x
        lastY = y
    }

    fun end(canvas: Canvas) {
        piece.rewind()
        piece.moveTo(midX, midY)
        // The tiny offset makes a plain tap leave a dot.
        piece.lineTo(lastX + 0.1f, lastY)
        drawPiece(canvas)
    }

    /** Draws [shape] (radius 1) centered at x, y with the given radius, mirrored if asked. */
    fun stamp(canvas: Canvas, shape: Path, x: Float, y: Float, radius: Float, flipX: Boolean = false, flipY: Boolean = false) {
        apply(fillPaint)
        val sx = if (flipX) -radius else radius
        val sy = if (flipY) -radius else radius
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(sx, sy)
        // The wallpaper stays fixed to the canvas, so it must not scale or flip with the stamp.
        fillPaint.shader?.setLocalMatrix(Matrix().apply {
            setTranslate(-x, -y)
            postScale(1f / sx, 1f / sy)
        })
        canvas.drawPath(shape, fillPaint)
        fillPaint.shader?.setLocalMatrix(null)
        canvas.restore()
    }

    private fun drawPiece(canvas: Canvas) {
        apply(linePaint)
        linePaint.strokeWidth = width
        canvas.drawPath(piece, linePaint)
    }

    private fun apply(paint: Paint) {
        paint.shader = shader
        paint.color = if (shader != null) Color.BLACK else color
    }

    companion object {
        /** A bright color from the rainbow; the fraction wraps around. */
        fun rainbow(fraction: Float): Int {
            val hue = ((fraction % 1f) + 1f) % 1f * 360f
            return Color.HSVToColor(floatArrayOf(hue, 0.85f, 0.95f))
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
