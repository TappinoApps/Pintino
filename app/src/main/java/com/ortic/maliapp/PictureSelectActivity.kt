package com.ortic.maliapp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Grid of the available coloring pictures. */
class PictureSelectActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        content.addView(TextView(this).apply {
            setText(R.string.choose_picture)
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF4E342E.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(12))
        })

        // Wider screens (tablets, landscape) get more columns.
        val columns = (resources.configuration.screenWidthDp / 170).coerceIn(2, 4)
        PICTURES.toList().chunked(columns).forEach { rowPictures ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in 0 until columns) {
                val cell = SquareImageView(this)
                cell.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(8), dp(8), dp(8), dp(8))
                }
                rowPictures.getOrNull(i)?.let { picture ->
                    cell.setImageResource(picture)
                    cell.background = roundedBackground(Color.WHITE, 20)
                    cell.elevation = dp(3).toFloat()
                    cell.setPadding(dp(10), dp(10), dp(10), dp(10))
                    cell.setOnClickListener {
                        startActivity(
                            Intent(this, PaintActivity::class.java)
                                .putExtra(PaintActivity.EXTRA_PICTURE, picture)
                        )
                    }
                }
                row.addView(cell)
            }
            content.addView(row)
        }

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
    }
}

private class SquareImageView(context: Context) : ImageView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, widthMeasureSpec)
    }
}
