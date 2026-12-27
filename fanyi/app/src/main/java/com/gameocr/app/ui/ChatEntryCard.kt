package com.gameocr.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gameocr.app.R
import com.gameocr.app.chat.ChatActivity
import androidx.compose.foundation.BorderStroke
import com.gameocr.app.ui.theme.GlassPill
import com.gameocr.app.ui.theme.ApricotOrb
import com.gameocr.app.ui.theme.apricotShadow

/** zlc 全能翻譯: entry to the chat translation page (the 译聊 chat, built into this app). */
@Composable
internal fun ChatEntryCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val openChat = { context.startActivity(Intent(context, ChatActivity::class.java)) }
    Card(
        onClick = openChat,
        modifier = modifier
            .padding(horizontal = 16.dp)
            .apricotShadow(MaterialTheme.shapes.large)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ApricotOrb(size = 72.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.fanyi_chat_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(R.string.fanyi_chat_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GlassPill(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    label = stringResource(R.string.fanyi_chat_open),
                    onClick = openChat,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** Small heading above the screen-translation card. */
@Composable
internal fun ScreenSectionLabel(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.fanyi_screen_title),
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
}
