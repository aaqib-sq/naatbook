package com.aistudio.mynaatnotebook.ui.theme

import android.graphics.Paint
import android.graphics.Typeface
import com.aistudio.mynaatnotebook.ui.theme.FontChoices

/**
 * Language/script categories shown at the top of the font picker.
 *
 * A font can belong to multiple categories (for example, an Urdu/Arabic font
 * that carries both standard Arabic and Urdu-specific letters).
 */
enum class FontCategory(val key: String) {
    ALL("all"),
    ARABIC("arabic"),
    URDU("urdu"),
    HINDI("hindi"),
    ENGLISH("english")
}

/**
 * Auto-detects which scripts a loaded custom font actually contains using
 * `Paint.hasGlyph` against the single-file [Typeface].
 */
object FontScriptDetector {
    // Standard Arabic core letters (using Arabic ك U+0643 and ي U+064A).
    internal val ARABIC_PROBES = listOf(
        "ا", "ب", "ت", "ج", "ح", "د", "ر", "س", "ص", "ع",
        "ف", "ق", "ك", "ل", "م", "ن", "ه", "و", "ي"
    )
    // Urdu-distinctive letters (including Urdu ک U+06A9 and ی U+06CC).
    internal val URDU_PROBES = listOf(
        "پ", "چ", "ٹ", "ڈ", "ڑ", "گ", "ں", "ھ", "ے", "ک", "ی"
    )
    // Devanagari (Hindi) core letters.
    internal val HINDI_PROBES = listOf(
        "अ", "इ", "उ", "क", "ख", "ग", "च", "त",
        "न", "प", "म", "र", "ल", "व", "स", "ह"
    )
    // Basic Latin (English) letters across upper and lower case.
    internal val ENGLISH_PROBES = listOf(
        "A", "B", "E", "G", "M", "R", "S",
        "a", "e", "g", "n", "r", "s", "z"
    )

    internal const val ARABIC_MIN_GLYPHS = 14
    internal const val URDU_MIN_GLYPHS = 6
    internal const val HINDI_MIN_GLYPHS = 12
    internal const val ENGLISH_MIN_GLYPHS = 12

    const val SAMPLE_ARABIC = "الصَّلَاةُ وَالسَّلَامُ عَلَيْكَ"
    const val SAMPLE_URDU = "مدینہ کا سفر"
    const val SAMPLE_HINDI = "मदीना का सफ़र"
    const val SAMPLE_ENGLISH = "Madina ka Safar"

    /** Pure threshold classifier so coverage logic is unit-testable on the JVM. */
    fun classifyCoverage(
        arabicHits: Int,
        urduHits: Int,
        hindiHits: Int,
        englishHits: Int
    ): Set<FontCategory> = buildSet {
        if (arabicHits >= ARABIC_MIN_GLYPHS) add(FontCategory.ARABIC)
        if (urduHits >= URDU_MIN_GLYPHS) add(FontCategory.URDU)
        if (hindiHits >= HINDI_MIN_GLYPHS) add(FontCategory.HINDI)
        if (englishHits >= ENGLISH_MIN_GLYPHS) add(FontCategory.ENGLISH)
    }

    /** Inspects a single-file [Typeface] and returns all supported script categories. */
    fun detectCategories(typeface: Typeface): Set<FontCategory> {
        val paint = Paint().apply { this.typeface = typeface }
        fun count(probes: List<String>): Int = probes.count { ch ->
            runCatching { paint.hasGlyph(ch) }.getOrDefault(false)
        }
        return classifyCoverage(
            arabicHits = count(ARABIC_PROBES),
            urduHits = count(URDU_PROBES),
            hindiHits = count(HINDI_PROBES),
            englishHits = count(ENGLISH_PROBES)
        )
    }

    /** Which built-in keys belong in [category]. */
    fun builtinKeysFor(category: FontCategory, allBuiltinKeys: List<String>): List<String> =
        when (category) {
            FontCategory.ALL -> allBuiltinKeys
            FontCategory.URDU -> allBuiltinKeys.filter { it == FontChoices.NASTALIQ }
            FontCategory.ENGLISH -> allBuiltinKeys.filter {
                it == FontChoices.SANS || it == FontChoices.SERIF
            }
            FontCategory.ARABIC, FontCategory.HINDI -> emptyList()
        }

    /** Script-appropriate preview text for a category tab or a font's detected scripts. */
    fun sampleText(
        selectedCategory: FontCategory,
        detectedCategories: Set<FontCategory>
    ): String = when (selectedCategory) {
        FontCategory.ARABIC -> SAMPLE_ARABIC
        FontCategory.URDU -> SAMPLE_URDU
        FontCategory.HINDI -> SAMPLE_HINDI
        FontCategory.ENGLISH -> SAMPLE_ENGLISH
        FontCategory.ALL -> when {
            FontCategory.URDU in detectedCategories -> SAMPLE_URDU
            FontCategory.ARABIC in detectedCategories -> SAMPLE_ARABIC
            FontCategory.HINDI in detectedCategories -> SAMPLE_HINDI
            FontCategory.ENGLISH in detectedCategories -> SAMPLE_ENGLISH
            else -> SAMPLE_URDU
        }
    }
}
