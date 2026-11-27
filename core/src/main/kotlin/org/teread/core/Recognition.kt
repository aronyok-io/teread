package org.teread.core

data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom
}

data class Word(
    val text: String,
    val bounds: Bounds,
    val line: Int,
    val paragraph: Int,
    val confidence: Float,
)

enum class Selection { Word, Line, Paragraph, All }

fun List<Word>.selection(anchor: Int, mode: Selection): Set<Int> {
    val word = getOrNull(anchor) ?: return emptySet()
    return indices.filterTo(linkedSetOf()) { index ->
        when (mode) {
            Selection.Word -> index == anchor
            Selection.Line -> this[index].line == word.line
            Selection.Paragraph -> this[index].paragraph == word.paragraph
            Selection.All -> true
        }
    }
}

fun List<Word>.transcribe(indices: Set<Int>): String = buildString {
    var previous: Word? = null
    for ((index, word) in this@transcribe.withIndex()) {
        if (index !in indices) continue
        previous?.let {
            append(when {
                it.paragraph != word.paragraph -> "\n\n"
                it.line != word.line -> "\n"
                else -> " "
            })
        }
        append(word.text)
        previous = word
    }
}

data class Fit(val scale: Float, val x: Float, val y: Float) {
    companion object {
        fun inside(width: Int, height: Int, viewWidth: Float, viewHeight: Float): Fit {
            val scale = minOf(viewWidth / width, viewHeight / height)
            return Fit(scale, (viewWidth - width * scale) / 2, (viewHeight - height * scale) / 2)
        }
    }
}

data class Code(val format: String, val text: String)
data class Scan(val words: List<Word>, val code: Code?)
