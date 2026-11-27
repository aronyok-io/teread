package org.teread.app

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val MAX_BYTES = 20 * 1024 * 1024
private const val MAX_PIXELS = 80_000_000L
private const val MAX_SIDE = 2560
private val imageTypes = setOf("image/jpeg", "image/png", "image/webp", "image/heic", "image/heif")

fun readImage(resolver: ContentResolver, uri: Uri): Bitmap {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    val bytes = resolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(output.size() + count <= MAX_BYTES)
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: error("Could not read image")
    return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
        val (width, height) = info.size.width to info.size.height
        require(info.mimeType in imageTypes)
        require(width > 0 && height > 0 && width.toLong() * height <= MAX_PIXELS)
        val ratio = minOf(1f, MAX_SIDE.toFloat() / maxOf(width, height))
        decoder.setTargetSize((width * ratio).roundToInt().coerceAtLeast(1), (height * ratio).roundToInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
    }
}

fun Bitmap.rotated(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

fun ImageProxy.uprightBitmap(maxSide: Int): Bitmap {
    require(width.toLong() * height <= MAX_PIXELS)
    val frame = toBitmap()
    val crop = cropRect
    val clipped = Bitmap.createBitmap(frame, crop.left, crop.top, crop.width(), crop.height())
    val scale = minOf(1f, maxSide.toFloat() / maxOf(clipped.width, clipped.height))
    val output = Bitmap.createScaledBitmap(
        clipped, (clipped.width * scale).roundToInt().coerceAtLeast(1),
        (clipped.height * scale).roundToInt().coerceAtLeast(1), true,
    )
    return output.rotated(imageInfo.rotationDegrees)
}

data class ImagePoint(val x: Float, val y: Float)

fun Bitmap.crop(first: ImagePoint, second: ImagePoint): Bitmap {
    val left = minOf(first.x, second.x).toInt()
    val top = minOf(first.y, second.y).toInt()
    val right = maxOf(first.x, second.x).roundToInt().coerceAtMost(width)
    val bottom = maxOf(first.y, second.y).roundToInt().coerceAtMost(height)
    require(right - left >= 8 && bottom - top >= 8)
    return Bitmap.createBitmap(this, left, top, right - left, bottom - top)
}

fun Bitmap.rectify(points: List<ImagePoint>): Bitmap {
    require(points.size == 4)
    for (index in points.indices) {
        val a = points[index]
        val b = points[(index + 1) % 4]
        val c = points[(index + 2) % 4]
        require((b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x) > 64)
    }
    fun length(a: Int, b: Int) = hypot(points[a].x - points[b].x, points[a].y - points[b].y)
    val w = maxOf(length(0, 1), length(2, 3)).roundToInt().coerceAtMost(MAX_SIDE)
    val h = maxOf(length(0, 3), length(1, 2)).roundToInt().coerceAtMost(MAX_SIDE)
    require(w >= 8 && h >= 8)
    val source = points.flatMap { listOf(it.x, it.y) }.toFloatArray()
    val target = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
    val matrix = Matrix()
    require(matrix.setPolyToPoly(source, 0, target, 0, 4))
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { result ->
        Canvas(result).apply {
            drawColor(Color.WHITE)
            drawBitmap(this@rectify, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }
}
