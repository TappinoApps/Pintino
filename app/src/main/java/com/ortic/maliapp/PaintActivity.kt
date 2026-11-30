package com.ortic.maliapp

import android.app.Activity
import android.content.ContentValues
import android.graphics.Bitmap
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
        root.addView(createPalette())
        setContentView(root)

        // Filling areas is the natural start for a coloring picture, a pen for an empty canvas.
        selectTool(if (picture != 0) Tool.FILL else Tool.PEN)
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

        toolButtons[Tool.PEN] = button(R.drawable.ic_pen, R.string.tool_pen) { selectTool(Tool.PEN) }
        toolButtons[Tool.MARKER] = button(R.drawable.ic_marker, R.string.tool_marker) { selectTool(Tool.MARKER) }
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

    /** Two rows of color swatches; all colors are visible at once, no scrolling needed. */
    private fun createPalette(): View {
        val palette = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(6))
        }
        val perRow = COLORS.size / 2
        // On tablets the swatches would drift far apart, so the rows get a fixed width there.
        val rowWidth = if (resources.configuration.smallestScreenWidthDp >= perRow * 60) {
            dp(perRow * 60)
        } else {
            LinearLayout.LayoutParams.MATCH_PARENT
        }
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
        for ((t, button) in toolButtons) {
            button.background = if (t == tool) {
                GradientDrawable().apply {
                    setColor(Color.WHITE)
                    setStroke(dp(3), 0xFFFB8C00.toInt())
                    cornerRadius = dp(14).toFloat()
                }
            } else {
                roundedBackground(Color.TRANSPARENT, 14)
            }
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
        // The eraser has no color, so picking one means the user wants to paint again.
        if (paintView.tool == Tool.ERASER) selectTool(Tool.PEN)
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
