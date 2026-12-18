package com.example

import com.example.engine.SentenceSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun normalizeExtractedText_joinsBrokenLinesAndKeepsParagraphs() {
        val raw = "Xin chào\nTP. Hồ Chí Minh hôm nay.\n\nĐoạn thứ hai\ncủa văn bản."
        val normalized = SentenceSplitter.normalizeExtractedText(raw)
        assertEquals(
            "Xin chào TP. Hồ Chí Minh hôm nay.\n\nĐoạn thứ hai của văn bản.",
            normalized
        )
    }

    @Test
    fun splitIntoSentences_preservesVietnameseAbbreviations() {
        val text = "Hội nghị tại TP. Hồ Chí Minh do TS. Nguyễn Văn A chủ trì. Buổi họp kết thúc tốt đẹp!"
        val sentences = SentenceSplitter.splitIntoSentences(text)
        assertEquals(2, sentences.size)
        assertEquals("Hội nghị tại TP. Hồ Chí Minh do TS. Nguyễn Văn A chủ trì.", sentences[0])
        assertEquals("Buổi họp kết thúc tốt đẹp!", sentences[1])
    }

    @Test
    fun splitIntoSentences_chunksVeryLongSentences() {
        val longSentence = List(150) { "từ" }.joinToString(" ") + "."
        val sentences = SentenceSplitter.splitIntoSentences(longSentence)
        assertTrue(sentences.size >= 2)
        assertTrue(sentences.all { it.length <= 360 })
    }

    @Test
    fun hasMeaningfulText_detectsScannedBlankPages() {
        assertFalse(SentenceSplitter.hasMeaningfulText("   \n  12  "))
        assertTrue(SentenceSplitter.hasMeaningfulText("Đây là một trang tài liệu tiếng Việt đầy đủ."))
    }
}
