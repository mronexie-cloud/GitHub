package com.gameocr.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingMenuTourPaletteTest {
    @Test
    fun colors_useExpectedApricotTokens_tableDriven() {
        data class Case(
            val name: String,
            val nightMode: Boolean,
            val expected: FloatingMenuTourColors,
        )

        val cases = listOf(
            Case(
                name = "light",
                nightMode = false,
                expected = FloatingMenuTourColors(
                    surface = 0xFFFFFFFF.toInt(),
                    text = 0xFF2F2B28.toInt(),
                    secondaryText = 0xFF7D756D.toInt(),
                    accent = 0xFFF26B1D.toInt(),
                    actionText = 0xFFFFFFFF.toInt(),
                    border = 0xFFEDE3D7.toInt(),
                ),
            ),
            Case(
                name = "dark",
                nightMode = true,
                expected = FloatingMenuTourColors(
                    surface = 0xFF2A2420.toInt(),
                    text = 0xFFF6EEE5.toInt(),
                    secondaryText = 0xFFA99D90.toInt(),
                    accent = 0xFFF26B1D.toInt(),
                    actionText = 0xFFFFFFFF.toInt(),
                    border = 0xFF3A322C.toInt(),
                ),
            ),
        )

        cases.forEach { case ->
            assertEquals(
                case.name,
                case.expected,
                FloatingMenuTourPalette.colors(case.nightMode),
            )
        }
    }
}
