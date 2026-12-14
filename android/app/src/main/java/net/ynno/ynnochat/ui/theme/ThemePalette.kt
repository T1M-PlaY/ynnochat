package net.ynno.ynnochat.ui.theme

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Тема оформления — обычный JSON-конфиг.
 *
 * Пользовательскую тему можно положить файлом в папку приложения
 * (files/themes) или импортировать через экран «Оформление». Формат:
 *
 * {
 *   "id": "my-theme",
 *   "name": "Моя тема",
 *   "dark": true,
 *   "background": "#0B0F14",
 *   "surface": "#111820",
 *   "surfaceHigh": "#18222C",
 *   "outline": "#26323E",
 *   "text": "#E8F1F8",
 *   "textDim": "#8FA3B5",
 *   "accent": "#5CB8FF",
 *   "accentDeep": "#2E8FD6",   // необязательно
 *   "accentSoft": "#A6D8FF",   // необязательно
 *   "ink": "#06121A",          // необязательно
 *   "danger": "#FF5C6C",       // необязательно
 *   "warn": "#FFB020",         // необязательно
 *   "warnBg": "#201A08"        // необязательно
 * }
 */
@Serializable
data class ThemeConfig(
    val id: String,
    val name: String,
    val dark: Boolean,
    val background: String,
    val surface: String,
    val surfaceHigh: String,
    val outline: String,
    val text: String,
    val textDim: String,
    val accent: String,
    val accentDeep: String? = null,
    val accentSoft: String? = null,
    val ink: String? = null,
    val danger: String? = null,
    val warn: String? = null,
    val warnBg: String? = null,
)

/** Готовая палитра с разобранными цветами. */
data class YnnoPalette(
    val id: String,
    val name: String,
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val text: Color,
    val textDim: Color,
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val ink: Color,
    val danger: Color,
    val warn: Color,
    val warnBg: Color,
)

data class AccentPreset(
    val id: String,
    val name: String,
    val accent: String,
    val deep: String,
    val soft: String,
    val ink: String,
)

fun parseThemeColor(value: String, fallback: Color): Color {
    val cleaned = value.trim().removePrefix("#")
    val full = when (cleaned.length) {
        6 -> "FF$cleaned"
        8 -> cleaned
        else -> return fallback
    }
    if (full.any { it !in "0123456789abcdefABCDEF" }) return fallback
    return runCatching { Color(full.toLong(16)) }.getOrDefault(fallback)
}

private fun mix(first: Color, second: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = first.red + (second.red - first.red) * t,
        green = first.green + (second.green - first.green) * t,
        blue = first.blue + (second.blue - first.blue) * t,
        alpha = first.alpha + (second.alpha - first.alpha) * t,
    )
}

fun ThemeConfig.resolve(): YnnoPalette {
    val background = parseThemeColor(background, Color(0xFF050706))
    val surface = parseThemeColor(surface, background)
    val surfaceRaised = parseThemeColor(surfaceHigh, surface)
    val accent = parseThemeColor(accent, Color(0xFF00E676))
    val fallbackInk = if (dark) Color(0xFF04120A) else Color.White
    return YnnoPalette(
        id = id,
        name = name,
        dark = dark,
        background = background,
        surface = surface,
        surfaceHigh = surfaceRaised,
        outline = parseThemeColor(outline, surfaceRaised),
        text = parseThemeColor(text, if (dark) Color(0xFFE8F5EC) else Color(0xFF101A14)),
        textDim = parseThemeColor(textDim, if (dark) Color(0xFF8CA096) else Color(0xFF5A7364)),
        accent = accent,
        accentDeep = parseThemeColor(accentDeep ?: accentHex(accent, 0.24f), accent),
        accentSoft = parseThemeColor(accentSoft ?: accentHex(accent, -0.45f), accent),
        ink = parseThemeColor(ink ?: "", fallbackInk),
        danger = parseThemeColor(danger ?: "", Color(0xFFFF5C6C)),
        warn = parseThemeColor(warn ?: "", Color(0xFFFFB020)),
        warnBg = parseThemeColor(warnBg ?: "", if (dark) Color(0xFF2A2108) else Color(0xFFFFF3D6)),
    )
}

/** Затемняет (amount > 0) или осветляет (amount < 0) цвет и возвращает hex. */
private fun accentHex(color: Color, amount: Float): String {
    val target = if (amount >= 0) Color.Black else Color.White
    val result = mix(color, target, kotlin.math.abs(amount))
    return result.toHex()
}

fun Color.toHex(): String {
    val r = (red * 255f).toInt().coerceIn(0, 255)
    val g = (green * 255f).toInt().coerceIn(0, 255)
    val b = (blue * 255f).toInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(r, g, b)
}

fun ThemeConfig.validate(): String? {
    if (!id.matches(Regex("[a-z0-9][a-z0-9_-]{0,39}"))) {
        return "id: латиница, цифры, дефис и подчёркивание, до 40 символов"
    }
    if (name.isBlank() || name.length > 40) return "name: от 1 до 40 символов"
    val required = listOf(
        background, surface, surfaceHigh, outline, text, textDim, accent,
    )
    if (required.any { !it.matches(Regex("#?[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) }) {
        return "цвета должны быть в формате #RRGGBB"
    }
    return null
}

val accentPresets = listOf(
    AccentPreset("green", "Зелёный", "#00E676", "#00B25A", "#69F0AE", "#04120A"),
    AccentPreset("sky", "Голубо-синий", "#5CB8FF", "#2E8FD6", "#A6D8FF", "#06121A"),
    AccentPreset("burgundy", "Бордовый", "#E0455F", "#B32B44", "#F58AA0", "#FFFFFF"),
    AccentPreset("pink", "Розовый", "#FF7BC4", "#E053A5", "#FFB3DD", "#1A0512"),
)

val builtinThemes = listOf(
    ThemeConfig(
        id = "neon-black",
        name = "Неоново-чёрная",
        dark = true,
        background = "#050706",
        surface = "#0C120E",
        surfaceHigh = "#131C16",
        outline = "#1E2B23",
        text = "#E8F5EC",
        textDim = "#8CA096",
        accent = "#00E676",
        accentDeep = "#00B25A",
        accentSoft = "#69F0AE",
        ink = "#04120A",
        danger = "#FF5C6C",
        warn = "#FFC861",
        warnBg = "#201A08",
    ),
    ThemeConfig(
        id = "dark-mint",
        name = "Тёмная мята",
        dark = true,
        background = "#06110C",
        surface = "#0C1A12",
        surfaceHigh = "#12261B",
        outline = "#1D3A2A",
        text = "#E7F7EE",
        textDim = "#87A796",
        accent = "#35E08F",
        accentDeep = "#1FAE6B",
        accentSoft = "#8AF0BE",
        ink = "#04120A",
        danger = "#FF6B7A",
        warn = "#FFC861",
        warnBg = "#1B2A12",
    ),
    ThemeConfig(
        id = "dark-sky",
        name = "Тёмное небо",
        dark = true,
        background = "#07101A",
        surface = "#0C1724",
        surfaceHigh = "#122132",
        outline = "#1D3348",
        text = "#E6F1FA",
        textDim = "#86A0B8",
        accent = "#5CB8FF",
        accentDeep = "#2E8FD6",
        accentSoft = "#A6D8FF",
        ink = "#06121A",
        danger = "#FF6B7A",
        warn = "#FFC861",
        warnBg = "#1A2410",
    ),
    ThemeConfig(
        id = "dark-burgundy",
        name = "Тёмный бордо",
        dark = true,
        background = "#130608",
        surface = "#1C0B10",
        surfaceHigh = "#261017",
        outline = "#3A1A23",
        text = "#F7E9EC",
        textDim = "#B08A92",
        accent = "#E0455F",
        accentDeep = "#B32B44",
        accentSoft = "#F58AA0",
        ink = "#FFFFFF",
        danger = "#FF7A8A",
        warn = "#FFC861",
        warnBg = "#2A1410",
    ),
    ThemeConfig(
        id = "dark-pink",
        name = "Тёмная роза",
        dark = true,
        background = "#140810",
        surface = "#1E0D18",
        surfaceHigh = "#291222",
        outline = "#3D1B32",
        text = "#F9E9F3",
        textDim = "#B58DA6",
        accent = "#FF7BC4",
        accentDeep = "#E053A5",
        accentSoft = "#FFB3DD",
        ink = "#1A0512",
        danger = "#FF7A9A",
        warn = "#FFC861",
        warnBg = "#2A1422",
    ),
    ThemeConfig(
        id = "light-mint",
        name = "Мятный",
        dark = false,
        background = "#F2FBF6",
        surface = "#FFFFFF",
        surfaceHigh = "#E6F6EC",
        outline = "#C9E5D6",
        text = "#0B1A12",
        textDim = "#5B7568",
        accent = "#0B8A54",
        accentDeep = "#076B41",
        accentSoft = "#5FC79A",
        ink = "#FFFFFF",
        danger = "#C63248",
        warn = "#A86A00",
        warnBg = "#FFF3D6",
    ),
    ThemeConfig(
        id = "light-sky",
        name = "Небесный",
        dark = false,
        background = "#F2F8FE",
        surface = "#FFFFFF",
        surfaceHigh = "#E6F1FB",
        outline = "#C8DCEC",
        text = "#0A1622",
        textDim = "#5A7186",
        accent = "#0F78B4",
        accentDeep = "#0A5C8C",
        accentSoft = "#7FC4EA",
        ink = "#FFFFFF",
        danger = "#C63248",
        warn = "#A86A00",
        warnBg = "#FFF3D6",
    ),
    ThemeConfig(
        id = "light-burgundy",
        name = "Светлый бордовый",
        dark = false,
        background = "#FDF3F5",
        surface = "#FFFFFF",
        surfaceHigh = "#F7E4E9",
        outline = "#EAC9D1",
        text = "#210A0F",
        textDim = "#7A5560",
        accent = "#B02545",
        accentDeep = "#8A1834",
        accentSoft = "#E08CA0",
        ink = "#FFFFFF",
        danger = "#C63248",
        warn = "#A86A00",
        warnBg = "#FFF3D6",
    ),
    ThemeConfig(
        id = "light-pink",
        name = "Мягко розовый",
        dark = false,
        background = "#FDF4F9",
        surface = "#FFFFFF",
        surfaceHigh = "#F9E7F1",
        outline = "#EDCBDD",
        text = "#210B16",
        textDim = "#7C586A",
        accent = "#C23A8A",
        accentDeep = "#9C2A6D",
        accentSoft = "#F0A6CE",
        ink = "#FFFFFF",
        danger = "#C63248",
        warn = "#A86A00",
        warnBg = "#FFF3D6",
    ),
)

fun themeJson(): Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    prettyPrint = true
}
