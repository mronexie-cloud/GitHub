package com.gameocr.app.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gameocr.app.data.OcrEngineKind
import com.gameocr.app.data.Settings
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.nio.FloatBuffer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The three native parts one by one, so a crash on some device shows which one it is. */
@RunWith(AndroidJUnit4::class)
class MyanmarNativePartsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun tesseractReadsBurmese() {
        val root = File(context.cacheDir, "tess")
        val data = File(root, "tessdata").apply { mkdirs() }
        for (name in listOf("mya.traineddata", "eng.traineddata")) {
            context.assets.open("models/myanmar/$name").use { input ->
                File(data, name).outputStream().use { input.copyTo(it) }
            }
        }
        val api = TessBaseAPI()
        assertTrue(api.init(root.absolutePath, "mya+eng", TessBaseAPI.OEM_LSTM_ONLY))
        api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_RAW_LINE)
        val line = line("မင်္ဂလာပါ နေကောင်းလား")
        val pixels = IntArray(line.width * line.height)
        line.getPixels(pixels, 0, line.width, 0, 0, line.width, line.height)
        api.setImage(ByteArray(pixels.size) { (pixels[it] and 0xFF).toByte() }, line.width, line.height, 1, line.width)
        val text = api.getUTF8Text()
        Log.i("BurmeseOcrTest", "tesseract: $text confidence ${api.meanConfidence()}")
        api.recycle()
        assertTrue("read: $text", text.orEmpty().replace(" ", "").contains("နေကောင်းလား"))
    }

    @Test
    fun detectorRuns() {
        val environment = OrtEnvironment.getEnvironment()
        val model = context.assets.open("models/myanmar/det.onnx").use { it.readBytes() }
        environment.createSession(model).use { session ->
            OnnxTensor.createTensor(environment, FloatBuffer.allocate(3 * 64 * 64), longArrayOf(1, 3, 64, 64)).use { input ->
                session.run(mapOf(session.inputNames.first() to input)).use { result ->
                    Log.i("BurmeseOcrTest", "detector: ${result.get(0).info}")
                    assertEquals(1, result.size())
                }
            }
        }
    }

    @Test
    fun mlKitChineseReadsLatinNextToBurmese() = runBlocking {
        val blocks = MlKitOcrEngine(context, MlKitOcrModuleManager(context))
            .recognize(line("Wi-Fi settings"), OcrEngineKind.ML_KIT_CHINESE, Settings())
        Log.i("BurmeseOcrTest", "ml kit: ${blocks.map { it.text }}")
        assertTrue(blocks.any { "settings" in it.text })
    }

    private fun line(text: String): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 40f; color = Color.BLACK }
        val bitmap = Bitmap.createBitmap(paint.measureText(text).toInt() + 40, 100, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { drawColor(Color.WHITE); drawText(text, 20f, 60f, paint) }
        return bitmap
    }
}
