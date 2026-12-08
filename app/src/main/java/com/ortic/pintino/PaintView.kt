package com.ortic.pintino

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Shader
import android.os.SystemClock
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class Tool { INSIDE_PEN, PEN, FILL, ERASER, STAMP }

/**
 * The drawing surface.
 *
 * Everything the user paints goes into [bitmap]. When coloring a picture, its black
 * outline lives in a separate [outline] bitmap that is always drawn on top, so pens
 * and the fill bucket can never destroy the lines.
 *
 * Next to the pixels, [ids] remembers for every pixel what was painted there: a color
 * or a wallpaper. The fill bucket and the inside pen find areas by these ids rather than
 * by the pixel colors, so an area painted with a many-colored wallpaper counts as one
 * area and can be filled over again with a single tap.
 *
 * A stroke is first drawn into [strokeLayer] and copied into [bitmap] when the finger
 * lifts. For the inside pen, [mask] limits it to one area.
 *
 * In a picture, stamps are stickers: they go into [stickers], which is drawn above the
 * outline, so they cover the lines. Pens and the fill bucket paint beneath them, and only
 * the eraser takes them off again. On an empty canvas there are no lines to cover, and
 * stamps are painted into [bitmap] like everything else.
 */
class PaintView(context: Context) : View(context) {

    /** Drawable resource of the picture to color, or 0 for an empty canvas. Set before first layout. */
    var pictureRes = 0
    var tool = Tool.PEN
    var color = Color.BLACK

    /** Paints this wallpaper instead of [color] when set. */
    var wallpaper: Wallpaper? = null
    var stamp = Stamp.STAR

    /** 0, 1 or 2: thin, medium or thick pen, and small, medium or large stamps. */
    var sizeLevel = 1

    /**
     * Mirror painting: 0 is off, 2 mirrors every stroke left to right, 4 also top to bottom,
     * so the child paints butterflies and snowflakes.
     */
    var mirror = 0
        set(value) {
            field = value
            invalidate()
        }

    /** Extra outline lines in the 200×200 units of the pictures, e.g. a finished connect-the-dots line. Set before first layout. */
    var extraOutline: Path? = null

    /**
     * Color by number: areas marked with a numbered color. Filling such an area only works with
     * its color. Set before first layout; areas without a number take any color.
     */
    var numberAreas: List<NumberArea> = emptyList()

    /** Called when a numbered area is tapped with a different color than its own. */
    var onWrongColor: (() -> Unit)? = null

    /** Called once when every numbered area has its color. */
    var onAllNumbersDone: (() -> Unit)? = null

    private var bitmap: Bitmap? = null
    private var bitmapCanvas: Canvas? = null
    private var ids: IntArray? = null
    private var outline: Bitmap? = null

    /** The stamps on top of a picture's outline; created with the first stamp. */
    private var stickers: Bitmap? = null
    private var stickerCanvas: Canvas? = null

    /** True while the stroke in [strokeLayer] is made of stamps that go into [stickers]. */
    private var stampOnTop = false
    private var strokeLayer: Bitmap? = null
    private var strokeCanvas: Canvas? = null
    private var mask: Bitmap? = null

    /** Scratch buffer the size of the bitmap, to avoid allocating one for every stroke. */
    private var scratch: IntArray? = null

    /** True for every pixel covered by the picture outline; fills and the inside pen stop there. */
    private var wall: BooleanArray? = null

    /** The area currently in [mask], reused while the inside pen stays in the same area of a picture. */
    private var maskRegion: Region? = null
    private var maskFromOutlineOnly = false
    private var masked = false

    private val undoStack = ArrayDeque<Snapshot>()
    private val tiles = mutableMapOf<Wallpaper, Bitmap>()
    private val shaders = mutableMapOf<Wallpaper, Shader>()

    private val toView = Matrix()
    private val toBitmap = Matrix()
    private val point = FloatArray(2)

    /** One renderer for each mirrored copy of the stroke. */
    private val renderers = Array(4) { StrokeRenderer() }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val erasePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }

    private val sparkles = Sparkles()
    private var sparkleDistance = 0f

    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = withAlpha(0xFF6C7CFF.toInt(), 0.55f)
    }

    private class Target(val area: NumberArea, val pixel: Int, val x: Float, val y: Float, val radius: Float)

    private var targets: List<Target> = emptyList()
    private var numbersDone = false
    private var shakeTarget: Target? = null
    private var shakeStart = 0L
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.HEAVY
        textAlign = Paint.Align.CENTER
        color = 0xFF263056.toInt()
    }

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
        ids = IntArray(width * height) { WHITE_ID }
        scratch = IntArray(width * height)

        val layer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        strokeLayer = layer
        strokeCanvas = Canvas(layer)
        mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        if (pictureRes != 0) {
            val o = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val outlineCanvas = Canvas(o)
            context.getDrawable(pictureRes)?.apply {
                setBounds(0, 0, width, height)
                draw(outlineCanvas)
            }
            extraOutline?.let { path ->
                // Drawn like the lines of the pictures: 3 units wide in their 200×200 box.
                val scale = width / 200f
                outlineCanvas.save()
                outlineCanvas.scale(scale, scale)
                outlineCanvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                })
                outlineCanvas.restore()
            }
            val pixels = IntArray(width * height)
            o.getPixels(pixels, 0, width, 0, 0, width, height)
            wall = BooleanArray(pixels.size) { Color.alpha(pixels[it]) >= 128 }
            outline = o
            targets = numberAreas.mapNotNull(::placeTarget)
        }
    }

    /**
     * Finds the area around a number's point and puts its label where the area is widest,
     * so the number sits in the middle of the area, away from the lines.
     */
    private fun placeTarget(area: NumberArea): Target? {
        val b = bitmap ?: return null
        val w = b.width
        val scale = w / 200f
        val x = (area.x * scale).roundToInt().coerceIn(0, w - 1)
        val y = (area.y * scale).roundToInt().coerceIn(0, b.height - 1)
        val start = nearestOpenPixel(x, y) ?: return null
        val region = floodRegion(start, false)
        val walls = wall ?: return null

        // Distance to the nearest line or edge, by a two-pass chamfer over the area's bounds.
        val r = region.bounds
        val rw = r.width()
        val rh = r.height()
        val dist = IntArray(rw * rh)
        val far = Int.MAX_VALUE / 2
        for (py in 0 until rh) for (px in 0 until rw) {
            val p = (r.top + py) * w + r.left + px
            dist[py * rw + px] = if (region.contains(p) && !walls[p]) far else 0
        }
        fun at(px: Int, py: Int) = if (px < 0 || py < 0 || px >= rw || py >= rh) 0 else dist[py * rw + px]
        for (py in 0 until rh) for (px in 0 until rw) {
            val i = py * rw + px
            if (dist[i] == 0) continue
            dist[i] = minOf(dist[i], at(px - 1, py) + 3, at(px, py - 1) + 3, at(px - 1, py - 1) + 4, at(px + 1, py - 1) + 4)
        }
        var best = -1
        var bestDist = 0
        for (py in rh - 1 downTo 0) for (px in rw - 1 downTo 0) {
            val i = py * rw + px
            if (dist[i] == 0) continue
            dist[i] = minOf(dist[i], at(px + 1, py) + 3, at(px, py + 1) + 3, at(px + 1, py + 1) + 4, at(px - 1, py + 1) + 4)
            if (dist[i] > bestDist) {
                bestDist = dist[i]
                best = i
            }
        }
        if (best < 0) return null
        val lx = r.left + best % rw
        val ly = r.top + best / rw
        // Narrow areas still get a label big enough to read; it may then touch the lines a little.
        val radius = (bestDist / 3f * 0.85f).coerceIn(unit * 2.6f, unit * 4.5f)
        return Target(area, start, lx.toFloat(), ly.toFloat(), radius)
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
        val stroking = activePointer != NO_POINTER
        if (stroking && !stampOnTop) drawStrokeLayer(canvas)
        outline?.let { canvas.drawBitmap(it, 0f, 0f, bitmapPaint) }
        drawStickers(canvas, stroking)
        drawMirrorGuides(canvas, b)
        drawNumbers(canvas)
        if (sparkles.draw(canvas)) postInvalidateOnAnimation()
        canvas.restore()
    }

    /** The stickers above the outline, with the stamps just being placed, or without what the eraser is taking off. */
    private fun drawStickers(canvas: Canvas, stroking: Boolean) {
        val layer = strokeLayer ?: return
        stickers?.let { s ->
            if (stroking && tool == Tool.ERASER) {
                val saved = canvas.saveLayer(0f, 0f, s.width.toFloat(), s.height.toFloat(), null)
                canvas.drawBitmap(s, 0f, 0f, bitmapPaint)
                canvas.drawBitmap(layer, 0f, 0f, erasePaint)
                canvas.restoreToCount(saved)
            } else {
                canvas.drawBitmap(s, 0f, 0f, bitmapPaint)
            }
        }
        if (stroking && stampOnTop) canvas.drawBitmap(layer, 0f, 0f, bitmapPaint)
    }

    /** Dashed lines along the mirror axes, only on screen, never in the saved picture. */
    private fun drawMirrorGuides(canvas: Canvas, b: Bitmap) {
        if (mirror == 0) return
        guidePaint.strokeWidth = unit * 0.6f
        guidePaint.pathEffect = DashPathEffect(floatArrayOf(unit * 2f, unit * 2f), 0f)
        canvas.drawLine(b.width / 2f, 0f, b.width / 2f, b.height.toFloat(), guidePaint)
        if (mirror == 4) canvas.drawLine(0f, b.height / 2f, b.width.toFloat(), b.height / 2f, guidePaint)
    }

    /** The number labels of the areas that do not have their color yet; a wrongly tapped one wiggles. */
    private fun drawNumbers(canvas: Canvas) {
        val idMap = ids ?: return
        val now = SystemClock.uptimeMillis()
        var animating = false
        for (t in targets) {
            if (idMap[t.pixel] == colorId(t.area.color)) continue
            var dx = 0f
            if (t == shakeTarget && now - shakeStart < SHAKE_TIME) {
                val age = (now - shakeStart) / SHAKE_TIME.toFloat()
                dx = sin(age * 6f * Math.PI.toFloat()) * (1f - age) * t.radius * 0.5f
                animating = true
            }
            val cx = t.x + dx
            labelPaint.color = t.area.color
            canvas.drawCircle(cx, t.y, t.radius, labelPaint)
            labelPaint.color = Color.WHITE
            canvas.drawCircle(cx, t.y, t.radius * 0.74f, labelPaint)
            labelText.textSize = t.radius * 1.1f
            canvas.drawText(t.area.number.toString(), cx, t.y - (labelText.ascent() + labelText.descent()) / 2f, labelText)
        }
        if (animating) postInvalidateOnAnimation()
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
        for (renderer in renderers) {
            renderer.color = if (eraser) Color.WHITE else color
            renderer.shader = if (eraser) null else wallpaper?.let(::shaderFor)
            renderer.width = PEN_SIZES[sizeLevel] * unit * (if (eraser) 2f else 1f)
        }
    }

    /** How many copies every stroke is painted in: 1, or 2 or 4 with mirror painting. */
    private val copies: Int
        get() = max(1, mirror)

    private fun flipX(copy: Int) = copy and 1 != 0
    private fun flipY(copy: Int) = copy and 2 != 0

    /** The point [x] as painted by the given mirrored copy. */
    private fun copyX(x: Float, copy: Int): Float = if (flipX(copy)) bitmap!!.width - x else x
    private fun copyY(y: Float, copy: Int): Float = if (flipY(copy)) bitmap!!.height - y else y

    private fun colorId(color: Int) = color or 0xFF000000.toInt()

    /** What the current tool paints, as stored in [ids]. */
    private fun paintId(): Int = when {
        tool == Tool.ERASER -> WHITE_ID
        else -> wallpaper?.let { it.ordinal + 1 } ?: colorId(color)
    }

    private fun startStroke(x: Float, y: Float) {
        configureRenderer()
        strokeLayer?.eraseColor(Color.TRANSPARENT)
        lastX = x
        lastY = y
        sparkleDistance = 0f
        stampOnTop = tool == Tool.STAMP && outline != null
        if (tool == Tool.STAMP) {
            // Stamps are like stickers: they are not cut off at the lines of the picture.
            masked = false
            placeStamp(x, y)
        } else {
            masked = tool == Tool.INSIDE_PEN && prepareInsideMask(x, y)
            for (c in 0 until copies) renderers[c].begin(copyX(x, c), copyY(y, c))
        }
    }

    private fun extendStroke(x: Float, y: Float) {
        if (tool == Tool.STAMP) {
            // Dragging leaves a trail of stamps with a little room between them.
            if (hypot(x - lastX, y - lastY) >= stampRadius() * 2.3f) placeStamp(x, y)
            return
        }
        strokeCanvas?.let { canvas ->
            for (c in 0 until copies) renderers[c].lineTo(canvas, copyX(x, c), copyY(y, c))
        }
        if (renderers[0].shader != null) {
            sparkleDistance += hypot(x - lastX, y - lastY)
            while (sparkleDistance > unit * 3f) {
                sparkleDistance -= unit * 3f
                for (c in 0 until copies) sparkles.add(copyX(x, c), copyY(y, c), unit * 8f, unit)
            }
        }
        lastX = x
        lastY = y
    }

    private fun stampRadius(): Float = STAMP_SIZES[sizeLevel] * unit / 2f

    /** Places a whole stamp; near the edge it moves inwards, so it is never cut off. */
    private fun placeStamp(x: Float, y: Float) {
        val b = bitmap ?: return
        val radius = stampRadius()
        val cx = x.coerceIn(radius, max(radius, b.width - radius))
        val cy = y.coerceIn(radius, max(radius, b.height - radius))
        for (c in 0 until copies) {
            val px = copyX(cx, c)
            val py = copyY(cy, c)
            // A mirrored stamp is mirrored too, so a fish swims towards its twin.
            strokeCanvas?.let { renderers[c].stamp(it, stamp.shape, px, py, radius, flipX(c), flipY(c)) }
            repeat(5) { sparkles.add(px, py, radius * 3f, unit) }
        }
        lastX = x
        lastY = y
    }

    private fun finishStroke() {
        if (tool != Tool.STAMP) strokeCanvas?.let { canvas -> for (c in 0 until copies) renderers[c].end(canvas) }
        pushUndo(withStickers = stampOnTop || (tool == Tool.ERASER && stickers != null))
        commitStrokeLayer()
        activePointer = NO_POINTER
        invalidate()
    }

    /** Copies the stroke layer into the drawing, limited to the mask if one is active, and records its ids. */
    private fun commitStrokeLayer() {
        val layer = strokeLayer ?: return
        if (stampOnTop) {
            if (stickers == null) {
                stickers = Bitmap.createBitmap(layer.width, layer.height, Bitmap.Config.ARGB_8888).also { stickerCanvas = Canvas(it) }
            }
            stickerCanvas?.drawBitmap(layer, 0f, 0f, null)
            return
        }
        if (tool == Tool.ERASER) stickerCanvas?.drawBitmap(layer, 0f, 0f, erasePaint)
        val m = mask
        if (masked && m != null) strokeCanvas?.drawBitmap(m, 0f, 0f, maskPaint)
        bitmapCanvas?.drawBitmap(layer, 0f, 0f, null)

        val pixels = scratch ?: return
        val idMap = ids ?: return
        layer.getPixels(pixels, 0, layer.width, 0, 0, layer.width, layer.height)
        val id = paintId()
        for (p in pixels.indices) if (pixels[p] ushr 24 >= 128) idMap[p] = id
    }

    /**
     * Loads the area under the finger into [mask], so the inside pen cannot paint over the lines.
     * In a picture the area is bounded by the outline; on the empty canvas by what was painted,
     * so the lines the child painted act as borders. With mirror painting the mask holds the
     * areas under every mirrored copy. Returns false if there is no area.
     */
    private fun prepareInsideMask(x: Float, y: Float): Boolean {
        val b = bitmap ?: return false
        val w = b.width
        val h = b.height
        val regions = ArrayList<Region>()
        for (c in 0 until copies) {
            val cx = copyX(x, c).toInt().coerceIn(0, w - 1)
            val cy = copyY(y, c).toInt().coerceIn(0, h - 1)
            if (wall != null) {
                // A finger landing right on a line most likely meant the area next to it.
                val start = nearestOpenPixel(cx, cy) ?: continue
                val cached = maskRegion
                if (copies == 1 && maskFromOutlineOnly && cached != null && cached.contains(start)) return true
                if (regions.none { it.contains(start) }) regions += floodRegion(start, false)
            } else {
                val start = cy * w + cx
                if (regions.none { it.contains(start) }) regions += floodRegion(start, true)
            }
        }
        if (regions.isEmpty()) return false
        loadMask(regions, cacheable = copies == 1 && wall != null)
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

    /** Puts the regions into [mask]; a [cacheable] one can be reused by the next stroke in the same area. */
    private fun loadMask(regions: List<Region>, cacheable: Boolean) {
        val m = mask ?: return
        val pixels = scratch ?: return
        for (p in pixels.indices) pixels[p] = if (regions.any { it.contains(p) }) Color.BLACK else Color.TRANSPARENT
        m.setPixels(pixels, 0, m.width, 0, 0, m.width, m.height)
        maskRegion = regions.singleOrNull()
        maskFromOutlineOnly = cacheable
    }

    /**
     * Fills the area around the given bitmap pixel with the current color or wallpaper, and with
     * mirror painting the areas under the mirrored copies too. A numbered area only takes its own color.
     */
    private fun fill(x: Int, y: Int) {
        val b = bitmap ?: return
        val idMap = ids ?: return
        val pixels = scratch ?: return
        val w = b.width
        val h = b.height
        if (x !in 0 until w || y !in 0 until h) return
        val id = paintId()

        val regions = ArrayList<Region>()
        for (c in 0 until copies) {
            val px = copyX(x.toFloat(), c).toInt().coerceIn(0, w - 1)
            val py = copyY(y.toFloat(), c).toInt().coerceIn(0, h - 1)
            val start = py * w + px
            if (wall?.get(start) == true || idMap[start] == id || regions.any { it.contains(start) }) continue
            val region = floodRegion(start, true)
            val wrong = targets.firstOrNull { region.contains(it.pixel) && colorId(it.area.color) != id }
            if (wrong != null) {
                shakeTarget = wrong
                shakeStart = SystemClock.uptimeMillis()
                onWrongColor?.invoke()
                invalidate()
                return
            }
            regions += region
        }
        if (regions.isEmpty()) return

        b.getPixels(pixels, 0, w, 0, 0, w, h)
        val pattern = wallpaper
        val tile = pattern?.let(::tileFor)
        val size = tile?.width ?: 1
        val tilePixels = tile?.let { IntArray(size * size).also { px -> it.getPixels(px, 0, size, 0, 0, size, size) } }
        for (region in regions) {
            val r = region.bounds
            if (tilePixels == null) {
                val fillColor = colorId(color)
                for (py in r.top until r.bottom) for (px in r.left until r.right) {
                    val p = py * w + px
                    if (region.contains(p)) pixels[p] = fillColor
                }
            } else {
                // Every pixel takes its piece of the wallpaper, so the pattern lines up everywhere.
                for (py in r.top until r.bottom) {
                    val row = (py % size) * size
                    for (px in r.left until r.right) {
                        val p = py * w + px
                        if (region.contains(p)) pixels[p] = tilePixels[row + px % size]
                    }
                }
            }
        }
        if (pattern != null) {
            for (c in 0 until copies) repeat(24) { sparkles.add(copyX(x.toFloat(), c), copyY(y.toFloat(), c), unit * 30f, unit) }
        }
        pushUndo()
        b.setPixels(pixels, 0, w, 0, 0, w, h)
        for (region in regions) {
            val r = region.bounds
            for (py in r.top until r.bottom) for (px in r.left until r.right) {
                val p = py * w + px
                if (region.contains(p)) idMap[p] = id
            }
        }
        checkNumbersDone()
        invalidate()
    }

    private fun checkNumbersDone() {
        val idMap = ids ?: return
        if (numbersDone || targets.isEmpty()) return
        if (targets.any { idMap[it.pixel] != colorId(it.area.color) }) return
        numbersDone = true
        val b = bitmap ?: return
        sparkles.burst(b.width / 2f, b.height / 2f, unit * 60f, unit, count = 120)
        onAllNumbersDone?.invoke()
    }

    /**
     * The connected area around [start]: pixels off the outline and, if [byPaint], with the
     * same paint id as the start. The outline pixels bordering the area belong to it too, so
     * painting it leaves no white fringe at the soft edge of the lines.
     */
    private fun floodRegion(start: Int, byPaint: Boolean): Region {
        val b = bitmap!!
        val w = b.width
        val h = b.height
        val walls = wall
        val idMap = if (byPaint) ids else null
        val target = idMap?.get(start) ?: 0
        val state = ByteArray(w * h)
        val stack = IntArray(w * h)
        var size = 0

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
            if (idMap != null && idMap[p] != target) {
                state[p] = OUTSIDE
                return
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

    /** The wallpaper tile is about a third of the canvas, so the pattern is easy to see. */
    private fun tileFor(wallpaper: Wallpaper): Bitmap =
        tiles.getOrPut(wallpaper) { wallpaper.tile((unit * 30f).roundToInt().coerceAtLeast(16)) }

    private fun shaderFor(wallpaper: Wallpaper): Shader =
        shaders.getOrPut(wallpaper) { BitmapShader(tileFor(wallpaper), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }

    /** [stickers] is only kept by the steps that change the stickers ([stickersChanged]); null then means there were none. */
    private class Snapshot(val pixels: Bitmap, val ids: IntArray, val stickersChanged: Boolean, val stickers: Bitmap?) {
        fun recycle() {
            pixels.recycle()
            stickers?.recycle()
        }
    }

    private fun pushUndo(withStickers: Boolean = false) {
        val b = bitmap ?: return
        val idMap = ids ?: return
        val stickerCopy = if (withStickers) stickers?.copy(Bitmap.Config.ARGB_8888, false) else null
        undoStack.addLast(Snapshot(b.copy(Bitmap.Config.ARGB_8888, false), idMap.copyOf(), withStickers, stickerCopy))
        if (undoStack.size > MAX_UNDO) undoStack.removeFirst().recycle()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        bitmapCanvas?.drawBitmap(previous.pixels, 0f, 0f, null)
        if (previous.stickersChanged) {
            stickers?.eraseColor(Color.TRANSPARENT)
            previous.stickers?.let { stickerCanvas?.drawBitmap(it, 0f, 0f, null) }
        }
        previous.recycle()
        ids = previous.ids
        numbersDone = false
        invalidate()
    }

    fun clear() {
        pushUndo(withStickers = stickers != null)
        stickers?.eraseColor(Color.TRANSPARENT)
        bitmapCanvas?.drawColor(Color.WHITE)
        ids?.fill(WHITE_ID)
        numbersDone = false
        invalidate()
    }

    /** The finished picture including the outline and the stickers, or null before the first layout. */
    fun export(): Bitmap? {
        val b = bitmap ?: return null
        val result = b.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        outline?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        stickers?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        return result
    }

    companion object {
        /** Pen widths in hundredths of the canvas: thin, medium, thick. */
        val PEN_SIZES = floatArrayOf(1.3f, 3f, 6f)

        /** Stamp diameters in hundredths of the canvas: small, medium, large. */
        val STAMP_SIZES = floatArrayOf(8f, 14f, 22f)

        private const val NO_POINTER = -1
        private const val PICTURE_SIZE = 1200
        private const val MAX_CANVAS_SIZE = 1600
        private const val MAX_UNDO = 6
        private const val SHAKE_TIME = 500L

        /** Paint id of untouched or erased paper. Wallpapers use small ids that no opaque color has. */
        private const val WHITE_ID = -1 // 0xFFFFFFFF

        private const val UNVISITED: Byte = 0
        private const val INSIDE: Byte = 1
        private const val OUTSIDE: Byte = 2
    }
}
