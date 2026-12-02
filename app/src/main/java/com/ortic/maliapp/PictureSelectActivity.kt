package com.ortic.maliapp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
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
 * Picture selection in two steps: first a grid of categories, then, in a second
 * instance of this screen, the pictures of the chosen category from simple to harder.
 */
class PictureSelectActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useStarrySky()

        val category = CATEGORIES.getOrNull(intent.getIntExtra(EXTRA_CATEGORY, -1))

        val content = MaxWidthColumn(this, dp(720 + 16)).apply {
            setPadding(dp(8), dp(14), dp(8), dp(12))
        }
        content.addView(headerBar(category?.title ?: R.string.choose_category))

        if (category == null) {
            addGrid(content, CATEGORIES.indices.toList()) { index ->
                categoryCell(CATEGORIES[index]) {
                    startActivity(Intent(this, PictureSelectActivity::class.java).putExtra(EXTRA_CATEGORY, index))
                }
            }
        } else {
            addGrid(content, category.pictures.toList()) { picture ->
                pictureCell(picture) {
                    startActivity(Intent(this, PaintActivity::class.java).putExtra(PaintActivity.EXTRA_PICTURE, picture))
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

    /** A round back button and the screen title. */
    private fun headerBar(title: Int): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_back)
            imageTintList = ColorStateList.valueOf(Sky.INK)
            background = ripple(oval(Color.WHITE), oval(Sky.SURFACE))
            elevation = dp(4).toFloat()
            val pad = dp(8)
            setPadding(pad, pad, pad, pad)
            contentDescription = getString(R.string.action_back)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(52), dp(52)))
        addView(TextView(context).apply {
            setText(title)
            textSize = 27f
            typeface = Sky.HEAVY
            setTextColor(Sky.INK)
            setPadding(dp(12), 0, 0, 0)
        })
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(8), 0, dp(8), dp(6))
        }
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

    /** A card with the picture on a white rounded square, optionally with a label below. */
    private fun card(picture: Int, label: Int?, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(Sky.SURFACE, 22)
            elevation = dp(4).toFloat()
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
            addView(SquareImageView(context).apply {
                setImageResource(picture)
                setBackgroundColor(Color.WHITE)
                roundCorners(dp(16).toFloat())
                val pad = dp(8)
                setPadding(pad, pad, pad, pad)
            })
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

    private fun pictureCell(picture: Int, onClick: () -> Unit): View = card(picture, null, onClick)

    private fun categoryCell(category: Category, onClick: () -> Unit): View = card(category.cover, category.title, onClick)

    companion object {
        const val EXTRA_CATEGORY = "category"
    }
}

private class SquareImageView(context: Context) : ImageView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, widthMeasureSpec)
    }
}
