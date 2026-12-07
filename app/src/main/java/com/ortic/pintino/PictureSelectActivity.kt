package com.ortic.pintino

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Choosing what to color, connect or trace. Coloring pictures and glyphs to trace come in two
 * steps: first a grid of categories, then, in a second instance of this screen, the items of
 * the chosen category from simple to harder. Connect the dots and color by number show their
 * pictures right away.
 */
class PictureSelectActivity : Activity() {

    /** The color-by-number pictures shown with a star; when it changes, the screen is built anew. */
    private var shownDone: Set<Int>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useStarrySky()

        val mode = intent.getIntExtra(EXTRA_MODE, MODE_COLOR)
        val categoryIndex = intent.getIntExtra(EXTRA_CATEGORY, -1)

        val content = MaxWidthColumn(this, dp(720 + 16)).apply {
            setPadding(dp(8), dp(14), dp(8), dp(12))
        }
        fun header(title: Int) = content.addView(headerBar(getString(title)))

        when (mode) {
            MODE_DOTS -> {
                header(R.string.connect_dots)
                addGrid(content, DOT_PUZZLES.indices.toList()) { index ->
                    card(DotsPreview(this, DOT_PUZZLES[index]), null) {
                        startActivity(Intent(this, DotsActivity::class.java).putExtra(DotsActivity.EXTRA_PUZZLE, index))
                    }
                }
            }

            MODE_NUMBERS -> {
                header(R.string.color_by_number)
                val done = NumberProgress.numbersDone(this).also { shownDone = it }
                addGrid(content, NUMBER_PICTURES.indices.toList()) { index ->
                    card(NumberPreview(this, NUMBER_PICTURES[index]), null, finished = index in done) {
                        startActivity(
                            Intent(this, PaintActivity::class.java)
                                .putExtra(PaintActivity.EXTRA_PICTURE, NUMBER_PICTURES[index].picture)
                                .putExtra(PaintActivity.EXTRA_NUMBERS, index),
                        )
                    }
                }
            }

            MODE_TRACE -> {
                val set = GLYPH_SETS.getOrNull(categoryIndex)
                if (set == null) {
                    header(R.string.trace)
                    addGrid(content, GLYPH_SETS.indices.toList()) { index ->
                        card(GlyphPreview(GLYPH_SETS[index].cover), GLYPH_SETS[index].title) {
                            startActivity(
                                Intent(this, PictureSelectActivity::class.java)
                                    .putExtra(EXTRA_MODE, MODE_TRACE).putExtra(EXTRA_CATEGORY, index),
                            )
                        }
                    }
                } else {
                    header(set.title)
                    addGrid(content, set.glyphs.indices.toList()) { index ->
                        card(GlyphPreview(set.glyphs[index]), null) {
                            startActivity(
                                Intent(this, TraceActivity::class.java)
                                    .putExtra(TraceActivity.EXTRA_SET, categoryIndex).putExtra(TraceActivity.EXTRA_GLYPH, index),
                            )
                        }
                    }
                }
            }

            else -> {
                val category = CATEGORIES.getOrNull(categoryIndex)
                if (category == null) {
                    header(R.string.choose_category)
                    addGrid(content, CATEGORIES.indices.toList()) { index ->
                        card(getDrawable(CATEGORIES[index].cover)!!, CATEGORIES[index].title) {
                            startActivity(Intent(this, PictureSelectActivity::class.java).putExtra(EXTRA_CATEGORY, index))
                        }
                    }
                } else {
                    header(category.title)
                    addGrid(content, category.pictures.toList()) { picture ->
                        card(getDrawable(picture)!!, null) {
                            startActivity(Intent(this, PaintActivity::class.java).putExtra(PaintActivity.EXTRA_PICTURE, picture))
                        }
                    }
                }
            }
        }

        val frame = FrameLayout(this).apply {
            setPadding(dp(8), 0, dp(8), 0)
            addView(content, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL,
            ))
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(frame)
        })
    }

    override fun onResume() {
        super.onResume()
        val shown = shownDone ?: return
        if (NumberProgress.numbersDone(this) != shown) recreate()
    }

    /** Lays the cells out in rows; wider screens (tablets, landscape) get more columns. */
    private fun <T> addGrid(content: LinearLayout, items: List<T>, cell: (T) -> View) {
        val width = minOf(resources.configuration.screenWidthDp, 720) - 16
        val columns = (width / 156).coerceIn(2, 5)
        items.chunked(columns).forEach { rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in 0 until columns) {
                val view = rowItems.getOrNull(i)?.let(cell) ?: View(this)
                row.addView(view, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(8), dp(8), dp(8), dp(8))
                })
            }
            content.addView(row)
        }
    }

    /** A card with the picture on a white rounded square, optionally with a label below and a star for a finished picture. */
    private fun card(picture: Drawable, label: Int?, finished: Boolean = false, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(Sky.SURFACE, 22)
            elevation = dp(4).toFloat()
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
            val image = SquareImageView(context).apply {
                setImageDrawable(picture)
                setBackgroundColor(Color.WHITE)
                roundCorners(dp(16).toFloat())
                val pad = dp(8)
                setPadding(pad, pad, pad, pad)
            }
            if (finished) {
                addView(FrameLayout(context).apply {
                    addView(image)
                    addView(FinishedStar(context).apply { contentDescription = getString(R.string.finished) },
                        FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.END).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
                })
            } else {
                addView(image)
            }
            if (label != null) addView(TextView(context).apply {
                setText(label)
                textSize = 17f
                typeface = Sky.BOLD
                setTextColor(Sky.INK)
                // Room for two lines on every card, so all cards are the same size;
                // a one-line title sits in the middle of that room.
                setLines(2)
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(2))
            })
        }

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_CATEGORY = "category"

        const val MODE_COLOR = 0
        const val MODE_DOTS = 1
        const val MODE_NUMBERS = 2
        const val MODE_TRACE = 3
    }
}

class SquareImageView(context: Context) : ImageView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, widthMeasureSpec)
    }
}
