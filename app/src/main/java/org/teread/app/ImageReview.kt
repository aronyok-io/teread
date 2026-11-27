package org.teread.app

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.teread.core.Fit
import org.teread.core.Word

@Composable
internal fun ImageReview(
    image: Bitmap,
    words: List<Word>,
    selected: Set<Int>,
    corners: List<ImagePoint>,
    modifier: Modifier,
    onTap: (ImagePoint) -> Unit,
) {
    var zoom by remember(image) { mutableFloatStateOf(1f) }
    var pan by remember(image) { mutableStateOf(Offset.Zero) }
    val bitmap = remember(image) { image.asImageBitmap() }
    val tap by rememberUpdatedState(onTap)

    fun fit(width: Int, height: Int) = Fit.inside(image.width, image.height, width.toFloat(), height.toFloat())

    Canvas(
        modifier.clipToBounds().background(Color(0xFF101717))
            .semantics { contentDescription = "Scanned image. Pinch to zoom. Use the text menu to select all." }
            .pointerInput(image) {
                detectTransformGestures { centroid, movement, factor, _ ->
                    val base = fit(size.width, size.height)
                    val targetZoom = (zoom * factor).coerceIn(1f, 5f)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val next = centroid - center - (centroid - center - pan) * (targetZoom / zoom) + movement
                    val maxX = ((image.width * base.scale * targetZoom - size.width) / 2).coerceAtLeast(0f)
                    val maxY = ((image.height * base.scale * targetZoom - size.height) / 2).coerceAtLeast(0f)
                    pan = Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
                    zoom = targetZoom
                }
            }
            .pointerInput(image) {
                detectTapGestures { position ->
                    val scale = fit(size.width, size.height).scale * zoom
                    if (scale <= 0f) return@detectTapGestures
                    val left = (size.width - image.width * scale) / 2 + pan.x
                    val top = (size.height - image.height * scale) / 2 + pan.y
                    val point = ImagePoint((position.x - left) / scale, (position.y - top) / scale)
                    if (point.x >= 0 && point.x < image.width && point.y >= 0 && point.y < image.height) tap(point)
                }
            },
    ) {
        val scale = fit(size.width.roundToInt(), size.height.roundToInt()).scale * zoom
        if (scale <= 0f) return@Canvas
        val left = (size.width - image.width * scale) / 2 + pan.x
        val top = (size.height - image.height * scale) / 2 + pan.y
        drawImage(
            bitmap,
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize((image.width * scale).roundToInt().coerceAtLeast(1), (image.height * scale).roundToInt().coerceAtLeast(1)),
        )
        val highlight = Color(0xFFA6E9C9)
        words.forEachIndexed { index, word ->
            val bounds = word.bounds
            val origin = Offset(left + bounds.left * scale, top + bounds.top * scale)
            val dimensions = Size((bounds.right - bounds.left) * scale, (bounds.bottom - bounds.top) * scale)
            if (index in selected) drawRect(highlight.copy(alpha = 0.45f), origin, dimensions)
            drawRect(highlight.copy(alpha = 0.8f), origin, dimensions, style = Stroke(1.dp.toPx()))
        }
        val marker = Color(0xFFFFD785)
        val points = corners.map { Offset(left + it.x * scale, top + it.y * scale) }
        points.zipWithNext().forEach { (a, b) -> drawLine(marker, a, b, 2.dp.toPx()) }
        if (points.size == 4) drawLine(marker, points.last(), points.first(), 2.dp.toPx())
        points.forEach { drawCircle(marker, 5.dp.toPx(), it) }
    }
}
