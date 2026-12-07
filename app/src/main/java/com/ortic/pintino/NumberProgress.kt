package com.ortic.pintino

import android.content.Context
import android.graphics.Canvas
import android.view.View
import kotlin.math.min

/** Which color-by-number pictures were colored to the end, kept across app starts. */
object NumberProgress {
    private const val PREFS = "progress"
    private const val NUMBERS_DONE = "numbers_done"

    fun numbersDone(context: Context): Set<Int> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(NUMBERS_DONE, emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }.toSet()

    fun markNumbersDone(context: Context, index: Int) {
        val done = numbersDone(context) + index
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(NUMBERS_DONE, done.map { it.toString() }.toSet()).apply()
    }

    /**
     * The color-by-number pictures to offer after [current] is finished: those not colored yet
     * come first, each group in the order of the list, starting after the current one.
     */
    fun nextNumberPictures(context: Context, current: Int, count: Int = 3): List<Int> {
        val done = numbersDone(context)
        val n = NUMBER_PICTURES.size
        val others = (1 until n).map { (current + it) % n }
        return (others.filter { it !in done } + others.filter { it in done }).take(count)
    }
}

/** A golden star in the corner of a picture that was already colored to the end. */
class FinishedStar(context: Context) : View(context) {
    private val renderer = StrokeRenderer().apply { color = 0xFFFFC107.toInt() }

    override fun onDraw(canvas: Canvas) {
        val s = min(width, height).toFloat()
        renderer.stamp(canvas, Stamp.STAR.shape, width / 2f, height / 2f, s * 0.48f)
    }
}
