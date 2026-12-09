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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useComicPage()
        val narrow = resources.configuration.screenWidthDp < 600

        val column = MaxWidthColumn(this, dp(900)).apply {
            noClipping()
            setPadding(0, dp(if (narrow) 16 else 28), 0, dp(24))
        }

        // The palette with the comic title and a speech bubble, like Fips in Findino.
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            noClipping()
        }
        hero.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_palette)
        }, LinearLayout.LayoutParams(dp(if (narrow) 84 else 120), dp(if (narrow) 84 else 120)))
        val words = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            noClipping()
        }
        words.addView(ComicTitle(this, getString(R.string.app_name).uppercase(), if (narrow) 50f else 68f))
        words.addView(Bubble(this).apply {
            setText(R.string.tagline)
            maxLines = 2
            if (narrow) textSize = 16f
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        hero.addView(words, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(if (narrow) 6 else 16)
        })
        column.addView(hero)

        column.addView(heading(getString(R.string.what_to_do), if (narrow) 22f else 26f), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dp(if (narrow) 22 else 30)
            bottomMargin = dp(10)
        })

        val grid = ModeGrid(this, if (narrow) 2 else 3, dp(if (narrow) 10 else 16))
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
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            isFillViewport = true
            addView(frame)
        })
    }

    private fun startGames(mode: Int) {
        startActivity(Intent(this, PictureSelectActivity::class.java).putExtra(PictureSelectActivity.EXTRA_MODE, mode))
    }

    /** A comic card with a colored band holding the icon, and the name below in the comic font. */
    private fun modeCard(icon: Int, label: Int, color: Int, onClick: () -> Unit): View {
        val band = 64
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
            addView(FitWordsText(context, getString(label), 23f).apply {
                minLines = 2
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(8), 0)
            })
        }
    }

    /**
     * A label in the comic font that never breaks inside a word: where the longest word is wider
     * than the card (long German words, large system font), the text gets smaller instead.
     */
    private class FitWordsText(context: android.content.Context, label: String, private val size: Float) : android.widget.TextView(context) {
        private val words = label.split(' ')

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
    private class ModeGrid(context: android.content.Context, private val columns: Int, private val gap: Int) : ViewGroup(context) {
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
}
