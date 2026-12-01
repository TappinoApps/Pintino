package com.ortic.maliapp

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.concurrent.thread

/** The painting screen, used both for coloring a picture and for the empty canvas. */
class PaintActivity : Activity() {

    private lateinit var paintView: PaintView
    private val toolButtons = mutableMapOf<Tool, View>()
    private val swatches = mutableMapOf<Int, View>()
    private val sizeButtons = mutableMapOf<Float, View>()
    private val patternButtons = mutableMapOf<Pattern, PatternPreview>()

    /** The inside pen for pictures; on the empty canvas the plain pen, as the child draws its own lines. */
    private var defaultPen = Tool.INSIDE_PEN

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val picture = intent.getIntExtra(EXTRA_PICTURE, 0)
        paintView = PaintView(this).apply {
            pictureRes = picture
            elevation = dp(2).toFloat()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        root.addView(createToolbar())
        root.addView(paintView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            setMargins(dp(8), dp(4), dp(8), dp(4))
        })
        root.addView(createOptions())
        root.addView(createPalette())
        setContentView(root)

        defaultPen = if (picture != 0) Tool.INSIDE_PEN else Tool.PEN
        selectTool(defaultPen)
        selectSize(SIZES[1])
        selectPattern(Pattern.SOLID)
        selectColor(if (picture != 0) COLORS[4] else COLORS[0])
    }

    private fun createToolbar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        fun button(icon: Int, description: Int, onClick: () -> Unit): View =
            ImageView(this).apply {
                setImageResource(icon)
                setPadding(dp(3), dp(4), dp(3), dp(4))
                contentDescription = getString(description)
                setOnClickListener { onClick() }
                bar.addView(this, LinearLayout.LayoutParams(0, dp(64), 1f).apply {
                    marginStart = dp(2)
                    marginEnd = dp(2)
                })
            }

        toolButtons[Tool.INSIDE_PEN] = button(R.drawable.ic_pen_inside, R.string.tool_inside_pen) { selectTool(Tool.INSIDE_PEN) }
        toolButtons[Tool.PEN] = button(R.drawable.ic_pen, R.string.tool_pen) { selectTool(Tool.PEN) }
        toolButtons[Tool.FILL] = button(R.drawable.ic_fill, R.string.tool_fill) { selectTool(Tool.FILL) }
        toolButtons[Tool.ERASER] = button(R.drawable.ic_eraser, R.string.tool_eraser) { selectTool(Tool.ERASER) }
        bar.addView(View(this), LinearLayout.LayoutParams(dp(10), 1))
        button(R.drawable.ic_undo, R.string.action_undo) { paintView.undo() }.plainBackground()
        button(R.drawable.ic_clear, R.string.action_clear) { paintView.clear() }.plainBackground()
        button(R.drawable.ic_save, R.string.action_save) { save() }.plainBackground()
        return bar
    }

    private fun View.plainBackground() {
        background = roundedBackground(Color.TRANSPARENT, 14)
    }

    /** Pen sizes and patterns in one row. */
    private fun createOptions(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        fun cellParams() = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        }

        SIZES.forEachIndexed { i, size ->
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xFF37474F.toInt())
                }
            }
            val diameter = dp(6 + i * 7)
            sizeButtons[size] = FrameLayout(this).apply {
                contentDescription = getString(SIZE_NAMES[i])
                setOnClickListener { selectSize(size) }
                addView(dot, FrameLayout.LayoutParams(diameter, diameter, Gravity.CENTER))
                row.addView(this, cellParams())
            }
        }
        row.addView(View(this), LinearLayout.LayoutParams(dp(10), 1))
        for (pattern in Pattern.entries) {
            patternButtons[pattern] = PatternPreview(this, pattern).apply {
                contentDescription = getString(PATTERN_NAMES.getValue(pattern))
                setOnClickListener { selectPattern(pattern) }
                row.addView(this, cellParams())
            }
        }

        return FrameLayout(this).apply {
            val rowWidth = cappedRowWidth(SIZES.size + Pattern.entries.size)
            addView(row, FrameLayout.LayoutParams(rowWidth, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        }
    }

    /** On tablets the buttons of a row would drift far apart, so the row gets a fixed width there. */
    private fun cappedRowWidth(items: Int): Int =
        if (resources.configuration.smallestScreenWidthDp >= items * 60) dp(items * 60) else LinearLayout.LayoutParams.MATCH_PARENT

    /** Two rows of color swatches; all colors are visible at once, no scrolling needed. */
    private fun createPalette(): View {
        val palette = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(6))
        }
        val perRow = COLORS.size / 2
        val rowWidth = cappedRowWidth(perRow)
        COLORS.toList().chunked(perRow).forEach { rowColors ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (color in rowColors) {
                val swatch = View(this).apply {
                    contentDescription = String.format("#%06X", color and 0xFFFFFF)
                }
                swatches[color] = swatch
                val cell = FrameLayout(this).apply {
                    setOnClickListener { selectColor(color) }
                    addView(swatch, FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER))
                }
                row.addView(cell, LinearLayout.LayoutParams(0, dp(50), 1f))
            }
            palette.addView(row, LinearLayout.LayoutParams(rowWidth, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            })
        }
        return palette
    }

    private fun selectTool(tool: Tool) {
        paintView.tool = tool
        for ((t, button) in toolButtons) button.highlight(t == tool)
    }

    private fun selectSize(size: Float) {
        paintView.thickness = size
        for ((s, button) in sizeButtons) button.highlight(s == size)
    }

    private fun selectPattern(pattern: Pattern) {
        paintView.pattern = pattern
        for ((p, button) in patternButtons) button.highlight(p == pattern)
        // The eraser has no pattern, so picking one means the user wants to paint again.
        if (paintView.tool == Tool.ERASER) selectTool(defaultPen)
    }

    private fun View.highlight(selected: Boolean) {
        background = if (selected) {
            GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(dp(3), 0xFFFB8C00.toInt())
                cornerRadius = dp(14).toFloat()
            }
        } else {
            roundedBackground(Color.TRANSPARENT, 14)
        }
    }

    private fun selectColor(color: Int) {
        paintView.color = color
        for ((c, swatch) in swatches) {
            val selected = c == color
            swatch.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(c)
                if (selected) setStroke(dp(4), 0xFF4E342E.toInt()) else setStroke(dp(1), 0xFFA1887F.toInt())
            }
            swatch.scaleX = if (selected) 1.25f else 1f
            swatch.scaleY = swatch.scaleX
        }
        for (button in patternButtons.values) button.color = color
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

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        renderer.pattern = pattern
        // White would vanish on the white button, so it is shown as light grey.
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
