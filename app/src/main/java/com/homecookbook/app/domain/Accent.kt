package com.homecookbook.app.domain

/**
 * The colour of buttons, tabs, chips and step numbers, picked in Settings. Each comes as a pair: a deep
 * shade for the white page and a pale one for dark mode, with a soft tint behind selected chips. All
 * stay readable (contrast 4.5:1 or more). Colours are ARGB.
 */
enum class Accent(
    val label: String,
    val light: Long,
    val lightTint: Long,
    /** The "Saved" note in the editor: a softer shade of [light]. */
    val lightSaved: Long,
    val dark: Long,
    /** Text and icons on a [dark] button. */
    val onDark: Long,
    val darkTint: Long,
) {
    GREEN("Green", 0xFF1E5B3A, 0xFFEAF2EC, 0xFF4C7A5E, 0xFF8FC9A3, 0xFF0D2618, 0xFF1F3327),
    TEAL("Teal", 0xFF0E5E62, 0xFFE3F0F0, 0xFF4A7C7F, 0xFF84CDD0, 0xFF00292B, 0xFF163234),
    BLUE("Blue", 0xFF23508F, 0xFFE8EEF7, 0xFF5774A0, 0xFFA3BFEB, 0xFF0B2142, 0xFF1C2A3F),
    PLUM("Plum", 0xFF6E3170, 0xFFF3EAF3, 0xFF8A6189, 0xFFDDB0DC, 0xFF35123A, 0xFF31233A),
    BERRY("Berry", 0xFF9A1F55, 0xFFF8E9F0, 0xFFA15E7C, 0xFFF2A9CC, 0xFF4A0B2A, 0xFF3A1F2D),
}
