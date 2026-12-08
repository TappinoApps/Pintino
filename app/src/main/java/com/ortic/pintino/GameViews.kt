package com.ortic.pintino

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Shared look of the game boards: soft ink on white paper, a pink "touch me" and a green "start here". */
private object Board {
    const val INK = 0xFF263056.toInt()
    const val DOT = 0xFF5C6699.toInt()
    const val NEXT = 0xFFFF4FA3.toInt()
    const val START = 0xFF2EBD6B.toInt()
    const val GUIDE = 0xFFE6E9F7.toInt()
    const val GUIDE_DASH = 0xFFA2ACD6.toInt()

    /** Bright colors for traced strokes, one per glyph. */
    val TRACE_COLORS = intArrayOf(
        0xFFFF4FA3.toInt(), 0xFF3F8CFF.toInt(), 0xFF2EBD6B.toInt(), 0xFFFF9800.toInt(), 0xFF9C4DFF.toInt(), 0xFFE53935.toInt(),
    )

    /** A slow pulse between 0 and 1. */
    fun pulse(): Float = (sin(SystemClock.uptimeMillis() / 260.0) * 0.5 + 0.5).toFloat()
}

/** Where the numbers of a connect-the-dots picture go: just outside the line, away from both neighbors. */
private fun labelOffsets(puzzle: DotPuzzle, distance: Float): FloatArray {
    val n = puzzle.count
    val result = FloatArray(n * 2)
    val outline = puzzle.path()
    val bounds = android.graphics.RectF().also { outline.computeBounds(it, true) }
    val region = android.graphics.Region().apply {
        setPath(outline, android.graphics.Region(bounds.left.toInt() - 1, bounds.top.toInt() - 1, bounds.right.toInt() + 1, bounds.bottom.toInt() + 1))
    }
    for (i in 0 until n) {
        val px = puzzle.x(i)
        val py = puzzle.y(i)
        val prev = if (i > 0) i - 1 else if (puzzle.closed) n - 1 else i
        val next = if (i < n - 1) i + 1 else if (puzzle.closed) 0 else i
        var nx = 0f
        var ny = 0f
        for ((ax, ay, bx, by) in listOf(
            floatArrayOf(puzzle.x(prev), puzzle.y(prev), px, py),
            floatArrayOf(px, py, puzzle.x(next), puzzle.y(next)),
        )) {
            val len = hypot(bx - ax, by - ay)
            if (len > 0f) {
                nx += (by - ay) / len
                ny += -(bx - ax) / len
            }
        }
        var len = hypot(nx, ny)
        if (len < 0.3f) {
            // A sharp tip: the number goes beyond the tip.
            nx = px - puzzle.x(prev) + px - puzzle.x(next)
            ny = py - puzzle.y(prev) + py - puzzle.y(next)
            len = hypot(nx, ny).coerceAtLeast(0.001f)
        }
        nx /= len
        ny /= len
        // The number belongs outside the shape.
        if (puzzle.closed && region.contains((px + nx * 4f).toInt(), (py + ny * 4f).toInt())) {
            nx = -nx
            ny = -ny
        }
        result[2 * i] = px + nx * distance
        result[2 * i + 1] = py + ny * distance
    }
    return result
}

/**
 * Connect the dots: the child draws from dot to dot; when the finger reaches the next dot,
 * a line snaps into place and the following dot lights up. Tapping the next dot works too.
 */
class DotsView(context: Context, private val puzzle: DotPuzzle, onDone: () -> Unit) : View(context) {

    private val finished = Runnable(onDone)

    private val details: Drawable? = context.getDrawable(puzzle.details)
    private val order = (0 until puzzle.count).toList() + if (puzzle.closed) listOf(0) else emptyList()
    private val labels = labelOffsets(puzzle, LABEL_DISTANCE)
    private var reached = 0
    private var doneAt = 0L

    private var touching = false
    private var fingerX = 0f
    private var fingerY = 0f

    private val sparkles = Sparkles()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.BLACK
    }
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        strokeCap = Paint.Cap.ROUND
        color = withAlpha(Board.NEXT, 0.7f)
        pathEffect = DashPathEffect(floatArrayOf(5f, 5f), 0f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.BOLD
        textAlign = Paint.Align.CENTER
        textSize = 9f
    }
    private val line = Path()

    private val done get() = reached >= order.size

    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        scale = min(w, h) / 200f
        offsetX = (w - 200f * scale) / 2f
        offsetY = (h - 200f * scale) / 2f
        details?.setBounds(0, 0, 200, 200)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)
        // The details are drawn in a 200 px box, so they are rendered sharply by scaling the canvas.
        details?.draw(canvas)

        line.rewind()
        for (k in 0 until reached) {
            val i = order[k]
            if (k == 0) line.moveTo(puzzle.x(i), puzzle.y(i)) else line.lineTo(puzzle.x(i), puzzle.y(i))
        }
        canvas.drawPath(line, linePaint)

        val fade = if (done) (1f - (SystemClock.uptimeMillis() - doneAt) / 500f).coerceIn(0f, 1f) else 1f
        if (!done && touching && reached > 0) {
            val last = order[reached - 1]
            canvas.drawLine(puzzle.x(last), puzzle.y(last), fingerX, fingerY, bandPaint)
        }
        if (fade > 0f) drawDots(canvas, fade)

        val animating = sparkles.draw(canvas)
        canvas.restore()
        if (animating || !done || fade > 0f) postInvalidateOnAnimation()
    }

    private fun drawDots(canvas: Canvas, fade: Float) {
        val next = if (done) -1 else order[reached]
        val pulse = Board.pulse()
        for (i in 0 until puzzle.count) {
            val x = puzzle.x(i)
            val y = puzzle.y(i)
            if (i == next) {
                dotPaint.color = withAlpha(Board.NEXT, 0.25f * fade)
                canvas.drawCircle(x, y, 7f + pulse * 3f, dotPaint)
                dotPaint.color = Board.NEXT
                dotPaint.alpha = (255 * fade).toInt()
                canvas.drawCircle(x, y, 3.6f, dotPaint)
                textPaint.color = Board.NEXT
                textPaint.textSize = 11f
            } else {
                val connected = order.indexOf(i) < reached
                dotPaint.color = if (connected) Color.BLACK else Board.DOT
                dotPaint.alpha = (255 * fade).toInt()
                canvas.drawCircle(x, y, 2.6f, dotPaint)
                textPaint.color = if (connected) withAlpha(Board.DOT, 0.45f) else Board.INK
                textPaint.textSize = 9f
            }
            textPaint.alpha = (textPaint.alpha * fade).toInt()
            val lx = labels[2 * i]
            val ly = labels[2 * i + 1]
            canvas.drawText((i + 1).toString(), lx, ly - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (done) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                touching = true
                for (h in 0 until event.historySize) reach(event.getHistoricalX(h), event.getHistoricalY(h))
                reach(event.x, event.y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touching = false
        }
        invalidate()
        return true
    }

    private fun reach(viewX: Float, viewY: Float) {
        fingerX = (viewX - offsetX) / scale
        fingerY = (viewY - offsetY) / scale
        while (!done) {
            val i = order[reached]
            if (hypot(fingerX - puzzle.x(i), fingerY - puzzle.y(i)) > HIT_RADIUS) return
            reached++
            repeat(6) { sparkles.add(puzzle.x(i), puzzle.y(i), 30f, 2f) }
            if (done) finish()
        }
    }

    private fun finish() {
        doneAt = SystemClock.uptimeMillis()
        touching = false
        sparkles.burst(100f, 100f, 260f, 1.3f, count = 90)
        postDelayed(finished, 1400)
    }

    private companion object {
        /** How close the finger must come to a dot, in the 200×200 box. */
        const val HIT_RADIUS = 11f
        const val LABEL_DISTANCE = 9f
    }
}

/** A thumbnail of a connect-the-dots picture: its details and dots, without numbers. */
class DotsPreview(context: Context, private val puzzle: DotPuzzle) : Drawable() {
    private val details = context.getDrawable(puzzle.details)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Board.DOT }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()) / 200f
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(s, s)
        details?.setBounds(0, 0, 200, 200)
        details?.draw(canvas)
        for (i in 0 until puzzle.count) canvas.drawCircle(puzzle.x(i), puzzle.y(i), 4f, paint)
        canvas.restore()
    }

    override fun getIntrinsicWidth() = 200
    override fun getIntrinsicHeight() = 200
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** A thumbnail of a color-by-number picture: the picture with a dot in the color of every area. */
class NumberPreview(context: Context, private val picture: NumberPicture) : Drawable() {
    private val drawable = context.getDrawable(picture.picture)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val b = bounds
        drawable?.bounds = b
        drawable?.draw(canvas)
        val s = min(b.width(), b.height()) / 200f
        for (area in picture.areas) {
            paint.color = area.color
            canvas.drawCircle(b.left + area.x * s, b.top + area.y * s, 7f * s, paint)
        }
    }

    override fun getIntrinsicWidth() = 200
    override fun getIntrinsicHeight() = 200
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Draws the dotted guide of a glyph: a wide soft track with a dashed line in the middle. */
private class GuidePainter {
    val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 13f
        color = Board.GUIDE
    }
    val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.6f
        color = Board.GUIDE_DASH
        pathEffect = DashPathEffect(floatArrayOf(0.1f, 4f), 0f)
    }

    fun draw(canvas: Canvas, glyph: Glyph) {
        for (stroke in glyph.strokes) canvas.drawPath(stroke, track)
        for (stroke in glyph.strokes) canvas.drawPath(stroke, dash)
    }
}

/** A thumbnail of a glyph to trace. */
class GlyphPreview(private val glyph: Glyph) : Drawable() {
    private val guide = GuidePainter().apply {
        track.color = 0xFFD5DAF0.toInt()
        dash.color = 0xFF8C97C9.toInt()
        dash.strokeWidth = 2.2f
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()) / 100f
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(s, s)
        guide.draw(canvas, glyph)
        canvas.restore()
    }

    override fun getIntrinsicWidth() = 200
    override fun getIntrinsicHeight() = 200
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Tracing a letter, number or shape. A green dot shows where to start and an arrow which way
 * to go; following the dotted line paints it in color. Lifting the finger keeps what is done,
 * so the child can go on from the green dot. Straying too far stops the color until the
 * finger comes back.
 */
class TraceView(context: Context, onDone: () -> Unit) : View(context) {

    private val done = Runnable(onDone)

    private class Stroke(val path: Path, val points: FloatArray, val length: Float) {
        val count get() = points.size / 2
    }

    private var strokes = emptyList<Stroke>()
    private var current = 0
    private var progress = 0
    private var tracing = false
    private var color = Board.TRACE_COLORS[0]
    private var finished = false

    private val guide = GuidePainter()
    private val sparkles = Sparkles()
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 10f
    }
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 2.6f
        color = Board.START
    }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.HEAVY
        textAlign = Paint.Align.CENTER
        textSize = 6.5f
        color = Color.WHITE
    }
    private val partial = Path()
    private val arrow = Path()
    private val pos = FloatArray(2)
    private val tan = FloatArray(2)

    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var lastX = 0f
    private var lastY = 0f

    fun show(glyph: Glyph, colorIndex: Int) {
        strokes = glyph.strokes.map { path ->
            val measure = PathMeasure(path, false)
            val length = measure.length
            val n = max(2, (length / STEP).toInt() + 1)
            val points = FloatArray(n * 2)
            for (k in 0 until n) {
                measure.getPosTan(length * k / (n - 1), pos, null)
                points[2 * k] = pos[0]
                points[2 * k + 1] = pos[1]
            }
            Stroke(path, points, length)
        }
        removeCallbacks(done)
        color = Board.TRACE_COLORS[colorIndex % Board.TRACE_COLORS.size]
        inkPaint.color = color
        current = 0
        progress = 0
        tracing = false
        finished = false
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // The glyph box gets a little room around it, so the wide track never touches the edge.
        scale = min(w, h) / 112f
        offsetX = (w - 100f * scale) / 2f
        offsetY = (h - 100f * scale) / 2f
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)
        for (s in strokes) canvas.drawPath(s.path, guide.track)
        for (s in strokes) canvas.drawPath(s.path, guide.dash)

        for (i in 0 until min(current, strokes.size)) canvas.drawPath(strokes[i].path, inkPaint)
        val stroke = strokes.getOrNull(current)
        if (stroke != null && progress > 0) {
            partial.rewind()
            PathMeasure(stroke.path, false).getSegment(0f, stroke.length * progress / (stroke.count - 1), partial, true)
            canvas.drawPath(partial, inkPaint)
        }
        if (stroke != null) drawMarker(canvas, stroke)
        val animating = sparkles.draw(canvas)
        canvas.restore()
        if (animating || stroke != null) postInvalidateOnAnimation()
    }

    /** The green dot where to go on, the stroke number when there are several, and an arrow ahead. */
    private fun drawMarker(canvas: Canvas, stroke: Stroke) {
        val x = stroke.points[2 * progress]
        val y = stroke.points[2 * progress + 1]

        val measure = PathMeasure(stroke.path, false)
        val at = stroke.length * progress / (stroke.count - 1)
        val ahead = min(stroke.length, at + 15f)
        if (ahead - at > 8f) {
            measure.getPosTan(ahead, pos, tan)
            val size = 3.4f
            arrow.rewind()
            arrow.moveTo(pos[0] - tan[0] * size - tan[1] * size, pos[1] - tan[1] * size + tan[0] * size)
            arrow.lineTo(pos[0], pos[1])
            arrow.lineTo(pos[0] - tan[0] * size + tan[1] * size, pos[1] - tan[1] * size - tan[0] * size)
            arrowPaint.alpha = if (tracing) 110 else 255
            canvas.drawPath(arrow, arrowPaint)
        }

        val pulse = if (tracing) 0f else Board.pulse()
        markerPaint.color = withAlpha(Board.START, 0.25f)
        canvas.drawCircle(x, y, 7.5f + pulse * 2.5f, markerPaint)
        markerPaint.color = Board.START
        canvas.drawCircle(x, y, 5f, markerPaint)
        if (strokes.size > 1 && progress == 0) {
            canvas.drawText((current + 1).toString(), x, y - (numberPaint.ascent() + numberPaint.descent()) / 2f, numberPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (finished) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val x = toGlyphX(event.x)
                val y = toGlyphY(event.y)
                tracing = distanceToProgress(x, y) < START_RADIUS
                lastX = x
                lastY = y
            }
            MotionEvent.ACTION_MOVE -> {
                for (h in 0 until event.historySize) moveTo(toGlyphX(event.getHistoricalX(h)), toGlyphY(event.getHistoricalY(h)))
                moveTo(toGlyphX(event.x), toGlyphY(event.y))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> tracing = false
        }
        invalidate()
        return true
    }

    private fun toGlyphX(x: Float) = (x - offsetX) / scale
    private fun toGlyphY(y: Float) = (y - offsetY) / scale

    private fun distanceToProgress(x: Float, y: Float): Float {
        val s = strokes.getOrNull(current) ?: return Float.MAX_VALUE
        return hypot(x - s.points[2 * progress], y - s.points[2 * progress + 1])
    }

    /** Follows the finger in small steps, so a quick swipe does not skip the line. */
    private fun moveTo(x: Float, y: Float) {
        val steps = max(1, (hypot(x - lastX, y - lastY) / STEP).toInt())
        for (k in 1..steps) {
            val px = lastX + (x - lastX) * k / steps
            val py = lastY + (y - lastY) * k / steps
            if (!tracing) {
                // Coming back to the green dot without lifting the finger picks the line up again.
                if (distanceToProgress(px, py) < START_RADIUS) tracing = true else continue
            }
            advance(px, py)
            if (finished) break
        }
        lastX = x
        lastY = y
    }

    private fun advance(x: Float, y: Float) {
        val stroke = strokes.getOrNull(current) ?: return
        // Look a little way ahead along the line for the farthest point near the finger; looking
        // only a little ahead keeps the end of a closed shape from counting at its start.
        val last = min(stroke.count - 1, progress + LOOK_AHEAD)
        for (k in last downTo progress + 1) {
            if (hypot(x - stroke.points[2 * k], y - stroke.points[2 * k + 1]) < TOLERANCE) {
                progress = k
                break
            }
        }
        if (distanceToProgress(x, y) > LOST_RADIUS) tracing = false

        if (progress >= stroke.count - 1) {
            repeat(10) { sparkles.add(x, y, 40f, 1.4f) }
            current++
            progress = 0
            tracing = false
            if (current >= strokes.size) {
                finished = true
                sparkles.burst(50f, 50f, 130f, 0.65f, count = 100)
                postDelayed(done, 1500)
            }
        }
    }

    private companion object {
        /** Distance between the checked points along a stroke, in the 100×100 box. */
        const val STEP = 1f
        const val LOOK_AHEAD = 12
        const val TOLERANCE = 9f
        const val START_RADIUS = 12f
        const val LOST_RADIUS = 18f
    }
}
