package com.gameocr.app.ocr

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Integer rectangle [left, right) x [top, bottom) in screen pixels. */
internal data class MyanmarBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/** A black-on-white 8-bit picture of one text line, and where its ink sits on the screen. */
internal class MyanmarLine(val pixels: ByteArray, val width: Int, val height: Int, val inkBox: MyanmarBox)

/** Joins detector pieces of one printed line; the detector often splits long Burmese lines. */
internal object MyanmarBoxMerger {
    private const val MAX_GAP = 0.9f

    fun merge(boxes: List<MyanmarBox>): List<MyanmarBox> {
        var current = boxes.sortedByDescending { it.width.toLong() * it.height }
        while (true) {
            var changed = false
            val out = mutableListOf<MyanmarBox>()
            for (box in current) {
                val index = out.indexOfFirst { related(box, it) != Relation.NONE }
                if (index < 0) {
                    out += box
                    continue
                }
                val other = out[index]
                if (related(box, other) == Relation.SAME_LINE) {
                    out[index] = MyanmarBox(
                        min(box.left, other.left), min(box.top, other.top),
                        max(box.right, other.right), max(box.bottom, other.bottom),
                    )
                }
                changed = true
            }
            current = out
            if (!changed) return current
        }
    }

    private enum class Relation { NONE, INSIDE, SAME_LINE }

    private fun related(a: MyanmarBox, b: MyanmarBox): Relation {
        val gap = max(a.left, b.left) - min(a.right, b.right)
        val vertical = min(a.bottom, b.bottom) - max(a.top, b.top)
        val small = min(a.height, b.height)
        val large = max(a.height, b.height)
        val centers = abs((a.top + a.bottom) - (b.top + b.bottom)) / 2f
        val alike = vertical > 0.6f * small && large < 1.6f * small
        // One piece can be much taller, with marks above and below, and still sit on the same middle.
        // A box over two lines cannot: its middle lies between them.
        val aligned = centers < 0.3f * small && large < 2.2f * small && a.width > a.height && b.width > b.height
        if ((alike || aligned) && gap < MAX_GAP * small) return Relation.SAME_LINE
        val inside = gap < 0 && vertical > 0.5f * a.height && a.height < 0.75f * b.height && -gap > 0.7f * a.width
        return if (inside) Relation.INSIDE else Relation.NONE
    }
}

/**
 * Boxes hug the ink, so the last line of a wrapped sentence can be much lower than the line above it
 * ("လေ" has no marks above or below). It then looked like a separate text and was translated on its own.
 * Such a line gets most of the height of the line it follows.
 */
internal object MyanmarLineHeights {
    private const val WANTED = 0.9f

    fun even(boxes: List<MyanmarBox>): List<MyanmarBox> = boxes.map { box ->
        val above = boxes.filter { it.bottom <= box.top && overlaps(it, box) }.maxByOrNull { it.bottom }
        val gap = above?.let { box.top - it.bottom } ?: return@map box
        val missing = (above.height * WANTED).toInt() - box.height
        if (gap > above.height || missing <= 0) return@map box
        val below = boxes.filter { it.top >= box.bottom && overlaps(it, box) }.minOfOrNull { it.top }
        val up = minOf(missing / 2, gap / 2)
        val down = minOf(missing - up, if (below == null) missing else (below - box.bottom) / 2)
        MyanmarBox(box.left, box.top - up, box.right, box.bottom + down)
    }

    private fun overlaps(a: MyanmarBox, b: MyanmarBox): Boolean =
        (minOf(a.right, b.right) - maxOf(a.left, b.left)) * 2 > minOf(a.width, b.width)
}

/**
 * zlc 全能翻譯: cuts one text line out of a screenshot for the Burmese recognizer.
 *
 * Burmese stacks marks above and below the letters, so a detector box usually clips them or catches
 * pieces of the next line; both ruin recognition. The base letters are found first (the densest rows),
 * then the crop grows upwards and downwards over the marks and stops at the empty rows between lines.
 * Any background colour works: ink is the distance from the most common colour in the box.
 */
internal object MyanmarLineImage {
    const val LINE_HEIGHT = 56
    private const val PADDING = 8
    private const val GROW = 0.25f
    private const val INK = 0.4f
    private const val MAX_UP = 1.15f
    private const val MAX_DOWN = 1.25f
    private const val ROW_GAP = 0.16f
    private const val MIN_CONTRAST = 24f

    /**
     * @param region ARGB pixels of [area] of the screenshot
     * @param box detector box, inside [area]
     * @param limits see [limits]; shapes centred outside belong to another line
     */
    fun prepare(
        region: IntArray,
        area: MyanmarBox,
        box: MyanmarBox,
        limits: IntRange = Int.MIN_VALUE..Int.MAX_VALUE,
    ): MyanmarLine? {
        val w = area.width
        val h = area.height
        if (w < 4 || h < 4 || region.size < w * h) return null
        val coreTop = (box.top - area.top).coerceIn(0, h - 1)
        val coreBottom = (box.bottom - area.top).coerceIn(coreTop + 1, h)
        val coreLeft = (box.left - area.left).coerceIn(0, w - 1)
        val coreRight = (box.right - area.left).coerceIn(coreLeft + 1, w)
        val background = dominantColor(region, w, coreLeft, coreTop, coreRight, coreBottom)

        val distance = FloatArray(w * h)
        for (i in distance.indices) {
            val p = region[i]
            distance[i] = maxOf(
                abs(((p shr 16) and 0xFF) - background[0]),
                abs(((p shr 8) and 0xFF) - background[1]),
                abs((p and 0xFF) - background[2]),
            )
        }
        val contrast = contrast(distance, w, coreTop, coreBottom)
        if (contrast < MIN_CONTRAST) return null
        for (i in distance.indices) distance[i] = (distance[i] / contrast).coerceAtMost(1f)

        val shapes = Shapes(distance, w, h)
        val limitTop = if (limits.first == Int.MIN_VALUE) -1 else limits.first - area.top
        val limitBottom = if (limits.last == Int.MAX_VALUE) h + 1 else limits.last - area.top
        if (limitTop > 0 || limitBottom < h) {
            shapes.erase { minY, maxY -> (minY + maxY) / 2 < limitTop || (minY + maxY) / 2 > limitBottom }
        }

        val rows = IntArray(h) { y -> (0 until w).count { x -> distance[y * w + x] > INK } }
        val boxHeight = box.height
        val letters = letterRows(rows, coreTop, coreBottom, boxHeight, (boxHeight * GROW).toInt() + 1)
        val (start, end) = letters
        val xHeight = end - start
        val gap = max(1, (ROW_GAP * xHeight * 2).roundToInt())
        val top = walk(rows, start, -1, max(0, start - (MAX_UP * xHeight).toInt()), gap)
        val bottom = walk(rows, end - 1, 1, min(h, end + (MAX_DOWN * xHeight).toInt()), gap) + 1
        // Marks of the lines above and below: shapes cut by the crop edge that never reach the letters.
        val cutTop = top == 0 || rows[top - 1] > 0
        val cutBottom = bottom == h || rows[bottom] > 0
        if (cutTop || cutBottom) {
            shapes.erase { minY, maxY ->
                (cutTop && minY <= top && maxY < start) || (cutBottom && maxY >= bottom - 1 && minY >= end)
            }
        }

        var inkTop = -1
        var inkBottom = -1
        var inkLeft = w
        var inkRight = -1
        for (y in top until bottom) for (x in 0 until w) {
            if (distance[y * w + x] <= INK) continue
            if (inkTop < 0) inkTop = y
            inkBottom = y
            if (x < inkLeft) inkLeft = x
            if (x > inkRight) inkRight = x
        }
        val inkW = inkRight - inkLeft + 1
        val inkH = inkBottom - inkTop + 1
        if (inkTop < 0 || inkH < 4 || inkW < 3) return null

        val outW = (inkW * LINE_HEIGHT / inkH.toFloat()).roundToInt().coerceIn(4, MAX_LINE_WIDTH)
        val scaled = resize(distance, w, inkLeft, inkTop, inkW, inkH, outW, LINE_HEIGHT)
        val fullW = outW + PADDING * 2
        val fullH = LINE_HEIGHT + PADDING * 2
        val pixels = ByteArray(fullW * fullH) { WHITE }
        for (y in 0 until LINE_HEIGHT) for (x in 0 until outW) {
            val value = (255f - scaled[y * outW + x].coerceIn(0f, 1f) * 255f).roundToInt()
            pixels[(y + PADDING) * fullW + x + PADDING] = value.toByte()
        }
        return MyanmarLine(
            pixels, fullW, fullH,
            MyanmarBox(area.left + inkLeft, area.top + inkTop, area.left + inkRight + 1, area.top + inkBottom + 1),
        )
    }

    /** The part of the screenshot [prepare] needs for [box]. */
    fun area(box: MyanmarBox, imageWidth: Int, imageHeight: Int): MyanmarBox {
        val growY = (box.height * GROW).toInt() + 1
        val growX = (box.height * 0.15f).toInt()
        return MyanmarBox(
            max(0, box.left - growX), max(0, box.top - growY),
            min(imageWidth, box.right + growX), min(imageHeight, box.bottom + growY),
        )
    }

    /**
     * Screen rows between which the marks of [box] may lie. Lines printed close together have
     * overlapping detector boxes; the middle of the overlap separates their marks.
     */
    fun limits(box: MyanmarBox, others: List<MyanmarBox>): IntRange {
        var top = Int.MIN_VALUE
        var bottom = Int.MAX_VALUE
        val center = (box.top + box.bottom) / 2
        for (other in others) {
            if (other === box) continue
            val shared = min(box.right, other.right) - max(box.left, other.left)
            if (shared < 0.2f * min(box.width, other.width)) continue
            val distance = (other.top + other.bottom) / 2 - center
            if (abs(distance) < 0.35f * max(box.height, other.height)) continue
            if (distance > 0) {
                bottom = min(bottom, max((box.bottom + other.top) / 2, box.top + (box.height * 0.65f).toInt()))
            } else {
                top = max(top, min((box.top + other.bottom) / 2, box.bottom - (box.height * 0.65f).toInt()))
            }
        }
        return top..bottom
    }

    private const val MAX_LINE_WIDTH = 6000
    private const val WHITE: Byte = -1

    private fun dominantColor(region: IntArray, width: Int, l: Int, t: Int, r: Int, b: Int): FloatArray {
        val counts = IntArray(1 shl 15)
        for (y in t until b) for (x in l until r) counts[bucket(region[y * width + x])]++
        val best = counts.indices.maxBy { counts[it] }
        var red = 0L
        var green = 0L
        var blue = 0L
        for (y in t until b) for (x in l until r) {
            val p = region[y * width + x]
            if (bucket(p) != best) continue
            red += (p shr 16) and 0xFF
            green += (p shr 8) and 0xFF
            blue += p and 0xFF
        }
        val n = counts[best].coerceAtLeast(1).toFloat()
        return floatArrayOf(red / n, green / n, blue / n)
    }

    private fun bucket(p: Int): Int =
        (((p shr 19) and 0x1F) shl 10) or (((p shr 11) and 0x1F) shl 5) or ((p shr 3) and 0x1F)

    /** 98th percentile of the distances, so a stray bright pixel does not make the text look faint. */
    private fun contrast(distance: FloatArray, width: Int, top: Int, bottom: Int): Float {
        val histogram = IntArray(256)
        var largest = 0f
        for (i in top * width until bottom * width) {
            histogram[distance[i].toInt().coerceIn(0, 255)]++
            if (distance[i] > largest) largest = distance[i]
        }
        var left = ((bottom - top) * width * 0.02f).toInt()
        var level = 255
        while (level > 0 && left >= histogram[level]) left -= histogram[level--]
        return max(level.toFloat(), largest * 0.6f)
    }

    /** Rows holding the base letters: the densest window, tightened or widened to the dense rows. */
    private fun letterRows(rows: IntArray, coreTop: Int, coreBottom: Int, boxHeight: Int, grow: Int): Pair<Int, Int> {
        val size = max(3, (boxHeight * 0.36f).toInt()).coerceAtMost(rows.size)
        val from = max(0, coreTop - grow / 2)
        val to = min(rows.size - size, coreBottom - size + grow / 2)
        var bestStart = from.coerceAtMost(rows.size - size)
        var bestSum = -1L
        for (s in from..to) {
            var sum = 0L
            for (y in s until s + size) sum += rows[y]
            if (sum > bestSum) {
                bestSum = sum
                bestStart = s
            }
        }
        var start = bestStart
        var end = bestStart + size
        val peak = (start until end).map { rows[it] }.average()
        while (end - start > 4 && rows[start] < 0.45 * peak) start++
        while (end - start > 4 && rows[end - 1] < 0.45 * peak) end--
        while (start > 0 && rows[start - 1] >= 0.55 * peak) start--
        while (end < rows.size && rows[end] >= 0.55 * peak) end++
        return start to end
    }

    /** Last row with ink before an empty gap longer than [maxGap] (or before [limit]). */
    private fun walk(rows: IntArray, from: Int, step: Int, limit: Int, maxGap: Int): Int {
        var last = from
        var empty = 0
        var y = from
        while (if (step < 0) y > limit else y < limit - 1) {
            y += step
            if (rows[y] > 0) {
                last = y
                empty = 0
            } else if (++empty > maxGap) {
                break
            }
        }
        return last
    }

    /** Connected ink shapes of one crop, so whole marks can be erased without cutting through others. */
    private class Shapes(private val ink: FloatArray, private val width: Int, private val height: Int) {
        private val label = IntArray(width * height)
        private val minY = ArrayList<Int>()
        private val maxY = ArrayList<Int>()

        init {
            val stack = IntArray(width * height)
            for (seed in label.indices) {
                if (label[seed] != 0 || ink[seed] <= INK) continue
                minY += seed / width
                maxY += seed / width
                val id = minY.size
                var size = 0
                stack[size++] = seed
                label[seed] = id
                while (size > 0) {
                    val i = stack[--size]
                    val x = i % width
                    val y = i / width
                    if (y > maxY[id - 1]) maxY[id - 1] = y
                    if (y < minY[id - 1]) minY[id - 1] = y
                    for (ny in max(0, y - 1)..min(height - 1, y + 1)) for (nx in max(0, x - 1)..min(width - 1, x + 1)) {
                        val n = ny * width + nx
                        if (label[n] == 0 && ink[n] > INK) {
                            label[n] = id
                            stack[size++] = n
                        }
                    }
                }
            }
        }

        /** Also clears the faint edge around an erased shape, unless it belongs to a kept one. */
        fun erase(foreign: (minY: Int, maxY: Int) -> Boolean) {
            val drop = BooleanArray(minY.size) { foreign(minY[it], maxY[it]) }
            if (drop.none { it }) return
            for (i in label.indices) {
                val id = label[i]
                if (id == 0 || !drop[id - 1]) continue
                val x = i % width
                val y = i / width
                for (ny in max(0, y - 1)..min(height - 1, y + 1)) for (nx in max(0, x - 1)..min(width - 1, x + 1)) {
                    val n = ny * width + nx
                    if (label[n] == 0 || label[n] == id) ink[n] = 0f
                }
            }
        }
    }

    /** Area average when shrinking, bilinear when enlarging. */
    internal fun resize(
        source: FloatArray, stride: Int, left: Int, top: Int, width: Int, height: Int, outW: Int, outH: Int,
    ): FloatArray {
        val horizontal = FloatArray(outW * height)
        val xs = spans(width, outW)
        for (y in 0 until height) for (x in 0 until outW) {
            var sum = 0f
            val span = xs[x]
            for (k in span.weights.indices) sum += span.weights[k] * source[(top + y) * stride + left + span.first + k]
            horizontal[y * outW + x] = sum
        }
        val out = FloatArray(outW * outH)
        val ys = spans(height, outH)
        for (y in 0 until outH) {
            val span = ys[y]
            for (k in span.weights.indices) {
                val weight = span.weights[k]
                val row = (span.first + k) * outW
                for (x in 0 until outW) out[y * outW + x] += weight * horizontal[row + x]
            }
        }
        return out
    }

    private class Span(val first: Int, val weights: FloatArray)

    private fun spans(size: Int, outSize: Int): Array<Span> {
        val scale = size.toFloat() / outSize
        return Array(outSize) { i ->
            if (scale > 1f) {
                val from = i * scale
                val to = min(size.toFloat(), (i + 1) * scale)
                val first = from.toInt().coerceAtMost(size - 1)
                val last = min(size - 1, kotlin.math.ceil(to).toInt() - 1).coerceAtLeast(first)
                val weights = FloatArray(last - first + 1) { k ->
                    (min(to, first + k + 1f) - max(from, (first + k).toFloat())).coerceAtLeast(0f)
                }
                val total = weights.sum().takeIf { it > 0f } ?: 1f
                Span(first, FloatArray(weights.size) { weights[it] / total })
            } else {
                val center = ((i + 0.5f) * scale - 0.5f).coerceIn(0f, size - 1f)
                val first = center.toInt()
                val fraction = center - first
                if (first + 1 >= size || fraction == 0f) Span(first, floatArrayOf(1f))
                else Span(first, floatArrayOf(1f - fraction, fraction))
            }
        }
    }
}
