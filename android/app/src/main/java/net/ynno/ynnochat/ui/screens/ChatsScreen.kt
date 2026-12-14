package net.ynno.ynnochat.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.ynno.ynnochat.data.BotChat
import net.ynno.ynnochat.data.ChatDto
import net.ynno.ynnochat.ui.AuthUiState
import net.ynno.ynnochat.ui.components.ConnectionDot
import net.ynno.ynnochat.ui.components.EmptyState
import net.ynno.ynnochat.ui.components.GradientButton
import net.ynno.ynnochat.ui.components.UserAvatar
import net.ynno.ynnochat.ui.components.YnnoLogo
import net.ynno.ynnochat.ui.components.formatChatTime
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoInk
import net.ynno.ynnochat.ui.theme.YnnoOutline
import net.ynno.ynnochat.ui.theme.YnnoSurfaceHigh
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim
import net.ynno.ynnochat.ui.theme.YnnoWarn
import net.ynno.ynnochat.ui.theme.YnnoWarnBg

@Composable
fun ChatsScreen(
    state: AuthUiState,
    chats: List<ChatDto>,
    connected: Boolean,
    onOpenChat: (Long) -> Unit,
    onProfile: () -> Unit,
    onNewChat: () -> Unit,
    onRefresh: () -> Unit,
) {
    LaunchedEffect(Unit) { onRefresh() }
    val me = state.me

    Scaffold(
        containerColor = YnnoBlack,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewChat,
                containerColor = YnnoGreen,
                contentColor = YnnoInk,
                shape = RoundedCornerShape(20.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Новый чат", modifier = Modifier.size(26.dp))
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YnnoLogo(40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Ynnochat",
                        color = YnnoText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "приватный мессенджер",
                        color = YnnoTextDim,
                        fontSize = 11.sp,
                    )
                }
                ConnectionDot(connected)
                Spacer(Modifier.width(12.dp))
                if (me != null) {
                    UserAvatar(me, 40.dp, showOnline = false, modifier = Modifier.clickable(onClick = onProfile))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Чаты",
                    color = YnnoText,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                )
                if (chats.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(YnnoSurfaceHigh)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text("${chats.size}", color = YnnoGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onNewChat)
                        .background(YnnoSurfaceHigh)
                        .padding(10.dp),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Поиск", tint = YnnoGreen, modifier = Modifier.size(20.dp))
                }
            }

            AnimatedVisibility(visible = !connected) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(YnnoWarnBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ConnectionDot(false)
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "Подключение к серверу…",
                        color = YnnoWarn,
                        fontSize = 12.sp,
                    )
                }
            }

            if (chats.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    title = "Пока тихо",
                    subtitle = "Найдите собеседника по 8-значному ID или @username и начните первый разговор.",
                    modifier = Modifier
                        .weight(1f)
                        .navigationBarsPadding(),
                    action = {
                        Box(Modifier.width(260.dp)) {
                            GradientButton(text = "Найти собеседника", onClick = onNewChat)
                        }
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        top = 4.dp,
                        bottom = 100.dp,
                    ),
                ) {
                    items(chats, key = { it.id }) { chat ->
                        ChatRow(
                            chat = chat,
                            meId = me?.id,
                            onClick = { onOpenChat(chat.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatRow(chat: ChatDto, meId: String?, onClick: () -> Unit) {
    val last = chat.lastMessage
    val isBot = chat.id == BotChat.CHAT_ID
    val preview = when {
        last == null && isBot -> "Локальный ИИ · история только на устройстве"
        last == null -> "Нет сообщений"
        last.deletedAt != null -> "Сообщение удалено"
        last.locked -> "🔒 Зашифрованное сообщение"
        last.kind == "image" -> {
            val prefix = if (last.senderId == meId) "Вы: " else ""
            prefix + "📷 Фото"
        }
        last.kind == "video" -> {
            val prefix = if (last.senderId == meId) "Вы: " else ""
            prefix + "🎬 Видео"
        }
        last.kind == "voice" -> {
            val prefix = if (last.senderId == meId) "Вы: " else ""
            prefix + "🎤 Голосовое сообщение"
        }
        else -> {
            val prefix = if (last.senderId == meId) "Вы: " else ""
            prefix + (last.text ?: "")
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (chat.unread > 0) YnnoGreen.copy(alpha = 0.045f) else Color.Transparent,
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(chat.peer, 56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = chat.peer.displayName.ifBlank { chat.peer.username },
                        color = YnnoText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isBot) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(YnnoGreen.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                "AI",
                                color = YnnoGreen,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (last == null && isBot) "" else formatChatTime(last?.createdAt ?: chat.createdAt),
                        color = if (chat.unread > 0) YnnoGreen else YnnoTextDim,
                        fontSize = 11.sp,
                        fontWeight = if (chat.unread > 0) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = preview,
                        color = if (chat.unread > 0) YnnoText else YnnoTextDim,
                        fontSize = 13.5.sp,
                        fontWeight = if (chat.unread > 0) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (chat.unread > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                                .clip(RoundedCornerShape(50))
                                .background(YnnoGreen)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (chat.unread > 99) "99+" else chat.unread.toString(),
                                color = YnnoInk,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 88.dp, end = 18.dp),
            thickness = 0.7.dp,
            color = YnnoOutline.copy(alpha = 0.55f),
        )
    }
}
