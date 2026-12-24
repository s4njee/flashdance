package dev.flashdance.ui.kit

import androidx.compose.foundation.text.input.TextFieldState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnlyOnceTest {
    @Test
    fun knowsWhatIsThereTwice() {
        assertTrue(repeats("か", "かか"))
        assertTrue(repeats("日本[[か]]語", "日本[[かか]]語"))
        assertTrue(repeats("ababab", "abababab"))
        assertFalse(repeats("か", "かき"))
        assertFalse(repeats("", "か"))
        assertFalse(repeats("かか", "か"))
        assertFalse(repeats("か", "か"))
        assertFalse(repeats("old", "a new text"), "a password manager may fill a field from outside")
    }

    @Test
    fun onlyWhoeverIsInTheFieldCanTypeTheSameTwice() {
        val state = TextFieldState("か")
        val once = OnlyOnce()

        fun type(text: String) =
            state.edit {
                append(text)
                with(once) { transformInput() }
            }
        type("か")
        assertEquals("か", state.text.toString())
        once.hasFocus = true
        type("か")
        assertEquals("かか", state.text.toString())
    }
}
