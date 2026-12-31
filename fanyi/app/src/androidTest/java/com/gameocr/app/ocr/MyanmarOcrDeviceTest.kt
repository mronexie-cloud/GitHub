package com.gameocr.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gameocr.app.data.AndroidKeystoreSettingsSecretCipher
import com.gameocr.app.data.OcrEngineKind
import com.gameocr.app.data.Settings
import com.gameocr.app.data.SettingsRepository
import java.io.File
import java.text.Normalizer
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reads the drawn Burmese phone screens in androidTest/assets/myanmar with the real engine and
 * compares every line with the text it was drawn from. Results also go to burmese-ocr.txt.
 */
@RunWith(AndroidJUnit4::class)
class MyanmarOcrDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val settings = Settings(sourceLang = "my", targetLang = "zh-TW", ocrEngine = OcrEngineKind.MYANMAR)
    private val report = StringBuilder()

    private class Truth(val text: String, val box: Rect)
    private class Score(var errors: Int = 0, var letters: Int = 0, var exact: Int = 0, var lines: Int = 0, var stray: Int = 0) {
        val rate get() = if (letters == 0) 0.0 else errors.toDouble() / letters
        fun add(other: Score) {
            errors += other.errors; letters += other.letters; exact += other.exact; lines += other.lines; stray += other.stray
        }
    }

    @Test
    fun readsBurmeseScreens() = runBlocking {
        val engine = MyanmarOcrEngine(
            context,
            MlKitOcrEngine(context, MlKitOcrModuleManager(context)),
            SettingsRepository(context, AndroidKeystoreSettingsSecretCipher(context)),
        )
        val assets = instrumentation.context.assets
        val full = Score()
        val cropped = Score()
        try {
            for (file in assets.list("myanmar")!!.filter { it.endsWith(".png") }.sorted()) {
                val name = file.removeSuffix(".png")
                val bitmap = assets.open("myanmar/$file").use { BitmapFactory.decodeStream(it) }
                val truth = truth(assets.open("myanmar/$name.json").use { it.readBytes().decodeToString() })
                full.add(read(engine, name, bitmap, truth))

                // The same screen as two smaller picked areas.
                for ((index, top) in listOf(300, 1300).withIndex()) {
                    val area = Rect(0, top, bitmap.width, top + 900)
                    val inside = truth.filter { area.contains(it.box) }
                        .map { Truth(it.text, Rect(it.box).apply { offset(0, -top) }) }
                    if (inside.isEmpty()) continue
                    val part = Bitmap.createBitmap(bitmap, area.left, area.top, area.width(), area.height())
                    cropped.add(read(engine, "$name area ${index + 1}", part, inside, countStray = false))
                }
            }
        } finally {
            engine.close()
        }
        line("TOTAL full screens: ${summary(full)}")
        line("TOTAL picked areas: ${summary(cropped)}")
        File(context.getExternalFilesDir(null), "burmese-ocr.txt").writeText(report.toString())
        assertTrue("full screens: ${summary(full)}", full.rate < 0.04 && full.stray == 0)
        assertTrue("picked areas: ${summary(cropped)}", cropped.rate < 0.07)
    }

    private suspend fun read(
        engine: OcrEngine, name: String, bitmap: Bitmap, truth: List<Truth>, countStray: Boolean = true,
    ): Score {
        val started = System.nanoTime()
        val blocks = engine.recognize(bitmap, OcrEngineKind.MYANMAR, settings)
        val elapsed = (System.nanoTime() - started) / 1_000_000
        val score = Score()
        val burmese = blocks.filter { it.recognizedLanguage == "my" }
        for (expected in truth) {
            val hits = burmese.filter { block ->
                val b = block.boundingBox
                val overlap = minOf(b.right, expected.box.right) - maxOf(b.left, expected.box.left)
                b.exactCenterY().toInt() in expected.box.top - 2..expected.box.bottom + 2 && overlap * 2 > b.width()
            }.sortedBy { it.boundingBox.left }
            val wanted = normal(expected.text)
            val got = normal(hits.joinToString(" ") { it.text })
            val errors = minOf(distance(wanted, got), wanted.length)
            score.errors += errors
            score.letters += wanted.length
            score.lines++
            if (errors == 0) score.exact++ else line("  $errors  ${expected.text}  =>  ${hits.joinToString(" ") { it.text }}")
        }
        if (countStray) {
            burmese.filter { block -> truth.none { Rect.intersects(it.box, block.boundingBox) } }.forEach {
                score.stray++
                line("  stray ${it.boundingBox} ${it.text}")
            }
        }
        blocks.filter { it.recognizedLanguage != "my" }.forEach { line("  other script: ${it.text}") }
        line("$name: ${summary(score)}, $elapsed ms, ${blocks.size} blocks")
        return score
    }

    private fun truth(json: String): List<Truth> {
        val lines = JSONArray(json)
        return (0 until lines.length()).map { lines.getJSONObject(it) }.map {
            val b = it.getJSONArray("b")
            Truth(it.getString("t"), Rect(b.getInt(0), b.getInt(1), b.getInt(2), b.getInt(3)))
        }.filter { line -> line.text.any { it in '\u1000'..'\u109f' } }
    }

    private fun summary(score: Score) = "wrong letters %.2f%%, exact lines %d/%d, stray lines %d"
        .format(score.rate * 100, score.exact, score.lines, score.stray)

    private fun line(text: String) {
        report.appendLine(text)
        Log.i("BurmeseOcrTest", text)
    }

    private fun normal(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
        .replace(Regex("[\\s\\u200b]+"), "").replace("…", "...")

    private fun distance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                current[j] = minOf(
                    previous[j] + 1, current[j - 1] + 1, previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1,
                )
            }
            previous = current
        }
        return previous[b.length]
    }
}
