package net.ynno.ynnochat.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.ynno.ynnochat.ui.MainViewModel
import net.ynno.ynnochat.ui.UiEvent
import net.ynno.ynnochat.ui.components.ErrorText
import net.ynno.ynnochat.ui.components.GradientButton
import net.ynno.ynnochat.ui.components.UserAvatar
import net.ynno.ynnochat.ui.components.presenceText
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoOutline
import net.ynno.ynnochat.ui.theme.YnnoSurface
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim

@Composable
fun PeerProfileScreen(
    vm: MainViewModel,
    userId: String,
    onBack: () -> Unit,
    onOpenChat: (Long) -> Unit,
) {
    val peer by vm.peerProfile.collectAsStateWithLifecycle()
    val loading by vm.peerLoading.collectAsStateWithLifecycle()
    val error by vm.peerError.collectAsStateWithLifecycle()
    val auth by vm.auth.collectAsStateWithLifecycle()
    val safety by vm.safetyNumber.collectAsStateWithLifecycle()
    val safetyLoading by vm.safetyLoading.collectAsStateWithLifecycle()
    val safetyError by vm.safetyError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val me = auth.me

    LaunchedEffect(userId) {
        vm.openPeer(userId)
        vm.loadSafetyNumber(userId)
    }
    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            if (event is UiEvent.OpenChat) onOpenChat(event.chatId)
        }
    }
    DisposableEffect(Unit) {
        onDispose { vm.clearPeer() }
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
                Text(
                    "Профиль",
                    color = YnnoText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    ) { padding ->
        val user = peer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                user == null && loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center).size(26.dp),
                        color = YnnoGreen,
                        strokeWidth = 2.5.dp,
                    )
                }

                user == null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(YnnoSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = YnnoTextDim, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                        ErrorText(error ?: "Не удалось загрузить профиль")
                        Spacer(Modifier.height(18.dp))
                        GradientButton(
                            text = "Повторить",
                            onClick = { vm.openPeer(userId) },
                            loading = loading,
                        )
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(8.dp))
                        UserAvatar(user, 96.dp)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = user.displayName.ifBlank { user.username },
                            color = YnnoText,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "@${user.username}",
                            color = YnnoGreen,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (user.online) YnnoGreen else YnnoTextDim),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = presenceText(user, false),
                                color = if (user.online) YnnoGreen else YnnoTextDim,
                                fontSize = 12.sp,
                            )
                        }

                        Spacer(Modifier.height(26.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0A1D13), RoundedCornerShape(22.dp))
                                .border(1.dp, Color(0xFF143524), RoundedCornerShape(22.dp))
                                .padding(18.dp),
                        ) {
                            Text("ID ПОЛЬЗОВАТЕЛЯ", color = YnnoTextDim, fontSize = 10.sp, letterSpacing = 1.6.sp)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = user.id,
                                    color = YnnoGreen,
                                    fontSize = 27.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 3.5.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = {
                                    clipboard.setText(AnnotatedString(user.id))
                                    Toast.makeText(context, "ID скопирован", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать", tint = YnnoTextDim)
                                }
                            }
                            Text(
                                "Постоянный ID. Его нельзя изменить.",
                                color = YnnoTextDim,
                                fontSize = 12.sp,
                            )
                        }

                        if (me?.id != user.id) {
                            Spacer(Modifier.height(16.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF0A1D13), RoundedCornerShape(22.dp))
                                    .border(1.dp, Color(0xFF143524), RoundedCornerShape(22.dp))
                                    .padding(18.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = YnnoGreen,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "КОД БЕЗОПАСНОСТИ",
                                        color = YnnoTextDim,
                                        fontSize = 10.sp,
                                        letterSpacing = 1.6.sp,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                when {
                                    safetyLoading -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                color = YnnoGreen,
                                                strokeWidth = 2.dp,
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text("Считаем…", color = YnnoTextDim, fontSize = 12.sp)
                                        }
                                    }

                                    safety != null -> {
                                        val code = safety!!
                                        Text(
                                            text = code,
                                            color = YnnoGreen,
                                            fontSize = 16.sp,
                                            lineHeight = 24.sp,
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 1.sp,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            "Сравните код с собеседником лично или по другому каналу. Если коды совпадают — ключи не подменялись.",
                                            color = YnnoTextDim,
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp,
                                        )
                                        TextButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(code.replace(" ", "")))
                                                Toast.makeText(context, "Код скопирован", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(0.dp),
                                        ) {
                                            Text("Скопировать код", color = YnnoGreen, fontSize = 12.sp)
                                        }
                                    }

                                    else -> {
                                        Text(
                                            safetyError ?: "Ключ ещё не опубликован",
                                            color = YnnoTextDim,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(20.dp))
                            GradientButton(
                                text = "Написать сообщение",
                                onClick = { vm.startChat(user.id) },
                                enabled = !auth.busy,
                                loading = auth.busy,
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(YnnoSurface, RoundedCornerShape(16.dp))
                                .border(1.dp, YnnoOutline, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = YnnoTextDim, modifier = Modifier.size(18.dp))
                            Text(
                                "В профиле только имя, @username и ID. Телефон и e-mail не запрашиваются.",
                                color = YnnoTextDim,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
