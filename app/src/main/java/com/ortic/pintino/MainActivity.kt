package com.ortic.pintino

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

/** Start screen: color a picture, paint on an empty canvas, mirror painting, color by number, connect the dots or trace. */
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
        }, LinearLayout.LayoutParams(dp(112), dp(112)))
        column.addView(TextView(this).apply {
            setText(R.string.app_name)
            textSize = 50f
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
        column.addView(bigButton(R.drawable.ic_mirror, R.string.mirror_paint, 0xFF7ED957.toInt(), 0xFF2FB28A.toInt()) {
            startActivity(Intent(this, PaintActivity::class.java).putExtra(PaintActivity.EXTRA_MIRROR, true))
        })
        column.addView(bigButton(R.drawable.ic_numbers, R.string.color_by_number, 0xFFFF9A5A.toInt(), 0xFFFF5F7E.toInt()) {
            startGames(PictureSelectActivity.MODE_NUMBERS)
        })
        column.addView(bigButton(R.drawable.ic_dots, R.string.connect_dots, 0xFF2FC4A0.toInt(), 0xFF2F9BD6.toInt()) {
            startGames(PictureSelectActivity.MODE_DOTS)
        })
        column.addView(bigButton(R.drawable.ic_trace, R.string.trace, 0xFF9C6BFF.toInt(), 0xFF5B5BE6.toInt()) {
            startGames(PictureSelectActivity.MODE_TRACE)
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

    private fun startGames(mode: Int) {
        startActivity(Intent(this, PictureSelectActivity::class.java).putExtra(PictureSelectActivity.EXTRA_MODE, mode))
    }

    private fun bigButton(icon: Int, label: Int, from: Int, to: Int, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(76)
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
                textSize = 24f
                typeface = Sky.BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(16), 0, 0, 0)
            })
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(7)
                bottomMargin = dp(7)
            }
        }
}
