package com.aistudio.mynaatnotebook.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FontScriptDetectorTest {

    @Test
    fun `classifyCoverage detects single and multi-script fonts`() {
        assertEquals(
            setOf(FontCategory.ARABIC),
            FontScriptDetector.classifyCoverage(arabicHits = 18, urduHits = 2, hindiHits = 0, englishHits = 3)
        )
        assertEquals(
            setOf(FontCategory.URDU),
            FontScriptDetector.classifyCoverage(arabicHits = 10, urduHits = 9, hindiHits = 0, englishHits = 0)
        )
        assertEquals(
            setOf(FontCategory.ARABIC, FontCategory.URDU),
            FontScriptDetector.classifyCoverage(arabicHits = 19, urduHits = 11, hindiHits = 0, englishHits = 0)
        )
        assertEquals(
            setOf(FontCategory.HINDI),
            FontScriptDetector.classifyCoverage(arabicHits = 0, urduHits = 0, hindiHits = 15, englishHits = 2)
        )
        assertEquals(
            setOf(FontCategory.ENGLISH),
            FontScriptDetector.classifyCoverage(arabicHits = 0, urduHits = 0, hindiHits = 0, englishHits = 14)
        )
        assertTrue(
            FontScriptDetector.classifyCoverage(arabicHits = 3, urduHits = 1, hindiHits = 2, englishHits = 4).isEmpty()
        )
    }

    @Test
    fun `builtinKeysFor maps built-in fonts to expected tabs`() {
        assertEquals(
            FontChoices.READER_KEYS,
            FontScriptDetector.builtinKeysFor(FontCategory.ALL, FontChoices.READER_KEYS)
        )
        assertEquals(
            listOf(FontChoices.NASTALIQ),
            FontScriptDetector.builtinKeysFor(FontCategory.URDU, FontChoices.READER_KEYS)
        )
        assertEquals(
            listOf(FontChoices.SERIF, FontChoices.SANS),
            FontScriptDetector.builtinKeysFor(FontCategory.ENGLISH, FontChoices.READER_KEYS)
        )
        assertTrue(FontScriptDetector.builtinKeysFor(FontCategory.ARABIC, FontChoices.READER_KEYS).isEmpty())
        assertTrue(FontScriptDetector.builtinKeysFor(FontCategory.HINDI, FontChoices.READER_KEYS).isEmpty())
    }

    @Test
    fun `sampleText returns language-appropriate previews`() {
        assertEquals(FontScriptDetector.SAMPLE_ARABIC, FontScriptDetector.sampleText(FontCategory.ARABIC, emptySet()))
        assertEquals(FontScriptDetector.SAMPLE_URDU, FontScriptDetector.sampleText(FontCategory.URDU, emptySet()))
        assertEquals(FontScriptDetector.SAMPLE_HINDI, FontScriptDetector.sampleText(FontCategory.HINDI, emptySet()))
        assertEquals(FontScriptDetector.SAMPLE_ENGLISH, FontScriptDetector.sampleText(FontCategory.ENGLISH, emptySet()))
        assertEquals(
            FontScriptDetector.SAMPLE_HINDI,
            FontScriptDetector.sampleText(FontCategory.ALL, setOf(FontCategory.HINDI))
        )
        assertEquals(
            FontScriptDetector.SAMPLE_ENGLISH,
            FontScriptDetector.sampleText(FontCategory.ALL, setOf(FontCategory.ENGLISH))
        )
        assertEquals(
            FontScriptDetector.SAMPLE_ARABIC,
            FontScriptDetector.sampleText(FontCategory.ALL, setOf(FontCategory.ARABIC))
        )
        assertEquals(
            FontScriptDetector.SAMPLE_URDU,
            FontScriptDetector.sampleText(FontCategory.ALL, setOf(FontCategory.ARABIC, FontCategory.URDU))
        )
    }
}
