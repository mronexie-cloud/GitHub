package com.gameocr.app.ocr

import com.gameocr.app.data.OcrEngineKind
import com.gameocr.app.data.Settings
import com.gameocr.app.translate.WrappedLineJoinPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyanmarTextPolicyTest {
    private fun word(text: String, confidence: Float, left: Int = 0, right: Int = 100) =
        MyanmarWord(text, confidence, left, right)

    @Test
    fun clean_tableDriven_fixesOnlyConfusedMarks() {
        listOf(
            "ကောင်းပါတယ်#" to "ကောင်းပါတယ်။",
            "ထုတ်ပေးမှာပါ႔#" to "ထုတ်ပေးမှာပါ။",
            "သိရသည်1" to "သိရသည်။",
            "အစ်မ႔ RM 350" to "အစ်မ၊ RM 350",
            "ဟုတ်တယ်! ကျန်တာကို" to "ဟုတ်တယ်၊ ကျန်တာကို",
            "ဖွင့်ရှ် မရပါ" to "ဖွင့်၍ မရပါ",
            "မက်ဆေ့ခ်ျ" to "မက်ဆေ့ချ်",
            "စျေးနှုန်း" to "ဈေးနှုန်း",
            "| ဆရာ  မ" to "ဆရာ မ",
            "အစ်မ\u1088 RM 350" to "အစ်မ၊ RM 350",
            "မိုးလေ\u1040သဌာန" to "မိုးလေ\u101dသဌာန",
            "၁၅\u1040\u1040 ကျပ်" to "၁၅\u1040\u1040 ကျပ်",
            "KL Sentral နားက" to "KL Sentral နားက",
            "Wi-Fi 6!" to "Wi-Fi 6!",
        ).forEach { (input, expected) -> assertEquals(input, expected, MyanmarTextPolicy.clean(input)) }
    }

    @Test
    fun merge_replacesGuessedLatinAndKeepsRealLatin() {
        val burmese = listOf(word("ဟုတ်တယ်#", 46f, 0, 90), word("ကျန်တာကို", 90f, 110, 200))
        val merged = MyanmarTextPolicy.merge(
            listOf(word("0205090511", 57f, 0, 92), word("ကျန်တာကို", 90f, 110, 200)), burmese,
        )
        assertEquals("ဟုတ်တယ်။ ကျန်တာကို", MyanmarTextPolicy.text(merged))

        val latin = listOf(word("Grab", 93f, 0, 80), word("ကားပေါ်", 90f, 90, 200))
        assertEquals("Grab ကားပေါ်", MyanmarTextPolicy.text(
            MyanmarTextPolicy.merge(latin, listOf(word("6;~[၁", 31f, 0, 80), word("ကားပေါ်", 90f, 90, 200))),
        ))
    }

    @Test
    fun merge_keepsBurmeseDigitsAndAsciiDigitsApart() {
        val price = MyanmarTextPolicy.merge(
            listOf(word("99000", 90f, 0, 80), word("ကျပ်ပါ", 90f, 90, 200)),
            listOf(word("၁၅၀၀၀", 85f, 0, 80), word("ကျပ်ပါ", 90f, 90, 200)),
        )
        assertEquals("၁၅၀၀၀ ကျပ်ပါ", MyanmarTextPolicy.text(price))
        val phone = MyanmarTextPolicy.merge(
            listOf(word("ဖုန်း", 90f, 0, 80), word("191", 95f, 90, 200)),
            listOf(word("ဖုန်း", 90f, 0, 80), word("191", 95f, 90, 200)),
        )
        assertEquals("ဖုန်း 191", MyanmarTextPolicy.text(phone))
    }

    @Test
    fun secondOpinion_onlyForDoubtfulWordsInBurmeseLines() {
        assertTrue(MyanmarTextPolicy.needsSecondOpinion(emptyList()))
        assertTrue(MyanmarTextPolicy.needsSecondOpinion(listOf(word("S00", 60f), word("ဒီလ", 90f))))
        assertFalse(MyanmarTextPolicy.needsSecondOpinion(listOf(word("ဆရာ", 90f), word("OK", 93f))))
        assertFalse("a clock is not worth a second pass", MyanmarTextPolicy.needsSecondOpinion(listOf(word("10:32", 90f))))
    }

    @Test
    fun burmeseLine_tableDriven() {
        listOf(
            listOf(word("ကျေးဇူးတင်ပါတယ်", 40f)) to true,
            listOf(word("KL", 96f), word("Sentral", 93f), word("နားက", 90f)) to true,
            listOf(word("QFAN,", 22f), word("HE", 0f), word("၉၅၅", 0f)) to false,
            listOf(word("7၅", 60f), word("၂", 60f), word("poy", 50f)) to false,
            listOf(word("10:32", 95f)) to false,
            listOf(word("အာ,", 71f), word("ARABS", 0f), word("RS", 37f)) to false,
            // a one-syllable last line, and a short button
            listOf(word("လေ", 88f)) to true,
            listOf(word("ပါဝင်မယ်", 70f)) to true,
            // what icons and Chinese labels of real screens come back as
            listOf(word("ငြ", 60f), word("တာ", 65f), word(",", 60f)) to false,
            listOf(word("ဤ.", 55f), word("န္ကု", 55f)) to false,
            listOf(word("ငြာ", 80f), word(":", 80f), word("Root", 82f)) to false,
            listOf(word("ပ)", 61f), word("က", 61f), word("မျင်", 61f), word("ပြ်", 61f), word("v", 61f)) to false,
            listOf(word("ဖြု", 36f), word("ဥိ", 36f), word("ဘင", 36f), word("ဤ", 36f), word("ဘင", 36f)) to false,
            emptyList<MyanmarWord>() to false,
        ).forEach { (words, expected) -> assertEquals(words.toString(), expected, MyanmarTextPolicy.isBurmeseLine(words)) }
    }

    @Test
    fun routing_followsTheSourceLanguage_tableDriven() {
        data class Case(val kind: OcrEngineKind, val source: String, val expected: OcrEngineKind)
        listOf(
            Case(OcrEngineKind.ML_KIT_AUTO, "my", OcrEngineKind.MYANMAR),
            Case(OcrEngineKind.ML_KIT_LATIN, "my-MM", OcrEngineKind.MYANMAR),
            Case(OcrEngineKind.PADDLE_ONNX, "my", OcrEngineKind.PADDLE_ONNX),
            Case(OcrEngineKind.MYANMAR, "my", OcrEngineKind.MYANMAR),
            Case(OcrEngineKind.MYANMAR, "auto", OcrEngineKind.MYANMAR),
            Case(OcrEngineKind.MYANMAR, "en", OcrEngineKind.ML_KIT_AUTO),
            Case(OcrEngineKind.ML_KIT_CHINESE, "zh-CN", OcrEngineKind.ML_KIT_CHINESE),
            Case(OcrEngineKind.ML_KIT_LATIN, "ms", OcrEngineKind.ML_KIT_LATIN),
            Case(OcrEngineKind.ML_KIT_AUTO, "auto", OcrEngineKind.ML_KIT_AUTO),
        ).forEach { assertEquals(it.toString(), it.expected, MyanmarOcrRouting.effectiveKind(it.kind, it.source)) }
        assertTrue(OcrLanguageCapability.supports(Settings(ocrEngine = OcrEngineKind.ML_KIT_AUTO), "my"))
        assertEquals(OcrEngineKind.MYANMAR, OcrLanguageCapability.recommendFor("my", Settings())?.engine)
    }

    @Test
    fun otherScripts_keepOnlyConvincingText() {
        assertTrue(MyanmarOtherScriptPolicy.keep("Account Settings", 0.9f, "zh-TW"))
        assertFalse("Chinese reader", MyanmarOtherScriptPolicy.keep("好的，记得", 0.9f, "zh-TW"))
        assertTrue("English reader", MyanmarOtherScriptPolicy.keep("好的，记得", 0.9f, "en"))
        assertFalse("clock", MyanmarOtherScriptPolicy.keep("12:41", 0.95f, "zh-CN"))
        assertFalse("misread Burmese", MyanmarOtherScriptPolicy.keep("GO3: 8:οοό", 0.6f, "zh-CN"))
        assertFalse("low confidence", MyanmarOtherScriptPolicy.keep("Account", 0.2f, "zh-CN"))
    }

    @Test
    fun wrappedBurmeseLines_joinUntilTheFullStop() {
        assertEquals("ကုန်တွေ အများကြီး ရောက်လာမယ်", WrappedLineJoinPolicy.join("ကုန်တွေ အများကြီး\nရောက်လာမယ်"))
        assertEquals("လာပေးပါ။\nကုန်တွေ", WrappedLineJoinPolicy.join("လာပေးပါ။\nကုန်တွေ"))
    }

    @Test
    fun detectionSizes_oneForTheScreenTwoForARegion() {
        assertEquals(listOf(960), MyanmarDetectionSizing.maxSides(1264, 2780))
        assertEquals(listOf(384, 640), MyanmarDetectionSizing.maxSides(920, 300))
        assertEquals(listOf(64), MyanmarDetectionSizing.maxSides(90, 40))
    }
}
