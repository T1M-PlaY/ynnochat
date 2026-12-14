package net.ynno.ynnochat.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.ynno.ynnochat.ui.theme.ThemeConfig
import net.ynno.ynnochat.ui.theme.ThemeManager
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoDanger
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoOutline
import net.ynno.ynnochat.ui.theme.YnnoSurface
import net.ynno.ynnochat.ui.theme.YnnoSurfaceHigh
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim
import net.ynno.ynnochat.ui.theme.accentPresets
import net.ynno.ynnochat.ui.theme.parseThemeColor

@Composable
fun ThemeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val themes = ThemeManager.themes
    val activeId = ThemeManager.activeId
    val accentId = ThemeManager.accentId
    var deleting by remember { mutableStateOf<ThemeConfig?>(null) }

    val importer = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            ThemeManager.importTheme(context.contentResolver, uri)
                .onSuccess { Toast.makeText(context, "Тема «${it.name}» добавлена", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, it.message ?: "Не удалось импортировать", Toast.LENGTH_LONG).show() }
        }
    }

    val dark = themes.filter { it.dark }
    val light = themes.filterNot { it.dark }
    val custom = themes.filterNot { ThemeManager.isBuiltin(it.id) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(YnnoBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад", tint = YnnoText)
                }
                Text(
                    "Оформление",
                    color = YnnoText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                )
            }
        }

        item { SectionTitle("Тёмные темы") }
        items(dark, key = { "dark-${it.id}" }) { theme ->
            ThemeRow(theme, theme.id == activeId) { ThemeManager.selectTheme(theme.id) }
        }

        item { SectionTitle("Светлые темы") }
        items(light, key = { "light-${it.id}" }) { theme ->
            ThemeRow(theme, theme.id == activeId) { ThemeManager.selectTheme(theme.id) }
        }

        item {
            SectionTitle("Акцент")
            Text(
                "Цвет кнопок, ссылок и выделений. «Как в теме» — родной акцент выбранной темы.",
                color = YnnoTextDim,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentRow(
                    title = "Как в теме",
                    color = ThemeManager.palette.accent,
                    selected = accentId == null,
                    onClick = { ThemeManager.selectAccent(null) },
                )
                accentPresets.forEach { preset ->
                    AccentRow(
                        title = preset.name,
                        color = parseThemeColor(preset.accent, YnnoGreen),
                        selected = accentId == preset.id,
                        onClick = { ThemeManager.selectAccent(preset.id) },
                    )
                }
            }
        }

        item { SectionTitle("Свои темы") }
        if (custom.isEmpty()) {
            item {
                Text(
                    "Пока нет. Импортируйте JSON-файл темы — он сохранится на телефоне и не удалится при обновлении приложения.",
                    color = YnnoTextDim,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
        } else {
            items(custom, key = { "custom-${it.id}" }) { theme ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        ThemeRow(theme, theme.id == activeId) { ThemeManager.selectTheme(theme.id) }
                    }
                    IconButton(onClick = { deleting = theme }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = YnnoDanger)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            ActionRow(Icons.Rounded.UploadFile, "Импортировать JSON") {
                importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            }
            ActionRow(Icons.Rounded.ContentCopy, "Скопировать шаблон") {
                clipboard.setText(AnnotatedString(ThemeManager.templateJson()))
                Toast.makeText(context, "Шаблон темы скопирован", Toast.LENGTH_SHORT).show()
            }
            ActionRow(Icons.Rounded.Add, "Как сделать свою тему") {
                clipboard.setText(AnnotatedString(THEME_HELP))
                Toast.makeText(context, "Инструкция скопирована", Toast.LENGTH_SHORT).show()
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }

    val pending = deleting
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Удалить тему?", color = YnnoText) },
            text = { Text("«${pending.name}» будет удалена с этого телефона.", color = YnnoTextDim) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        ThemeManager.deleteTheme(pending.id)
                            .onFailure { Toast.makeText(context, it.message ?: "Ошибка", Toast.LENGTH_SHORT).show() }
                    }
                    deleting = null
                }) {
                    Text("Удалить", color = YnnoDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text("Отмена", color = YnnoTextDim)
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = YnnoTextDim,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun ThemeRow(theme: ThemeConfig, selected: Boolean, onClick: () -> Unit) {
    val background = parseThemeColor(theme.background, Color.Black)
    val raised = parseThemeColor(theme.surfaceHigh, background)
    val accent = parseThemeColor(theme.accent, YnnoGreen)
    val text = parseThemeColor(theme.text, Color.White)
    val dim = parseThemeColor(theme.textDim, text.copy(alpha = 0.7f))
    val border = if (selected) YnnoGreen else YnnoOutline

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .border(if (selected) 1.5.dp else 1.dp, border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Swatch(background)
            Swatch(raised)
            Swatch(accent)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                theme.name,
                color = text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    theme.dark && ThemeManager.isBuiltin(theme.id) -> "встроенная · тёмная"
                    !theme.dark && ThemeManager.isBuiltin(theme.id) -> "встроенная · светлая"
                    theme.dark -> "своя · тёмная"
                    else -> "своя · светлая"
                },
                color = dim,
                fontSize = 11.sp,
            )
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "Выбрана", tint = accent, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(
        Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
    )
}

@Composable
private fun AccentRow(title: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(YnnoSurface)
            .border(1.dp, if (selected) color else YnnoOutline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(12.dp))
        Text(title, color = YnnoText, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(YnnoSurface)
            .border(1.dp, YnnoOutline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = YnnoGreen, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, color = YnnoText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
    Spacer(Modifier.height(8.dp))
}

private const val THEME_HELP = """Как добавить свою тему Ynnochat

1. Нажмите «Скопировать шаблон» — получите JSON.
2. Измените id, name и цвета (#RRGGBB).
3. Сохраните файл с расширением .json.
4. В приложении: Оформление → Импортировать JSON.

Обязательные поля: id, name, dark, background, surface,
surfaceHigh, outline, text, textDim, accent.
Необязательные: accentDeep, accentSoft, ink, danger, warn, warnBg.

id — латиница, цифры, дефис и подчёркивание, до 40 символов.
Свои темы хранятся в памяти приложения и переживают обновления."""
