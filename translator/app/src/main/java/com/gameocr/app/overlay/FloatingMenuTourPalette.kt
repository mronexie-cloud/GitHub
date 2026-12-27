package com.gameocr.app.overlay

internal data class FloatingMenuTourColors(
    val surface: Int,
    val text: Int,
    val secondaryText: Int,
    val accent: Int,
    val actionText: Int,
    val border: Int,
)

internal object FloatingMenuTourPalette {
    fun colors(nightMode: Boolean): FloatingMenuTourColors = if (nightMode) {
        FloatingMenuTourColors(
            surface = 0xFF2A2420.toInt(), // card
            text = 0xFFF6EEE5.toInt(), // ink
            secondaryText = 0xFFA99D90.toInt(), // secondary
            accent = 0xFFF26B1D.toInt(), // tangerine
            actionText = 0xFFFFFFFF.toInt(),
            border = 0xFF3A322C.toInt(), // hairline
        )
    } else {
        FloatingMenuTourColors(
            surface = 0xFFFFFFFF.toInt(), // card
            text = 0xFF2F2B28.toInt(), // ink
            secondaryText = 0xFF7D756D.toInt(), // secondary
            accent = 0xFFF26B1D.toInt(), // tangerine
            actionText = 0xFFFFFFFF.toInt(),
            border = 0xFFEDE3D7.toInt(), // hairline
        )
    }
}
