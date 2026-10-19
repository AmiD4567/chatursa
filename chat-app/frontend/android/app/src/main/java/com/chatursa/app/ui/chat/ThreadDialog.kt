package com.chatursa.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chatursa.app.data.model.Message
import com.chatursa.app.data.sticker.StickerManager
import com.chatursa.app.avatarUrl
import com.chatursa.app.ui.ChatAvatar
import com.chatursa.app.ui.theme.Purple500
import com.chatursa.app.ui.theme.TextSecondary

/**
 * Обсуждение (тред) под сообщением. Ответы помечаются `replyTo.thread = 1`
 * и не попадают в основную ленту чата.
 */
@Composable
fun ThreadDialog(
    original: Message?,
    replies: List<Message>,
    isLoading: Boolean,
    error: String?,
    currentUserId: String?,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (original == null && error == null && !isLoading) return

    var replyText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(replies.size) {
        if (replies.isNotEmpty()) listState.animateScrollToItem(replies.size - 1)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 620.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Forum, null, tint = Purple500, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Обсуждение",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "Закрыть", tint = TextSecondary)
                }
            }

            Spacer(Modifier.height(8.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = original?.senderName.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Purple500
                    )
                    Text(
                        text = StickerManager.stripStickerMarkers(original?.text.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            when {
                isLoading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }

                error != null -> Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Red
                )

                replies.isEmpty() -> Text(
                    text = "Ответов пока нет",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(replies, key = { it.id }) { reply ->
                        val isOwn = reply.senderId == currentUserId
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isOwn) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                color = if (isOwn) Purple500.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    if (!isOwn) {
                                        Text(
                                            text = reply.senderName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Purple500
                                        )
                                    }
                                    Text(
                                        text = StickerManager.stripStickerMarkers(reply.text),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (reply.status == "failed") {
                                        Text(
                                            text = "Не отправлено",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFFF5252)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text("Ответ в обсуждении...", color = TextSecondary) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Purple500,
                        unfocusedBorderColor = Color.Transparent,
                        cursorColor = Purple500,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        if (replyText.isNotBlank()) {
                            onSend(replyText.trim())
                            replyText = ""
                        }
                    },
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Purple500,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.Send, "Отправить", modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
fun ReadByDialog(
    message: Message?,
    users: List<com.chatursa.app.data.model.ReadByEntry>,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Кто прочитал") },
        text = {
            when {
                isLoading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }

                users.isEmpty() -> Text(
                    "Сообщение ещё не прочитано",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                else -> LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(users, key = { it.userId }) { reader ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ChatAvatar(
                                avatarUrl = reader.avatar ?: avatarUrl(reader.username),
                                name = reader.username,
                                size = 36.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = reader.username,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                reader.readAt?.let {
                                    Text(
                                        text = formatShortTimestamp(it),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}

private fun formatShortTimestamp(raw: String): String = runCatching {
    val ts = parseIsoMillis(raw)
    if (ts <= 0) return@runCatching ""
    java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("ru"))
        .format(java.util.Date(ts))
}.getOrDefault("")

@Composable
fun SelfDestructPicker(
    selectedSeconds: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Text(
                text = "Самоуничтожение сообщения",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            SelfDestructOptions.forEach { option ->
                val selected = option.seconds == selectedSeconds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(option.seconds) }
                        .background(
                            if (selected) Purple500.copy(alpha = 0.12f) else Color.Transparent
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .background(
                                if (selected) Purple500 else Color.Transparent,
                                CircleShape
                            )
                            .clickable { onSelect(option.seconds) }
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) Purple500 else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}