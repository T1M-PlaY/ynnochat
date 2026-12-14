package net.ynno.ynnochat.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.ynno.ynnochat.BuildConfig
import net.ynno.ynnochat.ui.AuthUiState
import net.ynno.ynnochat.ui.MainViewModel
import net.ynno.ynnochat.ui.components.ErrorText
import net.ynno.ynnochat.ui.components.UserAvatar
import net.ynno.ynnochat.ui.components.YnnoTextField
import net.ynno.ynnochat.ui.theme.ThemeManager
import net.ynno.ynnochat.ui.theme.accentPresets
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoDanger
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoOutline
import net.ynno.ynnochat.ui.theme.YnnoSurface
import net.ynno.ynnochat.ui.theme.YnnoSurfaceHigh
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim

@Composable
fun ProfileScreen(
    vm: MainViewModel,
    auth: AuthUiState,
    onBack: () -> Unit,
    onOpenTheme: () -> Unit,
) {
    val me = auth.me ?: return
    val currentTheme = ThemeManager.palette
    val accentName = ThemeManager.accentId?.let { id -> accentPresets.find { it.id == id }?.name }
    var editName by remember { mutableStateOf(false) }
    var editUsername by remember { mutableStateOf(false) }
    var editPassword by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmServer by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val useTor by vm.useTor.collectAsStateWithLifecycle()
    val notificationsEnabled by vm.notificationsEnabled.collectAsStateWithLifecycle()
    var canNotify by remember { mutableStateOf(canPostNotifications(context)) }
    LifecycleResumeEffect(Unit) {
        canNotify = canPostNotifications(context)
        onPauseOrDispose { }
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        canNotify = granted || canPostNotifications(context)
        if (granted) {
            vm.setNotificationsEnabled(true)
        } else {
            Toast.makeText(context, "Разрешите уведомления в настройках", Toast.LENGTH_LONG).show()
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    Scaffold(
        containerColor = YnnoBlack,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoBlack)
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад", tint = YnnoText)
                }
                Text("Профиль", color = YnnoText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(18.dp))
            UserAvatar(me, 94.dp, showOnline = false)
            Spacer(Modifier.height(14.dp))
            Text(
                me.displayName.ifBlank { me.username },
                color = YnnoText,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("@${me.username}", color = YnnoTextDim, fontSize = 14.sp)
            Spacer(Modifier.height(22.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurface, RoundedCornerShape(24.dp))
                    .border(1.dp, YnnoOutline, RoundedCornerShape(24.dp))
                    .padding(18.dp),
            ) {
                Text("ВАШ ID", color = YnnoTextDim, fontSize = 10.sp, letterSpacing = 1.6.sp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        me.id,
                        color = YnnoGreen,
                        fontSize = 31.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.sp,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(me.id))
                        Toast.makeText(context, "ID скопирован", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать ID", tint = YnnoTextDim)
                    }
                }
                Text(
                    "Постоянный идентификатор. Изменить его нельзя.",
                    color = YnnoTextDim,
                    fontSize = 12.sp,
                )
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurface, RoundedCornerShape(24.dp))
                    .border(1.dp, YnnoOutline, RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                ProfileRow(
                    icon = Icons.Rounded.Person,
                    title = "Отображаемое имя",
                    subtitle = me.displayName.ifBlank { "Не задано" },
                    onClick = { editName = true },
                )
                ProfileRow(
                    icon = Icons.Rounded.AlternateEmail,
                    title = "Имя пользователя",
                    subtitle = "@${me.username}",
                    onClick = { editUsername = true },
                )
                ProfileRow(
                    icon = Icons.Rounded.Lock,
                    title = "Пароль",
                    subtitle = "Изменить пароль",
                    onClick = { editPassword = true },
                )
                ProfileRow(
                    icon = Icons.Rounded.Dns,
                    title = "Сервер",
                    subtitle = auth.serverUrl.removePrefix("http://").removePrefix("https://"),
                    onClick = { confirmServer = true },
                )
                ProfileRow(
                    icon = Icons.Rounded.Palette,
                    title = "Оформление",
                    subtitle = if (accentName != null) {
                        "${currentTheme.name} · акцент: ${accentName.lowercase()}"
                    } else {
                        currentTheme.name
                    },
                    onClick = onOpenTheme,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            when {
                                notificationsEnabled && canNotify -> vm.setNotificationsEnabled(false)
                                canNotify -> vm.setNotificationsEnabled(true)
                                else -> notificationPermission.launch(
                                    Manifest.permission.POST_NOTIFICATIONS,
                                )
                            }
                        }
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (notificationsEnabled && canNotify) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsOff
                        },
                        contentDescription = null,
                        tint = if (notificationsEnabled && canNotify) YnnoGreen else YnnoTextDim,
                        modifier = Modifier.size(21.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Уведомления", color = YnnoText, fontSize = 15.sp)
                        Text(
                            when {
                                notificationsEnabled && !canNotify ->
                                    "Нет разрешения — нажмите, чтобы выдать"
                                notificationsEnabled -> "Локальные · без облака и FCM"
                                else -> "Выключены"
                            },
                            color = YnnoTextDim,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = notificationsEnabled && canNotify,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = YnnoBlack,
                            checkedTrackColor = YnnoGreen,
                            uncheckedThumbColor = YnnoTextDim,
                            uncheckedTrackColor = YnnoSurfaceHigh,
                            uncheckedBorderColor = YnnoOutline,
                        ),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.setUseTor(!useTor) }
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (useTor) YnnoGreen else YnnoTextDim,
                        modifier = Modifier.size(21.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Подключение через Tor", color = YnnoText, fontSize = 15.sp)
                        Text(
                            if (useTor) "Включено · Orbot, 127.0.0.1:9050" else "Выключено · прямое подключение",
                            color = YnnoTextDim,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = useTor,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = YnnoBlack,
                            checkedTrackColor = YnnoGreen,
                            uncheckedThumbColor = YnnoTextDim,
                            uncheckedTrackColor = YnnoSurfaceHigh,
                            uncheckedBorderColor = YnnoOutline,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurface, RoundedCornerShape(24.dp))
                    .border(1.dp, YnnoOutline, RoundedCornerShape(24.dp))
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = YnnoGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("Приватность", color = YnnoText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
                PrivacyLine("Без телефона, e-mail и адреса")
                PrivacyLine("Без доступа к контактам и геолокации")
                PrivacyLine("Без аналитики и рекламы")
                PrivacyLine("Сообщения хранятся только на вашем сервере")
            }

            Spacer(Modifier.height(22.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(YnnoSurface)
                    .border(1.dp, YnnoOutline, RoundedCornerShape(18.dp))
                    .clickable { vm.logout() }
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, tint = YnnoDanger, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                Text("Выйти из аккаунта", color = YnnoDanger, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }

            TextButton(onClick = { confirmDelete = true }) {
                Text("Удалить аккаунт", color = YnnoDanger.copy(alpha = 0.85f), fontSize = 13.sp)
            }

            Text("Ynnochat ${BuildConfig.VERSION_NAME}", color = YnnoTextDim.copy(alpha = 0.6f), fontSize = 11.sp)
            Spacer(Modifier.height(28.dp))
        }
    }

    if (editName) {
        var value by remember(me.displayName) { mutableStateOf(me.displayName) }
        AlertDialog(
            onDismissRequest = { editName = false },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Отображаемое имя", color = YnnoText) },
            text = {
                YnnoTextField(
                    value = value,
                    onValueChange = { if (it.length <= 40) value = it },
                    label = "Имя",
                    leadingIcon = Icons.Rounded.Person,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.updateProfile(displayName = value.trim())
                    editName = false
                }, enabled = value.isNotBlank()) {
                    Text("Сохранить", color = YnnoGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { editName = false }) { Text("Отмена", color = YnnoTextDim) }
            },
        )
    }

    if (editUsername) {
        var value by remember(me.username) { mutableStateOf(me.username) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editUsername = false },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Имя пользователя", color = YnnoText) },
            text = {
                Column {
                    YnnoTextField(
                        value = value,
                        onValueChange = {
                            value = it.removePrefix("@")
                            error = null
                        },
                        label = "@username",
                        leadingIcon = Icons.Rounded.AlternateEmail,
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Ascii,
                    )
                    if (error != null) {
                        Spacer(Modifier.height(10.dp))
                        ErrorText(error!!)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = value.trim().lowercase()
                    if (!Regex("^[a-z0-9_]{3,20}$").matches(clean)) {
                        error = "3–20 символов: латиница, цифры и _"
                    } else {
                        vm.updateProfile(username = clean)
                        editUsername = false
                    }
                }) {
                    Text("Сохранить", color = YnnoGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { editUsername = false }) { Text("Отмена", color = YnnoTextDim) }
            },
        )
    }

    if (editPassword) {
        var current by remember { mutableStateOf("") }
        var next by remember { mutableStateOf("") }
        var repeat by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editPassword = false },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Смена пароля", color = YnnoText) },
            text = {
                Column {
                    YnnoTextField(current, { current = it; error = null }, "Текущий пароль", isPassword = true)
                    Spacer(Modifier.height(10.dp))
                    YnnoTextField(next, { next = it; error = null }, "Новый пароль", isPassword = true)
                    Spacer(Modifier.height(10.dp))
                    YnnoTextField(repeat, { repeat = it; error = null }, "Повторите новый", isPassword = true)
                    if (error != null) {
                        Spacer(Modifier.height(10.dp))
                        ErrorText(error!!)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        next.length < 8 -> error = "Пароль должен быть не короче 8 символов"
                        next != repeat -> error = "Пароли не совпадают"
                        else -> {
                            vm.changePassword(current, next)
                            editPassword = false
                        }
                    }
                }) {
                    Text("Изменить", color = YnnoGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { editPassword = false }) { Text("Отмена", color = YnnoTextDim) }
            },
        )
    }

    if (confirmServer) {
        AlertDialog(
            onDismissRequest = { confirmServer = false },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Сменить сервер?", color = YnnoText) },
            text = {
                Text(
                    "Текущая сессия завершится. После подключения к другому серверу нужно войти заново.",
                    color = YnnoTextDim,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmServer = false
                    vm.changeServer()
                }) {
                    Text("Сменить", color = YnnoGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmServer = false }) { Text("Отмена", color = YnnoTextDim) }
            },
        )
    }

    if (confirmDelete) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Удалить аккаунт?", color = YnnoText) },
            text = {
                Column {
                    Text(
                        "Аккаунт, сообщения и чаты будут удалены без возможности восстановления.",
                        color = YnnoTextDim,
                    )
                    Spacer(Modifier.height(14.dp))
                    YnnoTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Пароль",
                        isPassword = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteAccount(password)
                        confirmDelete = false
                    },
                    enabled = password.isNotEmpty(),
                ) {
                    Text("Удалить навсегда", color = YnnoDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Отмена", color = YnnoTextDim) }
            },
        )
    }
}

@Composable
private fun ProfileRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(YnnoSurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = YnnoGreen, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = YnnoText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                color = YnnoTextDim,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = YnnoTextDim, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PrivacyLine(text: String) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Check, contentDescription = null, tint = YnnoGreen, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = YnnoTextDim, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

private fun canPostNotifications(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

