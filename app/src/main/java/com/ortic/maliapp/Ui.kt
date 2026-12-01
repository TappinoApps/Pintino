package com.ortic.maliapp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable

/** A group of coloring pictures, ordered from simple to harder. */
class Category(val title: Int, val cover: Int, val pictures: IntArray)

/** The coloring pictures offered on the selection screen. */
val CATEGORIES = listOf(
    Category(
        R.string.category_animals, R.drawable.pic_turtle,
        intArrayOf(
            R.drawable.pic_snail,
            R.drawable.pic_cat,
            R.drawable.pic_ladybug,
            R.drawable.pic_fish,
            R.drawable.pic_butterfly,
            R.drawable.pic_turtle,
        ),
    ),
    Category(
        R.string.category_vehicles, R.drawable.pic_car,
        intArrayOf(
            R.drawable.pic_boat,
            R.drawable.pic_rocket,
            R.drawable.pic_car,
            R.drawable.pic_airplane,
            R.drawable.pic_train,
            R.drawable.pic_firetruck,
        ),
    ),
    Category(
        R.string.category_nature, R.drawable.pic_flower,
        intArrayOf(
            R.drawable.pic_apple,
            R.drawable.pic_sun,
            R.drawable.pic_mushroom,
            R.drawable.pic_flower,
            R.drawable.pic_tree,
            R.drawable.pic_mountains,
        ),
    ),
    Category(
        R.string.category_houses, R.drawable.pic_castle,
        intArrayOf(
            R.drawable.pic_tent,
            R.drawable.pic_rainbow,
            R.drawable.pic_house,
            R.drawable.pic_lighthouse,
            R.drawable.pic_robot,
            R.drawable.pic_castle,
        ),
    ),
)

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

fun Context.roundedBackground(color: Int, radiusDp: Int = 24): Drawable {
    val shape = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }
    return RippleDrawable(ColorStateList.valueOf(Sky.RIPPLE), shape, null)
}
