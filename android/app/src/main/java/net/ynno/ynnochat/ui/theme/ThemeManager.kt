package net.ynno.ynnochat.ui.theme

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File

/**
 * Хранилище тем и текущей палитры.
 *
 * Встроенные темы лежат в коде, пользовательские — JSON-файлами в files/themes.
 * Файлы внутренней памяти переживают обновление приложения, а выбор темы
 * хранится в SharedPreferences.
 */
object ThemeManager {
    private const val PREFS = "ynnochat_prefs"
    private const val KEY_THEME = "theme_id"
    private const val KEY_ACCENT = "accent_id"

    private lateinit var prefs: SharedPreferences
    private lateinit var themesDir: File

    private val _palette = mutableStateOf(builtinThemes.first().resolve())
    val palette: YnnoPalette get() = _palette.value

    private val _themes = mutableStateOf(builtinThemes)
    val themes: List<ThemeConfig> get() = _themes.value

    private val _activeId = mutableStateOf(builtinThemes.first().id)
    val activeId: String get() = _activeId.value

    private val _accentId = mutableStateOf<String?>(null)
    val accentId: String? get() = _accentId.value

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        themesDir = File(context.applicationContext.filesDir, "themes").apply { mkdirs() }
        reload()
    }

    fun isBuiltin(id: String): Boolean = builtinThemes.any { it.id == id }

    fun selectTheme(id: String) {
        if (_themes.value.none { it.id == id }) return
        _activeId.value = id
        prefs.edit().putString(KEY_THEME, id).apply()
        applyCurrent()
    }

    /** null — вернуть акцент темы, иначе один из [accentPresets]. */
    fun selectAccent(id: String?) {
        _accentId.value = id?.takeIf { value -> accentPresets.any { it.id == value } }
        prefs.edit().putString(KEY_ACCENT, _accentId.value ?: "").apply()
        applyCurrent()
    }

    fun reload() {
        val custom = themesDir.listFiles { file -> file.isFile && file.extension == "json" }
            ?.mapNotNull { file -> runCatching { parse(file.readText()) }.getOrNull() }
            ?.filter { it.validate() == null && !isBuiltin(it.id) }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
        _themes.value = builtinThemes + custom.distinctBy { it.id }

        val storedTheme = prefs.getString(KEY_THEME, null)
        _activeId.value = _themes.value.find { it.id == storedTheme }?.id
            ?: builtinThemes.first().id
        _accentId.value = prefs.getString(KEY_ACCENT, null)
            ?.takeIf { value -> value.isNotBlank() && accentPresets.any { it.id == value } }
        applyCurrent()
    }

    private fun applyCurrent() {
        val base = _themes.value.find { it.id == _activeId.value } ?: builtinThemes.first()
        val preset = _accentId.value?.let { id -> accentPresets.find { it.id == id } }
        val config = if (preset == null) {
            base
        } else {
            base.copy(
                accent = preset.accent,
                accentDeep = preset.deep,
                accentSoft = preset.soft,
                ink = preset.ink,
            )
        }
        _palette.value = config.resolve()
    }

    suspend fun importTheme(resolver: ContentResolver, uri: Uri): Result<ThemeConfig> =
        withContext(Dispatchers.IO) {
            runCatching {
                val text = resolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader().readText()
                } ?: error("Не удалось прочитать файл")
                val config = parse(text)
                config.validate()?.let { error(it) }
                if (isBuiltin(config.id)) error("id «${config.id}» уже занят встроенной темой")
                val file = File(themesDir, "${config.id}.json")
                file.writeText(themeJson().encodeToString(config))
                withContext(Dispatchers.Main) { reload() }
                config
            }
        }

    suspend fun deleteTheme(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (isBuiltin(id)) error("Встроенную тему удалить нельзя")
            File(themesDir, "$id.json").delete()
            withContext(Dispatchers.Main) {
                if (_activeId.value == id) selectTheme(builtinThemes.first().id)
                reload()
            }
        }
    }

    fun templateJson(): String = themeJson().encodeToString(
        ThemeConfig(
            id = "my-theme",
            name = "Моя тема",
            dark = true,
            background = "#0B0F14",
            surface = "#111820",
            surfaceHigh = "#18222C",
            outline = "#26323E",
            text = "#E8F1F8",
            textDim = "#8FA3B5",
            accent = "#5CB8FF",
            accentDeep = "#2E8FD6",
            accentSoft = "#A6D8FF",
            ink = "#06121A",
        ),
    )

    private fun parse(text: String): ThemeConfig = themeJson().decodeFromString(text)
}
