package dev.flashdance.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.flashdance.ui.theme.FlashdanceAccent
import dev.flashdance.ui.theme.FlashdanceColors
import dev.flashdance.ui.theme.FlashdanceTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The artboards, `flashdance-tokens.json` and the Kotlin theme must agree. */
class DesignTokensTest {
    private val design = File(System.getProperty("flashdance.root"), "design")
    private val tokens =
        Json
            .parseToJsonElement(
                design.resolve("flashdance-tokens.json").readText(),
            ).jsonObject

    @Test
    fun kotlinColoursMatchTheTokens() {
        assertEquals(tokens.strings("colors"), FlashdanceColors().named.mapValues { it.value.hex() })
    }

    @Test
    fun accentsMatchTheTokens() {
        assertEquals(
            tokens.strings("accents"),
            FlashdanceAccent.entries.associate { it.name.lowercase() to it.color.hex() },
        )
        assertEquals(tokens.string("defaultAccent"), FlashdanceAccent.RED.name.lowercase())
        assertEquals(tokens.string("primaryButtonAccentShare").toFloat(), FlashdanceColors.ACCENT_FILL_SHARE)
        assertEquals(tokens.getValue("pointerScale").jsonPrimitive.float, FlashdanceTheme.POINTER_SCALE)
    }

    @Test
    fun tokensCoverEveryColourInTheArtboards() {
        val drawn =
            design
                .resolve("artboards")
                .listFiles { file -> file.extension == "html" }!!
                .flatMap { file -> Regex("#[0-9a-f]{6}").findAll(file.readText()).map { it.value } }
                .toSortedSet()
        val known = (tokens.strings("colors").values + tokens.strings("accents").values).toSortedSet()
        assertEquals(known, drawn)
    }

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

    private fun JsonObject.strings(key: String) =
        getValue(key).jsonObject.mapValues { it.value.jsonPrimitive.content }

    private fun Color.hex() = "#%06x".format(toArgb() and 0xFFFFFF)
}
