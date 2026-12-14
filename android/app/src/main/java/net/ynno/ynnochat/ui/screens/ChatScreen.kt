package net.ynno.ynnochat.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.SystemClock
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import net.ynno.ynnochat.data.BotChat
import net.ynno.ynnochat.data.MediaPayload
import net.ynno.ynnochat.data.MessageDto
import net.ynno.ynnochat.data.VoiceRecorder
import net.ynno.ynnochat.ui.MainViewModel
import java.io.File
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

private const val MAX_VOICE_MS = 5L * 60L * 1000L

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
    val upload by vm.upload.collectAsStateWithLifecycle()
    val isBot = chatId == BotChat.CHAT_ID
    var showBotInfo by remember { mutableStateOf(false) }

    var draft by rememberSaveable(chatId) { mutableStateOf("") }
    var editing by remember { mutableStateOf<MessageDto?>(null) }
    var deleting by remember { mutableStateOf<MessageDto?>(null) }
    var viewer by remember { mutableStateOf<MediaViewerState?>(null) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    var firstScrollDone by remember(chatId) { mutableStateOf(false) }
    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.sendMedia(uri)
    }

    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf<VoiceRecorder.Active?>(null) }
    var recordingElapsed by remember { mutableLongStateOf(0L) }

    val startRecording = {
        keyboard?.hide()
        runCatching { recorder.start() }
            .onSuccess {
                recording = it
                recordingElapsed = 0L
            }
            .onFailure { vm.showNotice("Не удалось начать запись. Проверьте микрофон") }
    }

    val recordPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startRecording()
        } else {
            vm.showNotice("Без доступа к микрофону голосовые сообщения не записать")
        }
    }

    val stopAndSendRecording = {
        val active = recording
        if (active != null) {
            recording = null
            val result = recorder.stop()
            if (result == null) {
                vm.showNotice("Запись слишком короткая")
            } else {
                vm.sendVoice(result.file, result.durationMs)
            }
        }
    }

    LaunchedEffect(recording?.file?.path) {
        val active = recording ?: return@LaunchedEffect
        while (recording?.file?.path == active.file.path) {
            val elapsed = SystemClock.elapsedRealtime() - active.startedAt
            recordingElapsed = elapsed
            if (elapsed >= MAX_VOICE_MS) {
                stopAndSendRecording()
                break
            }
            delay(100)
        }
    }

    LaunchedEffect(chatId) { vm.openChat(chatId) }
    DisposableEffect(chatId) {
        onDispose {
            recorder.cancel()
            vm.closeChat(chatId)
        }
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
                            .clickable { if (isBot) showBotInfo = true else onOpenProfile(peerChat.peer.id) }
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
                                text = when {
                                    typing -> "печатает…"
                                    isBot -> "локальный ИИ · ${BotChat.MODEL_LABEL}"
                                    else -> presenceText(peerChat.peer, false)
                                },
                                color = if (typing || isBot || peerChat.peer.online) YnnoGreen else YnnoTextDim,
                                fontSize = 12.sp,
                            )
                        }
                    }
                } else {
                    Text("Чат", color = YnnoText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                if (encrypted) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(YnnoGreen.copy(alpha = 0.12f))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Сквозное шифрование",
                            tint = YnnoGreen,
                            modifier = Modifier.size(11.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "E2EE",
                            color = YnnoGreen,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                if (chat != null) {
                    IconButton(onClick = { if (isBot) showBotInfo = true else onOpenProfile(chat!!.peer.id) }) {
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
                            listOf(YnnoBlack, YnnoBlack),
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
                            icon = if (isBot) Icons.Rounded.AutoAwesome else Icons.Rounded.Forum,
                            title = if (isBot) "Спросите Ynnochat AI" else "Начните разговор",
                            subtitle = if (isBot) {
                                "Локальная модель ${BotChat.MODEL_LABEL}. История хранится только на этом телефоне."
                            } else {
                                "Напишите первое сообщение — собеседник увидит его сразу."
                            },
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
                                        peerRead = if (isBot) Long.MAX_VALUE else chat?.peerRead ?: 0,
                                        onCopy = {
                                            message.text?.let { clipboard.setText(AnnotatedString(it)) }
                                        },
                                        onEdit = { editing = message },
                                        onDelete = { deleting = message },
                                        mediaLoader = { item ->
                                            vm.mediaFile(item.chatId, item.mediaId ?: "")
                                        },
                                        onOpenMedia = { file, mime -> viewer = MediaViewerState(file, mime) },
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

            AnimatedVisibility(visible = upload != null) {
                val info = upload
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(YnnoSurface)
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = when (info?.kind) {
                            "video" -> "Отправка видео…"
                            "voice" -> "Отправка голосового…"
                            else -> "Отправка фото…"
                        },
                        color = YnnoTextDim,
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { info?.progress ?: 0f },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = YnnoGreen,
                        trackColor = YnnoSurfaceHigh,
                    )
                }
            }

            if (recording != null) {
                RecordingBar(
                    elapsedMs = recordingElapsed,
                    onCancel = {
                        recorder.cancel()
                        recording = null
                    },
                    onSend = stopAndSendRecording,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(YnnoSurface)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (!isBot) {
                        IconButton(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                )
                            },
                            enabled = upload == null,
                        ) {
                        Icon(
                            Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "Прикрепить фото или видео",
                            tint = if (upload == null) YnnoGreen else YnnoTextDim,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                startRecording()
                            } else {
                                recordPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = upload == null,
                    ) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = "Записать голосовое",
                            tint = if (upload == null) YnnoGreen else YnnoTextDim,
                        )
                    }
                    }
                    TextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            if (it.isNotBlank()) vm.notifyTyping()
                        },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(if (isBot) "Спросите Ynnochat AI…" else "Сообщение…", color = YnnoTextDim)
                        },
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
            text = {
                Text(
                    if (isBot) "Сообщение исчезнет только на этом телефоне."
                    else "Сообщение исчезнет у вас и у собеседника.",
                    color = YnnoTextDim,
                )
            },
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

    if (showBotInfo) {
        AlertDialog(
            onDismissRequest = { showBotInfo = false },
            containerColor = YnnoSurfaceHigh,
            title = { Text(BotChat.DISPLAY_NAME, color = YnnoText) },
            text = {
                Column {
                    Text(
                        "Локальный ИИ на ${BotChat.MODEL_LABEL}. Отвечает на любые вопросы, " +
                            "а про Ynnochat — по документации.",
                        color = YnnoTextDim,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "История хранится только на этом телефоне в зашифрованном виде. " +
                            "Сервер получает текст только на время ответа и не сохраняет его.",
                        color = YnnoTextDim,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearBotChat()
                    showBotInfo = false
                }) {
                    Text("Очистить чат", color = YnnoDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBotInfo = false }) {
                    Text("Закрыть", color = YnnoTextDim)
                }
            },
        )
    }

    viewer?.let { state ->
        MediaViewerDialog(state, onDismiss = { viewer = null })
    }
}

@Composable
private fun RecordingBar(
    elapsedMs: Long,
    onCancel: () -> Unit,
    onSend: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(YnnoSurface)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCancel) {
            Icon(Icons.Rounded.Close, contentDescription = "Отменить запись", tint = YnnoTextDim)
        }
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(YnnoDanger),
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Запись ${formatDuration(elapsedMs)}",
                color = YnnoText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Нажмите ➤, чтобы отправить · максимум 5:00",
                color = YnnoTextDim,
                fontSize = 10.5.sp,
            )
        }
        FilledIconButton(
            onClick = onSend,
            modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = YnnoGreen,
                contentColor = YnnoInk,
            ),
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.Send,
                contentDescription = "Отправить голосовое",
                modifier = Modifier.size(21.dp),
            )
        }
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
    mediaLoader: suspend (MessageDto) -> File?,
    onOpenMedia: (File, String) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val deleted = message.deletedAt != null
    val mediaPayload = rememberMediaPayload(message)
    val hasMedia = mediaPayload != null && !deleted && !message.locked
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
                    .widthIn(max = if (hasMedia) 300.dp else 310.dp)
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
                    .padding(
                        start = if (hasMedia) 6.dp else 14.dp,
                        end = if (hasMedia) 6.dp else 14.dp,
                        top = if (hasMedia) 6.dp else 9.dp,
                        bottom = if (hasMedia) 5.dp else 9.dp,
                    ),
            ) {
                if (hasMedia && mediaPayload != null) {
                    MediaContent(
                        message = message,
                        payload = mediaPayload,
                        isMine = isMine,
                        loader = mediaLoader,
                        onOpen = onOpenMedia,
                    )
                    if (mediaPayload.caption.isNotBlank()) {
                        Text(
                            text = mediaPayload.caption,
                            color = if (isMine) YnnoInk else YnnoText,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .padding(top = 5.dp),
                        )
                    }
                } else {
                    Text(
                        text = when {
                            deleted -> "Сообщение удалено"
                            message.locked && message.kind == "voice" -> "🔒 Голосовое сообщение"
                            message.locked && message.kind != "text" -> "🔒 Медиа"
                            message.locked -> "🔒 Зашифрованное сообщение"
                            message.kind == "voice" -> "Голосовое сообщение"
                            message.kind != "text" -> "Медиа недоступно"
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
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 3.dp)
                        .padding(end = if (hasMedia) 8.dp else 0.dp),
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
                if (!deleted && message.kind == "text" && message.text != null && !message.locked) {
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
                if (isMine && !deleted && !message.locked && message.kind == "text") {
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

private data class MediaViewerState(val file: File, val mime: String)

private val mediaJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

@Composable
private fun rememberMediaPayload(message: MessageDto): MediaPayload? =
    remember(message.id, message.kind, message.text) {
        if (message.kind == "text") {
            null
        } else {
            message.text?.let { runCatching { mediaJson.decodeFromString<MediaPayload>(it) }.getOrNull() }
        }
    }

@Composable
private fun MediaContent(
    message: MessageDto,
    payload: MediaPayload,
    isMine: Boolean,
    loader: suspend (MessageDto) -> File?,
    onOpen: (File, String) -> Unit,
) {
    var file by remember(message.id, message.mediaId) { mutableStateOf<File?>(null) }
    var failed by remember(message.id, message.mediaId) { mutableStateOf(false) }
    LaunchedEffect(message.id, message.mediaId) {
        failed = false
        val loaded = loader(message)
        file = loaded
        failed = loaded == null
    }

    val loaded = file
    if (loaded == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(YnnoSurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (failed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = YnnoTextDim)
                    Spacer(Modifier.height(4.dp))
                    Text("Не удалось загрузить", color = YnnoTextDim, fontSize = 12.sp)
                }
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = YnnoGreen,
                    strokeWidth = 2.dp,
                )
            }
        }
        return
    }

    if (message.kind == "voice" || payload.mime.startsWith("audio/")) {
        VoiceContent(loaded, payload, isMine)
    } else if (payload.mime.startsWith("video/")) {
        VideoPreview(loaded, payload, isMine) { onOpen(loaded, payload.mime) }
    } else {
        val bitmap by produceState<Bitmap?>(null, loaded.path) {
            value = withContext(Dispatchers.IO) { decodeSampled(loaded, 1600) }
        }
        val decoded = bitmap
        if (decoded == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(YnnoSurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = YnnoGreen,
                    strokeWidth = 2.dp,
                )
            }
        } else {
            val ratio = (decoded.width.toFloat() / decoded.height.toFloat()).coerceIn(0.55f, 1.9f)
            Image(
                bitmap = decoded.asImageBitmap(),
                contentDescription = "Фото",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpen(loaded, payload.mime) },
            )
        }
    }
}

@Composable
private fun VoiceContent(file: File, payload: MediaPayload, isMine: Boolean) {
    val player = remember(file.path) {
        runCatching {
            MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
            }
        }.getOrNull()
    }
    var playing by remember(file.path) { mutableStateOf(false) }
    var position by remember(file.path) { mutableLongStateOf(0L) }
    val total = remember(file.path, player, payload.durationMs) {
        val fromPlayer = runCatching { player?.duration?.toLong() ?: 0L }.getOrDefault(0L)
        if (fromPlayer > 0L) fromPlayer else payload.durationMs
    }

    DisposableEffect(player) {
        player?.setOnCompletionListener {
            playing = false
            position = 0L
        }
        player?.setOnErrorListener { _, _, _ ->
            playing = false
            true
        }
        onDispose { runCatching { player?.release() } }
    }

    LaunchedEffect(playing, player) {
        if (playing && player != null) {
            while (playing) {
                position = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                delay(100)
            }
        }
    }

    val foreground = if (isMine) YnnoInk else YnnoText
    val accent = if (isMine) YnnoInk else YnnoGreen
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = player != null) {
                val mediaPlayer = player ?: return@clickable
                if (playing) {
                    mediaPlayer.pause()
                    position = mediaPlayer.currentPosition.toLong()
                    playing = false
                } else {
                    if (total > 0L && mediaPlayer.currentPosition >= total - 100L) mediaPlayer.seekTo(0)
                    runCatching { mediaPlayer.start() }.onSuccess { playing = true }
                }
            }
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Пауза" else "Воспроизвести",
                tint = accent,
                modifier = Modifier.size(25.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            LinearProgressIndicator(
                progress = {
                    if (total > 0L) (position.toFloat() / total).coerceIn(0f, 1f) else 0f
                },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = accent,
                trackColor = foreground.copy(alpha = 0.18f),
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDuration(if (position > 0L) position else total),
                    color = foreground.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Голосовое",
                    color = foreground.copy(alpha = 0.65f),
                    fontSize = 10.5.sp,
                )
            }
        }
    }
}

@Composable
private fun VideoPreview(file: File, payload: MediaPayload, isMine: Boolean, onClick: () -> Unit) {
    val thumb by produceState<Bitmap?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.getFrameAtTime(0)
                } finally {
                    retriever.release()
                }
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        thumb?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = "Воспроизвести",
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }
        if (payload.durationMs > 0) {
            Text(
                text = formatDuration(payload.durationMs),
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun MediaViewerDialog(state: MediaViewerState, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (state.mime.startsWith("video/")) {
                AndroidView(
                    factory = { context ->
                        VideoView(context).apply {
                            setVideoPath(state.file.absolutePath)
                            val controller = MediaController(context)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setOnPreparedListener { player ->
                                player.isLooping = false
                                start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val bitmap by produceState<Bitmap?>(null, state.file.path) {
                    value = withContext(Dispatchers.IO) { decodeSampled(state.file, 2800) }
                }
                bitmap?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(10.dp),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White)
            }
        }
    }
}

private fun decodeSampled(file: File, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
        sample *= 2
    }
    return BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )
}

private fun formatDuration(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
