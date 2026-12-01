package com.ortic.maliapp

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/** The painting screen, used both for coloring a picture and for the empty canvas. */
class PaintActivity : Activity() {

    private lateinit var paintView: PaintView
    private lateinit var titleView: TextView
    private val toolButtons = mutableMapOf<Tool, GlowButton>()
    private lateinit var palette: PaletteView
    private val sizeButtons = mutableMapOf<Float, GlowButton>()
    private val patternButtons = mutableMapOf<Pattern, GlowButton>()
    private val patternPreviews = mutableListOf<PatternPreview>()

    /** The inside pen for pictures; on the empty canvas the plain pen, as the child draws its own lines. */
    private var defaultPen = Tool.INSIDE_PEN

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useStarrySky()

        val picture = intent.getIntExtra(EXTRA_PICTURE, 0)
        paintView = PaintView(this).apply { pictureRes = picture }

        // Top to bottom: actions, colors, the board, sizes and patterns, and the floating tool dock.
        val column = MaxWidthColumn(this, dp(820)).apply {
            noClipping()
            setPadding(0, dp(6), 0, dp(12))
        }
        column.addView(createTopBar(if (picture != 0) R.string.color_pictures else R.string.free_paint))
        column.addView(createPalette(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(72)))
        column.addView(Stage(this, paintView), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        column.addView(createOptions(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
            bottomMargin = dp(12)
        })
        column.addView(createToolDock(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })

        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            noClipping()
            setPadding(dp(16), 0, dp(16), 0)
            addView(column, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL,
            ))
        })
        updateTitle()

        defaultPen = if (picture != 0) Tool.INSIDE_PEN else Tool.PEN
        selectTool(defaultPen)
        selectSize(SIZES[1])
        selectPattern(Pattern.SOLID)
        selectColor(if (picture != 0) COLORS[4] else COLORS[0])
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateTitle()
    }

    /** The title only shows where there is room for it next to the buttons. */
    private fun updateTitle() {
        titleView.visibility = if (resources.configuration.screenWidthDp >= 520) View.VISIBLE else View.INVISIBLE
    }

    private fun createTopBar(titleText: Int): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun button(icon: Int, description: Int, onClick: () -> Unit) {
            bar.addView(ImageView(this).apply {
                setImageResource(icon)
                val pad = dp(6)
                setPadding(pad, pad, pad, pad)
                background = ripple(oval(Color.WHITE))
                contentDescription = getString(description)
                setOnClickListener { onClick() }
            }, LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginStart = dp(2) })
        }

        button(R.drawable.ic_home, R.string.action_home) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        titleView = TextView(this).apply {
            setText(titleText)
            textSize = 21f
            typeface = Sky.HEAVY
            setTextColor(Sky.INK)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), 0)
        }
        bar.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        button(R.drawable.ic_undo, R.string.action_undo) { paintView.undo() }
        button(R.drawable.ic_clear, R.string.action_clear) { paintView.clear() }
        button(R.drawable.ic_save, R.string.action_save) { save() }
        return bar
    }

    /** One row of glowing swatches; it scrolls sideways where the screen is too narrow for all of them. */
    private fun createPalette(): View {
        palette = PaletteView(this, COLORS) { selectColor(it) }.apply {
            setPadding(dp(10), 0, dp(10), 0)
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
            addView(palette, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
    }

    /** Pen sizes and patterns in one row; the buttons shrink a little on narrow phones. */
    private fun createOptions(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            noClipping()
        }
        fun add(button: GlowButton) = row.addView(button, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(3)
            marginEnd = dp(3)
        })

        SIZES.forEachIndexed { i, size ->
            val dot = View(this).apply { background = oval(Sky.INK) }
            val button = GlowButton(this, dot, DOT_RATIOS[i], fill = Sky.SURFACE, maxSize = dp(46)).apply {
                contentDescription = getString(SIZE_NAMES[i])
                setOnClickListener { selectSize(size) }
            }
            sizeButtons[size] = button
            add(button)
        }
        row.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        for (pattern in Pattern.entries) {
            val preview = PatternPreview(this, pattern)
            patternPreviews += preview
            val button = GlowButton(this, preview, 0.8f, cornerRadius = dp(12).toFloat(), maxSize = dp(46)).apply {
                contentDescription = getString(PATTERN_NAMES.getValue(pattern))
                setOnClickListener { selectPattern(pattern) }
            }
            patternButtons[pattern] = button
            add(button)
        }
        return row
    }

    /** The drawing tools in a floating pill at the bottom. */
    private fun createToolDock(): View {
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pill(Sky.SURFACE)
            elevation = dp(10).toFloat()
            noClipping()
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        fun tool(tool: Tool, icon: Int, description: Int) {
            val image = ImageView(this).apply { setImageResource(icon) }
            val button = GlowButton(this, image, 0.72f).apply {
                contentDescription = getString(description)
                setOnClickListener { selectTool(tool) }
            }
            toolButtons[tool] = button
            dock.addView(button, LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        tool(Tool.INSIDE_PEN, R.drawable.ic_pen_inside, R.string.tool_inside_pen)
        tool(Tool.PEN, R.drawable.ic_pen, R.string.tool_pen)
        tool(Tool.FILL, R.drawable.ic_fill, R.string.tool_fill)
        tool(Tool.ERASER, R.drawable.ic_eraser, R.string.tool_eraser)
        return dock
    }

    private fun selectTool(tool: Tool) {
        paintView.tool = tool
        for ((t, button) in toolButtons) button.on = t == tool
    }

    private fun selectSize(size: Float) {
        paintView.thickness = size
        for ((s, button) in sizeButtons) button.on = s == size
    }

    private fun selectPattern(pattern: Pattern) {
        paintView.pattern = pattern
        for ((p, button) in patternButtons) button.on = p == pattern
        // The eraser has no pattern, so picking one means the user wants to paint again.
        if (paintView.tool == Tool.ERASER) selectTool(defaultPen)
    }

    private fun selectColor(color: Int) {
        paintView.color = color
        palette.selected = color
        for (preview in patternPreviews) preview.color = color
        // The eraser has no color, so picking one means the user wants to paint again.
        if (paintView.tool == Tool.ERASER) selectTool(defaultPen)
    }

    /** Stores the picture as PNG in the device gallery (Pictures/Maliapp). */
    private fun save() {
        val bitmap = paintView.export() ?: return
        thread {
            val saved = try {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "maliapp_${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Maliapp")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                true
            } catch (e: Exception) {
                false
            }
            bitmap.recycle()
            runOnUiThread {
                Toast.makeText(this, if (saved) R.string.saved else R.string.save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        const val EXTRA_PICTURE = "picture"

        /** Pen widths in hundredths of the canvas: thin, medium, thick. */
        private val SIZES = floatArrayOf(1.3f, 3f, 6f)
        /** Dot diameter on the size buttons, relative to the button. */
        private val DOT_RATIOS = floatArrayOf(8f / 46f, 15f / 46f, 24f / 46f)
        private val SIZE_NAMES = intArrayOf(R.string.size_thin, R.string.size_medium, R.string.size_thick)

        private val PATTERN_NAMES = mapOf(
            Pattern.SOLID to R.string.pattern_solid,
            Pattern.RAINBOW to R.string.pattern_rainbow,
            Pattern.DOTS to R.string.pattern_dots,
            Pattern.STARS to R.string.pattern_stars,
            Pattern.HEARTS to R.string.pattern_hearts,
        )

        private val COLORS = intArrayOf(
            0xFF000000.toInt(), // black
            0xFF9E9E9E.toInt(), // grey
            0xFFFFFFFF.toInt(), // white
            0xFF795548.toInt(), // brown
            0xFFE53935.toInt(), // red
            0xFFFB8C00.toInt(), // orange
            0xFFFDD835.toInt(), // yellow
            0xFFFFCCBC.toInt(), // peach
            0xFF9CCC65.toInt(), // light green
            0xFF2E7D32.toInt(), // dark green
            0xFF26C6DA.toInt(), // turquoise
            0xFF81D4FA.toInt(), // light blue
            0xFF1E88E5.toInt(), // blue
            0xFF3949AB.toInt(), // indigo
            0xFF8E24AA.toInt(), // purple
            0xFFF06292.toInt(), // pink
        )
    }
}

/** A short wavy stroke showing what a pattern looks like in the current color. */
class PatternPreview(context: Context, private val pattern: Pattern) : View(context) {

    var color = Color.BLACK
        set(value) {
            field = value
            invalidate()
        }

    private val renderer = StrokeRenderer()
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        // A little piece of paper, so every color shows the way it will look on the board.
        val radius = h * 0.22f
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, cardPaint)
        renderer.pattern = pattern
        // White would vanish on the white card, so it is shown as light grey.
        renderer.color = if (color == Color.WHITE) 0xFFCFD8DC.toInt() else color
        renderer.width = h * 0.15f
        renderer.rainbowLength = w * 0.7f

        val left = w * 0.22f
        val right = w * 0.78f
        val amplitude = h * 0.12f
        fun yAt(x: Float) = h / 2f - amplitude * kotlin.math.sin((x - left) / (right - left) * 2f * Math.PI).toFloat()
        renderer.begin(left, yAt(left))
        var x = left
        while (x < right) {
            x = minOf(right, x + 2f)
            renderer.lineTo(canvas, x, yAt(x))
        }
        renderer.end(canvas)
    }
}
