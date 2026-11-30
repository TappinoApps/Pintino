package com.ortic.maliapp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class Tool { PEN, MARKER, FILL, ERASER }

/**
 * The drawing surface.
 *
 * Everything the user paints goes into [bitmap]. When coloring a picture, its black
 * outline lives in a separate [outline] bitmap that is always drawn on top, so pens
 * and the fill bucket can never destroy the lines.
 */
class PaintView(context: Context) : View(context) {

    /** Drawable resource of the picture to color, or 0 for an empty canvas. Set before first layout. */
    var pictureRes = 0
    var tool = Tool.PEN
    var color = Color.BLACK

    private var bitmap: Bitmap? = null
    private var bitmapCanvas: Canvas? = null
    private var outline: Bitmap? = null

    /** True for every pixel covered by the picture outline; the fill bucket stops there. */
    private var wall: BooleanArray? = null

    private val undoStack = ArrayDeque<Bitmap>()

    private val toView = Matrix()
    private val toBitmap = Matrix()
    private val point = FloatArray(2)

    private val path = Path()
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private var activePointer = NO_POINTER
    private var lastX = 0f
    private var lastY = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        if (bitmap == null) createBitmap(w, h)
        updateMatrix()
    }

    private fun createBitmap(viewWidth: Int, viewHeight: Int) {
        val width: Int
        val height: Int
        if (pictureRes != 0) {
            width = PICTURE_SIZE
            height = PICTURE_SIZE
        } else {
            val scale = min(1f, MAX_CANVAS_SIZE / max(viewWidth, viewHeight).toFloat())
            width = (viewWidth * scale).toInt()
            height = (viewHeight * scale).toInt()
        }

        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.WHITE)
        bitmap = b
        bitmapCanvas = Canvas(b)

        if (pictureRes != 0) {
            val o = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            context.getDrawable(pictureRes)?.apply {
                setBounds(0, 0, width, height)
                draw(Canvas(o))
            }
            val pixels = IntArray(width * height)
            o.getPixels(pixels, 0, width, 0, 0, width, height)
            wall = BooleanArray(pixels.size) { Color.alpha(pixels[it]) >= 128 }
            outline = o
        }
    }

    /** Fits the bitmap centered into the view, so rotating the device keeps the drawing. */
    private fun updateMatrix() {
        val b = bitmap ?: return
        val scale = min(width / b.width.toFloat(), height / b.height.toFloat())
        toView.setScale(scale, scale)
        toView.postTranslate((width - b.width * scale) / 2f, (height - b.height * scale) / 2f)
        toView.invert(toBitmap)
    }

    override fun onDraw(canvas: Canvas) {
        val b = bitmap ?: return
        canvas.save()
        canvas.concat(toView)
        canvas.clipRect(0, 0, b.width, b.height)
        canvas.drawBitmap(b, 0f, 0f, bitmapPaint)
        if (activePointer != NO_POINTER) canvas.drawPath(path, strokePaint)
        outline?.let { canvas.drawBitmap(it, 0f, 0f, bitmapPaint) }
        canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bitmap == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mapToBitmap(event.x, event.y)
                if (tool == Tool.FILL) {
                    fill(point[0].toInt(), point[1].toInt())
                } else {
                    activePointer = event.getPointerId(0)
                    configureStroke()
                    path.reset()
                    path.moveTo(point[0], point[1])
                    lastX = point[0]
                    lastY = point[1]
                    parent?.requestDisallowInterceptTouchEvent(true)
                    invalidate()
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(activePointer)
                if (index >= 0) {
                    for (i in 0 until event.historySize) {
                        mapToBitmap(event.getHistoricalX(index, i), event.getHistoricalY(index, i))
                        extendStroke(point[0], point[1])
                    }
                    mapToBitmap(event.getX(index), event.getY(index))
                    extendStroke(point[0], point[1])
                    invalidate()
                }
            }

            // Only the first finger draws; a second finger or a resting palm is ignored.
            MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(event.actionIndex) == activePointer) finishStroke()

            MotionEvent.ACTION_UP -> if (activePointer != NO_POINTER) finishStroke()

            MotionEvent.ACTION_CANCEL -> {
                activePointer = NO_POINTER
                path.reset()
                invalidate()
            }
        }
        return true
    }

    private fun mapToBitmap(x: Float, y: Float) {
        point[0] = x
        point[1] = y
        toBitmap.mapPoints(point)
    }

    private fun configureStroke() {
        val b = bitmap ?: return
        val unit = min(b.width, b.height) / 100f
        when (tool) {
            Tool.PEN -> {
                strokePaint.color = color
                strokePaint.strokeWidth = unit * 1.3f
            }
            Tool.MARKER -> {
                strokePaint.color = color
                strokePaint.alpha = 130
                strokePaint.strokeWidth = unit * 5f
            }
            Tool.ERASER -> {
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = unit * 6f
            }
            Tool.FILL -> Unit
        }
    }

    private fun extendStroke(x: Float, y: Float) {
        // Curve through the midpoints for a smooth line instead of visible corners.
        path.quadTo(lastX, lastY, (x + lastX) / 2f, (y + lastY) / 2f)
        lastX = x
        lastY = y
    }

    private fun finishStroke() {
        // The tiny offset makes a plain tap leave a dot.
        path.lineTo(lastX + 0.1f, lastY)
        pushUndo()
        bitmapCanvas?.drawPath(path, strokePaint)
        path.reset()
        activePointer = NO_POINTER
        invalidate()
    }

    /** Flood-fills the area around the given bitmap pixel with the current color. */
    private fun fill(startX: Int, startY: Int) {
        val b = bitmap ?: return
        val w = b.width
        val h = b.height
        if (startX !in 0 until w || startY !in 0 until h) return

        val walls = wall
        val start = startY * w + startX
        if (walls != null && walls[start]) return

        val pixels = IntArray(w * h)
        b.getPixels(pixels, 0, w, 0, 0, w, h)
        val target = pixels[start]
        val fillColor = color or 0xFF000000.toInt()
        if (target == fillColor) return

        val targetR = Color.red(target)
        val targetG = Color.green(target)
        val targetB = Color.blue(target)

        val visited = BooleanArray(pixels.size)
        val stack = IntArray(pixels.size)
        var size = 0
        stack[size++] = start
        visited[start] = true

        fun visit(p: Int) {
            if (visited[p]) return
            visited[p] = true
            if (walls != null && walls[p]) {
                // Paint one pixel underneath the outline so no white fringe shows at its soft edge.
                pixels[p] = fillColor
                return
            }
            val c = pixels[p]
            val difference = abs(Color.red(c) - targetR) + abs(Color.green(c) - targetG) + abs(Color.blue(c) - targetB)
            if (difference <= FILL_TOLERANCE) stack[size++] = p
        }

        while (size > 0) {
            val p = stack[--size]
            pixels[p] = fillColor
            val x = p % w
            if (x > 0) visit(p - 1)
            if (x < w - 1) visit(p + 1)
            if (p >= w) visit(p - w)
            if (p < pixels.size - w) visit(p + w)
        }

        pushUndo()
        b.setPixels(pixels, 0, w, 0, 0, w, h)
        invalidate()
    }

    private fun pushUndo() {
        val b = bitmap ?: return
        undoStack.addLast(b.copy(Bitmap.Config.ARGB_8888, false))
        if (undoStack.size > MAX_UNDO) undoStack.removeFirst().recycle()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        bitmapCanvas?.drawBitmap(previous, 0f, 0f, null)
        previous.recycle()
        invalidate()
    }

    fun clear() {
        pushUndo()
        bitmapCanvas?.drawColor(Color.WHITE)
        invalidate()
    }

    /** The finished picture including the outline, or null before the first layout. */
    fun export(): Bitmap? {
        val b = bitmap ?: return null
        val result = b.copy(Bitmap.Config.ARGB_8888, true)
        outline?.let { Canvas(result).drawBitmap(it, 0f, 0f, null) }
        return result
    }

    private companion object {
        const val NO_POINTER = -1
        const val PICTURE_SIZE = 1200
        const val MAX_CANVAS_SIZE = 1600
        const val MAX_UNDO = 6
        const val FILL_TOLERANCE = 48
    }
}
