package com.ortic.pintino

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

/** Start screen: color a picture, paint on an empty canvas, mirror painting, color by number, connect the dots or trace. */
class MainActivity : Activity() {

    /** Each sets one size of the page for a compactness from 0 (as designed) to 1 (tightest). */
    private val compactors = mutableListOf<(Float) -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useComicPage()
        val narrow = resources.configuration.screenWidthDp < 600

        val column = MaxWidthColumn(this, dp(900)).apply {
            noClipping()
            setPadding(0, dp(if (narrow) 16 else 28), 0, dp(24))
        }
        compactors += { f -> column.setPadding(0, dp(shrink(if (narrow) 16 else 28, f, 0.6f)), 0, dp(shrink(24, f, 0.65f))) }

        // The palette with the comic title and a speech bubble, like Fips in Findino.
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            noClipping()
        }
        val palette = ImageView(this).apply { setImageResource(R.drawable.ic_palette) }
        hero.addView(palette, LinearLayout.LayoutParams(dp(if (narrow) 84 else 120), dp(if (narrow) 84 else 120)))
        compactors += { f -> palette.resize(dp(shrink(if (narrow) 84 else 120, f, 0.2f))) }
        val words = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            noClipping()
        }
        val title = ComicTitle(this, getString(R.string.app_name).uppercase(), if (narrow) 50f else 68f)
        words.addView(title)
        compactors += { f -> title.size = shrink(if (narrow) 50f else 68f, f, 0.16f) }
        val bubble = Bubble(this).apply {
            setText(R.string.tagline)
            maxLines = 2
            if (narrow) textSize = 16f
        }
        compactors += { f -> bubble.textSize = shrink(if (narrow) 16f else 17f, f, 0.12f) }
        words.addView(bubble, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        hero.addView(words, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(if (narrow) 6 else 16)
        })
        column.addView(hero)

        val heading = heading(getString(R.string.what_to_do), if (narrow) 22f else 26f)
        column.addView(heading, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dp(if (narrow) 22 else 30)
            bottomMargin = dp(10)
        })
        compactors += { f ->
            heading.textSize = shrink(if (narrow) 22f else 26f, f, 0.12f)
            heading.setMargins(dp(shrink(if (narrow) 22 else 30, f, 0.55f)), dp(shrink(10, f, 0.5f)))
        }

        val grid = ModeGrid(this, if (narrow) 2 else 3, dp(if (narrow) 10 else 16))
        compactors += { f -> grid.gap = dp(shrink(if (narrow) 10 else 16, f, 0.5f)) }
        grid.addView(modeCard(R.drawable.ic_picture, R.string.color_pictures, 0xFFFF5FA2.toInt()) {
            startActivity(Intent(this, PictureSelectActivity::class.java))
        })
        grid.addView(modeCard(R.drawable.ic_marker, R.string.free_paint, 0xFF3D8BFF.toInt()) {
            startActivity(Intent(this, PaintActivity::class.java))
        })
        grid.addView(modeCard(R.drawable.ic_mirror, R.string.mirror_paint, 0xFF2FB25A.toInt()) {
            startActivity(Intent(this, PaintActivity::class.java).putExtra(PaintActivity.EXTRA_MIRROR, true))
        })
        grid.addView(modeCard(R.drawable.ic_numbers, R.string.color_by_number, 0xFFFF8A3D.toInt()) {
            startGames(PictureSelectActivity.MODE_NUMBERS)
        })
        grid.addView(modeCard(R.drawable.ic_dots, R.string.connect_dots, 0xFF19B3A6.toInt()) {
            startGames(PictureSelectActivity.MODE_DOTS)
        })
        grid.addView(modeCard(R.drawable.ic_trace, R.string.trace, 0xFF8B5CF6.toInt()) {
            startGames(PictureSelectActivity.MODE_TRACE)
        })
        column.addView(grid)

        val frame = FrameLayout(this).apply {
            setPadding(dp(16), 0, dp(16), 0)
            noClipping()
            addView(column, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL,
            ))
        }
        setContentView(FitScrollView().apply {
            fitsSystemWindows = true
            isFillViewport = true
            addView(frame)
        })
    }

    /** [value] made smaller by up to [by] (a share of it) at compactness [f]. */
    private fun shrink(value: Int, f: Float, by: Float) = Math.round(value * (1f - by * f))
    private fun shrink(value: Float, f: Float, by: Float) = value * (1f - by * f)

    private fun View.resize(size: Int) {
        val lp = layoutParams
        if (lp.width != size || lp.height != size) {
            lp.width = size
            lp.height = size
            layoutParams = lp
        }
    }

    private fun View.setMargins(top: Int, bottom: Int) {
        val lp = layoutParams as ViewGroup.MarginLayoutParams
        if (lp.topMargin != top || lp.bottomMargin != bottom) {
            lp.topMargin = top
            lp.bottomMargin = bottom
            layoutParams = lp
        }
    }

    /**
     * Scrolls the page, but where it is only a little too tall (at most [MAX_OVERFLOW] of the screen),
     * it first makes the spacing and the text a bit smaller, step by step, until the page fits.
     */
    private inner class FitScrollView : ScrollView(this@MainActivity) {
        private var fittedFor = 0L
        private var compactness = 0f

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val child = if (childCount > 0) getChildAt(0) else null
            val viewport = MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom
            val width = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            val key = (width.toLong() shl 32) or viewport.toLong()
            // Only fit again when the room changes: the compactors ask for a new layout themselves.
            if (child != null && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED && viewport > 0 && width > 0 && key != fittedFor) {
                fittedFor = key
                val childWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
                fun heightAt(f: Float): Int {
                    compact(f)
                    child.measure(childWidth, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                    return child.measuredHeight
                }
                val full = heightAt(0f)
                if (full > viewport && full <= viewport * (1f + MAX_OVERFLOW)) {
                    for (step in 1..COMPACT_STEPS) {
                        if (heightAt(step / COMPACT_STEPS.toFloat()) <= viewport) break
                    }
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        private fun compact(f: Float) {
            if (f == compactness) return
            compactness = f
            compactors.forEach { it(f) }
        }
    }

    private fun startGames(mode: Int) {
        startActivity(Intent(this, PictureSelectActivity::class.java).putExtra(PictureSelectActivity.EXTRA_MODE, mode))
    }

    /** A comic card with a colored band holding the icon, and the name below in the comic font. */
    private fun modeCard(icon: Int, label: Int, color: Int, onClick: () -> Unit): View {
        val band = 64
        val text = FitWordsText(this, getString(label), 23f).apply {
            minLines = 2
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(10), dp(10), 0)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val box = ComicBox(resources.displayMetrics.density, Look.CARD, 20f, shadow = SHADOW_DP.toFloat(), band = color, bandHeight = band.toFloat())
            background = ripple(android.graphics.drawable.GradientDrawable().apply {
                setColor(android.graphics.Color.WHITE)
                cornerRadius = dp(20).toFloat()
            }, box)
            setPadding(0, 0, dp(SHADOW_DP), dp(12) + dp(SHADOW_DP))
            contentDescription = getString(label)
            setOnClickListener { onClick() }
            addView(FrameLayout(context).apply {
                addView(ImageView(context).apply { setImageResource(icon) }, FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(band)))
            addView(text)
            val card = this
            compactors += { f ->
                text.size = shrink(23f, f, 0.17f)
                text.setPadding(dp(10), dp(shrink(10, f, 0.6f)), dp(10), 0)
                card.setPadding(0, 0, dp(SHADOW_DP), dp(shrink(12, f, 0.5f)) + dp(SHADOW_DP))
            }
        }
    }

    /**
     * A label in the comic font that never breaks inside a word: where the longest word is wider
     * than the card (long German words, large system font), the text gets smaller instead.
     */
    private class FitWordsText(context: android.content.Context, label: String, size: Float) : android.widget.TextView(context) {
        private val words = label.split(' ')

        /** The largest text size in sp; it gets smaller where a word does not fit. */
        var size: Float = size
            set(value) {
                if (field != value) {
                    field = value
                    requestLayout()
                }
            }

        init {
            text = label
            textSize = size
            typeface = Look.COMIC
            letterSpacing = 0.03f
            setTextColor(Look.INK)
            includeFontPadding = false
            maxLines = 2
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED && room > 0) {
                // Measured at the full size with a copy of the paint, so the size is only set when it really changes.
                val full = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, size, resources.displayMetrics)
                val probe = android.text.TextPaint(paint).apply { textSize = full }
                val widest = words.maxOf { probe.measureText(it) }
                val target = if (widest > room) full * room / widest * 0.97f else full
                if (textSize != target) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, target)
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    /** Equally wide cells in rows; every cell of a row is as tall as the tallest one. */
    private class ModeGrid(context: android.content.Context, private val columns: Int, gap: Int) : ViewGroup(context) {
        var gap: Int = gap
            set(value) {
                if (field != value) {
                    field = value
                    requestLayout()
                }
            }

        init {
            clipChildren = false
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val cell = (w - gap * (columns - 1)) / columns
            var h = 0
            for (row in 0 until (childCount + columns - 1) / columns) {
                val cells = (row * columns until minOf(childCount, (row + 1) * columns)).map { getChildAt(it) }
                cells.forEach { it.measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)) }
                val rowH = cells.maxOf { it.measuredHeight }
                cells.forEach { it.measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(rowH, MeasureSpec.EXACTLY)) }
                h += rowH + if (row > 0) gap else 0
            }
            setMeasuredDimension(w, h)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val cell = (width - gap * (columns - 1)) / columns
            var y = 0
            var i = 0
            while (i < childCount) {
                var rowH = 0
                for (k in i until minOf(i + columns, childCount)) {
                    val c = getChildAt(k)
                    val x = (k - i) * (cell + gap)
                    c.layout(x, y, x + cell, y + c.measuredHeight)
                    rowH = maxOf(rowH, c.measuredHeight)
                }
                y += rowH + gap
                i += columns
            }
        }
    }

    private companion object {
        /** How much taller than the screen the page may be and still be squeezed to fit. */
        const val MAX_OVERFLOW = 0.10f
        const val COMPACT_STEPS = 4
    }
}
