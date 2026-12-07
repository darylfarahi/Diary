package com.ex.diary.data

object RichText {
    fun normalize(textLength: Int, spans: List<TextSpan>): List<TextSpan> {
        if (textLength <= 0) return emptyList()
        return compress(paint(textLength, spans))
    }

    fun applyToggle(
        textLength: Int,
        spans: List<TextSpan>,
        start: Int,
        end: Int,
        flag: StyleFlag,
    ): List<TextSpan> {
        if (textLength <= 0) return emptyList()
        val from = minOf(start, end).coerceIn(0, textLength)
        val to = maxOf(start, end).coerceIn(0, textLength)
        if (from == to) return normalize(textLength, spans)
        val flags = paint(textLength, spans)
        val enable = !(from until to).all { flags[it].has(flag) }
        for (index in from until to) {
            flags[index] = flags[index].set(flag, enable)
        }
        return compress(flags)
    }

    fun adjustEdit(
        oldText: String,
        newText: String,
        spans: List<TextSpan>,
        typing: TypingStyle,
    ): List<TextSpan> {
        if (newText.isEmpty()) return emptyList()
        if (oldText == newText) return normalize(newText.length, spans)

        val prefix = commonPrefix(oldText, newText)
        var oldSuffix = oldText.length
        var newSuffix = newText.length
        while (oldSuffix > prefix && newSuffix > prefix &&
            oldText[oldSuffix - 1] == newText[newSuffix - 1]
        ) {
            oldSuffix--
            newSuffix--
        }

        val oldFlags = paint(oldText.length, spans)
        val inserted = Flags(typing.bold, typing.italic, typing.underline)
        val updated = Array(newText.length) { Flags() }
        for (index in 0 until prefix) {
            updated[index] = oldFlags[index]
        }
        for (index in prefix until newSuffix) {
            updated[index] = inserted
        }
        var oldIndex = oldSuffix
        for (index in newSuffix until newText.length) {
            updated[index] = if (oldIndex < oldFlags.size) oldFlags[oldIndex] else Flags()
            oldIndex++
        }
        return compress(updated)
    }

    fun typingAt(textLength: Int, spans: List<TextSpan>, cursor: Int): TypingStyle {
        if (textLength <= 0) return TypingStyle()
        val index = if (cursor <= 0) 0 else (cursor - 1).coerceAtMost(textLength - 1)
        val flags = paint(textLength, spans)[index]
        return TypingStyle(flags.bold, flags.italic, flags.underline)
    }

    fun displayStyle(
        text: String,
        spans: List<TextSpan>,
        selectionStart: Int,
        selectionEnd: Int,
        typing: TypingStyle,
    ): TypingStyle {
        if (text.isEmpty() || selectionStart == selectionEnd) return typing
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        if (start == end) return typing
        val flags = paint(text.length, spans)
        return TypingStyle(
            bold = (start until end).all { flags[it].bold },
            italic = (start until end).all { flags[it].italic },
            underline = (start until end).all { flags[it].underline },
        )
    }

    fun slice(spans: List<TextSpan>, start: Int, end: Int): List<TextSpan> {
        if (start >= end) return emptyList()
        return spans.mapNotNull { span ->
            val from = maxOf(span.start, start)
            val to = minOf(span.end, end)
            if (from >= to) {
                null
            } else {
                span.copy(start = from - start, end = to - start)
            }
        }
    }

    private fun paint(textLength: Int, spans: List<TextSpan>): Array<Flags> {
        val flags = Array(textLength) { Flags() }
        for (span in spans) {
            val start = span.start.coerceIn(0, textLength)
            val end = span.end.coerceIn(0, textLength)
            for (index in start until end) {
                flags[index] = Flags(span.bold, span.italic, span.underline)
            }
        }
        return flags
    }

    private fun compress(flags: Array<Flags>): List<TextSpan> {
        if (flags.isEmpty()) return emptyList()
        val spans = mutableListOf<TextSpan>()
        var start = 0
        var current = flags[0]
        for (index in 1..flags.size) {
            if (index == flags.size || flags[index] != current) {
                if (current.any()) {
                    spans += TextSpan(
                        start = start,
                        end = index,
                        bold = current.bold,
                        italic = current.italic,
                        underline = current.underline,
                    )
                }
                if (index < flags.size) {
                    start = index
                    current = flags[index]
                }
            }
        }
        return spans
    }

    private fun commonPrefix(left: String, right: String): Int {
        val limit = minOf(left.length, right.length)
        var index = 0
        while (index < limit && left[index] == right[index]) {
            index++
        }
        return index
    }

    private data class Flags(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
    ) {
        fun any(): Boolean = bold || italic || underline

        fun has(flag: StyleFlag): Boolean = when (flag) {
            StyleFlag.Bold -> bold
            StyleFlag.Italic -> italic
            StyleFlag.Underline -> underline
        }

        fun set(flag: StyleFlag, enabled: Boolean): Flags = when (flag) {
            StyleFlag.Bold -> copy(bold = enabled)
            StyleFlag.Italic -> copy(italic = enabled)
            StyleFlag.Underline -> copy(underline = enabled)
        }
    }
}
