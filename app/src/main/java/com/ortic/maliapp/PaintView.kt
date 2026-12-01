package com.ortic.maliapp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class Tool { INSIDE_PEN, PEN, FILL, ERASER }

/**
 * The drawing surface.
 *
 * Everything the user paints goes into [bitmap]. When coloring a picture, its black
 * outline lives in a separate [outline] bitmap that is always drawn on top, so pens
 * and the fill bucket can never destroy the lines.
 *
 * A stroke is first drawn into [strokeLayer] and copied into [bitmap] when the finger
 * lifts. For the inside pen and patterned fills, [mask] limits it to one area.
 */
class PaintView(context: Context) : View(context) {

    /** Drawable resource of the picture to color, or 0 for an empty canvas. Set before first layout. */
    var pictureRes = 0
    var tool = Tool.PEN
    var color = Color.BLACK
    var pattern = Pattern.SOLID

    /** Pen width in hundredths of the shorter canvas side. */
    var thickness = 3f

    private var bitmap: Bitmap? = null
    private var bitmapCanvas: Canvas? = null
    private var outline: Bitmap? = null
    private var strokeLayer: Bitmap? = null
    private var strokeCanvas: Canvas? = null
    private var mask: Bitmap? = null

    /** True for every pixel covered by the picture outline; fills and the inside pen stop there. */
    private var wall: BooleanArray? = null

    /** The area currently in [mask], reused while the inside pen stays in the same area of a picture. */
    private var maskRegion: Region? = null
    private var maskFromOutlineOnly = false
    private var masked = false

    private val undoStack = ArrayDeque<Bitmap>()

    private val toView = Matrix()
    private val toBitmap = Matrix()
    private val point = FloatArray(2)

    private val renderer = StrokeRenderer()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }

    private val sparkles = ArrayList<Sparkle>()
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var sparkleDistance = 0f

    private var activePointer = NO_POINTER
    private var lastX = 0f
    private var lastY = 0f

    /** One hundredth of the shorter canvas side; sizes are given in this unit. */
    private val unit: Float
        get() = bitmap?.let { min(it.width, it.height) / 100f } ?: 1f

    /** Width / height of the drawing, or 0 while an empty canvas has not been created yet. */
    val canvasAspect: Float
        get() = bitmap?.let { it.width.toFloat() / it.height } ?: if (pictureRes != 0) 1f else 0f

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

        val layer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        strokeLayer = layer
        strokeCanvas = Canvas(layer)
        mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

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
        if (activePointer != NO_POINTER) drawStrokeLayer(canvas)
        outline?.let { canvas.drawBitmap(it, 0f, 0f, bitmapPaint) }
        drawSparkles(canvas)
        canvas.restore()
    }

    private fun drawStrokeLayer(canvas: Canvas) {
        val layer = strokeLayer ?: return
        val m = mask
        if (masked && m != null) {
            val saved = canvas.saveLayer(0f, 0f, layer.width.toFloat(), layer.height.toFloat(), null)
            canvas.drawBitmap(layer, 0f, 0f, bitmapPaint)
            canvas.drawBitmap(m, 0f, 0f, maskPaint)
            canvas.restoreToCount(saved)
        } else {
            canvas.drawBitmap(layer, 0f, 0f, bitmapPaint)
        }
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
                    startStroke(point[0], point[1])
                    activePointer = event.getPointerId(0)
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

    private fun configureRenderer() {
        val eraser = tool == Tool.ERASER
        renderer.color = if (eraser) Color.WHITE else color
        renderer.pattern = if (eraser) Pattern.SOLID else pattern
        renderer.width = thickness * unit * (if (eraser) 2f else 1f)
        renderer.rainbowLength = unit * 40f
    }

    private fun startStroke(x: Float, y: Float) {
        configureRenderer()
        masked = tool == Tool.INSIDE_PEN && prepareInsideMask(x.toInt(), y.toInt())
        strokeLayer?.eraseColor(Color.TRANSPARENT)
        renderer.begin(x, y)
        lastX = x
        lastY = y
        sparkleDistance = 0f
    }

    private fun extendStroke(x: Float, y: Float) {
        strokeCanvas?.let { renderer.lineTo(it, x, y) }
        if (renderer.pattern != Pattern.SOLID) {
            sparkleDistance += hypot(x - lastX, y - lastY)
            while (sparkleDistance > unit * 3f) {
                sparkleDistance -= unit * 3f
                addSparkle(x, y, unit * 8f)
            }
        }
        lastX = x
        lastY = y
    }

    private fun finishStroke() {
        strokeCanvas?.let { renderer.end(it) }
        pushUndo()
        commitStrokeLayer()
        activePointer = NO_POINTER
        invalidate()
    }

    /** Copies the stroke layer into the drawing, limited to the mask if one is active. */
    private fun commitStrokeLayer() {
        val layer = strokeLayer ?: return
        val m = mask
        if (masked && m != null) strokeCanvas?.drawBitmap(m, 0f, 0f, maskPaint)
        bitmapCanvas?.drawBitmap(layer, 0f, 0f, null)
    }

    /**
     * Loads the area under the finger into [mask], so the inside pen cannot paint over the lines.
     * In a picture the area is bounded by the outline; on the empty canvas by color changes,
     * so the lines the child painted act as borders. Returns false if there is no area.
     */
    private fun prepareInsideMask(x: Int, y: Int): Boolean {
        val b = bitmap ?: return false
        val w = b.width
        val h = b.height
        val cx = x.coerceIn(0, w - 1)
        val cy = y.coerceIn(0, h - 1)
        if (wall != null) {
            // A finger landing right on a line most likely meant the area next to it.
            val start = nearestOpenPixel(cx, cy) ?: return false
            val cached = maskRegion
            if (maskFromOutlineOnly && cached != null && cached.contains(start)) return true
            loadMask(floodRegion(start, null), IntArray(w * h), fromOutlineOnly = true)
        } else {
            val pixels = IntArray(w * h)
            b.getPixels(pixels, 0, w, 0, 0, w, h)
            loadMask(floodRegion(cy * w + cx, pixels), pixels, fromOutlineOnly = false)
        }
        return true
    }

    private fun nearestOpenPixel(x: Int, y: Int): Int? {
        val walls = wall ?: return null
        val b = bitmap ?: return null
        val w = b.width
        val h = b.height
        val maxRadius = (unit * 2.5f).toInt()
        for (r in 0..maxRadius) {
            for (dy in -r..r) {
                for (dx in -r..r) {
                    if (max(abs(dx), abs(dy)) != r) continue
                    val px = x + dx
                    val py = y + dy
                    if (px !in 0 until w || py !in 0 until h) continue
                    val p = py * w + px
                    if (!walls[p]) return p
                }
            }
        }
        return null
    }

    /** Writes the region into [mask]; [scratch] is overwritten. */
    private fun loadMask(region: Region, scratch: IntArray, fromOutlineOnly: Boolean) {
        val m = mask ?: return
        for (p in scratch.indices) scratch[p] = if (region.contains(p)) Color.BLACK else Color.TRANSPARENT
        m.setPixels(scratch, 0, m.width, 0, 0, m.width, m.height)
        maskRegion = region
        maskFromOutlineOnly = fromOutlineOnly
    }

    /** Fills the area around the given bitmap pixel with the current color or pattern. */
    private fun fill(x: Int, y: Int) {
        val b = bitmap ?: return
        val w = b.width
        val h = b.height
        if (x !in 0 until w || y !in 0 until h) return
        val start = y * w + x
        if (wall?.get(start) == true) return

        val pixels = IntArray(w * h)
        b.getPixels(pixels, 0, w, 0, 0, w, h)

        if (pattern == Pattern.SOLID) {
            val fillColor = color or 0xFF000000.toInt()
            if (pixels[start] == fillColor) return
            val region = floodRegion(start, pixels)
            for (p in pixels.indices) if (region.contains(p)) pixels[p] = fillColor
            pushUndo()
            b.setPixels(pixels, 0, w, 0, 0, w, h)
        } else {
            val region = floodRegion(start, pixels)
            loadMask(region, pixels, fromOutlineOnly = false)
            configureRenderer()
            renderer.width = max(renderer.width, unit * 2f)
            strokeLayer?.eraseColor(Color.TRANSPARENT)
            val r = region.bounds
            strokeCanvas?.let {
                renderer.fillArea(it, r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
            }
            pushUndo()
            masked = true
            commitStrokeLayer()
            masked = false
            repeat(24) { addSparkle(x.toFloat(), y.toFloat(), unit * 30f) }
        }
        invalidate()
    }

    /**
     * The connected area around [start]: pixels off the outline and, if [pixels] is given,
     * close to the start color. The outline pixels bordering the area belong to it too, so
     * painting it leaves no white fringe at the soft edge of the lines.
     */
    private fun floodRegion(start: Int, pixels: IntArray?): Region {
        val b = bitmap!!
        val w = b.width
        val h = b.height
        val walls = wall
        val state = ByteArray(w * h)
        val stack = IntArray(w * h)
        var size = 0

        val target = pixels?.get(start) ?: 0
        val targetR = Color.red(target)
        val targetG = Color.green(target)
        val targetB = Color.blue(target)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        fun include(p: Int) {
            state[p] = INSIDE
            val px = p % w
            val py = p / w
            if (px < minX) minX = px
            if (px > maxX) maxX = px
            if (py < minY) minY = py
            if (py > maxY) maxY = py
        }

        fun visit(p: Int) {
            if (state[p] != UNVISITED) return
            if (walls != null && walls[p]) {
                include(p)
                return
            }
            if (pixels != null) {
                val c = pixels[p]
                val difference = abs(Color.red(c) - targetR) + abs(Color.green(c) - targetG) + abs(Color.blue(c) - targetB)
                if (difference > FILL_TOLERANCE) {
                    state[p] = OUTSIDE
                    return
                }
            }
            include(p)
            stack[size++] = p
        }

        visit(start)
        while (size > 0) {
            val p = stack[--size]
            val px = p % w
            if (px > 0) visit(p - 1)
            if (px < w - 1) visit(p + 1)
            if (p >= w) visit(p - w)
            if (p < state.size - w) visit(p + w)
        }
        return Region(state, Rect(minX, minY, maxX + 1, maxY + 1))
    }

    private class Region(private val state: ByteArray, val bounds: Rect) {
        fun contains(p: Int) = state[p] == INSIDE
    }

    private class Sparkle(
        val x: Float, val y: Float, val vx: Float, val vy: Float,
        val size: Float, val color: Int, val born: Long,
    )

    /** Adds a twinkling star that drifts away and fades; [speed] is in bitmap pixels per second. */
    private fun addSparkle(x: Float, y: Float, speed: Float) {
        if (sparkles.size >= MAX_SPARKLES) return
        sparkles += Sparkle(
            x, y,
            vx = (Random.nextFloat() - 0.5f) * 2f * speed,
            vy = (Random.nextFloat() - 0.8f) * 2f * speed,
            size = unit * (0.8f + Random.nextFloat() * 1.2f),
            color = StrokeRenderer.rainbow(Random.nextFloat()),
            born = SystemClock.uptimeMillis(),
        )
    }

    private fun drawSparkles(canvas: Canvas) {
        if (sparkles.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        sparkles.removeAll { now - it.born >= SPARKLE_LIFE }
        for (s in sparkles) {
            val t = (now - s.born) / 1000f
            val age = (now - s.born) / SPARKLE_LIFE.toFloat()
            sparklePaint.color = s.color
            sparklePaint.alpha = ((1f - age) * 255).toInt()
            canvas.save()
            canvas.translate(s.x + s.vx * t, s.y + s.vy * t)
            canvas.rotate(age * 90f)
            val scale = s.size * (1f - age * 0.5f)
            canvas.scale(scale, scale)
            canvas.drawPath(StrokeRenderer.SPARKLE, sparklePaint)
            canvas.restore()
        }
        if (sparkles.isNotEmpty()) postInvalidateOnAnimation()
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
        const val MAX_SPARKLES = 80
        const val SPARKLE_LIFE = 700L

        const val UNVISITED: Byte = 0
        const val INSIDE: Byte = 1
        const val OUTSIDE: Byte = 2
    }
}
