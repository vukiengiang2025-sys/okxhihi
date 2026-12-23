package com.example.okxkelly.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.data.model.OkxTicker
import com.example.okxkelly.ui.theme.Accent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import com.example.okxkelly.ui.theme.WinGreen

/** Watched pairs first, then by volume. Pairs whose coin starts with [query] come before other matches. */
internal fun matchingPairs(pairs: List<OkxTicker>, query: String, watchlist: Set<String>): List<OkxTicker> {
    val text = query.trim().uppercase().replace('/', '-').removeSuffix("-USDT")
    return pairs.filter { text in it.instId.substringBefore('-') }
        .sortedWith(compareByDescending<OkxTicker> { it.instId.startsWith(text) }.thenByDescending { it.instId in watchlist })
}

@Composable
fun PairPickerDialog(
    pairs: List<OkxTicker>,
    watchlist: Set<String>,
    onSelect: (String) -> Unit,
    onToggleWatch: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Starring a pair must not make the list jump under the finger, so the order is fixed while the dialog is open.
    val initialWatchlist = remember { watchlist }
    val matches = remember(pairs, query) { matchingPairs(pairs, query, initialWatchlist) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn cặp") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Tìm coin, ví dụ BTC") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pair_search")
                )
                if (matches.isEmpty()) {
                    Caption(if (pairs.isEmpty()) "Đang tải danh sách cặp…" else "Không có cặp USDT nào khớp.", Modifier.padding(top = 16.dp))
                }
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp).padding(top = 8.dp)) {
                    items(matches, key = { it.instId }) { ticker ->
                        PairRow(ticker, ticker.instId in watchlist, { onSelect(ticker.instId) }, { onToggleWatch(ticker.instId) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}

@Composable
private fun PairRow(ticker: OkxTicker, watched: Boolean, onSelect: () -> Unit, onToggleWatch: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).clickable(onClick = onSelect).padding(vertical = 10.dp).testTag("pair_${ticker.instId}")) {
            Text(ticker.instId, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Row {
                val last = ticker.last.toDoubleOrNull()
                val open = ticker.open24h.toDoubleOrNull()?.takeIf { it > 0.0 }
                Text(last?.let(::price) ?: "--", color = TextSecondary, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                if (last != null && open != null) {
                    val change = last / open - 1.0
                    Text("  ${signedPercent(change)}", color = if (change >= 0.0) WinGreen else LossRed, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
        WatchButton(ticker.instId, watched, onToggleWatch)
    }
}

@Composable
internal fun WatchButton(instId: String, watched: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.testTag("watch_$instId")) {
        Icon(
            if (watched) Icons.Default.Star else Icons.Default.StarBorder,
            contentDescription = if (watched) "Bỏ theo dõi $instId" else "Theo dõi $instId",
            tint = if (watched) Accent else TextSecondary
        )
    }
}
