package net.ynno.ynnochat.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import net.ynno.ynnochat.data.UserDto
import net.ynno.ynnochat.ui.MainViewModel
import net.ynno.ynnochat.ui.UiEvent
import net.ynno.ynnochat.ui.components.UserAvatar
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
fun NewChatScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenChat: (Long) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results by vm.searchResults.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val auth by vm.auth.collectAsStateWithLifecycle()
    val me = auth.me
    val focusRequester = remember { FocusRequester() }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            if (event is UiEvent.OpenChat) onOpenChat(event.chatId)
        }
    }
    LaunchedEffect(query) { vm.searchUsers(query) }
    LaunchedEffect(Unit) {
        delay(180)
        focusRequester.requestFocus()
    }
    DisposableEffect(Unit) {
        onDispose { vm.clearSearch() }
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
                    "Новый чат",
                    color = YnnoText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (auth.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 14.dp)
                            .size(18.dp),
                        color = YnnoGreen,
                        strokeWidth = 2.dp,
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            YnnoTextField(
                value = query,
                onValueChange = { query = it },
                label = "ID или @username",
                leadingIcon = Icons.Rounded.Search,
                trailing = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить", tint = YnnoTextDim)
                        }
                    }
                },
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Search,
                modifier = Modifier.focusRequester(focusRequester),
            )

            Spacer(Modifier.height(18.dp))

            if (query.isBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(YnnoSurface, RoundedCornerShape(22.dp))
                        .border(1.dp, YnnoOutline, RoundedCornerShape(22.dp))
                        .padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = null,
                            tint = YnnoGreen,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text("Как найти собеседника", color = YnnoText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(14.dp))
                    Step(1, "Введите 8-значный ID пользователя")
                    Step(2, "Или его @username")
                    Step(3, "Нажмите на результат — чат откроется")
                }

                Spacer(Modifier.height(14.dp))

                if (me != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(YnnoSurface, RoundedCornerShape(22.dp))
                            .border(1.dp, YnnoOutline, RoundedCornerShape(22.dp))
                            .padding(18.dp),
                    ) {
                        Text("ВАШ ID", color = YnnoTextDim, fontSize = 10.sp, letterSpacing = 1.6.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                me.id,
                                color = YnnoGreen,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 3.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(me.id))
                                Toast.makeText(context, "ID скопирован", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать", tint = YnnoTextDim)
                            }
                        }
                        Text(
                            "Поделитесь ID — по нему вас смогут найти.",
                            color = YnnoTextDim,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else {
                if (searching && results.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = YnnoGreen,
                            strokeWidth = 2.5.dp,
                        )
                    }
                } else if (results.isEmpty() && !searching) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(YnnoSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = YnnoTextDim, modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Ничего не найдено", color = YnnoText, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Проверьте ID или @username",
                            color = YnnoTextDim,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp),
                    ) {
                        items(results, key = { it.id }) { user ->
                            SearchResultRow(user) { vm.startChat(user.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(YnnoSurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", color = YnnoGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = YnnoTextDim, fontSize = 13.sp)
    }
}

@Composable
private fun SearchResultRow(user: UserDto, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(user, 50.dp)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                user.displayName.ifBlank { user.username },
                color = YnnoText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "@${user.username}",
                color = YnnoTextDim,
                fontSize = 12.sp,
            )
        }
        Text(
            if (user.online) "в сети" else "не в сети",
            color = if (user.online) YnnoGreen else YnnoTextDim,
            fontSize = 11.sp,
        )
    }
}
