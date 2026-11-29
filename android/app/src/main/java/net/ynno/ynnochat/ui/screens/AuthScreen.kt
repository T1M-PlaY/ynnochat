package net.ynno.ynnochat.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.ynno.ynnochat.ui.AuthUiState
import net.ynno.ynnochat.ui.components.ErrorText
import net.ynno.ynnochat.ui.components.GradientButton
import net.ynno.ynnochat.ui.components.YnnoLogo
import net.ynno.ynnochat.ui.components.YnnoTextField
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoInk
import net.ynno.ynnochat.ui.theme.YnnoOutline
import net.ynno.ynnochat.ui.theme.YnnoSurface
import net.ynno.ynnochat.ui.theme.YnnoSurfaceHigh
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim

@Composable
fun AuthScreen(
    state: AuthUiState,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    onClearError: () -> Unit,
) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var identifier by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordRepeat by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(mode) {
        localError = null
        onClearError()
    }

    fun submit() {
        localError = null
        onClearError()
        if (mode == 0) {
            if (identifier.isBlank() || password.isEmpty()) {
                localError = "Введите ID или @username и пароль"
                return
            }
            onLogin(identifier, password)
        } else {
            val clean = username.trim().removePrefix("@")
            if (!Regex("^[A-Za-z0-9_]{3,20}$").matches(clean)) {
                localError = "Имя пользователя: 3–20 символов, латиница, цифры и _"
                return
            }
            if (password.length < 8) {
                localError = "Пароль должен быть не короче 8 символов"
                return
            }
            if (password != passwordRepeat) {
                localError = "Пароли не совпадают"
                return
            }
            onRegister(clean, displayName.trim(), password)
        }
    }

    val error = localError ?: state.error

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF081710), YnnoBlack, YnnoBlack),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(YnnoGreen.copy(alpha = 0.13f), Color.Transparent),
                        radius = 850f,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            YnnoLogo(68.dp)
            Spacer(Modifier.height(18.dp))
            Text("Ynnochat", color = YnnoText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                if (mode == 0) "С возвращением" else "Создайте аккаунт",
                color = YnnoTextDim,
                fontSize = 15.sp,
            )

            Spacer(Modifier.height(30.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurfaceHigh, RoundedCornerShape(16.dp))
                    .padding(4.dp),
            ) {
                ModeTab(
                    text = "Вход",
                    selected = mode == 0,
                    modifier = Modifier.weight(1f),
                    onClick = { mode = 0 },
                )
                ModeTab(
                    text = "Регистрация",
                    selected = mode == 1,
                    modifier = Modifier.weight(1f),
                    onClick = { mode = 1 },
                )
            }

            Spacer(Modifier.height(18.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurface.copy(alpha = 0.94f), RoundedCornerShape(28.dp))
                    .border(1.dp, YnnoOutline, RoundedCornerShape(28.dp))
                    .padding(20.dp),
            ) {
                if (mode == 0) {
                    YnnoTextField(
                        value = identifier,
                        onValueChange = {
                            identifier = it
                            localError = null
                            onClearError()
                        },
                        label = "ID или @username",
                        leadingIcon = Icons.Rounded.Person,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next,
                    )
                    Spacer(Modifier.height(14.dp))
                    PasswordField(
                        value = password,
                        onValueChange = {
                            password = it
                            localError = null
                            onClearError()
                        },
                        visible = visible,
                        onToggle = { visible = !visible },
                        imeAction = ImeAction.Done,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Вход по 8-значному ID или @username",
                        color = YnnoTextDim,
                        fontSize = 12.sp,
                    )
                } else {
                    YnnoTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            localError = null
                            onClearError()
                        },
                        label = "@username",
                        leadingIcon = Icons.Rounded.AlternateEmail,
                        placeholder = "ynno_user",
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                    )
                    Spacer(Modifier.height(14.dp))
                    YnnoTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = "Отображаемое имя (необязательно)",
                        leadingIcon = Icons.Rounded.Person,
                        imeAction = ImeAction.Next,
                    )
                    Spacer(Modifier.height(14.dp))
                    PasswordField(
                        value = password,
                        onValueChange = {
                            password = it
                            localError = null
                            onClearError()
                        },
                        visible = visible,
                        onToggle = { visible = !visible },
                        imeAction = ImeAction.Next,
                    )
                    Spacer(Modifier.height(14.dp))
                    PasswordField(
                        value = passwordRepeat,
                        onValueChange = {
                            passwordRepeat = it
                            localError = null
                            onClearError()
                        },
                        visible = visible,
                        onToggle = { visible = !visible },
                        label = "Повторите пароль",
                        imeAction = ImeAction.Done,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0A1D13), RoundedCornerShape(14.dp))
                            .border(1.dp, Color(0xFF143524), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = YnnoGreen,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(9.dp))
                        Text(
                            "8-значный ID создастся автоматически. Изменить его нельзя — только имя и пароль.",
                            color = YnnoTextDim,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }

                if (error != null) {
                    Spacer(Modifier.height(14.dp))
                    ErrorText(error)
                }

                Spacer(Modifier.height(20.dp))
                GradientButton(
                    text = if (mode == 0) "Войти" else "Создать аккаунт",
                    onClick = { submit() },
                    loading = state.busy,
                )
            }

            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurface.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = YnnoGreen,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.size(9.dp))
                Text(
                    "Без телефона, e-mail и контактов. Мы не собираем личные данные и не передаём их третьим лицам.",
                    color = YnnoTextDim,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun ModeTab(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(
                if (selected) YnnoGreen else Color.Transparent,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) YnnoInk else YnnoTextDim,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggle: () -> Unit,
    label: String = "Пароль",
    imeAction: ImeAction = ImeAction.Next,
) {
    YnnoTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        leadingIcon = Icons.Rounded.Lock,
        trailing = {
            IconButton(onClick = onToggle) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "Скрыть пароль" else "Показать пароль",
                    tint = YnnoTextDim,
                )
            }
        },
        isPassword = !visible,
        keyboardType = KeyboardType.Password,
        imeAction = imeAction,
    )
}
