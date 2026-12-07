package com.spendwise.ai.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.spendwise.ai.core.LocalAssistant
import com.spendwise.ai.ui.ChatMessage
import com.spendwise.ai.ui.components.AiRobotAvatar
import com.spendwise.ai.ui.components.SwCard
import com.spendwise.ai.ui.theme.SW

@Composable
fun AssistantScreen(messages: List<ChatMessage>, enoughData: Boolean, onAsk: (String) -> Unit, modifier: Modifier = Modifier) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex) }

    fun send(text: String) {
        if (text.trim().length >= 2) { onAsk(text); input = "" }
    }

    Column(modifier.fillMaxSize()) {
        // AI Advisor Header Banner
        SwCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            radius = 20.dp,
            containerColor = SW.Lavender,
            borderColor = SW.LavenderBorder,
            padding = 14.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AiRobotAvatar(size = 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("SpendWise AI Advisor", style = MaterialTheme.typography.titleMedium, color = SW.Text)
                    Text(
                        if (enoughData) "Uses only verified figures calculated on this phone. Nothing leaves unless you opt in."
                        else "Not enough spending history yet, so answers will avoid guessing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SW.Muted,
                    )
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(messages) { m -> Bubble(m) }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(LocalAssistant.suggestions) { q ->
                AssistChip(
                    onClick = { send(q) },
                    label = { Text(q, style = MaterialTheme.typography.labelMedium) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = SW.Card,
                        labelColor = SW.Violet,
                    ),
                    border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = SW.LavenderBorder),
                    shape = RoundedCornerShape(14.dp),
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .background(SW.Card)
                .border(1.dp, SW.OutlineSoft)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter { c -> !c.isISOControl() }.take(300) },
                placeholder = { Text("Ask about your budget...", color = SW.Muted) },
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SW.Background,
                    unfocusedContainerColor = SW.Background,
                    focusedBorderColor = SW.Emerald,
                    unfocusedBorderColor = SW.Outline,
                ),
            )
            IconButton(
                onClick = { send(input) },
                enabled = input.trim().length >= 2,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (input.trim().length >= 2) SW.Emerald else SW.SurfaceHigh),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send question",
                    tint = if (input.trim().length >= 2) Color.White else SW.Muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun Bubble(m: ChatMessage) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!m.fromUser) {
            AiRobotAvatar(size = 32.dp, modifier = Modifier.padding(end = 8.dp))
        }
        Text(
            m.text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (m.fromUser) Color.White else SW.Text,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (m.fromUser) 20.dp else 6.dp,
                        bottomEnd = if (m.fromUser) 6.dp else 20.dp,
                    ),
                )
                .background(if (m.fromUser) SW.Emerald else SW.Card)
                .then(if (m.fromUser) Modifier else Modifier.border(1.dp, SW.Outline, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}
