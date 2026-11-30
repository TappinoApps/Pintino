package com.ortic.maliapp

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Start screen: choose between coloring a picture and painting on an empty canvas. */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            fitsSystemWindows = true
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }

        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_palette)
        }, LinearLayout.LayoutParams(dp(120), dp(120)))
        root.addView(TextView(this).apply {
            setText(R.string.app_name)
            textSize = 40f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF4E342E.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(32))
        })

        root.addView(bigButton(R.drawable.ic_picture, R.string.color_pictures, 0xFF43A047.toInt()) {
            startActivity(Intent(this, PictureSelectActivity::class.java))
        })
        root.addView(bigButton(R.drawable.ic_marker, R.string.free_paint, 0xFF1E88E5.toInt()) {
            startActivity(Intent(this, PaintActivity::class.java))
        })

        setContentView(root)
    }

    private fun bigButton(icon: Int, label: Int, color: Int, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = roundedBackground(color, 28)
            elevation = dp(4).toFloat()
            setPadding(dp(16), dp(22), dp(16), dp(22))
            setOnClickListener { onClick() }
            addView(ImageView(context).apply { setImageResource(icon) }, LinearLayout.LayoutParams(dp(52), dp(52)))
            addView(TextView(context).apply {
                setText(label)
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(14), 0, 0, 0)
            })
            layoutParams = LinearLayout.LayoutParams(dp(320), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
                bottomMargin = dp(12)
            }
        }
}
