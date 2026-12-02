package com.ortic.maliapp

import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs

// The pictures and shapes of the three little games: color by number, connect the dots
// and tracing letters, numbers and shapes. Coordinates of pictures are in the 200×200 box
// of the picture drawables; glyphs to trace are in a 100×100 box.

/** A numbered area of a color-by-number picture: any point inside it, its number and color. */
class NumberArea(val x: Float, val y: Float, val number: Int, val color: Int)

/** A coloring picture with numbered areas; [colors] are the paints, numbered from 1. */
class NumberPicture(val picture: Int, val colors: IntArray, areas: List<Triple<Number, Number, Int>>) {
    val areas = areas.map { (x, y, n) -> NumberArea(x.toFloat(), y.toFloat(), n, colors[n - 1]) }
}

private object Paints {
    const val RED = 0xFFE53935.toInt()
    const val ORANGE = 0xFFFB8C00.toInt()
    const val YELLOW = 0xFFFDD835.toInt()
    const val LIGHT_GREEN = 0xFF8BC34A.toInt()
    const val DARK_GREEN = 0xFF2E7D32.toInt()
    const val LIGHT_BLUE = 0xFF4FC3F7.toInt()
    const val DARK_BLUE = 0xFF1E4DB7.toInt()
    const val BROWN = 0xFF8D6E63.toInt()
    const val BEIGE = 0xFFF3DDB8.toInt()
    const val GREY = 0xFFB0BEC5.toInt()
    const val BLACK = 0xFF212121.toInt()
}

/** Color-by-number pictures, from simple to harder. */
val NUMBER_PICTURES = with(Paints) {
    listOf(
        NumberPicture(
            R.drawable.pic_apple, intArrayOf(RED, DARK_GREEN, LIGHT_BLUE),
            listOf(Triple(100, 120, 1), Triple(125, 39, 2), Triple(15, 185, 3)),
        ),
        NumberPicture(
            R.drawable.pic_sun, intArrayOf(YELLOW, ORANGE, LIGHT_BLUE),
            listOf(
                Triple(100, 70, 1),
                Triple(124.4, 41, 2), Triple(159, 75.6, 2), Triple(159, 124.4, 2), Triple(124.4, 159, 2),
                Triple(75.6, 159, 2), Triple(41, 124.4, 2), Triple(41, 75.6, 2), Triple(75.6, 41, 2),
                Triple(100, 192, 3),
            ),
        ),
        NumberPicture(
            R.drawable.pic_mushroom, intArrayOf(RED, BEIGE, LIGHT_GREEN, LIGHT_BLUE),
            listOf(Triple(85, 105, 1), Triple(100, 150, 2), Triple(100, 190, 3), Triple(100, 20, 4)),
        ),
        NumberPicture(
            R.drawable.pic_fish, intArrayOf(ORANGE, YELLOW, LIGHT_BLUE),
            listOf(
                Triple(75, 112, 1), Triple(110, 100, 2), Triple(132, 100, 1), Triple(170, 100, 1),
                Triple(95, 59, 2), Triple(100, 20, 3), Triple(100, 192, 2),
            ),
        ),
        NumberPicture(
            R.drawable.pic_house, intArrayOf(RED, YELLOW, BROWN, LIGHT_GREEN, LIGHT_BLUE),
            listOf(
                Triple(100, 80, 1), Triple(132.5, 62, 1), Triple(75, 152, 2), Triple(100, 150, 3),
                Triple(100, 185, 4), Triple(100, 20, 5), Triple(165, 32, 2),
            ),
        ),
        NumberPicture(
            R.drawable.pic_boat, intArrayOf(RED, YELLOW, ORANGE, DARK_BLUE, LIGHT_BLUE),
            listOf(
                Triple(100, 130, 1), Triple(81, 89, 2), Triple(122, 84, 3), Triple(32, 36, 2),
                Triple(100, 180, 4), Triple(180, 80, 5),
            ),
        ),
        NumberPicture(
            R.drawable.pic_ladybug, intArrayOf(RED, BLACK, LIGHT_GREEN),
            listOf(
                Triple(85, 120, 1), Triple(115, 120, 1),
                Triple(72, 98, 2), Triple(128, 98, 2), Triple(66, 135, 2), Triple(134, 135, 2),
                Triple(82, 158, 2), Triple(118, 158, 2), Triple(100, 36, 2),
                Triple(100, 192, 3),
            ),
        ),
        NumberPicture(
            R.drawable.pic_rocket, intArrayOf(RED, GREY, LIGHT_BLUE, ORANGE, YELLOW, DARK_BLUE),
            listOf(
                Triple(100, 120, 2), Triple(100, 75, 3), Triple(58, 132, 1), Triple(142, 132, 1),
                Triple(100, 177, 4), Triple(100, 152, 5), Triple(20, 100, 6),
            ),
        ),
    )
}

/**
 * A connect-the-dots picture: the [dots] in the order they are connected, and a drawable with
 * the [details] (eyes, windows, …) that are there from the start.
 */
class DotPuzzle(val details: Int, private val points: FloatArray, val closed: Boolean = true) {
    val count get() = points.size / 2
    fun x(i: Int) = points[2 * i]
    fun y(i: Int) = points[2 * i + 1]

    /** The finished line through all dots, in the 200×200 box. */
    fun path(): Path = Path().apply {
        moveTo(x(0), y(0))
        for (i in 1 until count) lineTo(x(i), y(i))
        if (closed) close()
    }
}

/** Connect-the-dots pictures, from few dots to many. */
val DOT_PUZZLES = listOf(
    DotPuzzle(R.drawable.dots_house, floatArrayOf(50f, 170f, 50f, 95f, 100f, 45f, 150f, 95f, 150f, 170f)),
    DotPuzzle(
        R.drawable.dots_boat,
        floatArrayOf(55f, 165f, 38f, 140f, 95f, 140f, 95f, 30f, 128f, 85f, 160f, 140f, 145f, 165f),
    ),
    DotPuzzle(
        R.drawable.dots_star,
        floatArrayOf(
            100f, 26f, 120f, 80.5f, 178f, 82.7f, 132.3f, 118.5f, 148.2f, 174.3f,
            100f, 142f, 51.8f, 174.3f, 67.7f, 118.5f, 22f, 82.7f, 80f, 80.5f,
        ),
    ),
    DotPuzzle(
        R.drawable.dots_cat,
        floatArrayOf(
            85f, 52f, 115f, 52f, 148f, 25f, 150f, 72f, 162f, 105f, 150f, 140f, 125f, 160f,
            100f, 165f, 75f, 160f, 50f, 140f, 38f, 105f, 50f, 72f, 52f, 25f,
        ),
    ),
    DotPuzzle(
        R.drawable.dots_heart,
        floatArrayOf(
            100f, 65f, 112f, 48f, 135f, 38f, 160f, 45f, 172f, 70f, 165f, 102f, 140f, 135f,
            100f, 170f, 60f, 135f, 35f, 102f, 28f, 70f, 40f, 45f, 65f, 38f, 88f, 48f,
        ),
    ),
    DotPuzzle(
        R.drawable.dots_fish,
        floatArrayOf(
            28f, 100f, 40f, 78f, 65f, 63f, 95f, 60f, 122f, 68f, 142f, 88f, 175f, 62f,
            168f, 100f, 175f, 138f, 142f, 112f, 122f, 132f, 95f, 140f, 65f, 137f, 40f, 122f,
        ),
    ),
    DotPuzzle(
        R.drawable.dots_butterfly,
        floatArrayOf(
            100f, 70f, 120f, 40f, 160f, 30f, 175f, 55f, 160f, 95f, 130f, 105f, 160f, 120f,
            165f, 150f, 140f, 170f, 115f, 150f, 100f, 125f, 85f, 150f, 60f, 170f, 35f, 150f,
            40f, 120f, 70f, 105f, 40f, 95f, 25f, 55f, 40f, 30f, 80f, 40f,
        ),
    ),
    DotPuzzle(
        R.drawable.dots_dino,
        floatArrayOf(
            150f, 38f, 168f, 40f, 176f, 52f, 162f, 60f, 150f, 62f, 146f, 90f, 148f, 120f,
            150f, 160f, 134f, 160f, 132f, 135f, 95f, 138f, 93f, 160f, 77f, 160f, 75f, 132f,
            55f, 124f, 14f, 116f, 50f, 104f, 78f, 90f, 108f, 85f, 130f, 78f, 135f, 48f,
        ),
    ),
)

/**
 * A letter, number or shape to trace: its strokes in the order and direction they are drawn,
 * written as `M x y`, `L x y`, `Q cx cy x y` and `E cx cy rx ry startAngle sweepAngle`
 * (an elliptic arc, angles in degrees clockwise from the right), strokes separated by `|`.
 */
class Glyph(val name: String, spec: String) {
    val strokes: List<Path> = spec.split('|').map(::parseStroke)

    private fun parseStroke(text: String): Path {
        val path = Path()
        val tokens = TOKEN.findAll(text).map { it.value }.toList()
        var i = 0
        fun num() = tokens[i++].toFloat()
        while (i < tokens.size) {
            when (tokens[i++]) {
                "M" -> path.moveTo(num(), num())
                "L" -> path.lineTo(num(), num())
                "Q" -> path.quadTo(num(), num(), num(), num())
                "E" -> {
                    val cx = num()
                    val cy = num()
                    val rx = num()
                    val ry = num()
                    val oval = RectF(cx - rx, cy - ry, cx + rx, cy + ry)
                    val start = num()
                    val sweep = num()
                    // A full circle in one arc draws nothing, so it goes in two halves.
                    if (abs(sweep) >= 360f) {
                        path.arcTo(oval, start, sweep / 2f, false)
                        path.arcTo(oval, start + sweep / 2f, sweep / 2f, false)
                    } else {
                        path.arcTo(oval, start, sweep, false)
                    }
                }
                else -> error("Unknown command in glyph $name")
            }
        }
        return path
    }

    private companion object {
        val TOKEN = Regex("[A-Z]|-?[0-9]+(\\.[0-9]+)?")
    }
}

/** A group of glyphs to trace, e.g. the letters. */
class GlyphSet(val title: Int, val glyphs: List<Glyph>, coverIndex: Int = 0) {
    val cover = glyphs[coverIndex]
}

private fun starSpec(): String {
    val points = (0..10).map { i ->
        val a = Math.toRadians(-90.0 + 36 * (i % 10))
        val r = if (i % 2 == 0) 38.0 else 15.5
        "%.1f %.1f".format(java.util.Locale.ROOT, 50 + r * Math.cos(a), 54 + r * Math.sin(a))
    }
    return "M " + points.joinToString(" L ")
}

private fun spiralSpec(): String {
    val points = (0..120).map { i ->
        val t = i / 120.0
        val a = t * 2.75 * 2 * Math.PI
        val r = 3 + t * 33
        "%.1f %.1f".format(java.util.Locale.ROOT, 50 + r * Math.cos(a), 52 + r * Math.sin(a))
    }
    return "M " + points.joinToString(" L ")
}

val GLYPH_SETS = listOf(
    GlyphSet(
        R.string.trace_letters,
        listOf(
            Glyph("A", "M50 15 L22 85 | M50 15 L78 85 | M33 57 L67 57"),
            Glyph("B", "M28 15 L28 85 | M28 15 L52 15 E52 32.5 20 17.5 -90 180 L28 50 | M28 50 L56 50 E56 67.5 22 17.5 -90 180 L28 85"),
            Glyph("C", "E50 50 30 35 -40 -280"),
            Glyph("D", "M28 15 L28 85 | M28 15 L45 15 E45 50 30 35 -90 180 L28 85"),
            Glyph("E", "M28 15 L28 85 | M28 15 L72 15 | M28 50 L64 50 | M28 85 L72 85"),
            Glyph("F", "M28 15 L28 85 | M28 15 L72 15 | M28 50 L64 50"),
            Glyph("G", "E50 50 30 35 -40 -320 L56 50"),
            Glyph("H", "M25 15 L25 85 | M75 15 L75 85 | M25 50 L75 50"),
            Glyph("I", "M50 15 L50 85 | M35 15 L65 15 | M35 85 L65 85"),
            Glyph("J", "M65 15 L65 65 E47 65 18 20 0 180"),
            Glyph("K", "M28 15 L28 85 | M72 15 L28 57 | M42 44 L74 85"),
            Glyph("L", "M30 15 L30 85 L72 85"),
            Glyph("M", "M22 85 L22 15 L50 60 L78 15 L78 85"),
            Glyph("N", "M25 85 L25 15 L75 85 L75 15"),
            Glyph("O", "E50 50 30 35 -90 -360"),
            Glyph("P", "M28 15 L28 85 | M28 15 L52 15 E52 33 22 18 -90 180 L28 51"),
            Glyph("Q", "E50 50 30 35 -90 -360 | M58 66 L80 88"),
            Glyph("R", "M28 15 L28 85 | M28 15 L52 15 E52 33 22 18 -90 180 L28 51 | M48 51 L74 85"),
            Glyph("S", "E50 32.5 22 17.5 -20 -250 E50 67.5 24 17.5 -90 250"),
            Glyph("T", "M20 15 L80 15 | M50 15 L50 85"),
            Glyph("U", "M25 15 L25 60 E50 60 25 25 180 -180 L75 15"),
            Glyph("V", "M22 15 L50 85 L78 15"),
            Glyph("W", "M15 15 L32 85 L50 35 L68 85 L85 15"),
            Glyph("X", "M25 15 L75 85 | M75 15 L25 85"),
            Glyph("Y", "M22 15 L50 50 L50 85 | M78 15 L50 50"),
            Glyph("Z", "M25 15 L75 15 L25 85 L75 85"),
        ),
    ),
    GlyphSet(
        R.string.trace_numbers,
        listOf(
            Glyph("0", "E50 50 26 35 -90 -360"),
            Glyph("1", "M35 30 L55 15 L55 85"),
            Glyph("2", "E50 35 23 20 200 180 L25 85 L75 85"),
            Glyph("3", "E48 32.5 22 17.5 200 250 E48 67.5 24 17.5 -90 250"),
            Glyph("4", "M55 15 L22 62 L80 62 | M62 15 L62 85"),
            Glyph("5", "M72 15 L34 15 L30.3 45.7 E48 62 25 23 -135 260"),
            Glyph("6", "M68 18 Q32 30 28 64 E50 64 22 21 180 360"),
            Glyph("7", "M25 15 L75 15 L42 85"),
            Glyph("8", "E50 32 19 17 -90 -360 | E50 67 23 18 -90 360"),
            Glyph("9", "E50 36 22 21 0 -360 L72 85"),
        ),
    ),
    GlyphSet(
        R.string.trace_shapes,
        listOf(
            Glyph("line", "M15 50 L85 50"),
            Glyph("zigzag", "M10 65 L25 35 L40 65 L55 35 L70 65 L85 35"),
            Glyph("wave", "M12.5 50 Q25 20 37.5 50 Q50 80 62.5 50 Q75 20 87.5 50"),
            Glyph("circle", "E50 50 33 33 -90 360"),
            Glyph("square", "M20 20 L80 20 L80 80 L20 80 L20 20"),
            Glyph("triangle", "M50 15 L85 80 L15 80 L50 15"),
            Glyph("heart", "M50 85 L18.3 44.5 E33 36 17 17 150 210 E67 36 17 17 180 210 L50 85"),
            Glyph("star", starSpec()),
            Glyph("spiral", spiralSpec()),
        ),
        coverIndex = 7,
    ),
)
