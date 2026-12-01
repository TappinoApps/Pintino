package com.ortic.maliapp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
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

        val category = CATEGORIES.getOrNull(intent.getIntExtra(EXTRA_CATEGORY, -1))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        content.addView(TextView(this).apply {
            setText(category?.title ?: R.string.choose_category)
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF4E342E.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(12))
        })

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

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
    }

    /** Lays the cells out in rows; wider screens (tablets, landscape) get more columns. */
    private fun <T> addGrid(content: LinearLayout, items: List<T>, cell: (T) -> View) {
        val columns = (resources.configuration.screenWidthDp / 170).coerceIn(2, 4)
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

    private fun pictureCell(picture: Int, onClick: () -> Unit): View =
        SquareImageView(this).apply {
            setImageResource(picture)
            background = roundedBackground(Color.WHITE, 20)
            elevation = dp(3).toFloat()
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
        }

    private fun categoryCell(category: Category, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(Color.WHITE, 20)
            elevation = dp(3).toFloat()
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
            addView(SquareImageView(context).apply { setImageResource(category.cover) })
            addView(TextView(context).apply {
                setText(category.title)
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF4E342E.toInt())
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, 0)
            })
        }

    companion object {
        const val EXTRA_CATEGORY = "category"
    }
}

private class SquareImageView(context: Context) : ImageView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, widthMeasureSpec)
    }
}
