package dev.flashdance.core

import kotlin.test.Test
import kotlin.test.assertEquals

class FrontSizeTest {
    @Test
    fun followsTheDesign() {
        assertEquals(FrontSize.GLYPH, FrontSize.of("懐かしい"))
        assertEquals(FrontSize.NORMAL, FrontSize.of("Rc<T>"))
        assertEquals(FrontSize.NORMAL, FrontSize.of("What is the capital of Bhutan?"))
        assertEquals(FrontSize.NORMAL, FrontSize.of("a".repeat(90)))
        assertEquals(FrontSize.LONG, FrontSize.of("a".repeat(91)))
    }
}
