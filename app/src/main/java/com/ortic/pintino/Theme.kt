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

fun withAlpha(color: Int, alpha: Float): Int = (color and 0xFFFFFF) or ((alpha * 255).roundToInt() shl 24)

fun Context.ripple(mask: Drawable?, content: Drawable? = null): Drawable =
    RippleDrawable(ColorStateList.valueOf(Look.RIPPLE), content, mask)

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
 * When [on], it becomes a yellow comic panel with an inked border. In a weighted row it shrinks to the space it gets,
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
    private val border = context.dp(3).toFloat()
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Look.LINE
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
            // Chosen: a sunny comic panel with an inked border and a hard shadow.
            shapePaint.color = Look.LINE
            rect.offset(inset, inset)
            canvas.drawRoundRect(rect, radius, radius, shapePaint)
            rect.offset(-inset, -inset)
            shapePaint.color = Look.SELECTED
            canvas.drawRoundRect(rect, radius, radius, shapePaint)
            linePaint.strokeWidth = border
            canvas.drawRoundRect(rect, radius, radius, linePaint)
        } else if (Color.alpha(fill) > 0) {
            shapePaint.color = fill
            canvas.drawRoundRect(rect, radius, radius, shapePaint)
            linePaint.strokeWidth = border * 0.7f
            canvas.drawRoundRect(rect, radius, radius, linePaint)
        }
    }
}

/**
 * Round comic color swatches with an inked edge and a hard shadow; the chosen one grows a little
 * and gets a white ring.
 * With [columns] = 0 they form one row (the palette above the board), otherwise a grid
 * filling the given width. With [onMore], a last swatch with a rainbow edge opens more colors;
 * once a [custom] color has been chosen there, that swatch shows it.
 * With [numbered], every swatch carries its number, for color by number.
 * Drawn as a single view so the rings and shadows can overlap their neighbors.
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
        strokeWidth = context.dp(3).toFloat()
        color = Look.LINE
    }
    private val shadow = context.dp(3).toFloat()
    private val plus = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Look.INK
    }
    private val rainbow = IntArray(7) { StrokeRenderer.rainbow(it / 6f) }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.HEAVY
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
                    numberPaint.color = if (Color.luminance(colors[i]) > 0.45f) Look.INK else Color.WHITE
                    canvas.drawText((i + 1).toString(), cx, cy - (numberPaint.ascent() + numberPaint.descent()) / 2f, numberPaint)
                }
            } else {
                moreSwatch(canvas, cx, cy, radius)
            }
        }
    }

    private fun swatch(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int, chosen: Boolean) {
        val r = if (chosen) radius * 1.12f else radius
        val outer = if (chosen) r + ring else r
        disc(canvas, cx, cy, outer)
        if (chosen) {
            paint.color = Color.WHITE
            canvas.drawCircle(cx, cy, outer, paint)
            canvas.drawCircle(cx, cy, outer, edge)
            paint.color = color
            canvas.drawCircle(cx, cy, r - ring / 2f, paint)
            edge.strokeWidth = ring * 0.6f
            canvas.drawCircle(cx, cy, r - ring / 2f, edge)
            edge.strokeWidth = ring
        } else {
            paint.color = color
            canvas.drawCircle(cx, cy, r, paint)
            canvas.drawCircle(cx, cy, r, edge)
        }
    }

    /** The hard shadow under a swatch, to the bottom right. */
    private fun disc(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        paint.color = Look.LINE
        canvas.drawCircle(cx + shadow, cy + shadow, r, paint)
    }

    /** A rainbow disc with a plus, or the custom color in a rainbow ring. */
    private fun moreSwatch(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val color = custom
        val chosen = color != null && color == selected
        val r = if (chosen) radius * 1.12f else radius
        disc(canvas, cx, cy, if (chosen) r + ring else r)
        if (chosen) {
            paint.color = Color.WHITE
            canvas.drawCircle(cx, cy, r + ring, paint)
            canvas.drawCircle(cx, cy, r + ring, edge)
        }
        paint.shader = SweepGradient(cx, cy, rainbow, null)
        canvas.drawCircle(cx, cy, r - if (chosen) ring / 2f else 0f, paint)
        paint.shader = null
        if (color != null) {
            paint.color = Color.WHITE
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
        canvas.drawCircle(cx, cy, r - if (chosen) ring / 2f else 0f, edge)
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
}

/**
 * Holds a board (the paint view or a game) as a white comic panel with an inked frame and a hard shadow. A picture gets
 * a square board; the empty canvas fills the space and keeps its shape when the device is rotated.
 * [aspect] gives the board's width / height, or 0 to fill the space.
 */
class Stage(context: Context, private val board: View, private val aspect: () -> Float = { 1f }) : ViewGroup(context) {

    private val ring = context.dp(4).toFloat()
    private val shadow = context.dp(6).toFloat()
    private val radius = context.dp(20).toFloat()
    private val glow = context.dp(14)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.LINE }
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
        rect.offset(shadow, shadow)
        canvas.drawRoundRect(rect, radius + ring, radius + ring, framePaint)
        rect.offset(-shadow, -shadow)
        canvas.drawRoundRect(rect, radius + ring, radius + ring, framePaint)
    }
}
