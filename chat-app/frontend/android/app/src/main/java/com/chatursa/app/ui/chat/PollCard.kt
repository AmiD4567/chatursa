package com.chatursa.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chatursa.app.data.model.BotButton
import com.chatursa.app.data.model.MessagePoll
import com.chatursa.app.ui.theme.Purple500

/**
 * Опрос внутри сообщения. Сервер присылает готовый объект в `new_message`,
 * результаты приходят событием `poll_vote`.
 */
@Composable
fun PollCard(
    poll: MessagePoll,
    isOwn: Boolean,
    onVote: (Int) -> Unit
) {
    val showResults = poll.resultsVisible()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Text(
            text = poll.question,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )

        Spacer(Modifier.height(6.dp))

        poll.options.forEach { option ->
            val selected = option.index in poll.votedIndices
            val percent = if (poll.totalVotes == 0) 0f
            else (option.votes.toFloat() / poll.totalVotes).coerceIn(0f, 1f)

            BoxedPollOption(
                text = option.text,
                selected = selected,
                showResults = showResults,
                percent = percent,
                votes = option.votes,
                isOwn = isOwn,
                onClick = { onVote(option.index) }
            )
            Spacer(Modifier.height(4.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Голосов: ${poll.totalVotes}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f)
            )
            if (poll.allowsMultiple) {
                Text(
                    text = "Несколько вариантов",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
private fun BoxedPollOption(
    text: String,
    selected: Boolean,
    showResults: Boolean,
    percent: Float,
    votes: Int,
    isOwn: Boolean,
    onClick: () -> Unit
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = if (isOwn) 0.14f else 0.07f))
            .border(
                width = 1.dp,
                color = if (selected) Purple500 else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        if (showResults) {
            LinearProgressIndicator(
                progress = { percent },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (selected) Purple500 else Color.White.copy(alpha = 0.45f),
                trackColor = Color.White.copy(alpha = 0.10f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showResults) {
                Text(
                    text = "${(percent * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.width(44.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            if (showResults) {
                Text(
                    text = votes.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
        }
    }
}


/** Inline-кнопки, которые бот присылает вместе с сообщением. */
@Composable
fun BotButtonsRow(buttons: List<BotButton>, onClick: (BotButton) -> Unit) {
    if (buttons.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        buttons.forEach { button ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onClick(button) },
                color = Purple500.copy(alpha = 0.22f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = button.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }
    }
}

/** Диалог создания опроса. */
@Composable
fun PollCreatorDialog(
    onCreate: (String, List<String>, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var question by remember { mutableStateOf("") }
    var isAnonymous by remember { mutableStateOf(false) }
    var allowsMultiple by remember { mutableStateOf(false) }
    val options = remember { mutableStateListOf("", "") }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый опрос") },
        text = {
            Column(modifier = Modifier.height(380.dp)) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Вопрос") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                options.forEachIndexed { index, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { options[index] = it },
                        label = { Text("Вариант ${index + 1}") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        trailingIcon = {
                            if (options.size > 2) {
                                TextButton(onClick = { options.removeAt(index) }) { Text("✕") }
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (options.size < 10) {
                    TextButton(onClick = { options.add("") }) { Text("+ Ещё вариант") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isAnonymous, onCheckedChange = { isAnonymous = it })
                    Text("Анонимный", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowsMultiple, onCheckedChange = { allowsMultiple = it })
                    Text("Несколько ответов", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(question, options.toList(), isAnonymous, allowsMultiple) }) {
                Text("Создать")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}