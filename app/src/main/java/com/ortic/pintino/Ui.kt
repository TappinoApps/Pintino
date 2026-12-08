package com.ortic.pintino

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** A group of coloring pictures, ordered from simple to harder. */
class Category(val title: Int, val cover: Int, val pictures: IntArray)

/** The coloring pictures offered on the selection screen. */
val CATEGORIES = listOf(
    Category(
        R.string.category_animals, R.drawable.pic_turtle,
        intArrayOf(
            R.drawable.pic_snail,
            R.drawable.pic_cat,
            R.drawable.pic_fish,
            R.drawable.pic_ladybug,
            R.drawable.pic_butterfly,
            R.drawable.pic_bird,
            R.drawable.pic_rabbit,
            R.drawable.pic_pig,
            R.drawable.pic_dog,
            R.drawable.pic_turtle,
            R.drawable.pic_elephant,
            R.drawable.pic_owl,
            R.drawable.pic_horse,
        ),
    ),
    Category(
        R.string.category_vehicles, R.drawable.pic_car,
        intArrayOf(
            R.drawable.pic_boat,
            R.drawable.pic_rocket,
            R.drawable.pic_car,
            R.drawable.pic_policecar,
            R.drawable.pic_sportscar,
            R.drawable.pic_airplane,
            R.drawable.pic_tractor,
            R.drawable.pic_racecar,
            R.drawable.pic_train,
            R.drawable.pic_firetruck,
            R.drawable.pic_excavator,
            R.drawable.pic_crane,
        ),
    ),
    Category(
        R.string.category_nature, R.drawable.pic_flower,
        intArrayOf(
            R.drawable.pic_apple,
            R.drawable.pic_cloud_rain,
            R.drawable.pic_strawberry,
            R.drawable.pic_sun,
            R.drawable.pic_mushroom,
            R.drawable.pic_rainbow,
            R.drawable.pic_cactus,
            R.drawable.pic_flower,
            R.drawable.pic_tulips,
            R.drawable.pic_sunflower,
            R.drawable.pic_tree,
            R.drawable.pic_palm_island,
            R.drawable.pic_mountains,
            R.drawable.pic_forest,
        ),
    ),
    Category(
        R.string.category_houses, R.drawable.pic_castle,
        intArrayOf(
            R.drawable.pic_tent,
            R.drawable.pic_house,
            R.drawable.pic_lighthouse,
            R.drawable.pic_robot,
            R.drawable.pic_castle,
        ),
    ),
    Category(
        R.string.category_mandala, R.drawable.pic_mandala_4,
        intArrayOf(
            R.drawable.pic_mandala_1,
            R.drawable.pic_mandala_2,
            R.drawable.pic_mandala_3,
            R.drawable.pic_mandala_4,
            R.drawable.pic_mandala_5,
            R.drawable.pic_mandala_6,
        ),
    ),
    Category(
        R.string.category_christmas, R.drawable.pic_xmas_tree,
        intArrayOf(
            R.drawable.pic_xmas_bauble,
            R.drawable.pic_xmas_star,
            R.drawable.pic_xmas_gift,
            R.drawable.pic_xmas_gingerbread,
            R.drawable.pic_xmas_candle,
            R.drawable.pic_xmas_snowman,
            R.drawable.pic_xmas_santa,
            R.drawable.pic_xmas_tree,
            R.drawable.pic_xmas_reindeer,
        ),
    ),
    Category(
        R.string.category_dinosaurs, R.drawable.pic_dino_trex,
        intArrayOf(
            R.drawable.pic_dino_egg,
            R.drawable.pic_dino_trex,
            R.drawable.pic_dino_stegosaurus,
            R.drawable.pic_dino_pterodactyl,
            R.drawable.pic_dino_brachiosaurus,
            R.drawable.pic_dino_triceratops,
            R.drawable.pic_dino_scene,
        ),
    ),
    Category(
        R.string.category_people, R.drawable.pic_person_girl,
        intArrayOf(
            R.drawable.pic_person_baby,
            R.drawable.pic_person_girl,
            R.drawable.pic_person_boy,
            R.drawable.pic_person_woman,
            R.drawable.pic_person_man,
            R.drawable.pic_person_grandma,
            R.drawable.pic_person_grandpa,
            R.drawable.pic_person_doctor,
            R.drawable.pic_person_racer,
            R.drawable.pic_person_astronaut,
        ),
    ),
)

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

/** A comic card: [color] with an inked border and a hard shadow (kept free at the right and bottom: [SHADOW_DP]). */
fun Context.roundedBackground(color: Int, radiusDp: Int = 24): Drawable {
    val card = comic(color, radiusDp.toFloat(), SHADOW_DP.toFloat())
    val mask = GradientDrawable().apply {
        setColor(Color.WHITE)
        cornerRadius = dp(radiusDp).toFloat()
    }
    return RippleDrawable(ColorStateList.valueOf(Look.RIPPLE), card, mask)
}

/** The hard shadow of comic cards and buttons, in dp. */
const val SHADOW_DP = 4

/**
 * A round comic button with an icon, as used in the bars at the top of the screens.
 * One-colored icons are [tinted] in ink; colorful ones keep their colors.
 */
fun Context.roundButton(icon: Int, description: Int, tinted: Boolean = true, onClick: () -> Unit): ImageView = ImageView(this).apply {
    setImageResource(icon)
    if (tinted) imageTintList = ColorStateList.valueOf(Look.INK)
    background = ripple(oval(Color.WHITE), comic(Look.CARD, 999f, 3f))
    val pad = dp(9)
    val shadow = dp(3)
    setPadding(pad, pad, pad + shadow, pad + shadow)
    contentDescription = getString(description)
    setOnClickListener { onClick() }
}

/** A round back button and the screen title; [extra] views (e.g. arrows) go to the right. */
fun Activity.headerBar(title: CharSequence, vararg extra: View): View = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    addView(roundButton(R.drawable.ic_back, R.string.action_back) { finish() }, LinearLayout.LayoutParams(dp(52), dp(52)))
    addView(heading(title, 30f).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(12), 0, dp(8), 0)
    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    for (view in extra) addView(view, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(8) })
    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        setMargins(dp(8), 0, dp(8), dp(6))
    }
}
