package com.ortic.pintino

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** "Starry Night": a deep-blue look for calm drawing, with glowing colors and a sky of stars. */
object Sky {
    const val BG = 0xFF141A3A.toInt()
    const val SURFACE = 0xFF232B5E.toInt()
    const val SURFACE_2 = 0xFF2E3876.toInt()
    const val INK = 0xFFF2F4FF.toInt()
    const val MUTED = 0xFFA3ACDB.toInt()
    const val ACCENT = 0xFF7CF0FF.toInt()
    const val SELECTED = 0xFF33407F.toInt()
    const val RIPPLE = 0x33FFFFFF

    val HEAVY: Typeface = Typeface.create(Typeface.DEFAULT, 800, false)
    val BOLD: Typeface = Typeface.create(Typeface.DEFAULT, 700, false)
}

fun withAlpha(color: Int, alpha: Float): Int = (color and 0xFFFFFF) or ((alpha * 255).roundToInt() shl 24)

/** Puts the starry sky behind the whole window, status and navigation bar included. */
fun Activity.useStarrySky() {
    window.setBackgroundDrawable(StarrySky(resources.displayMetrics.density))
}

fun Context.ripple(mask: Drawable?, content: Drawable? = null): Drawable =
    RippleDrawable(ColorStateList.valueOf(Sky.RIPPLE), content, mask)

fun Context.oval(color: Int): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
}

fun Context.pill(color: Int): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(999).toFloat()
}

/** Clips a view to rounded corners, e.g. an image inside a card. */
fun View.roundCorners(radius: Float) {
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
    }
    clipToOutline = true
}

/** Lets glows and selection rings of children draw beyond their bounds. */
fun ViewGroup.noClipping() {
    clipChildren = false
    clipToPadding = false
}

/** A vertical column that never gets wider than [maxWidth], so tablets keep a compact layout. */
class MaxWidthColumn(context: Context, private val maxWidth: Int) : LinearLayout(context) {
    init {
        orientation = VERTICAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val spec = if (width > maxWidth) MeasureSpec.makeMeasureSpec(maxWidth, MeasureSpec.EXACTLY) else widthMeasureSpec
        super.onMeasure(spec, heightMeasureSpec)
    }
}

/**
 * A square button holding one view (an icon, a dot, a preview) at [contentRatio] of its size.
 * When [on], it glows with a light ring. In a weighted row it shrinks to the space it gets,
 * but never grows beyond [maxSize].
 */
class GlowButton(
    context: Context,
    private val content: View,
    private val contentRatio: Float,
    private val fill: Int = Color.TRANSPARENT,
    private val cornerRadius: Float = -1f,
    private val maxSize: Int = Int.MAX_VALUE,
) : ViewGroup(context) {

    var on = false
        set(value) {
            field = value
            invalidate()
        }

    private val inset = context.dp(3).toFloat()
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = inset
        color = Sky.ACCENT
    }
    private val rect = RectF()

    init {
        setWillNotDraw(false)
        addView(content)
        val mask = if (cornerRadius < 0) context.oval(Color.WHITE) else GradientDrawable().apply {
            setColor(Color.WHITE)
            this.cornerRadius = this@GlowButton.cornerRadius
        }
        foreground = context.ripple(mask)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = min(MeasureSpec.getSize(widthMeasureSpec), maxSize)
        val inner = MeasureSpec.makeMeasureSpec((size * contentRatio).roundToInt(), MeasureSpec.EXACTLY)
        content.measure(inner, inner)
        setMeasuredDimension(size, size)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val left = (width - content.measuredWidth) / 2
        val top = (height - content.measuredHeight) / 2
        content.layout(left, top, left + content.measuredWidth, top + content.measuredHeight)
    }

    override fun onDraw(canvas: Canvas) {
        rect.set(inset, inset, width - inset, height - inset)
        val radius = if (cornerRadius < 0) rect.width() / 2f else cornerRadius
        if (on) {
            shapePaint.color = Sky.SELECTED
            shapePaint.setShadowLayer(context.dp(14).toFloat(), 0f, 0f, withAlpha(Sky.ACCENT, 0.55f))
            canvas.drawRoundRect(rect, radius, radius, shapePaint)
            rect.inset(-inset / 2f, -inset / 2f)
            canvas.drawRoundRect(rect, radius + inset / 2f, radius + inset / 2f, ringPaint)
        } else if (Color.alpha(fill) > 0) {
            shapePaint.color = fill
            shapePaint.clearShadowLayer()
            canvas.drawRoundRect(rect, radius, radius, shapePaint)
        }
    }
}

/**
 * Round, glowing color swatches; the chosen one gets a white ring and grows a little.
 * With [columns] = 0 they form one row (the palette above the board), otherwise a grid
 * filling the given width. With [onMore], a last swatch with a rainbow edge opens more colors;
 * once a [custom] color has been chosen there, that swatch shows it.
 * With [numbered], every swatch carries its number, for color by number.
 * Drawn as a single view so the glows can overlap their neighbors.
 */
class PaletteView(
    context: Context,
    private val colors: IntArray,
    private val columns: Int = 0,
    private val numbered: Boolean = false,
    private val onMore: (() -> Unit)? = null,
    private val onPick: (Int) -> Unit,
) : View(context) {

    /** The highlighted color, or null when none is (e.g. while a wallpaper is chosen). */
    var selected: Int? = null
        set(value) {
            field = value
            invalidate()
        }

    var custom: Int? = null
        set(value) {
            field = value
            invalidate()
        }

    private val count = colors.size + if (onMore != null) 1 else 0
    private val rowCell = context.dp(50).toFloat()
    private var cell = rowCell
    private val ring = context.dp(3).toFloat()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
        color = 0x26FFFFFF
    }
    private val plus = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Sky.SURFACE
    }
    private val rainbow = IntArray(7) { StrokeRenderer.rainbow(it / 6f) }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Sky.HEAVY
        textAlign = Paint.Align.CENTER
    }

    init {
        isClickable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (columns == 0) {
            cell = rowCell
            // At least as wide as offered, so a short row (color by number) sits in the middle.
            val offered = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(widthMeasureSpec) else 0
            setMeasuredDimension(
                maxOf((count * cell).toInt() + paddingLeft + paddingRight, offered),
                getDefaultSize(suggestedMinimumHeight, heightMeasureSpec),
            )
        } else {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            cell = (width - paddingLeft - paddingRight) / columns.toFloat()
            val rows = (count + columns - 1) / columns
            setMeasuredDimension(width, (rows * cell).toInt() + paddingTop + paddingBottom)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val radius = cell * 0.4f
        for (i in 0 until count) {
            val cx = centerX(i)
            val cy = centerY(i)
            if (i < colors.size) {
                swatch(canvas, cx, cy, radius, colors[i], colors[i] == selected)
                if (numbered) {
                    numberPaint.textSize = radius * 1.1f
                    numberPaint.color = if (Color.luminance(colors[i]) > 0.45f) 0xFF263056.toInt() else Color.WHITE
                    canvas.drawText((i + 1).toString(), cx, cy - (numberPaint.ascent() + numberPaint.descent()) / 2f, numberPaint)
                }
            } else {
                moreSwatch(canvas, cx, cy, radius)
            }
        }
    }

    private fun swatch(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int, chosen: Boolean) {
        if (chosen) {
            val r = radius * 1.12f
            paint.color = Color.WHITE
            paint.setShadowLayer(context.dp(10).toFloat(), 0f, 0f, glowColor(color, 0.9f))
            canvas.drawCircle(cx, cy, r + 2 * ring, paint)
            paint.clearShadowLayer()
            paint.color = Sky.BG
            canvas.drawCircle(cx, cy, r + ring, paint)
            paint.color = color
            canvas.drawCircle(cx, cy, r, paint)
            canvas.drawCircle(cx, cy, r, edge)
        } else {
            paint.color = color
            paint.setShadowLayer(context.dp(10).toFloat(), 0f, 0f, glowColor(color, 0.7f))
            canvas.drawCircle(cx, cy, radius, paint)
            paint.clearShadowLayer()
            canvas.drawCircle(cx, cy, radius, edge)
        }
    }

    /** A rainbow disc with a plus, or the custom color in a rainbow ring. */
    private fun moreSwatch(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val color = custom
        val chosen = color != null && color == selected
        val r = if (chosen) radius * 1.12f else radius
        if (chosen) {
            paint.color = Color.WHITE
            paint.setShadowLayer(context.dp(10).toFloat(), 0f, 0f, glowColor(color!!, 0.9f))
            canvas.drawCircle(cx, cy, r + 2 * ring, paint)
            paint.clearShadowLayer()
            paint.color = Sky.BG
            canvas.drawCircle(cx, cy, r + ring, paint)
        }
        paint.shader = SweepGradient(cx, cy, rainbow, null)
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
        if (color != null) {
            paint.color = Sky.BG
            canvas.drawCircle(cx, cy, r * 0.68f, paint)
            paint.color = color
            canvas.drawCircle(cx, cy, r * 0.6f, paint)
        } else {
            paint.color = Color.WHITE
            canvas.drawCircle(cx, cy, r * 0.5f, paint)
            plus.strokeWidth = r * 0.14f
            val arm = r * 0.26f
            canvas.drawLine(cx - arm, cy, cx + arm, cy, plus)
            canvas.drawLine(cx, cy - arm, cx, cy + arm, plus)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) indexAt(event.x, event.y)?.let { i ->
            if (i < colors.size) onPick(colors[i]) else onMore?.invoke()
        }
        return super.onTouchEvent(event)
    }

    private fun indexAt(x: Float, y: Float): Int? {
        if (columns == 0) {
            val offset = x - start()
            return if (offset >= 0f) (offset / cell).toInt().takeIf { it < count } else null
        }
        val col = ((x - paddingLeft) / cell).toInt()
        val row = ((y - paddingTop) / cell).toInt()
        if (x < paddingLeft || y < paddingTop || col >= columns) return null
        return (row * columns + col).takeIf { it < count }
    }

    private fun centerX(i: Int): Float =
        if (columns == 0) start() + cell * (i + 0.5f) else paddingLeft + cell * (i % columns + 0.5f)

    private fun centerY(i: Int): Float =
        if (columns == 0) height / 2f else paddingTop + cell * (i / columns + 0.5f)

    /** Where the first swatch of the row begins; it is centered when the screen is wider than it. */
    private fun start(): Float = maxOf(paddingLeft.toFloat(), (width - count * cell) / 2f)

    /** Black would not glow on the night sky, so dark colors get a soft light glow instead. */
    private fun glowColor(color: Int, alpha: Float): Int =
        withAlpha(if (Color.luminance(color) < 0.02f) Sky.MUTED else color, alpha * 0.8f)
}

/**
 * Holds a board (the paint view or a game) as a white board with a glowing frame. A picture gets
 * a square board; the empty canvas fills the space and keeps its shape when the device is rotated.
 * [aspect] gives the board's width / height, or 0 to fill the space.
 */
class Stage(context: Context, private val board: View, private val aspect: () -> Float = { 1f }) : ViewGroup(context) {

    private val ring = context.dp(6).toFloat()
    private val radius = context.dp(20).toFloat()
    private val glow = context.dp(20)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Sky.SURFACE_2
        setShadowLayer(context.dp(24).toFloat(), 0f, 0f, withAlpha(Sky.ACCENT, 0.3f))
    }
    private val rect = RectF()

    init {
        setWillNotDraw(false)
        board.roundCorners(radius)
        addView(board)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val availableW = (w - 2 * glow).coerceAtLeast(1)
        val availableH = (h - 2 * glow).coerceAtLeast(1)
        val ratio = aspect()
        var boardW = availableW
        var boardH = availableH
        if (ratio > 0f) {
            if (availableW / ratio <= availableH) boardH = (availableW / ratio).roundToInt()
            else boardW = (availableH * ratio).roundToInt()
        }
        board.measure(
            MeasureSpec.makeMeasureSpec(boardW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(boardH, MeasureSpec.EXACTLY),
        )
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val left = (width - board.measuredWidth) / 2
        val top = (height - board.measuredHeight) / 2
        board.layout(left, top, left + board.measuredWidth, top + board.measuredHeight)
    }

    override fun onDraw(canvas: Canvas) {
        rect.set(board.left - ring, board.top - ring, board.right + ring, board.bottom + ring)
        canvas.drawRoundRect(rect, radius + ring, radius + ring, framePaint)
    }
}

/**
 * The night sky: two soft glows and stars scattered at random but never in clumps.
 * A fixed seed gives every screen of the same size the same sky.
 */
class StarrySky(private val density: Float) : Drawable() {

    private class Star(val path: Path, val color: Int, val alpha: Int, val glow: Float)

    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint()
    private var stars = emptyList<Star>()
    private var glows = emptyList<Shader>()

    override fun onBoundsChange(bounds: Rect) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val d = density

        glows = listOf(
            glow(bounds.left + w * 0.85f, bounds.top.toFloat(), 0xFF2B2F7A.toInt(), 220 * d, 420 * d),
            glow(bounds.left.toFloat(), bounds.bottom.toFloat(), 0xFF22285E.toInt(), 160 * d, 380 * d),
        )

        val random = Random(SEED)
        val count = (w * h / (d * d) / 6500f).roundToInt().coerceIn(35, 150)
        val gap = sqrt(w * h / count) * 0.6f
        val points = ArrayList<PointF>()
        var tries = 0
        while (points.size < count && tries < count * 60) {
            tries++
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h
            val need = gap * (0.35f + random.nextFloat() * 0.75f)
            if (points.all { hypot(it.x - x, it.y - y) > need }) points.add(PointF(x, y))
        }

        stars = points.map { p ->
            val size = (5f + random.nextFloat().pow(2.8f) * 20f) * d // mostly small, a few big ones
            val color = TINTS[random.nextInt(TINTS.size)]
            val alpha = 0.5f + random.nextFloat() * 0.5f
            val sparkle = size > 13 * d || random.nextFloat() < 0.55f
            val matrix = Matrix().apply {
                setTranslate(-12f, -12f)
                postScale(size / 24f, size / 24f)
                postRotate(random.nextFloat() * 50f - 25f)
                postTranslate(bounds.left + p.x, bounds.top + p.y)
            }
            val path = Path(if (sparkle) SPARKLE else STAR).apply { transform(matrix) }
            Star(path, color, (alpha * 255).roundToInt(), if (size > 11 * d) size / 4f else 0f)
        }
    }

    private fun glow(x: Float, y: Float, color: Int, solid: Float, radius: Float): Shader =
        RadialGradient(
            x, y, radius,
            intArrayOf(color, color, color and 0xFFFFFF),
            floatArrayOf(0f, solid / radius, 1f),
            Shader.TileMode.CLAMP,
        )

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Sky.BG)
        for (shader in glows) {
            glowPaint.shader = shader
            canvas.drawRect(bounds, glowPaint)
        }
        for (star in stars) {
            starPaint.color = star.color
            starPaint.alpha = star.alpha
            if (star.glow > 0f) starPaint.setShadowLayer(star.glow, 0f, 0f, star.color) else starPaint.clearShadowLayer()
            canvas.drawPath(star.path, starPaint)
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    private companion object {
        const val SEED = 7
        val TINTS = intArrayOf(
            0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFF4C2.toInt(), 0xFFD7E3FF.toInt(), 0xFFFFE0F1.toInt(),
        )

        /** A four-pointed twinkle in a 24×24 box. */
        val SPARKLE = Path().apply {
            moveTo(12f, 0f)
            cubicTo(13f, 8f, 16f, 11f, 24f, 12f)
            cubicTo(16f, 13f, 13f, 16f, 12f, 24f)
            cubicTo(11f, 16f, 8f, 13f, 0f, 12f)
            cubicTo(8f, 11f, 11f, 8f, 12f, 0f)
            close()
        }

        /** A classic five-pointed star in a 24×24 box. */
        val STAR = Path().apply {
            val points = floatArrayOf(
                12f, 1.5f, 14.8f, 8.7f, 22.5f, 9.1f, 16.5f, 14f, 18.5f, 21.5f,
                12f, 17.3f, 5.5f, 21.5f, 7.5f, 14f, 1.5f, 9.1f, 9.2f, 8.7f,
            )
            moveTo(points[0], points[1])
            for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
            close()
        }
    }
}
