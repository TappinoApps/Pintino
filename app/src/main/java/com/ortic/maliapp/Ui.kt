package com.ortic.maliapp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable

/** The coloring pictures offered on the selection screen. */
val PICTURES = intArrayOf(
    R.drawable.pic_butterfly,
    R.drawable.pic_house,
    R.drawable.pic_fish,
    R.drawable.pic_flower,
    R.drawable.pic_car,
    R.drawable.pic_cat,
)

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

fun Context.roundedBackground(color: Int, radiusDp: Int = 24): Drawable {
    val shape = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }
    return RippleDrawable(ColorStateList.valueOf(0x33000000), shape, null)
}
