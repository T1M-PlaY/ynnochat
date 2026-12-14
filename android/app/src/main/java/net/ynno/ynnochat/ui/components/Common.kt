package net.ynno.ynnochat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import net.ynno.ynnochat.data.UserDto
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoDanger
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoGreenDeep
import net.ynno.ynnochat.ui.theme.YnnoInk
import net.ynno.ynnochat.ui.theme.YnnoOutline
import net.ynno.ynnochat.ui.theme.YnnoSurface
import net.ynno.ynnochat.ui.theme.YnnoSurfaceHigh
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim
import net.ynno.ynnochat.ui.theme.YnnoWarn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val YnnoGradient: Brush get() = Brush.linearGradient(listOf(YnnoGreen, YnnoGreenDeep))

fun parseHexColor(value: String): Color = runCatching {
    val hex = value.removePrefix("#")
    val full = if (hex.length == 6) "FF$hex" else hex
    Color(full.toLong(16))
}.getOrDefault(YnnoGreen)

fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")
private val shortDateFormat = DateTimeFormatter.ofPattern("dd.MM")
private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale("ru"))

fun formatClock(timestamp: Long): String =
    clockFormat.format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))

fun formatChatTime(timestamp: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when {
        date == today -> formatClock(timestamp)
        date == today.minusDays(1) -> "вчера"
        else -> shortDateFormat.format(date)
    }
}

fun formatDayLabel(timestamp: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (date) {
        today -> "Сегодня"
        today.minusDays(1) -> "Вчера"
        else -> dayFormat.format(date)
    }
}

fun sameDay(first: Long, second: Long): Boolean {
    val zone = ZoneId.systemDefault()
    return Instant.ofEpochMilli(first).atZone(zone).toLocalDate() ==
        Instant.ofEpochMilli(second).atZone(zone).toLocalDate()
}

fun presenceText(user: UserDto, typing: Boolean): String = when {
    typing -> "печатает…"
    user.online -> "в сети"
    user.lastSeen > 0 -> "был(а) ${formatChatTime(user.lastSeen)}"
    else -> "не в сети"
}

@Composable
fun YnnoLogo(size: Dp = 64.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(YnnoGradient),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Y",
            color = YnnoInk,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size.value * 0.46f).sp,
        )
    }
}

@Composable
fun UserAvatar(
    user: UserDto,
    size: Dp = 52.dp,
    showOnline: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val color = remember(user.avatarColor) { parseHexColor(user.avatarColor) }
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.55f)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials(user.displayName.ifBlank { user.username }),
                color = YnnoInk,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.34f).sp,
            )
        }
        if (showOnline && user.online) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.28f)
                    .clip(CircleShape)
                    .background(YnnoGreen)
                    .border((size.value * 0.05f).dp, YnnoBlack, CircleShape),
            )
        }
    }
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (enabled) YnnoGradient
                else Brush.linearGradient(listOf(YnnoSurfaceHigh, YnnoSurfaceHigh)),
            )
            .clickable(enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = YnnoInk,
                strokeWidth = 2.5.dp,
            )
        } else {
            Text(
                text = text,
                color = if (enabled) YnnoInk else YnnoTextDim,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
    }
}

@Composable
fun YnnoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    enabled: Boolean = true,
    placeholder: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = YnnoTextDim.copy(alpha = 0.6f)) } },
        leadingIcon = leadingIcon?.let {
            { Icon(it, contentDescription = null, tint = YnnoTextDim) }
        },
        trailingIcon = trailing,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        singleLine = singleLine,
        maxLines = maxLines,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = YnnoGreen,
            unfocusedBorderColor = YnnoOutline,
            disabledBorderColor = YnnoOutline,
            focusedLabelColor = YnnoGreen,
            unfocusedLabelColor = YnnoTextDim,
            cursorColor = YnnoGreen,
            focusedContainerColor = YnnoSurface,
            unfocusedContainerColor = YnnoSurface,
            disabledContainerColor = YnnoSurface,
            focusedTextColor = YnnoText,
            unfocusedTextColor = YnnoText,
            disabledTextColor = YnnoTextDim,
        ),
    )
}

@Composable
fun ErrorText(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(YnnoDanger),
        )
        Spacer(Modifier.width(8.dp))
        Text(text = text, color = YnnoDanger, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
fun DayDivider(timestamp: Long) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = formatDayLabel(timestamp),
            color = YnnoTextDim,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(YnnoSurface.copy(alpha = 0.9f))
                .border(1.dp, YnnoOutline, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(YnnoSurfaceHigh)
                .border(1.dp, YnnoOutline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = YnnoGreen, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = title,
            color = YnnoText,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            color = YnnoTextDim,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(24.dp))
            action()
        }
    }
}

@Composable
fun ConnectionDot(connected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (connected) YnnoGreen else YnnoWarn),
    )
}
