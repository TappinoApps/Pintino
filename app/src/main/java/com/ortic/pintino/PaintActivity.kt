package com.ortic.pintino

import android.app.Activity
import android.app.Dialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread
import kotlin.math.min
import kotlin.math.roundToInt

/** The painting screen, used for coloring a picture, for the empty canvas and for mirror painting. */
class PaintActivity : Activity() {

    private lateinit var paintView: PaintView
    private lateinit var titleView: TextView
    private val toolButtons = mutableMapOf<Tool, GlowButton>()
    private lateinit var palette: PaletteView
    private lateinit var wallpaperButton: GlowButton
    private lateinit var wallpaperPreview: WallpaperPreview
    private lateinit var stampPreview: StampPreview

    /** Until a stamp was picked, the stamp tool opens the stamps to choose from. */
    private var stampPicked = false
    private val sizeButtons = mutableListOf<GlowButton>()
    private val sizeIcons = mutableListOf<SizeIcon>()
    private val mirrorButtons = mutableMapOf<Int, GlowButton>()

    /** Mirror painting on an empty canvas: every stroke is mirrored, and the dock offers two or four corners. */
    private var mirror = false

    /** The inside pen for pictures; on the empty canvas the plain pen, as the child draws its own lines. */
    private var defaultPen = Tool.INSIDE_PEN

    /** Color by number: the index of the picture in [NUMBER_PICTURES], or -1. */
    private var numbersIndex = -1

    /** After a color-by-number picture is finished: a moment to admire it, then the pictures to color next. */
    private val showWhatNext = Runnable { if (!isFinishing && !isDestroyed) showWhatNext() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useComicPage()

        val picture = intent.getIntExtra(EXTRA_PICTURE, 0)
        val dots = DOT_PUZZLES.getOrNull(intent.getIntExtra(EXTRA_DOTS, -1))
        val numbers = NUMBER_PICTURES.getOrNull(intent.getIntExtra(EXTRA_NUMBERS, -1))
        if (numbers != null) numbersIndex = intent.getIntExtra(EXTRA_NUMBERS, -1)
        mirror = intent.getBooleanExtra(EXTRA_MIRROR, false) && picture == 0 && dots == null && numbers == null
        paintView = PaintView(this).apply {
            pictureRes = picture
            extraOutline = dots?.path()
            numberAreas = numbers?.areas.orEmpty()
            onAllNumbersDone = ::numbersDone
        }
        val title = when {
            numbers != null -> R.string.color_by_number
            dots != null -> R.string.connect_dots
            picture != 0 -> R.string.color_pictures
            mirror -> R.string.mirror_paint
            else -> R.string.free_paint
        }

        // Top to bottom: actions, colors with wallpapers, the board, sizes, and the floating tool dock.
        val column = MaxWidthColumn(this, dp(820)).apply {
            noClipping()
            setPadding(0, dp(6), 0, dp(12))
        }
        // Color by number has only its numbered colors and the fill bucket, so there are no sizes or tools to show.
        column.addView(createTopBar(title))
        column.addView(createPaints(numbers))
        column.addView(Stage(this, paintView) { paintView.canvasAspect }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val sizes = createSizes()
        val dock = createToolDock()
        if (numbers == null) {
            column.addView(sizes, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
                bottomMargin = dp(12)
            })
            // On narrow phones (e.g. mirror painting with its extra buttons) the dock scrolls sideways.
            // The scroller has room around the pill for its shadow and the glow of the selected tool;
            // negative margins keep that room from changing the layout.
            val room = dp(16)
            val dockScroller = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                isHorizontalFadingEdgeEnabled = true
                setFadingEdgeLength(dp(24))
                overScrollMode = View.OVER_SCROLL_NEVER
                setPadding(room, room, room, room)
                clipToPadding = false
                addView(dock, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            }
            column.addView(dockScroller, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setMargins(-room, -room, -room, -room)
            })
        }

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
        selectTool(if (numbers != null) Tool.FILL else defaultPen)
        selectSize(1)
        if (mirror) selectMirror(2)
        selectColor(numbers?.colors?.first() ?: if (picture != 0) COLORS[0] else Color.BLACK)
    }

    override fun onDestroy() {
        paintView.removeCallbacks(showWhatNext)
        super.onDestroy()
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
            bar.addView(roundButton(icon, description, tinted = false, onClick = onClick), LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginStart = dp(6) })
        }

        button(R.drawable.ic_home, R.string.action_home) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        titleView = heading(getString(titleText), 26f).apply {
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

    /**
     * The basic colors with a swatch for more colors, and right next to them the wallpaper button.
     * Where the screen is too narrow, the colors scroll sideways and the wallpaper button stays visible.
     */
    private fun createPaints(numbers: NumberPicture?): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            noClipping()
        }
        palette = if (numbers != null) {
            PaletteView(this, numbers.colors, numbered = true, onPick = ::selectColor)
        } else {
            PaletteView(this, COLORS, onMore = ::showMoreColors, onPick = ::selectColor)
        }
        palette.apply {
            setPadding(dp(10), 0, dp(10), 0)
            contentDescription = getString(R.string.more_colors)
        }
        val scroller = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(24))
            overScrollMode = View.OVER_SCROLL_NEVER
            isFillViewport = true
            addView(palette, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        // The row lets the buttons glow beyond their bounds, but the scrolled swatches must stay in their own space.
        if (numbers != null) {
            row.addView(FrameLayout(this).apply { addView(scroller) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            row.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(72))
        } else {
            // As wide as the colors need and no wider than the screen: the row sits in the middle and the colors give way.
            val wrap = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT)
            row.addView(FrameLayout(this).apply { addView(scroller, wrap) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            row.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(72)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }

        wallpaperPreview = WallpaperPreview(this)
        wallpaperButton = GlowButton(this, wallpaperPreview, 0.74f, fill = Look.CARD, cornerRadius = dp(16).toFloat()).apply {
            contentDescription = getString(R.string.wallpapers)
            setOnClickListener { showWallpapers() }
        }
        if (numbers == null) row.addView(wallpaperButton, LinearLayout.LayoutParams(dp(58), dp(58)))
        return row
    }

    /** Thin, medium and thick, or small, medium and large stamps while stamping. */
    private fun createSizes(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            noClipping()
        }
        for (level in 0..2) {
            val icon = SizeIcon(this, level)
            val button = GlowButton(this, icon, 0.8f, fill = Look.CARD).apply {
                setOnClickListener { selectSize(level) }
            }
            sizeIcons += icon
            sizeButtons += button
            row.addView(button, LinearLayout.LayoutParams(dp(50), dp(50)).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            })
        }
        return row
    }

    /** The drawing tools in a floating pill at the bottom. */
    private fun createToolDock(): View {
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = comic(Look.CARD, 999f)
            noClipping()
            setPadding(dp(10), dp(6), dp(10) + dp(SHADOW_DP), dp(6) + dp(SHADOW_DP))
        }
        fun tool(tool: Tool, content: View, description: Int, onClick: () -> Unit = { selectTool(tool) }) {
            val button = GlowButton(this, content, 0.72f).apply {
                contentDescription = getString(description)
                setOnClickListener { onClick() }
            }
            toolButtons[tool] = button
            dock.addView(button, LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        fun icon(res: Int) = ImageView(this).apply { setImageResource(res) }
        tool(Tool.INSIDE_PEN, icon(R.drawable.ic_pen_inside), R.string.tool_inside_pen)
        tool(Tool.PEN, icon(R.drawable.ic_pen), R.string.tool_pen)
        tool(Tool.FILL, icon(R.drawable.ic_fill), R.string.tool_fill)
        // The stamp tool shows the current stamp; tapping it again opens the other stamps.
        stampPreview = StampPreview(this)
        tool(Tool.STAMP, stampPreview, R.string.stamps) {
            if (stampPicked && paintView.tool != Tool.STAMP) selectTool(Tool.STAMP) else showStamps()
        }
        tool(Tool.ERASER, icon(R.drawable.ic_eraser), R.string.tool_eraser)
        if (!mirror) return dock

        dock.addView(View(this).apply { setBackgroundColor(withAlpha(Look.LINE, 0.25f)) }, LinearLayout.LayoutParams(dp(2), dp(32)).apply {
            marginStart = dp(6)
            marginEnd = dp(6)
        })
        if (mirror) {
            // Mirror painting: left and right, or into all four corners.
            for (mode in intArrayOf(2, 4)) {
                val button = GlowButton(this, MirrorIcon(this).apply { this.mode = mode }, 0.72f).apply {
                    contentDescription = getString(if (mode == 2) R.string.mirror_two else R.string.mirror_four)
                    setOnClickListener { selectMirror(mode) }
                }
                mirrorButtons[mode] = button
                dock.addView(button, LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                    marginStart = dp(2)
                    marginEnd = dp(2)
                })
            }
        }
        return dock
    }

    private fun selectMirror(mode: Int) {
        paintView.mirror = mode
        for ((m, button) in mirrorButtons) button.on = m == mode
    }

    private fun selectTool(tool: Tool) {
        paintView.tool = tool
        for ((t, button) in toolButtons) button.on = t == tool
        for (icon in sizeIcons) icon.stamp = if (tool == Tool.STAMP) paintView.stamp else null
        val names = if (tool == Tool.STAMP) STAMP_SIZE_NAMES else PEN_SIZE_NAMES
        sizeButtons.forEachIndexed { i, button ->
            button.contentDescription = getString(names[i])
            // The fill bucket has no size.
            button.alpha = if (tool == Tool.FILL) 0.35f else 1f
        }
    }

    private fun selectSize(level: Int) {
        paintView.sizeLevel = level
        sizeButtons.forEachIndexed { i, button -> button.on = i == level }
    }

    private fun selectColor(color: Int) {
        paintView.color = color
        paintView.wallpaper = null
        palette.selected = color
        wallpaperButton.on = false
        stampPreview.paint(color, null)
        // The eraser has no color, so picking one means the user wants to paint again.
        if (paintView.tool == Tool.ERASER) selectTool(defaultPen)
    }

    private fun selectWallpaper(wallpaper: Wallpaper) {
        paintView.wallpaper = wallpaper
        palette.selected = null
        wallpaperPreview.wallpaper = wallpaper
        wallpaperButton.on = true
        stampPreview.paint(paintView.color, wallpaper)
        if (paintView.tool == Tool.ERASER) selectTool(defaultPen)
    }

    private fun selectStamp(stamp: Stamp) {
        paintView.stamp = stamp
        stampPreview.stamp = stamp
        stampPicked = true
        selectTool(Tool.STAMP)
    }

    private fun showMoreColors() {
        showMenu(R.string.more_colors, maxWidth = dp(560)) { dialog ->
            PaletteView(this, MORE_COLORS, columns = 10) { color ->
                if (color !in COLORS) palette.custom = color
                selectColor(color)
                dialog.dismiss()
            }.apply { selected = paintView.color.takeIf { paintView.wallpaper == null } }
        }
    }

    private fun showWallpapers() {
        showMenu(R.string.wallpapers, maxWidth = dp(420)) { dialog ->
            choiceGrid(Wallpaper.entries, columns = 3) { wallpaper ->
                GlowButton(this, WallpaperPreview(this).apply { this.wallpaper = wallpaper }, 0.82f, cornerRadius = dp(20).toFloat()).apply {
                    on = paintView.wallpaper == wallpaper
                    contentDescription = getString(wallpaper.title)
                    setOnClickListener {
                        selectWallpaper(wallpaper)
                        dialog.dismiss()
                    }
                }
            }
        }
    }

    private fun showStamps() {
        showMenu(R.string.stamps, maxWidth = dp(440)) { dialog ->
            choiceGrid(Stamp.entries, columns = 4) { stamp ->
                val preview = StampPreview(this).apply {
                    this.stamp = stamp
                    paint(paintView.color, paintView.wallpaper)
                }
                GlowButton(this, preview, 0.82f, cornerRadius = dp(20).toFloat()).apply {
                    on = paintView.tool == Tool.STAMP && paintView.stamp == stamp
                    contentDescription = getString(stamp.title)
                    setOnClickListener {
                        selectStamp(stamp)
                        dialog.dismiss()
                    }
                }
            }
        }
    }

    /** A small floating card with a title; tapping beside it or going back closes it. */
    private fun showMenu(title: Int, maxWidth: Int, content: (Dialog) -> View) {
        val dialog = Dialog(this).apply { requestWindowFeature(Window.FEATURE_NO_TITLE) }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = comic(Look.CARD, 28f)
            noClipping()
            setPadding(dp(14), dp(14), dp(14) + dp(SHADOW_DP), dp(16) + dp(SHADOW_DP))
        }
        card.addView(heading(getString(title), 26f).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        })
        card.addView(content(dialog), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        dialog.setContentView(card)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(min(resources.displayMetrics.widthPixels - dp(24), maxWidth), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun <T> choiceGrid(items: List<T>, columns: Int, cell: (T) -> View): View {
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            noClipping()
        }
        items.chunked(columns).forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                noClipping()
            }
            for (i in 0 until columns) {
                row.addView(rowItems.getOrNull(i)?.let(cell) ?: View(this), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            grid.addView(row)
        }
        return grid
    }

    /** The last numbered area is filled: the picture is kept in the gallery, and after the sparkles the next pictures are offered. */
    private fun numbersDone() {
        if (numbersIndex < 0) return
        NumberProgress.markNumbersDone(this, numbersIndex)
        save()
        paintView.removeCallbacks(showWhatNext)
        paintView.postDelayed(showWhatNext, WHAT_NEXT_DELAY)
    }

    /** Big cards with other pictures to color; tapping beside them or "keep painting" stays on this one. */
    private fun showWhatNext() {
        showMenu(R.string.what_next, maxWidth = dp(560)) { dialog ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                noClipping()
            }
            val done = NumberProgress.numbersDone(this)
            column.addView(choiceGrid(NumberProgress.nextNumberPictures(this, numbersIndex), columns = 3) { index ->
                FrameLayout(this).apply {
                    background = roundedBackground(Look.CARD, 20)
                    setPadding(0, 0, dp(SHADOW_DP), dp(SHADOW_DP))
                    contentDescription = getString(R.string.color_by_number)
                    addView(SquareImageView(context).apply {
                        setImageDrawable(NumberPreview(context, NUMBER_PICTURES[index]))
                        val pad = dp(10)
                        setPadding(pad, pad, pad, pad)
                    })
                    if (index in done) addView(FinishedStar(context), FrameLayout.LayoutParams(dp(28), dp(28), Gravity.TOP or Gravity.END).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    })
                    setOnClickListener {
                        dialog.dismiss()
                        startActivity(
                            Intent(this@PaintActivity, PaintActivity::class.java)
                                .putExtra(EXTRA_PICTURE, NUMBER_PICTURES[index].picture)
                                .putExtra(EXTRA_NUMBERS, index),
                        )
                        @Suppress("DEPRECATION")
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                        finish()
                    }
                }
            })
            column.addView(TextView(this).apply {
                setText(R.string.keep_painting)
                textSize = 17f
                typeface = Look.BOLD
                setTextColor(Look.INK)
                gravity = Gravity.CENTER_VERTICAL
                setCompoundDrawablesRelative(getDrawable(R.drawable.ic_fill)!!.apply { setBounds(0, 0, dp(34), dp(34)) }, null, null, null)
                compoundDrawablePadding = dp(8)
                background = roundedBackground(Look.SELECTED, 999)
                setPadding(dp(14), dp(6), dp(20) + dp(SHADOW_DP), dp(6) + dp(SHADOW_DP))
                setOnClickListener { dialog.dismiss() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(56)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(14)
            })
            column
        }
    }

    /** Stores the picture as PNG in the device gallery (Pictures/Pintino). */
    private fun save() {
        val bitmap = paintView.export() ?: return
        thread {
            val saved = try {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "pintino_${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Pintino")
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

        /** Index into [DOT_PUZZLES]: the picture is a finished connect-the-dots picture, its line is added to the outline. */
        const val EXTRA_DOTS = "dots"

        /** Index into [NUMBER_PICTURES]: color by number. */
        const val EXTRA_NUMBERS = "numbers"

        /** Mirror painting on an empty canvas. */
        const val EXTRA_MIRROR = "mirror"

        private const val WHAT_NEXT_DELAY = 2600L

        private val PEN_SIZE_NAMES = intArrayOf(R.string.size_thin, R.string.size_medium, R.string.size_thick)
        private val STAMP_SIZE_NAMES = intArrayOf(R.string.size_small, R.string.size_medium, R.string.size_large)

        /** The basic colors above the board. */
        private val COLORS = intArrayOf(
            0xFFE53935.toInt(), // red
            0xFFFB8C00.toInt(), // orange
            0xFFFDD835.toInt(), // yellow
            0xFF8BC34A.toInt(), // light green
            0xFF2E7D32.toInt(), // dark green
            0xFF4FC3F7.toInt(), // light blue
            0xFF1E4DB7.toInt(), // dark blue
            0xFF8E24AA.toInt(), // purple
            0xFF000000.toInt(), // black
            0xFFFFFFFF.toInt(), // white
        )

        /** More colors: ten color families from light to dark, skin and brown tones, and greys. */
        private val MORE_COLORS = longArrayOf(
            // red, pink, purple, indigo, blue, cyan, green, lime, yellow, orange
            0xFFFFCDD2, 0xFFF8BBD0, 0xFFE1BEE7, 0xFFC5CAE9, 0xFFBBDEFB, 0xFFB2EBF2, 0xFFC8E6C9, 0xFFF0F4C3, 0xFFFFF9C4, 0xFFFFE0B2,
            0xFFE57373, 0xFFF06292, 0xFFBA68C8, 0xFF7986CB, 0xFF64B5F6, 0xFF4DD0E1, 0xFF81C784, 0xFFDCE775, 0xFFFFF176, 0xFFFFB74D,
            0xFFF44336, 0xFFE91E63, 0xFF9C27B0, 0xFF3F51B5, 0xFF2196F3, 0xFF00BCD4, 0xFF4CAF50, 0xFFCDDC39, 0xFFFFEB3B, 0xFFFF9800,
            0xFFD32F2F, 0xFFC2185B, 0xFF7B1FA2, 0xFF303F9F, 0xFF1976D2, 0xFF0097A7, 0xFF388E3C, 0xFFAFB42B, 0xFFFBC02D, 0xFFF57C00,
            0xFFB71C1C, 0xFF880E4F, 0xFF4A148C, 0xFF1A237E, 0xFF0D47A1, 0xFF006064, 0xFF1B5E20, 0xFF827717, 0xFFF57F17, 0xFFE65100,
            // skin tones and browns
            0xFFFFE5D0, 0xFFFAD0B0, 0xFFF1B98C, 0xFFDDA06E, 0xFFC08250, 0xFFA0663A, 0xFF7E4A2A, 0xFF5D3420, 0xFF795548, 0xFF4E342E,
            // greys from white to black
            0xFFFFFFFF, 0xFFF5F5F5, 0xFFE0E0E0, 0xFFBDBDBD, 0xFF9E9E9E, 0xFF757575, 0xFF616161, 0xFF424242, 0xFF212121, 0xFF000000,
        ).map { it.toInt() }.toIntArray()
    }
}

/** A rounded square showing a piece of a wallpaper. */
class WallpaperPreview(context: Context) : View(context) {

    var wallpaper = Wallpaper.RAINBOW
        set(value) {
            field = value
            shader = null
            invalidate()
        }

    private var shader: Shader? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        shader = null
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0) return
        val s = shader ?: BitmapShader(wallpaper.tile((width * 0.9f).roundToInt().coerceAtLeast(8)), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        shader = s
        paint.shader = s
        val radius = width * 0.24f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
    }
}

/** A stamp on a little piece of paper, in the color or wallpaper it will be stamped with. */
class StampPreview(context: Context) : View(context) {

    var stamp = Stamp.STAR
        set(value) {
            field = value
            invalidate()
        }

    private var color = Color.BLACK
    private var wallpaper: Wallpaper? = null
    private var shader: Shader? = null
    private val renderer = StrokeRenderer()
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    fun paint(color: Int, wallpaper: Wallpaper?) {
        this.color = color
        if (wallpaper != this.wallpaper) shader = null
        this.wallpaper = wallpaper
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        shader = null
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        if (w == 0f) return
        val radius = w * 0.24f
        canvas.drawRoundRect(0f, 0f, w, height.toFloat(), radius, radius, cardPaint)
        // White would vanish on the white card, so it is shown as light grey.
        renderer.color = if (color == Color.WHITE) 0xFFCFD8DC.toInt() else color
        renderer.shader = wallpaper?.let { wp ->
            shader ?: BitmapShader(wp.tile((w * 0.6f).roundToInt().coerceAtLeast(8)), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                .also { shader = it }
        }
        renderer.stamp(canvas, stamp.shape, w / 2f, height / 2f, w * 0.36f)
    }
}

/** A dot in the size of a pen, or the current stamp in the size it will be stamped. */
class SizeIcon(context: Context, private val level: Int) : View(context) {

    var stamp: Stamp? = null
        set(value) {
            field = value
            invalidate()
        }

    private val renderer = StrokeRenderer().apply { color = Look.INK }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.INK }

    override fun onDraw(canvas: Canvas) {
        val size = min(width, height).toFloat()
        val shape = stamp
        if (shape == null) {
            canvas.drawCircle(width / 2f, height / 2f, size * DOTS[level] / 2f, paint)
        } else {
            renderer.stamp(canvas, shape.shape, width / 2f, height / 2f, size * STAMPS[level] / 2f)
        }
    }

    private companion object {
        val DOTS = floatArrayOf(0.2f, 0.38f, 0.6f)
        val STAMPS = floatArrayOf(0.42f, 0.66f, 0.95f)
    }
}

/**
 * A mirror painting choice: two fish facing each other across a dashed line, or four
 * around a dashed cross when every stroke is mirrored into all four corners.
 */
class MirrorIcon(context: Context) : View(context) {

    var mode = 0
        set(value) {
            field = value
            invalidate()
        }

    private val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Look.INK
    }
    private val blob = Paint(Paint.ANTI_ALIAS_FLAG)
    private val renderer = StrokeRenderer()

    override fun onDraw(canvas: Canvas) {
        val s = min(width, height).toFloat()
        if (s == 0f) return
        val cx = width / 2f
        val cy = height / 2f
        axis.strokeWidth = s * 0.06f
        axis.pathEffect = DashPathEffect(floatArrayOf(s * 0.09f, s * 0.09f), 0f)
        canvas.drawLine(cx, cy - s * 0.46f, cx, cy + s * 0.46f, axis)
        val four = mode == 4
        if (four) canvas.drawLine(cx - s * 0.46f, cy, cx + s * 0.46f, cy, axis)

        val r = s * (if (four) 0.15f else 0.2f)
        val dx = s * 0.25f
        val dy = if (four) s * 0.24f else 0f
        val corners = if (four) 4 else 2
        for (c in 0 until corners) {
            val flipX = c and 1 != 0
            val flipY = c and 2 != 0
            renderer.color = COLORS[c]
            renderer.stamp(
                canvas, Stamp.FISH.shape,
                cx + if (flipX) dx else -dx, cy + if (flipY) dy else if (four) -dy else 0f,
                r, flipX, flipY,
            )
        }
    }

    private companion object {
        val COLORS = intArrayOf(0xFFFF4F9A.toInt(), 0xFFFF4F9A.toInt(), 0xFF29A8F0.toInt(), 0xFF29A8F0.toInt())
    }
}
