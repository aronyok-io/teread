package org.teread.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.teread.core.transcribe

@RunWith(AndroidJUnit4::class)
class RecognitionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun readsSyntheticTextAndBounds() {
        val bitmap = Bitmap.createBitmap(1000, 240, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawText("Offline text", 60f, 145f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 84f
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            })
        }
        Recognizer(context).use { engine ->
            val result = engine.scan(bitmap, OcrLanguage.English)
            assertEquals("Offline text", result.words.transcribe(result.words.indices.toSet()))
            assertTrue(result.words.all { it.bounds.left >= 0 && it.bounds.right <= bitmap.width })
        }
        bitmap.recycle()
    }

    @Test
    fun preservesQrPayloadAsPlainText() {
        val text = "https://example.invalid/scan"
        val data = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 320, 320)
        val pixels = IntArray(320 * 320) { if (data.get(it % 320, it / 320)) Color.BLACK else Color.WHITE }
        val bitmap = Bitmap.createBitmap(pixels, 320, 320, Bitmap.Config.ARGB_8888)
        Recognizer(context).use { engine ->
            assertEquals(text, engine.scan(bitmap, OcrLanguage.English).code?.text)
        }
        bitmap.recycle()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFileScheme() {
        readImage(context.contentResolver, Uri.parse("file:///example.png"))
    }
}
