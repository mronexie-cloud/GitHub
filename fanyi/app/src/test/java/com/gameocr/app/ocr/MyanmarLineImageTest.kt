package com.gameocr.app.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyanmarLineImageTest {
    private val width = 300
    private val height = 160

    /** Letters are 20 px squares; a mark is a small dash above or below them. */
    private fun screen(background: Int, ink: Int, draw: (rect: (Int, Int, Int, Int) -> Unit) -> Unit): IntArray {
        val pixels = IntArray(width * height) { background }
        draw { l, t, r, b -> for (y in t until b) for (x in l until r) pixels[y * width + x] = ink }
        return pixels
    }

    private fun crop(pixels: IntArray, area: MyanmarBox) =
        IntArray(area.width * area.height) { i -> pixels[(area.top + i / area.width) * width + area.left + i % area.width] }

    private fun prepare(pixels: IntArray, box: MyanmarBox, all: List<MyanmarBox> = listOf(box)): MyanmarLine? {
        val area = MyanmarLineImage.area(box, width, height)
        return MyanmarLineImage.prepare(crop(pixels, area), area, box, MyanmarLineImage.limits(box, all))
    }

    private fun letters(rect: (Int, Int, Int, Int) -> Unit, top: Int) {
        for (x in 40 until 240 step 30) rect(x, top, x + 20, top + 20)
    }

    @Test
    fun cropIncludesMarksOutsideTheDetectorBox_onLightAndDarkBackgrounds() {
        for ((background, ink) in listOf(0xFFFFFFFF.toInt() to 0xFF202020.toInt(), 0xFF101418.toInt() to 0xFFE9EDEF.toInt(), 0xFF0084FF.toInt() to 0xFFFFFFFF.toInt())) {
            val pixels = screen(background, ink) { rect ->
                letters(rect, 60)
                rect(70, 50, 90, 55) // mark above
                rect(130, 84, 150, 90) // mark below
            }
            val line = prepare(pixels, MyanmarBox(35, 54, 245, 86))
            assertNotNull(line)
            assertEquals(MyanmarBox(40, 50, 240, 90), line!!.inkBox)
            assertEquals(MyanmarLineImage.LINE_HEIGHT + 16, line.height)
            assertEquals("padding is white", -1, line.pixels[0].toInt())
            assertTrue("ink is black", line.pixels.any { it.toInt() == 0 })
        }
    }

    @Test
    fun marksOfTheNextLineAreRemoved() {
        val pixels = screen(0xFFFFFFFF.toInt(), 0xFF000000.toInt()) { rect ->
            letters(rect, 40)
            rect(100, 64, 110, 70) // below line 1
            rect(160, 76, 180, 81) // above line 2
            letters(rect, 86)
        }
        val first = MyanmarBox(35, 32, 245, 78)
        val second = MyanmarBox(35, 72, 245, 114)
        assertEquals(MyanmarBox(40, 40, 240, 70), prepare(pixels, first, listOf(first, second))!!.inkBox)
        assertEquals(MyanmarBox(40, 76, 240, 106), prepare(pixels, second, listOf(first, second))!!.inkBox)
    }

    @Test
    fun emptyAreaGivesNothing() {
        assertNull(prepare(screen(0xFF808080.toInt(), 0) { }, MyanmarBox(35, 54, 245, 86)))
    }

    @Test
    fun merger_joinsPiecesOfOneLineOnly() {
        val merged = MyanmarBoxMerger.merge(
            listOf(
                MyanmarBox(40, 100, 200, 150), MyanmarBox(215, 104, 400, 152), // same line
                MyanmarBox(60, 110, 90, 130), // piece inside
                MyanmarBox(40, 160, 300, 210), // next line
                MyanmarBox(700, 100, 900, 150), // another column
            ),
        ).sortedWith(compareBy({ it.top }, { it.left }))
        assertEquals(
            listOf(MyanmarBox(40, 100, 400, 152), MyanmarBox(700, 100, 900, 150), MyanmarBox(40, 160, 300, 210)), merged,
        )
    }

    @Test
    fun resize_keepsTheAverage() {
        val source = FloatArray(12 * 8) { if ((it % 12) < 6) 1f else 0f }
        val small = MyanmarLineImage.resize(source, 12, 0, 0, 12, 8, 4, 4)
        assertEquals(0.5f, small.average().toFloat(), 0.001f)
        val large = MyanmarLineImage.resize(source, 12, 0, 0, 12, 8, 24, 16)
        assertEquals(0.5f, large.average().toFloat(), 0.02f)
    }

    @Test
    fun lowLastLineOfAWrappedSentenceGetsTheHeightOfTheLineAbove() {
        val line = MyanmarBox(40, 100, 900, 175)
        val last = MyanmarBox(40, 215, 110, 250)
        val next = MyanmarBox(40, 400, 900, 475)
        val even = MyanmarLineHeights.even(listOf(line, last, next))
        assertEquals(line, even[0])
        assertEquals(next, even[2])
        assertTrue("$even", even[1].height >= 60 && even[1].top > line.bottom && even[1].bottom < next.top)
        assertEquals(last.left to last.right, even[1].left to even[1].right)
        // Far below, or beside it: another text.
        val far = MyanmarBox(40, 260, 110, 295)
        val beside = MyanmarBox(1000, 215, 1100, 250)
        assertEquals(listOf(line, far), MyanmarLineHeights.even(listOf(line, far)))
        assertEquals(listOf(line, beside), MyanmarLineHeights.even(listOf(line, beside)))
    }

    @Test
    fun piecesOfOneLineJoinEvenWhenOneIsMuchTaller() {
        // Two pieces of one printed line, a stray mark under it, and a box over two lines next to one of them.
        assertEquals(
            listOf(MyanmarBox(70, 510, 931, 627)),
            MyanmarBoxMerger.merge(listOf(MyanmarBox(445, 510, 931, 627), MyanmarBox(70, 545, 453, 606))),
        )
        assertEquals(
            listOf(MyanmarBox(64, 154, 687, 226)),
            MyanmarBoxMerger.merge(listOf(MyanmarBox(64, 154, 687, 226), MyanmarBox(296, 204, 383, 238))),
        )
        val twoLines = listOf(MyanmarBox(40, 100, 500, 240), MyanmarBox(510, 100, 900, 165))
        assertEquals(twoLines.toSet(), MyanmarBoxMerger.merge(twoLines).toSet())
    }
}
