package com.mahjongpur.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.mahjongpur.app.game.FACE_COUNT
import kotlin.math.cos
import kotlin.math.sin

/** Height of a tile face relative to its width. */
const val TILE_RATIO = 1.28f

/** Visible tile thickness to the right and below, relative to the width. */
const val EDGE_X = 0.05f
const val EDGE_Y = 0.10f

/** Faces told apart by a numeral in their upper half. */
val CHARACTER_FACES = 18..26

/** Draws all tile designs once per size. The artwork is code, there are no image assets. */
class TileArt(val width: Float) {
    val height = width * TILE_RATIO
    private val faces = arrayOfNulls<ImageBitmap>(FACE_COUNT)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun face(i: Int): ImageBitmap = faces[i] ?: tile(false) { drawFace(it, i) }.also { faces[i] = it }
    val back: ImageBitmap by lazy { tile(true, ::drawBack) }

    private fun tile(concealed: Boolean, content: (Canvas) -> Unit): ImageBitmap {
        val w = width
        val h = height
        val bitmap = Bitmap.createBitmap((w * (1 + EDGE_X)).toInt() + 1, (h + w * EDGE_Y).toInt() + 1, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val r = w * 0.13f
        val gap = w * 0.012f
        fill(JADE_DARK)
        c.drawRoundRect(RectF(gap, gap, w * (1 + EDGE_X), h + w * EDGE_Y), r, r, paint)
        fill(JADE)
        c.drawRoundRect(RectF(gap, gap, w * (1 + EDGE_X * 0.75f), h + w * EDGE_Y * 0.7f), r, r, paint)
        fill(0xFFD8CBB2.toInt())
        c.drawRoundRect(RectF(gap, gap, w * (1 + EDGE_X * 0.4f), h + w * EDGE_Y * 0.4f), r, r, paint)
        val front = RectF(gap, gap, w - gap, h - gap)
        val top = if (concealed) 0xFF3B9580.toInt() else 0xFFFFFBF2.toInt()
        val bottom = if (concealed) JADE_DARK else 0xFFF1E6D0.toInt()
        fill(top)
        paint.shader = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP)
        c.drawRoundRect(front, r, r, paint)
        stroke(if (concealed) JADE_DARK else 0xFFCDBE9F.toInt(), w * 0.018f)
        c.drawRoundRect(front, r, r, paint)
        content(c)
        return bitmap.asImageBitmap()
    }

    private fun fill(color: Int) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = color
    }

    private fun stroke(color: Int, width: Float) {
        fill(color)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.ROUND
    }

    private fun text(c: Canvas, s: String, x: Float, centerY: Float, size: Float, color: Int, serif: Boolean = true) {
        fill(color)
        paint.textSize = size
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.SANS_SERIF, Typeface.BOLD)
        c.drawText(s, x, centerY - (paint.ascent() + paint.descent()) / 2, paint)
    }

    /** Latin index, so nobody has to read Chinese numerals to play. */
    private fun corner(c: Canvas, s: String, color: Int) =
        text(c, s, width * 0.15f, height * 0.125f, width * 0.2f, color, serif = false)

    private fun drawBack(c: Canvas) {
        stroke(0x66F6EEDF, width * 0.03f)
        val m = width * 0.13f
        c.drawRoundRect(RectF(m, m, width - m, height - m), width * 0.07f, width * 0.07f, paint)
        for (k in 1..3) c.drawCircle(width / 2, height / 2, width * 0.085f * k, paint)
    }

    private fun drawFace(c: Canvas, i: Int) = when {
        i < 9 -> dots(c, i + 1)
        i < 18 -> bamboo(c, i - 8)
        i < 27 -> {
            text(c, "一二三四五六七八九"[i - 18].toString(), width * 0.53f, height * 0.31f, width * 0.46f, INK)
            text(c, "萬", width * 0.53f, height * 0.69f, width * 0.5f, RED)
            corner(c, "${i - 17}", INK)
        }
        i < 31 -> {
            text(c, "東南西北"[i - 27].toString(), width / 2, height * 0.54f, width * 0.74f, INK)
            corner(c, "ESWN"[i - 27].toString(), INK)
        }
        i == 31 -> text(c, "中", width / 2, height / 2, width * 0.82f, RED)
        i == 32 -> text(c, "發", width / 2, height / 2, width * 0.76f, GREEN)
        i == 33 -> {
            stroke(BLUE, width * 0.07f)
            c.drawRect(width * 0.22f, height * 0.2f, width * 0.78f, height * 0.8f, paint)
            stroke(BLUE, width * 0.025f)
            c.drawRect(width * 0.32f, height * 0.28f, width * 0.68f, height * 0.72f, paint)
        }
        i < 38 -> flower(c, i - 34)
        else -> season(c, i - 38)
    }

    private fun dots(c: Canvas, n: Int) {
        val l = .27f
        val r = .73f
        val at: List<Pair<Float, Float>> = when (n) {
            1 -> listOf(.5f to .5f)
            2 -> listOf(.5f to .29f, .5f to .71f)
            3 -> listOf(.27f to .25f, .5f to .5f, .73f to .75f)
            4 -> listOf(l to .3f, r to .3f, l to .7f, r to .7f)
            5 -> listOf(l to .25f, r to .25f, .5f to .5f, l to .75f, r to .75f)
            6 -> listOf(l to .24f, r to .24f, l to .5f, r to .5f, l to .76f, r to .76f)
            7 -> listOf(.24f to .19f, .5f to .28f, .76f to .37f, l to .61f, r to .61f, l to .83f, r to .83f)
            8 -> (0..3).flatMap { listOf(l to .17f + .22f * it, r to .17f + .22f * it) }
            else -> (0..2).flatMap { row -> (0..2).map { (.22f + .28f * it) to (.23f + .27f * row) } }
        }
        val radius = width * when (n) {
            1 -> .31f
            2 -> .19f
            3, 4 -> .155f
            5, 6 -> .14f
            else -> .118f
        }
        at.forEachIndexed { k, (x, y) ->
            val color = when {
                n == 1 -> RED
                n == 7 && k < 3 -> GREEN
                n == 9 -> listOf(BLUE, RED, GREEN)[k / 3]
                n % 2 == 1 && k == n / 2 -> RED
                k % 2 == 0 -> BLUE
                else -> GREEN
            }
            fill(color)
            c.drawCircle(x * width, y * height, radius, paint)
            fill(IVORY)
            c.drawCircle(x * width, y * height, radius * .62f, paint)
            fill(color)
            c.drawCircle(x * width, y * height, radius * .36f, paint)
        }
        if (n == 1) {
            fill(IVORY)
            spokes(12) { dx, dy -> c.drawCircle(width / 2 + radius * .81f * dx, height / 2 + radius * .81f * dy, width * .025f, paint) }
        }
    }

    private fun bamboo(c: Canvas, n: Int) {
        if (n == 1) {
            stick(c, .5f, .55f, .3f, GREEN, .17f)
            leaf(c, .53f, .42f, 1f)
            leaf(c, .47f, .56f, -1f)
            corner(c, "1", GREEN)
            return
        }
        val rows = when (n) {
            2 -> listOf(1, 1)
            3 -> listOf(1, 2)
            4 -> listOf(2, 2)
            5 -> listOf(2, 1, 2)
            6 -> listOf(3, 3)
            7 -> listOf(1, 3, 3)
            8 -> listOf(4, 4)
            else -> listOf(3, 3, 3)
        }
        val half = if (rows.size == 2) .17f else .115f
        rows.forEachIndexed { r, count ->
            val y = (r + .5f) / rows.size * .84f + .08f
            for (k in 0 until count) {
                val x = .5f + (k - (count - 1) / 2f) * if (count == 4) .2f else .27f
                val red = (n == 5 && r == 1) || (n == 7 && r == 0) || (n == 9 && k == 1)
                val blue = (n == 8 && k in 1..2) || (n == 3 && r == 0) || (n == 6 && k == 1)
                stick(c, x, y, half, if (red) RED else if (blue) BLUE else GREEN, if (count == 4) .1f else .12f)
            }
        }
    }

    private fun stick(c: Canvas, x: Float, y: Float, half: Float, color: Int, thick: Float) {
        stroke(color, width * thick)
        val inset = width * thick / 2
        c.drawLine(x * width, (y - half) * height + inset, x * width, (y + half) * height - inset, paint)
        stroke(IVORY, width * .022f)
        c.drawLine((x - thick / 2) * width, y * height, (x + thick / 2) * width, y * height, paint)
        c.drawLine(x * width, (y - half * .65f) * height, x * width, (y - half * .3f) * height, paint)
        c.drawLine(x * width, (y + half * .3f) * height, x * width, (y + half * .65f) * height, paint)
    }

    private fun leaf(c: Canvas, x: Float, y: Float, side: Float) {
        fill(GREEN)
        val p = Path()
        p.moveTo(x * width, y * height)
        p.quadTo((x + side * .12f) * width, (y - .16f) * height, (x + side * .34f) * width, (y - .1f) * height)
        p.quadTo((x + side * .24f) * width, (y + .04f) * height, x * width, y * height)
        c.drawPath(p, paint)
    }

    /** Flowers differ in petal count as well as colour. */
    private fun flower(c: Canvas, k: Int) {
        val petals = listOf(5, 4, 8, 6)[k]
        val color = listOf(0xFFC2336B, 0xFF7A4FB5, 0xFFE08A1E, 0xFF2B7FC4)[k].toInt()
        val size = listOf(.15f, .17f, .1f, .125f)[k] * width
        fill(color)
        spokes(petals) { dx, dy -> c.drawCircle(width / 2 + width * .22f * dx, height / 2 + width * .22f * dy, size, paint) }
        fill(0xFFFFD66B.toInt())
        c.drawCircle(width / 2, height / 2, width * .1f, paint)
    }

    private fun season(c: Canvas, k: Int) {
        val x = width / 2
        val y = height / 2
        when (k) {
            0 -> {
                stroke(SUN, width * .06f)
                spokes(8) { dx, dy ->
                    c.drawLine(x + dx * width * .28f, y + dy * width * .28f, x + dx * width * .38f, y + dy * width * .38f, paint)
                }
                fill(SUN)
                c.drawCircle(x, y, width * .2f, paint)
            }
            1 -> {
                val moon = Path().apply { addCircle(x, y, width * .32f, Path.Direction.CW) }
                val cut = Path().apply { addCircle(x + width * .15f, y - width * .08f, width * .27f, Path.Direction.CW) }
                moon.op(cut, Path.Op.DIFFERENCE)
                fill(0xFF44549C.toInt())
                c.drawPath(moon, paint)
            }
            2 -> {
                stroke(0xFF2A9DB8.toInt(), width * .05f)
                spokes(6) { dx, dy ->
                    c.drawLine(x, y, x + dx * width * .35f, y + dy * width * .35f, paint)
                    val bx = x + dx * width * .2f
                    val by = y + dy * width * .2f
                    for (s in listOf(-1f, 1f)) {
                        c.drawLine(bx, by, bx + (dx * .5f - s * dy * .87f) * width * .12f, by + (dy * .5f + s * dx * .87f) * width * .12f, paint)
                    }
                }
            }
            else -> {
                val s = width * .38f
                val p = Path()
                p.moveTo(x, y - s)
                p.cubicTo(x + s, y - s * .5f, x + s * .8f, y + s * .6f, x, y + s * .75f)
                p.cubicTo(x - s * .8f, y + s * .6f, x - s, y - s * .5f, x, y - s)
                fill(LEAF)
                c.drawPath(p, paint)
                stroke(LEAF, width * .05f)
                c.drawLine(x, y + s * .75f, x, y + s * 1.05f, paint)
                stroke(IVORY, width * .03f)
                c.drawLine(x, y - s * .55f, x, y + s * .6f, paint)
                for (t in listOf(-.15f, .2f)) for (d in listOf(-1f, 1f)) {
                    c.drawLine(x, y + s * (t + .2f), x + d * s * .4f, y + s * (t - .1f), paint)
                }
            }
        }
    }

    private fun spokes(n: Int, draw: (Float, Float) -> Unit) {
        for (i in 0 until n) {
            val a = i * 2 * Math.PI / n - Math.PI / 2
            draw(cos(a).toFloat(), sin(a).toFloat())
        }
    }

    private companion object {
        const val INK = 0xFF1D2A33.toInt()
        const val RED = 0xFFC8321F.toInt()
        const val GREEN = 0xFF1E7A4C.toInt()
        const val BLUE = 0xFF23508F.toInt()
        const val IVORY = 0xFFFBF4E6.toInt()
        const val JADE = 0xFF2F7D6B.toInt()
        const val JADE_DARK = 0xFF1C5447.toInt()
        const val SUN = 0xFFE0A01E.toInt()
        const val LEAF = 0xFFB5541F.toInt()
    }
}
