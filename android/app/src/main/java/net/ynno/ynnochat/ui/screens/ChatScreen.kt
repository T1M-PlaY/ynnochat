package net.ynno.ynnochat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.ynno.ynnochat.data.MessageDto
import net.ynno.ynnochat.ui.MainViewModel
import net.ynno.ynnochat.ui.components.DayDivider
import net.ynno.ynnochat.ui.components.EmptyState
import net.ynno.ynnochat.ui.components.UserAvatar
import net.ynno.ynnochat.ui.components.YnnoGradient
import net.ynno.ynnochat.ui.components.formatClock
import net.ynno.ynnochat.ui.components.presenceText
import net.ynno.ynnochat.ui.components.sameDay
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoDanger
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoInk
import net.ynno.ynnochat.ui.theme.YnnoOutline
import net.ynno.ynnochat.ui.theme.YnnoSurface
import net.ynno.ynnochat.ui.theme.YnnoSurfaceHigh
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim

@Composable
fun ChatScreen(vm: MainViewModel, chatId: Long, onBack: () -> Unit, onOpenProfile: (String) -> Unit) {
    val chat by vm.activeChat.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val typing by vm.peerTyping.collectAsStateWithLifecycle()
    val loading by vm.loadingMessages.collectAsStateWithLifecycle()
    val hasMore by vm.hasMore.collectAsStateWithLifecycle()
    val loadingOlder by vm.loadingOlder.collectAsStateWithLifecycle()
    val auth by vm.auth.collectAsStateWithLifecycle()
    val encryptedChats by vm.encryptedChats.collectAsStateWithLifecycle()
    val encrypted = chatId in encryptedChats

    var draft by rememberSaveable(chatId) { mutableStateOf("") }
    var editing by remember { mutableStateOf<MessageDto?>(null) }
    var deleting by remember { mutableStateOf<MessageDto?>(null) }
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var firstScrollDone by remember(chatId) { mutableStateOf(false) }

    LaunchedEffect(chatId) { vm.openChat(chatId) }
    DisposableEffect(chatId) {
        onDispose { vm.closeChat(chatId) }
    }

    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) {
            val target = messages.lastIndex + (if (hasMore) 1 else 0)
            if (!firstScrollDone) {
                listState.scrollToItem(target)
                firstScrollDone = true
            } else {
                listState.animateScrollToItem(target)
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
                    .background(YnnoSurface.copy(alpha = 0.96f))
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        tint = YnnoText,
                    )
                }
                if (chat != null) {
                    val peerChat = chat!!
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenProfile(peerChat.peer.id) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(peerChat.peer, 42.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = peerChat.peer.displayName.ifBlank { peerChat.peer.username },
                                color = YnnoText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = presenceText(peerChat.peer, typing),
                                color = if (typing || peerChat.peer.online) YnnoGreen else YnnoTextDim,
                                fontSize = 12.sp,
                            )
                        }
                    }
                } else {
                    Text("Чат", color = YnnoText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                if (encrypted) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = "Сквозное шифрование",
                        tint = YnnoGreen,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                }
                if (chat != null) {
                    IconButton(onClick = { onOpenProfile(chat!!.peer.id) }) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = "Профиль собеседника",
                            tint = YnnoTextDim,
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(YnnoBlack, Color(0xFF070D09)),
                        ),
                    ),
            ) {
                when {
                    loading && messages.isEmpty() -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center).size(26.dp),
                            color = YnnoGreen,
                            strokeWidth = 2.5.dp,
                        )
                    }
                    messages.isEmpty() -> {
                        EmptyState(
                            icon = Icons.Rounded.Forum,
                            title = "Начните разговор",
                            subtitle = "Напишите первое сообщение — собеседник увидит его сразу.",
                        )
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 10.dp),
                        ) {
                            if (hasMore) {
                                item(key = "older") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TextButton(
                                            onClick = { vm.loadOlder() },
                                            enabled = !loadingOlder,
                                        ) {
                                            if (loadingOlder) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    color = YnnoGreen,
                                                    strokeWidth = 2.dp,
                                                )
                                            } else {
                                                Text("Загрузить ранее", color = YnnoGreen, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                            itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                                val previous = messages.getOrNull(index - 1)
                                val showDay = previous == null || !sameDay(previous.createdAt, message.createdAt)
                                Column {
                                    if (showDay) DayDivider(message.createdAt)
                                    MessageBubble(
                                        message = message,
                                        isMine = message.senderId == auth.me?.id,
                                        peerRead = chat?.peerRead ?: 0,
                                        onCopy = {
                                            message.text?.let { clipboard.setText(AnnotatedString(it)) }
                                        },
                                        onEdit = { editing = message },
                                        onDelete = { deleting = message },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = typing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "печатает…",
                        color = YnnoGreen.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurface)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                TextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        if (it.isNotBlank()) vm.notifyTyping()
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Сообщение…", color = YnnoTextDim) },
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 5,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = YnnoSurfaceHigh,
                        unfocusedContainerColor = YnnoSurfaceHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = YnnoText,
                        unfocusedTextColor = YnnoText,
                        cursorColor = YnnoGreen,
                        focusedPlaceholderColor = YnnoTextDim,
                        unfocusedPlaceholderColor = YnnoTextDim,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        val text = draft.trim()
                        if (text.isNotEmpty()) {
                            vm.sendMessage(text)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = YnnoGreen,
                        contentColor = YnnoInk,
                        disabledContainerColor = YnnoSurfaceHigh,
                        disabledContentColor = YnnoTextDim,
                    ),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Отправить",
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }

    val editingMessage = editing
    if (editingMessage != null) {
        var text by remember(editingMessage.id) { mutableStateOf(editingMessage.text ?: "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Изменить сообщение", color = YnnoText) },
            text = {
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = YnnoSurface,
                        unfocusedContainerColor = YnnoSurface,
                        focusedIndicatorColor = YnnoGreen,
                        unfocusedIndicatorColor = YnnoOutline,
                        focusedTextColor = YnnoText,
                        unfocusedTextColor = YnnoText,
                        cursorColor = YnnoGreen,
                    ),
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.editMessage(editingMessage.id, text)
                        editing = null
                    },
                    enabled = text.isNotBlank(),
                ) {
                    Text("Сохранить", color = YnnoGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) {
                    Text("Отмена", color = YnnoTextDim)
                }
            },
        )
    }

    val deletingMessage = deleting
    if (deletingMessage != null) {
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Удалить сообщение?", color = YnnoText) },
            text = { Text("Сообщение исчезнет у вас и у собеседника.", color = YnnoTextDim) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteMessage(deletingMessage.id)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: MessageDto,
    isMine: Boolean,
    peerRead: Long,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val deleted = message.deletedAt != null
    val shape = if (isMine) {
        RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
    } else {
        RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
    }
    val background = if (isMine) {
        YnnoGradient
    } else {
        Brush.linearGradient(listOf(YnnoSurfaceHigh, YnnoSurfaceHigh))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
    ) {
        Box {
            Column(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(shape)
                    .background(background)
                    .then(
                        if (isMine) Modifier
                        else Modifier.border(1.dp, YnnoOutline, shape),
                    )
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { menu = true },
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text(
                    text = when {
                        deleted -> "Сообщение удалено"
                        message.locked -> "🔒 Зашифрованное сообщение"
                        else -> message.text ?: ""
                    },
                    color = when {
                        deleted && isMine -> YnnoInk.copy(alpha = 0.55f)
                        deleted -> YnnoTextDim
                        message.locked -> if (isMine) YnnoInk.copy(alpha = 0.7f) else YnnoTextDim
                        isMine -> YnnoInk
                        else -> YnnoText
                    },
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontStyle = if (deleted || message.locked) FontStyle.Italic else FontStyle.Normal,
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (message.enc && !deleted) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (isMine) YnnoInk.copy(alpha = 0.5f) else YnnoGreen.copy(alpha = 0.7f),
                            modifier = Modifier.size(10.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                    }
                    if (message.editedAt != null && !deleted) {
                        Text(
                            "изм. ",
                            color = if (isMine) YnnoInk.copy(alpha = 0.5f) else YnnoTextDim,
                            fontSize = 9.5.sp,
                        )
                    }
                    Text(
                        text = formatClock(message.createdAt),
                        color = if (isMine) YnnoInk.copy(alpha = 0.55f) else YnnoTextDim,
                        fontSize = 10.sp,
                    )
                    if (isMine && !deleted) {
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            imageVector = if (peerRead >= message.id) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                            contentDescription = null,
                            tint = YnnoInk.copy(alpha = if (peerRead >= message.id) 0.85f else 0.45f),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (!deleted && message.text != null && !message.locked) {
                    DropdownMenuItem(
                        text = { Text("Копировать", color = YnnoText) },
                        leadingIcon = {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = YnnoTextDim)
                        },
                        onClick = {
                            menu = false
                            onCopy()
                        },
                    )
                }
                if (isMine && !deleted && !message.locked) {
                    DropdownMenuItem(
                        text = { Text("Изменить", color = YnnoText) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = YnnoTextDim)
                        },
                        onClick = {
                            menu = false
                            onEdit()
                        },
                    )
                }
                if (isMine && !deleted) {
                    DropdownMenuItem(
                        text = { Text("Удалить", color = YnnoDanger) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = YnnoDanger)
                        },
                        onClick = {
                            menu = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}
