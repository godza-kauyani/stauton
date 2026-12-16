package com.example.ui.theme

import androidx.compose.ui.graphics.Color

data class BoardThemeSpec(
    val id: String,
    val name: String,
    val lightSquare: Color,
    val darkSquare: Color,
    val lastMoveTint: Color,
    val selectedTint: Color,
    val frameColor: Color,
    val markedRedLight: Color = BoardMarkRedLight,
    val markedRedDark: Color = BoardMarkRedDark
)

object BoardThemes {
    const val CUSTOM_ID = "custom"

    val Tournament = BoardThemeSpec(
        id = "tournament",
        name = "Green",
        lightSquare = BoardLightClassic,
        darkSquare = BoardDarkClassic,
        lastMoveTint = Color(0x8CF6F669),
        selectedTint = Color(0xAAF6F669),
        frameColor = BoardFrameClassic,
        markedRedLight = BoardMarkRedLight,
        markedRedDark = BoardMarkRedDark
    )

    val Walnut = BoardThemeSpec(
        id = "walnut",
        name = "Walnut",
        lightSquare = Color(0xFFF0D9B5),
        darkSquare = Color(0xFFB58863),
        lastMoveTint = Color(0x8CF5E356),
        selectedTint = Color(0xAAF5E356),
        frameColor = Color(0xFF343330)
    )

    val Slate = BoardThemeSpec(
        id = "slate",
        name = "Slate",
        lightSquare = Color(0xFFDEE4E8),
        darkSquare = Color(0xFF6A8396),
        lastMoveTint = Color(0x8C7FC4E8),
        selectedTint = Color(0xAA7FC4E8),
        frameColor = Color(0xFF343330)
    )

    val Obsidian = BoardThemeSpec(
        id = "obsidian",
        name = "Charcoal",
        lightSquare = Color(0xFFCBCBC6),
        darkSquare = Color(0xFF4F5357),
        lastMoveTint = Color(0x8CDFB456),
        selectedTint = Color(0xAADFB456),
        frameColor = Color(0xFF262421)
    )

    val Rosewood = BoardThemeSpec(
        id = "rosewood",
        name = "Crimson",
        lightSquare = Color(0xFFF2E2CC),
        darkSquare = Color(0xFF9E5248),
        lastMoveTint = Color(0x8CE9C45C),
        selectedTint = Color(0xAAE9C45C),
        frameColor = Color(0xFF343330)
    )

    val Emerald = BoardThemeSpec(
        id = "emerald",
        name = "Emerald",
        lightSquare = Color(0xFFE9EFEA),
        darkSquare = Color(0xFF4B7356),
        lastMoveTint = Color(0x8CCBD964),
        selectedTint = Color(0xAACBD964),
        frameColor = Color(0xFF343330)
    )

    val presets: List<BoardThemeSpec> = listOf(
        Tournament,
        Walnut,
        Emerald,
        Slate,
        Rosewood,
        Obsidian
    )

    fun custom(lightHex: Long, darkHex: Long, highlightHex: Long): BoardThemeSpec {
        val light = Color(lightHex.toInt())
        val dark = Color(darkHex.toInt())
        val hl = Color(highlightHex.toInt()).copy(alpha = 0.62f)
        return BoardThemeSpec(
            id = CUSTOM_ID,
            name = "Custom",
            lightSquare = light,
            darkSquare = dark,
            lastMoveTint = hl,
            selectedTint = hl.copy(alpha = 0.78f),
            frameColor = BoardFrameClassic
        )
    }

    fun resolve(
        id: String,
        customLightHex: Long = DEFAULT_CUSTOM_LIGHT,
        customDarkHex: Long = DEFAULT_CUSTOM_DARK,
        customHighlightHex: Long = DEFAULT_CUSTOM_HIGHLIGHT
    ): BoardThemeSpec {
        if (id == CUSTOM_ID) return custom(customLightHex, customDarkHex, customHighlightHex)
        return presets.firstOrNull { it.id == id } ?: Tournament
    }

    const val DEFAULT_CUSTOM_LIGHT = 0xFFEEEED5L
    const val DEFAULT_CUSTOM_DARK = 0xFF7D945DL
    const val DEFAULT_CUSTOM_HIGHLIGHT = 0xFFE2514CL

    val lightSwatches = listOf(
        0xFFEEEED5L, 0xFFF0D9B5L, 0xFFF2E2CCL, 0xFFDEE4E8L,
        0xFFE9EFEAL, 0xFFCBCBC6L, 0xFFF7F0E4L, 0xFFE4D5C7L
    )
    val darkSwatches = listOf(
        0xFF7D945DL, 0xFFB58863L, 0xFF4B7356L, 0xFF6A8396L,
        0xFF9E5248L, 0xFF4F5357L, 0xFF5C6B73L, 0xFF6E5773L
    )
    val highlightSwatches = listOf(
        0xFFE2514CL, 0xFFF6F669L, 0xFF81B64CL, 0xFF7FC4E8L,
        0xFFE8986CL, 0xFFD99BC4L
    )
}

enum class PieceSetStyle(val id: String, val label: String, val subtitle: String) {
    NEO("neo", "Neo", "Crisp cel-shaded tournament pieces"),
    STAUNTON("staunton", "Staunton", "Classic sculpted silhouettes"),
    MINIMAL("minimal", "Architectural", "Bold geometric minimal forms"),
    IVORY_EBONY("ivory_ebony", "Ivory & Ebony", "Warm boxwood and gilded dark");

    companion object {
        fun fromId(id: String?): PieceSetStyle =
            entries.firstOrNull { it.id == id } ?: NEO
    }
}
