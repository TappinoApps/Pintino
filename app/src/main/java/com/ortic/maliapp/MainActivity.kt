package com.ortic.maliapp

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Start screen: choose between coloring a picture and painting on an empty canvas. */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useStarrySky()

        val column = MaxWidthColumn(this, dp(440)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            val top = resources.displayMetrics.heightPixels * 4 / 100
            setPadding(0, top, 0, dp(24))
        }

        column.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_palette)
        }, LinearLayout.LayoutParams(dp(132), dp(132)))
        column.addView(TextView(this).apply {
            setText(R.string.app_name)
            textSize = 54f
            typeface = Sky.HEAVY
            setTextColor(Sky.INK)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })
        column.addView(TextView(this).apply {
            setText(R.string.tagline)
            textSize = 18f
            typeface = Sky.BOLD
            setTextColor(Sky.MUTED)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
            bottomMargin = dp(16)
        })

        column.addView(bigButton(R.drawable.ic_picture, R.string.color_pictures, 0xFFFF6FB5.toInt(), 0xFFC55BFF.toInt()) {
            startActivity(Intent(this, PictureSelectActivity::class.java))
        })
        column.addView(bigButton(R.drawable.ic_marker, R.string.free_paint, 0xFF6C7CFF.toInt(), 0xFF3FA9FF.toInt()) {
            startActivity(Intent(this, PaintActivity::class.java))
        })

        val frame = FrameLayout(this).apply {
            setPadding(dp(16), 0, dp(16), 0)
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

    private fun bigButton(icon: Int, label: Int, from: Int, to: Int, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(84)
            val gradient = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(from, to)).apply {
                cornerRadius = dp(28).toFloat()
            }
            background = ripple(gradient, gradient)
            elevation = dp(10).toFloat()
            outlineSpotShadowColor = Color.BLACK
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setOnClickListener { onClick() }
            addView(ImageView(context).apply { setImageResource(icon) }, LinearLayout.LayoutParams(dp(46), dp(46)))
            addView(TextView(context).apply {
                setText(label)
                textSize = 26f
                typeface = Sky.BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(16), 0, 0, 0)
            })
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        }
}
