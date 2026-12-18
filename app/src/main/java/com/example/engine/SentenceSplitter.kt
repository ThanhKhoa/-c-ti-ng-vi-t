package com.example.engine

object SentenceSplitter {

    private const val MAX_CHUNK_CHARS = 360

    fun normalizeExtractedText(raw: String): String {
        if (raw.isBlank()) return ""
        val cleaned = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\u00AD", "") // soft hyphen
            .replace("-\n", "")    // de-hyphenate line breaks
            .replace(Regex("[\\t ]+"), " ")

        val lines = cleaned.split("\n").map { it.trim() }
        val paragraphs = mutableListOf<String>()
        val currentParagraph = StringBuilder()

        for (line in lines) {
            if (line.isEmpty()) {
                if (currentParagraph.isNotEmpty()) {
                    paragraphs.add(currentParagraph.toString().trim())
                    currentParagraph.clear()
                }
            } else {
                if (currentParagraph.isNotEmpty()) {
                    val lastChar = currentParagraph.last()
                    val startsNewBlock = line.startsWith("•") ||
                        line.startsWith("-") ||
                        Regex("^\\d+[.)]\\s+").containsMatchIn(line)
                    if (startsNewBlock && (lastChar == '.' || lastChar == ':' || lastChar == '?' || lastChar == '!')) {
                        paragraphs.add(currentParagraph.toString().trim())
                        currentParagraph.clear()
                    } else {
                        currentParagraph.append(' ')
                    }
                }
                currentParagraph.append(line)
            }
        }
        if (currentParagraph.isNotEmpty()) {
            paragraphs.add(currentParagraph.toString().trim())
        }
        return paragraphs.joinToString("\n\n")
    }

    fun splitIntoSentences(text: String): List<String> {
        val normalized = text.trim()
        if (normalized.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        val paragraphs = normalized.split(Regex("\n+"))

        for (paragraph in paragraphs) {
            val trimmedPara = paragraph.trim()
            if (trimmedPara.isEmpty()) continue

            val rawSentences = splitParagraphAtPunctuation(trimmedPara)
            for (sentence in rawSentences) {
                val clean = sentence.trim()
                if (clean.isEmpty()) continue
                if (clean.length <= MAX_CHUNK_CHARS) {
                    result.add(clean)
                } else {
                    result.addAll(chunkLongSentence(clean, MAX_CHUNK_CHARS))
                }
            }
        }
        return result
    }

    private fun splitParagraphAtPunctuation(paragraph: String): List<String> {
        val sentences = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < paragraph.length) {
            val ch = paragraph[i]
            current.append(ch)
            val isTerminator = ch == '.' || ch == '!' || ch == '?' || ch == '…' || ch == ';'
            if (isTerminator) {
                val nextChar = paragraph.getOrNull(i + 1)
                val isEndOrSpace = nextChar == null || nextChar.isWhitespace()
                if (isEndOrSpace && !isLikelyAbbreviationOrNumber(current.toString(), paragraph, i)) {
                    sentences.add(current.toString().trim())
                    current.clear()
                }
            }
            i++
        }
        if (current.isNotBlank()) {
            sentences.add(current.toString().trim())
        }
        return sentences
    }

    private fun isLikelyAbbreviationOrNumber(
        built: String,
        fullText: String,
        dotIndex: Int
    ): Boolean {
        if (fullText[dotIndex] != '.') return false
        val nextNonSpace = fullText.drop(dotIndex + 1).firstOrNull { !it.isWhitespace() }
        if (nextNonSpace != null && nextNonSpace.isDigit()) {
            val prevChar = fullText.getOrNull(dotIndex - 1)
            if (prevChar != null && prevChar.isDigit()) return true
        }
        val lastToken = built.trimEnd('.').takeLastWhile { !it.isWhitespace() }.lowercase()
        val abbreviations = setOf("tp", "ts", "ths", "pgs", "gs", "bs", "tr", "mr", "mrs", "dr", "st", "vd")
        if (lastToken in abbreviations) return true
        // Single digit list marker like "1." or "2." at start of line
        if (lastToken.all { it.isDigit() } && built.trim().length <= 4) return true
        return false
    }

    private fun chunkLongSentence(sentence: String, maxChars: Int): List<String> {
        val chunks = mutableListOf<String>()
        var remaining = sentence.trim()
        while (remaining.length > maxChars) {
            var splitAt = remaining.lastIndexOf(',', maxChars)
            if (splitAt < maxChars / 3) {
                splitAt = remaining.lastIndexOf(' ', maxChars)
            }
            if (splitAt <= 0) {
                splitAt = maxChars
            } else {
                splitAt += 1
            }
            chunks.add(remaining.substring(0, splitAt).trim())
            remaining = remaining.substring(splitAt).trim()
        }
        if (remaining.isNotEmpty()) {
            chunks.add(remaining)
        }
        return chunks
    }

    fun hasMeaningfulText(text: String): Boolean {
        val lettersAndDigits = text.count { it.isLetterOrDigit() }
        return lettersAndDigits >= 15
    }
}
