package com.ex.diary.data

data class TextSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
)

enum class StyleFlag {
    Bold,
    Italic,
    Underline,
}

data class TypingStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
)

sealed interface DiaryBlock {
    data class Text(
        val text: String,
        val spans: List<TextSpan>,
    ) : DiaryBlock

    data class Image(
        val fileName: String,
    ) : DiaryBlock
}

data class DiaryEntry(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val blocks: List<DiaryBlock>,
) {
    fun imageNames(): Set<String> = blocks.mapNotNull { block ->
        (block as? DiaryBlock.Image)?.fileName
    }.toSet()

    fun plainText(): String = blocks.mapNotNull { block ->
        (block as? DiaryBlock.Text)?.text
    }.joinToString("\n").trim()

    fun isBlank(): Boolean = title.isBlank() && plainText().isBlank() && imageNames().isEmpty()
}
