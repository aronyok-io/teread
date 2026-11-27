package org.teread.app

import android.content.Context
import android.graphics.Bitmap
import android.util.AtomicFile
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.googlecode.tesseract.android.TessBaseAPI
import com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import org.teread.core.Bounds
import org.teread.core.Code
import org.teread.core.Scan
import org.teread.core.Word

enum class OcrLanguage(val label: String, val model: String) {
    English("English", "eng"), Bengali("বাংলা", "ben"), Hindi("हिन्दी", "hin"),
    Russian("Русский", "rus"), SimplifiedChinese("简体中文", "chi_sim"),
    TraditionalChinese("繁體中文", "chi_tra"), French("Français", "fra"),
    Spanish("Español", "spa"), German("Deutsch", "deu"), Japanese("日本語", "jpn"),
    Tagalog("Tagalog", "fil"), Korean("한국어", "kor"),
}

class Recognizer(private val context: Context) : AutoCloseable {
    private val modelRoot = File(context.noBackupFilesDir, "ocr-4.1.0")
    private var engine: TessBaseAPI? = null
    private var activeLanguage: OcrLanguage? = null

    @Synchronized
    fun scan(image: Bitmap, language: OcrLanguage): Scan {
        val api = engine(language)
        api.setImage(image)
        val words = try {
            api.getUTF8Text()
            readWords(api, image.width, image.height)
        } finally {
            api.clear()
        }
        return Scan(words, barcode(image))
    }

    private fun engine(language: OcrLanguage): TessBaseAPI {
        engine?.takeIf { activeLanguage == language }?.let { return it }
        close()
        install(language.model)
        val api = TessBaseAPI()
        try {
            check(api.init(modelRoot.absolutePath, language.model, TessBaseAPI.OEM_LSTM_ONLY))
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        } catch (error: Exception) {
            api.recycle()
            throw error
        }
        engine = api
        activeLanguage = language
        return api
    }

    private fun install(model: String) {
        val (_, length, expected) = context.assets.open("models.tsv").bufferedReader().useLines {
            it.first { line -> line.startsWith("$model\t") }.split('\t')
        }
        val size = length.toLong()
        val directory = File(modelRoot, "tessdata")
        check(directory.isDirectory || directory.mkdirs())
        val destination = File(directory, "$model.traineddata")
        val atomic = AtomicFile(destination)
        if (destination.isFile && destination.length() == size &&
            atomic.openRead().use { hash(it, size) } == expected
        ) return
        val output = atomic.startWrite()
        try {
            val digest = context.assets.open("tessdata/$model.traineddata").use { input ->
                hash(input, size) { chunk, count -> output.write(chunk, 0, count) }
            }
            check(digest == expected)
            atomic.finishWrite(output)
        } catch (error: Exception) {
            atomic.failWrite(output)
            throw error
        }
    }

    private fun hash(input: InputStream, size: Long, copy: (ByteArray, Int) -> Unit = { _, _ -> }): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            total += count
            check(total <= size)
            digest.update(buffer, 0, count)
            copy(buffer, count)
        }
        check(total == size)
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    private fun readWords(api: TessBaseAPI, width: Int, height: Int): List<Word> {
        val iterator = api.resultIterator ?: return emptyList()
        val level = PageIteratorLevel.RIL_WORD
        var paragraph = 0
        var line = 0
        return try {
            buildList {
                iterator.begin()
                do {
                    if (iterator.isAtBeginningOf(PageIteratorLevel.RIL_PARA)) paragraph++
                    if (iterator.isAtBeginningOf(PageIteratorLevel.RIL_TEXTLINE)) line++
                    val value = iterator.getUTF8Text(level)?.trim().orEmpty()
                    if (value.isEmpty()) continue
                    val box = iterator.getBoundingRect(level) ?: continue
                    val bounds = Bounds(
                        box.left.coerceIn(0, width), box.top.coerceIn(0, height),
                        box.right.coerceIn(0, width), box.bottom.coerceIn(0, height),
                    )
                    if (bounds.left < bounds.right && bounds.top < bounds.bottom) {
                        add(Word(value, bounds, line, paragraph, iterator.confidence(level)))
                    }
                } while (size < 10_000 && iterator.next(level))
            }
        } finally {
            iterator.delete()
        }
    }

    private fun barcode(image: Bitmap): Code? {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        val source = RGBLuminanceSource(image.width, image.height, pixels)
        val reader = MultiFormatReader()
        for (candidate in listOf(source, source.invert())) {
            try {
                val result = reader.decode(BinaryBitmap(HybridBinarizer(candidate)))
                return Code(result.barcodeFormat.toString(), result.text)
            } catch (_: NotFoundException) {
                reader.reset()
            }
        }
        return null
    }

    @Synchronized
    override fun close() {
        engine?.recycle()
        engine = null
        activeLanguage = null
    }
}
