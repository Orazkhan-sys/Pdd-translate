package com.example.pddtranslator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FullReviewRegressionTest {
    // Reproduces an English review shown unmodified on the full-comments screen
    // while its short preview on the product page had a Russian translation.
    private val fullReview =
        "Wow, this bird cage is way better than I expected! The quality is excellent—the wires " +
        "are thick and sturdy, not flimsy at all. My monk parakeet's old cage was too small, " +
        "so this one is much more spacious. I'll just need to buy some extra accessories " +
        "later, but it's almost like having a mansion for my birds! And best of all, " +
        "the price is fantastic. Highly recommend!"

    @Test fun fullEnglishCommentIsRoutedToEnglishTranslation() {
        assertEquals(true, fullReview.length > 220)
        assertEquals(TranslationRouter.Source.ENGLISH, TranslationRouter.source(fullReview))
        assertEquals(fullReview, AccessibilityTextFilter.candidate(
            fullReview, "", "TextView", "", 0, 700, 410, 3f
        ))
        assertNull(EnglishGlossary.translate(fullReview))
    }

    @Test fun longEnglishTextContainingBrandCanStillBeProse() {
        val review = "I used this Xiaomi speaker for several days. ".repeat(12)
        assertEquals(TranslationRouter.Source.ENGLISH, TranslationRouter.source(review))
    }

    @Test fun dangerousNonProseIsStillRejected() {
        assertEquals(TranslationRouter.Source.NONE,
            TranslationRouter.source("ABC-1234"))
        assertEquals(TranslationRouter.Source.NONE,
            TranslationRouter.source("Nike Air Max 270"))
        assertEquals(TranslationRouter.Source.NONE,
            TranslationRouter.source("https://shop.example.com"))
        assertEquals(TranslationRouter.Source.NONE,
            TranslationRouter.source("enough words to count ".repeat(1200)))
    }
}
