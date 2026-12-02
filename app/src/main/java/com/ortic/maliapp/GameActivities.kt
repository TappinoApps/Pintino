package com.ortic.maliapp

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Puts a header and a square board below it on the starry sky. */
private fun Activity.showBoard(header: View, board: View) {
    val column = MaxWidthColumn(this, dp(820)).apply {
        noClipping()
        setPadding(0, dp(14), 0, dp(16))
        addView(header)
        addView(Stage(context, board), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    }
    setContentView(FrameLayout(this).apply {
        fitsSystemWindows = true
        noClipping()
        setPadding(dp(8), 0, dp(8), 0)
        addView(column, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL,
        ))
    })
}

/**
 * Connect the dots. When the last dot is reached, the finished picture opens on the paint
 * screen, so the child can color it right away.
 */
class DotsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useStarrySky()
        val index = intent.getIntExtra(EXTRA_PUZZLE, 0).coerceIn(DOT_PUZZLES.indices)
        val puzzle = DOT_PUZZLES[index]
        val board = DotsView(this, puzzle) {
            if (isFinishing || isDestroyed) return@DotsView
            startActivity(
                Intent(this, PaintActivity::class.java)
                    .putExtra(PaintActivity.EXTRA_PICTURE, puzzle.details)
                    .putExtra(PaintActivity.EXTRA_DOTS, index),
            )
            @Suppress("DEPRECATION")
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            finish()
        }
        showBoard(headerBar(getString(R.string.connect_dots)), board)
    }

    companion object {
        const val EXTRA_PUZZLE = "puzzle"
    }
}

/**
 * Tracing letters, numbers and shapes, one after the other. When one is done, the next one
 * comes by itself; the arrows go back and forth, and the clear button starts over.
 */
class TraceActivity : Activity() {

    private lateinit var set: GlyphSet
    private lateinit var board: TraceView
    private var index = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useStarrySky()
        set = GLYPH_SETS[intent.getIntExtra(EXTRA_SET, 0).coerceIn(GLYPH_SETS.indices)]
        index = (savedInstanceState?.getInt(EXTRA_GLYPH) ?: intent.getIntExtra(EXTRA_GLYPH, 0)).coerceIn(set.glyphs.indices)

        board = TraceView(this) { if (!isFinishing && !isDestroyed) show(index + 1) }
        val restart = roundButton(R.drawable.ic_clear, R.string.action_clear) { show(index) }
        val previous = roundButton(R.drawable.ic_back, R.string.action_previous) { show(index - 1) }
        val next = roundButton(R.drawable.ic_back, R.string.action_next) { show(index + 1) }.apply { scaleX = -1f }
        showBoard(headerBar(getString(set.title), restart, previous, next), board)
        show(index)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_GLYPH, index)
    }

    /** Shows the glyph at [i]; past the end it starts over at the first one. */
    private fun show(i: Int) {
        val count = set.glyphs.size
        index = ((i % count) + count) % count
        board.show(set.glyphs[index], index)
    }

    companion object {
        const val EXTRA_SET = "set"
        const val EXTRA_GLYPH = "glyph"
    }
}
