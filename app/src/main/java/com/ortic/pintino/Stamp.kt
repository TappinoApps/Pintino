package com.ortic.pintino

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** The stamp motifs; each [shape] fits into a circle of radius 1 around the origin. */
enum class Stamp(val title: Int) {
    CIRCLE(R.string.stamp_circle),
    HEART(R.string.stamp_heart),
    STAR(R.string.stamp_star),
    FLOWER(R.string.stamp_flower),
    BUTTERFLY(R.string.stamp_butterfly),
    PAW(R.string.stamp_paw),
    SMILEY(R.string.stamp_smiley),
    FISH(R.string.stamp_fish);

    val shape: Path by lazy { createShape(this) }
}

private fun createShape(stamp: Stamp): Path = when (stamp) {
    Stamp.CIRCLE -> circle(0f, 0f, 0.95f)

    Stamp.HEART -> Path().apply {
        moveTo(0f, 0.92f)
        cubicTo(-1.3f, 0.02f, -1.05f, -1.12f, 0f, -0.5f)
        cubicTo(1.05f, -1.12f, 1.3f, 0.02f, 0f, 0.92f)
        close()
        offset(0f, 0.08f)
    }

    Stamp.STAR -> Path().apply {
        for (i in 0 until 10) {
            val radius = if (i % 2 == 0) 1f else 0.48f
            val angle = Math.PI * (i / 5.0 - 0.5)
            val x = (radius * cos(angle)).toFloat()
            val y = (radius * sin(angle)).toFloat() + 0.1f
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    // Five round petals and a heart, kept apart by a thin ring.
    Stamp.FLOWER -> {
        val flower = circle(0f, 0f, 0.42f)
        for (i in 0 until 5) {
            val angle = Math.PI * (2.0 * i / 5 - 0.5)
            flower.op(circle((0.6f * cos(angle)).toFloat(), (0.6f * sin(angle)).toFloat(), 0.38f), Path.Op.UNION)
        }
        flower.op(ring(0f, 0f, 0.27f, 0.36f), Path.Op.DIFFERENCE)
        flower
    }

    // Four wings with a little gap around the body, so the body shows.
    Stamp.BUTTERFLY -> {
        val wings = Path()
        for (side in floatArrayOf(-1f, 1f)) {
            wings.op(oval(side * 0.5f, -0.3f, 0.48f, 0.4f, side * -25f), Path.Op.UNION)
            wings.op(oval(side * 0.38f, 0.4f, 0.34f, 0.3f, side * 25f), Path.Op.UNION)
        }
        val body = Path().apply { addRoundRect(RectF(-0.11f, -0.55f, 0.11f, 0.8f), 0.11f, 0.11f, Path.Direction.CW) }
        val gap = Path().apply { addRoundRect(RectF(-0.19f, -0.63f, 0.19f, 0.88f), 0.19f, 0.19f, Path.Direction.CW) }
        wings.op(gap, Path.Op.DIFFERENCE)
        wings.op(body, Path.Op.UNION)
        for (side in floatArrayOf(-1f, 1f)) {
            val antenna = Path().apply {
                moveTo(side * 0.04f, -0.5f)
                quadTo(side * 0.1f, -0.8f, side * 0.32f, -0.88f)
            }
            wings.op(stroked(antenna, 0.07f), Path.Op.UNION)
            wings.op(circle(side * 0.32f, -0.88f, 0.08f), Path.Op.UNION)
        }
        wings
    }

    Stamp.PAW -> Path().apply {
        op(oval(0f, 0.38f, 0.5f, 0.42f, 0f), Path.Op.UNION)
        op(oval(-0.66f, -0.12f, 0.2f, 0.26f, -25f), Path.Op.UNION)
        op(oval(-0.25f, -0.58f, 0.21f, 0.28f, -8f), Path.Op.UNION)
        op(oval(0.25f, -0.58f, 0.21f, 0.28f, 8f), Path.Op.UNION)
        op(oval(0.66f, -0.12f, 0.2f, 0.26f, 25f), Path.Op.UNION)
    }

    // A face with eyes and a smile cut out.
    Stamp.SMILEY -> circle(0f, 0f, 0.95f).apply {
        op(oval(-0.33f, -0.25f, 0.12f, 0.18f, 0f), Path.Op.DIFFERENCE)
        op(oval(0.33f, -0.25f, 0.12f, 0.18f, 0f), Path.Op.DIFFERENCE)
        val smile = Path().apply {
            moveTo(-0.5f, 0.18f)
            quadTo(0f, 0.75f, 0.5f, 0.18f)
        }
        op(stroked(smile, 0.15f), Path.Op.DIFFERENCE)
    }

    Stamp.FISH -> oval(-0.18f, 0f, 0.7f, 0.5f, 0f).apply {
        op(Path().apply {
            moveTo(0.35f, 0f)
            lineTo(0.98f, -0.5f)
            quadTo(0.85f, 0f, 0.98f, 0.5f)
            close()
        }, Path.Op.UNION)
        op(circle(-0.5f, -0.1f, 0.1f), Path.Op.DIFFERENCE)
        val gill = Path().apply {
            moveTo(-0.22f, -0.3f)
            quadTo(-0.08f, 0f, -0.22f, 0.3f)
        }
        op(stroked(gill, 0.08f), Path.Op.DIFFERENCE)
    }
}

private fun circle(x: Float, y: Float, r: Float) = Path().apply { addCircle(x, y, r, Path.Direction.CW) }

private fun ring(x: Float, y: Float, inner: Float, outer: Float) = circle(x, y, outer).apply {
    op(circle(x, y, inner), Path.Op.DIFFERENCE)
}

private fun oval(x: Float, y: Float, rx: Float, ry: Float, degrees: Float) = Path().apply {
    addOval(RectF(-rx, -ry, rx, ry), Path.Direction.CW)
    transform(Matrix().apply {
        setRotate(degrees)
        postTranslate(x, y)
    })
}

/** The outline of a round-capped line of the given width, as a shape. */
private fun stroked(line: Path, width: Float): Path {
    val paint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
    }
    // getFillPath works in pixel precision, so the tiny shape is scaled up first.
    val scale = 100f
    val big = Path(line).apply { transform(Matrix().apply { setScale(scale, scale) }) }
    paint.strokeWidth = width * scale
    val out = Path()
    @Suppress("DEPRECATION")
    paint.getFillPath(big, out)
    out.transform(Matrix().apply { setScale(1f / scale, 1f / scale) })
    return out
}
