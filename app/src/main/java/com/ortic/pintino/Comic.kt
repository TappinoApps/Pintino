package com.ortic.pintino

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Gravity
import android.view.View
import android.widget.TextView
import kotlin.math.min

/** The comic look (as in Findino): a sunny yellow page with halftone dots, inked outlines and hard shadows. */
object Look {
    const val BG = 0xFFFFD23F.toInt()
    const val CARD = 0xFFFFFFFF.toInt()
    const val CARD_2 = 0xFFFFF1C2.toInt()
    const val INK = 0xFF2A1A0A.toInt()
    const val LINE = 0xFF1B1208.toInt()
    const val MUTED = 0xFF7A6340.toInt()
    const val MARK = 0xFFFF3B6B.toInt()
    const val SELECTED = 0xFFFFD23F.toInt()
    const val RIPPLE = 0x33000000

    /** Round text (Baloo 2) in three weights, and the comic headings (Bangers). */
    lateinit var BODY: Typeface; private set
    lateinit var BOLD: Typeface; private set
    lateinit var HEAVY: Typeface; private set
    lateinit var COMIC: Typeface; private set

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        fun baloo(weight: Int) = try {
            Typeface.Builder(context.assets, "fonts/Baloo2-Variable.ttf").setFontVariationSettings("'wght' $weight").build()
        } catch (_: Exception) {
            Typeface.create(Typeface.DEFAULT, weight, false)
        }
        BODY = baloo(500)
        BOLD = baloo(700)
        HEAVY = baloo(800)
        COMIC = try {
            Typeface.createFromAsset(context.assets, "fonts/Bangers-Regular.ttf")
        } catch (_: Exception) {
            HEAVY
        }
        loaded = true
    }
}

/** Loads the fonts and puts the comic page behind the whole window, status and navigation bar included. */
fun Activity.useComicPage() {
    Look.load(this)
    window.setBackgroundDrawable(Halftone(resources.displayMetrics.density))
}

fun Context.dpf(value: Float): Float = value * resources.displayMetrics.density

/**
 * A comic panel: a rounded shape with an inked border and a hard shadow to the bottom right.
 * The shadow lies inside the bounds, so views keep [shadow] free at their right and bottom.
 * With a [band] color, the top [bandHeight] dp are painted in it, like a label strip.
 */
class ComicBox(
    private val density: Float,
    var fill: Int,
    private val radius: Float,
    private val border: Float = 3f,
    private val shadow: Float = 4f,
    private val band: Int = 0,
    private val bandHeight: Float = 0f,
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = shadow * density
        val bw = border * density
        val r = min(radius * density, (b.height() - s) / 2f)
        rect.set(b.left + bw / 2, b.top + bw / 2, b.right - s - bw / 2, b.bottom - s - bw / 2)
        paint.style = Paint.Style.FILL
        if (s > 0) {
            paint.color = Look.LINE
            rect.offset(s, s)
            canvas.drawRoundRect(rect, r, r, paint)
            rect.offset(-s, -s)
        }
        if (Color.alpha(fill) > 0) {
            paint.color = fill
            canvas.drawRoundRect(rect, r, r, paint)
        }
        if (band != 0) {
            val h = bandHeight * density
            canvas.save()
            clip.reset()
            clip.addRoundRect(rect, r, r, Path.Direction.CW)
            canvas.clipPath(clip)
            paint.color = band
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + h, paint)
            paint.color = Look.LINE
            canvas.drawRect(rect.left, rect.top + h - bw / 2, rect.right, rect.top + h + bw / 2, paint)
            canvas.restore()
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = bw
        paint.color = Look.LINE
        canvas.drawRoundRect(rect, r, r, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

fun Context.comic(fill: Int = Look.CARD, radius: Float = 999f, shadow: Float = 4f, border: Float = 3f) =
    ComicBox(resources.displayMetrics.density, fill, radius, border, shadow)

/** The window background: the comic page with its fine halftone dots. */
class Halftone(private val density: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Look.LINE, 0.13f) }

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Look.BG)
        val step = 14 * density
        val r = 1.5f * density
        var y = bounds.top + step / 2
        while (y < bounds.bottom) {
            var x = bounds.left + step / 2
            while (x < bounds.right) {
                canvas.drawCircle(x, y, r, paint)
                x += step
            }
            y += step
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** A heading in the comic font. */
fun Context.heading(value: CharSequence, size: Float = 24f): TextView = TextView(this).apply {
    text = value
    textSize = size
    typeface = Look.COMIC
    letterSpacing = 0.03f
    setTextColor(Look.INK)
    includeFontPadding = false
}

/** A speech bubble with its little tail pointing left. */
class Bubble(context: Context) : TextView(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = context.comic(Look.CARD, 18f)
    private val tail = Path()

    init {
        textSize = 17f
        typeface = Look.BOLD
        setTextColor(Look.INK)
        gravity = Gravity.CENTER_VERTICAL
        minHeight = context.dp(50)
        setPadding(context.dp(30), context.dp(8), context.dp(18), context.dp(12))
        includeFontPadding = false
        // Baloo's lines are tall on their own; without this, two lines look like three.
        setLineSpacing(0f, 0.85f)
    }

    override fun onDraw(canvas: Canvas) {
        val t = context.dpf(16f)
        val s = context.dpf(4f)
        box.setBounds(t.toInt(), 0, width, height)
        box.draw(canvas)
        val cy = (height - s) / 2f
        val bw = context.dpf(3f)
        tail.reset()
        tail.moveTo(0f, cy)
        tail.lineTo(t + bw, cy - context.dpf(10f))
        tail.lineTo(t + bw, cy + context.dpf(10f))
        tail.close()
        paint.color = Look.LINE
        canvas.drawPath(tail, paint)
        tail.reset()
        tail.moveTo(context.dpf(7f), cy)
        tail.lineTo(t + bw * 1.6f, cy - context.dpf(6f))
        tail.lineTo(t + bw * 1.6f, cy + context.dpf(6f))
        tail.close()
        paint.color = Look.CARD
        canvas.drawPath(tail, paint)
        super.onDraw(canvas)
    }
}

/** The big title: coral comic letters with an inked outline and a hard shadow. */
class ComicTitle(context: Context, private val value: String, size: Float) : View(context) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = context.dpf(size)
        typeface = Look.COMIC
        letterSpacing = 0.03f
        strokeJoin = Paint.Join.ROUND
    }
    private val offset = context.dpf(if (size > 50) 5f else 3f)
    private var layout: StaticLayout? = null

    /** The text size in dp; changing it lays the title out again. */
    var size: Float = size
        set(value) {
            if (field == value) return
            field = value
            paint.textSize = context.dpf(value)
            requestLayout()
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val max = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE / 2 else MeasureSpec.getSize(widthMeasureSpec)
        val pad = (offset + context.dpf(4f)).toInt()
        val want = paint.measureText(value).toInt() + 1
        var w = minOf(want, max - pad).coerceAtLeast(1)
        fun build() = StaticLayout.Builder.obtain(value, 0, value.length, paint, w).setIncludePad(false).build()
        var l = build()
        // The measured width can come out a little short for StaticLayout, which then wraps the last letter: widen while there is room.
        val lines = if (want <= max - pad) 1 else Int.MAX_VALUE
        while (l.lineCount > lines && w < max - pad) {
            w = minOf(w + context.dp(4), max - pad)
            l = build()
        }
        layout = l
        setMeasuredDimension(w + pad, l.height + pad)
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout ?: return
        val inset = context.dpf(2f)
        canvas.save()
        canvas.translate(inset + offset, inset + offset)
        paint.style = Paint.Style.FILL_AND_STROKE
        paint.strokeWidth = context.dpf(3f)
        paint.color = Look.LINE
        l.draw(canvas)
        canvas.restore()
        canvas.save()
        canvas.translate(inset, inset)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = context.dpf(6f)
        l.draw(canvas)
        paint.style = Paint.Style.FILL
        paint.color = Look.MARK
        l.draw(canvas)
        canvas.restore()
    }
}
