package com.gameocr.app.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.gameocr.app.data.OcrEngineKind
import com.gameocr.app.data.PaddleDetectionProfile
import com.gameocr.app.data.Settings
import com.gameocr.app.data.SettingsRepository
import com.gameocr.app.util.CpuThreadPolicy
import com.googlecode.tesseract.android.TessBaseAPI
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * zlc 全能翻譯: reads Burmese (緬甸文) on the screen. ML Kit and PaddleOCR have no Burmese recognizer.
 *
 * Everything runs on the phone with files packed in the APK, so there is nothing to download and
 * no screenshot leaves the device:
 *  1. PP-OCRv4 mobile detection finds the text lines;
 *  2. [MyanmarLineImage] cuts each line out as clean black-on-white text;
 *  3. Tesseract 5 (Burmese + English) reads the lines, several at a time.
 * Lines that are not Burmese (Chinese or English next to it) come from ML Kit as before.
 */
@Singleton
class MyanmarOcrEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mlKit: MlKitOcrEngine,
    private val settingsRepository: SettingsRepository,
) : OcrEngine {

    /** [burmese] is needed for few lines, so it is loaded the first time one comes up. */
    private class Reader(val mixed: TessBaseAPI, private val openBurmese: () -> TessBaseAPI) {
        private var burmeseApi: TessBaseAPI? = null
        val burmese: TessBaseAPI get() = burmeseApi ?: openBurmese().also { burmeseApi = it }

        fun recycle() {
            mixed.recycle()
            burmeseApi?.recycle()
            burmeseApi = null
        }
    }

    private class ReadLine(val box: MyanmarBox, val text: String, val confidence: Float, val burmese: Boolean)

    /** One frame at a time; the readers are not shared between frames. */
    private val lock = Mutex()
    private var detector: OrtSession? = null
    private var readers: List<Reader> = emptyList()

    override suspend fun recognize(bitmap: Bitmap, kind: OcrEngineKind): List<TextBlock> =
        recognize(bitmap, kind, settingsRepository.get())

    override suspend fun recognize(
        bitmap: Bitmap,
        kind: OcrEngineKind,
        settings: Settings,
    ): List<TextBlock> = coroutineScope {
        val others = async { readOtherScripts(bitmap, settings) }
        val lines = withContext(Dispatchers.Default) {
            lock.withLock {
                prepare()
                readLines(bitmap)
            }
        }
        val read = lines.filter { it.burmese }
        val burmese = read.zip(MyanmarLineHeights.even(read.map { it.box })) { line, box ->
            val bounds = MyanmarBox(box.left, maxOf(box.top, 0), box.right, minOf(box.bottom, bitmap.height))
            block(bounds, line.text, "my", (line.confidence / 100f).coerceIn(MIN_BLOCK_CONFIDENCE, 1f))
        }
        combine(burmese, others)
    }

    /** Burmese lines win; a line of another script is kept only where no Burmese was read. */
    private suspend fun combine(burmese: List<TextBlock>, others: Deferred<List<TextBlock>>): List<TextBlock> {
        val rest = others.await().filter { other ->
            burmese.none { MyanmarOtherScriptPolicy.sameLine(it.boundingBox.toBox(), other.boundingBox.toBox()) }
        }
        return (burmese + rest).sortedWith(compareBy({ it.boundingBox.top }, { it.boundingBox.left }))
    }

    private suspend fun readOtherScripts(bitmap: Bitmap, settings: Settings): List<TextBlock> = try {
        mlKit.recognize(bitmap, OcrEngineKind.ML_KIT_CHINESE, settings)
            .filter { MyanmarOtherScriptPolicy.keep(it.text, it.confidence, settings.targetLang) }
            // ML Kit block numbers mean nothing next to the lines read here.
            .map { it.copy(parentRegionId = null, bubbleGroupId = null) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Timber.w(error, "ML Kit pass next to Burmese failed")
        emptyList()
    }

    private fun prepare() {
        if (detector == null) {
            val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(CpuThreadPolicy.current()) }
            val model = context.assets.open("$ASSET_DIR/$DETECTOR").use { it.readBytes() }
            detector = OrtEnvironment.getEnvironment().createSession(model, options)
        }
        if (readers.isEmpty()) {
            val dataPath = installLanguageData()
            val created = mutableListOf<Reader>()
            try {
                repeat(readerCount()) {
                    created += Reader(newApi(dataPath, "mya+eng")) { newApi(dataPath, "mya") }
                }
            } catch (error: Throwable) {
                created.forEach { it.recycle() }
                throw error
            }
            readers = created
        }
    }

    private fun readerCount(): Int = when (CpuThreadPolicy.availableProcessors()) {
        in 0..2 -> 1
        in 3..5 -> 2
        else -> 4
    }

    private fun newApi(dataPath: File, languages: String): TessBaseAPI {
        val api = TessBaseAPI()
        if (!api.init(dataPath.absolutePath, languages, TessBaseAPI.OEM_LSTM_ONLY)) {
            api.recycle()
            throw IllegalStateException("Burmese OCR data could not be loaded")
        }
        api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_RAW_LINE)
        return api
    }

    /** Tesseract opens its files by path, so they are copied out of the APK once (again after an update). */
    private fun installLanguageData(): File {
        val root = File(context.filesDir, "models/myanmar")
        val directory = File(root, "tessdata").apply { mkdirs() }
        for (name in LANGUAGE_FILES) {
            val target = File(directory, name)
            val size = context.assets.open("$ASSET_DIR/$name").use { input ->
                var total = 0L
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                }
                total
            }
            if (target.length() == size) continue
            val partial = File(directory, "$name.part")
            context.assets.open("$ASSET_DIR/$name").use { input ->
                partial.outputStream().use { input.copyTo(it) }
            }
            check(partial.renameTo(target)) { "Burmese OCR data could not be written" }
        }
        return root
    }

    private suspend fun readLines(bitmap: Bitmap): List<ReadLine> = coroutineScope {
        val boxes = detect(bitmap)
        val next = AtomicInteger(0)
        readers.map { reader ->
            async(Dispatchers.Default) {
                val out = mutableListOf<ReadLine>()
                while (true) {
                    ensureActive()
                    val index = next.getAndIncrement()
                    if (index >= boxes.size) break
                    readLine(bitmap, boxes, index, reader)?.let(out::add)
                }
                out
            }
        }.awaitAll().flatten()
    }

    private fun readLine(bitmap: Bitmap, boxes: List<MyanmarBox>, index: Int, reader: Reader): ReadLine? {
        val box = boxes[index]
        val area = MyanmarLineImage.area(box, bitmap.width, bitmap.height)
        val pixels = IntArray(area.width * area.height)
        bitmap.getPixels(pixels, 0, area.width, area.left, area.top, area.width, area.height)
        val line = MyanmarLineImage.prepare(pixels, area, box, MyanmarLineImage.limits(box, boxes)) ?: return null
        val mixed = read(reader.mixed, line)
        val words = if (MyanmarTextPolicy.needsSecondOpinion(mixed)) {
            MyanmarTextPolicy.merge(mixed, read(reader.burmese, line))
        } else {
            mixed
        }
        val text = MyanmarTextPolicy.text(words)
        val burmese = text.isNotEmpty() && MyanmarTextPolicy.isBurmeseLine(words)
        Timber.tag(TAG).d("line %s burmese=%s conf=%.0f %s", line.inkBox, burmese, MyanmarTextPolicy.confidence(words), text)
        return ReadLine(line.inkBox, text, MyanmarTextPolicy.confidence(words), burmese)
    }

    private fun read(api: TessBaseAPI, line: MyanmarLine): List<MyanmarWord> {
        api.setImage(line.pixels, line.width, line.height, 1, line.width)
        val text = api.getUTF8Text()
        if (text.isNullOrBlank()) return emptyList()
        val iterator = api.resultIterator ?: return emptyList()
        val words = mutableListOf<MyanmarWord>()
        try {
            iterator.begin()
            do {
                val word = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim()
                if (word.isNullOrEmpty()) continue
                val bounds = iterator.getBoundingBox(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                words += MyanmarWord(
                    text = word,
                    confidence = iterator.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD),
                    left = bounds[0],
                    right = bounds[2],
                )
            } while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
        } finally {
            iterator.delete()
            api.clear()
        }
        return words
    }

    private fun detect(bitmap: Bitmap): List<MyanmarBox> {
        val boxes = MyanmarDetectionSizing.maxSides(bitmap.width, bitmap.height).flatMap { side -> detect(bitmap, side) }
        return MyanmarBoxMerger.merge(boxes)
    }

    private fun detect(bitmap: Bitmap, maxSide: Int): List<MyanmarBox> {
        val session = detector ?: return emptyList()
        val plan = PaddleDetectionSizing.plan(
            bitmap.width, bitmap.height, PaddleDetectionProfile.FAST, maxSide,
        )
        val resized = if (plan.resized) {
            Bitmap.createScaledBitmap(bitmap, plan.targetWidth, plan.targetHeight, true)
        } else {
            bitmap
        }
        try {
            val width = resized.width
            val height = resized.height
            val pixels = IntArray(width * height)
            resized.getPixels(pixels, 0, width, 0, 0, width, height)
            val plane = width * height
            val input = ByteBuffer.allocateDirect(plane * 3 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            // PaddleOCR models expect BGR.
            for (channel in 0..2) {
                val shift = channel * 8
                for (pixel in pixels) {
                    input.put((((pixel shr shift) and 0xFF) / 255f - DET_MEAN[channel]) / DET_STD[channel])
                }
            }
            input.flip()
            val shape = longArrayOf(1, 3, height.toLong(), width.toLong())
            OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), input, shape).use { tensor ->
                session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    val map = (result.get(0).value as Array<Array<Array<FloatArray>>>)[0][0]
                    val scale = PaddleDetectionSizing.outputScale(
                        bitmap.width, bitmap.height, map.firstOrNull()?.size ?: 0, map.size,
                    )
                    return DBPostprocessor.extractQuads(
                        probMap = map, scaleX = scale.x, scaleY = scale.y,
                        binThresh = DET_PIXEL_THRESHOLD, scoreThresh = DET_BOX_THRESHOLD, unclipRatio = DET_UNCLIP,
                    ).mapNotNull { quad ->
                        val b = quad.axisAlignedBounds()
                        MyanmarBox(
                            b[0].coerceIn(0, bitmap.width), b[1].coerceIn(0, bitmap.height),
                            b[2].coerceIn(0, bitmap.width), b[3].coerceIn(0, bitmap.height),
                        ).takeIf { it.width >= MIN_BOX_SIDE && it.height >= MIN_BOX_SIDE }
                    }
                }
            }
        } finally {
            if (resized !== bitmap) resized.recycle()
        }
    }

    private fun block(box: MyanmarBox, text: String, language: String, confidence: Float): TextBlock {
        val rect = Rect(box.left, box.top, box.right, box.bottom)
        return TextBlock(
            text = text,
            boundingBox = rect,
            confidence = confidence,
            recognizedLanguage = language,
            layoutOrientation = TextOrientation.HORIZONTAL_LTR,
            sourceBoxes = listOf(Rect(rect)),
            regionGranularity = TextRegionGranularity.LINE,
        )
    }

    private fun Rect.toBox() = MyanmarBox(left, top, right, bottom)

    override fun close() {
        // Called while the capture service is torn down; a frame still being read keeps its readers.
        if (!lock.tryLock()) return
        try {
            readers.forEach { runCatching { it.recycle() } }
            readers = emptyList()
            runCatching { detector?.close() }
            detector = null
        } finally {
            lock.unlock()
        }
    }

    private companion object {
        const val TAG = "MyanmarOCR"
        const val ASSET_DIR = "models/myanmar"
        const val DETECTOR = "det.onnx"
        val LANGUAGE_FILES = listOf("mya.traineddata", "eng.traineddata")
        const val MIN_BOX_SIDE = 6
        const val MIN_BLOCK_CONFIDENCE = 0.6f

        // Lower than PaddleOCR's own values: it was trained without Burmese and is less sure of it.
        const val DET_PIXEL_THRESHOLD = 0.15f
        const val DET_BOX_THRESHOLD = 0.35f
        const val DET_UNCLIP = 1.5f
        val DET_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        val DET_STD = floatArrayOf(0.229f, 0.224f, 0.225f)
    }
}
