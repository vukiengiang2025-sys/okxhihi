package com.example.okxkelly.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.domain.PaperSession
import com.example.okxkelly.ui.components.Caption
import com.example.okxkelly.ui.components.ConfirmDialog
import com.example.okxkelly.ui.components.EquityChart
import com.example.okxkelly.ui.components.Panel
import com.example.okxkelly.ui.components.PaperSessionCard
import com.example.okxkelly.ui.components.SecondaryButton
import com.example.okxkelly.ui.components.SectionTitle
import com.example.okxkelly.ui.components.StatRow
import com.example.okxkelly.ui.components.TradeLogItem
import com.example.okxkelly.ui.components.money
import com.example.okxkelly.ui.components.signedPercent
import com.example.okxkelly.ui.theme.Accent
import com.example.okxkelly.ui.theme.BgColor
import com.example.okxkelly.ui.theme.BorderColor
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.WinGreen
import kotlinx.coroutines.launch

@Composable
fun PaperTab(
    state: SimulatorUiState,
    onSelect: (Long) -> Unit,
    onStop: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onShareCsv: (PaperSession) -> Unit,
    onShareImage: (PaperSession, Bitmap) -> Unit,
    onSaveNote: (Long, String) -> Unit,
    onReuse: (PaperSession) -> Unit,
    onAnalyze: (PaperSession) -> Unit,
    modifier: Modifier = Modifier
) {
    val session = state.selectedSession
    var confirming by rememberSaveable { mutableStateOf(false) }
    var editingNote by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picture = rememberGraphicsLayer()

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("paper_list"),
        contentPadding = TAB_PADDING,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "sessions") { SessionList(state.sessions, session?.id, onSelect) }
        if (session == null) return@LazyColumn

        item(key = "session") {
            Column(
                modifier = Modifier.drawWithContent {
                    // A software canvas, as used by some long-screenshot tools, cannot draw a recorded layer.
                    if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        picture.record { this@drawWithContent.drawContent() }
                        drawLayer(picture)
                    } else {
                        drawContent()
                    }
                }.background(BgColor),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                PaperSessionCard(session)
                EquityChart(session.equity, session.capital, session.startCapital, Modifier.height(260.dp))
            }
        }
        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    "Chia sẻ ảnh",
                    onClick = { scope.launch { onShareImage(session, picture.toImageBitmap().asAndroidBitmap()) } },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton("Xuất CSV", onClick = { onShareCsv(session) }, enabled = session.trades.isNotEmpty(), modifier = Modifier.weight(1f))
                SecondaryButton(
                    if (session.isRunning) "Dừng" else "Xóa",
                    onClick = { confirming = true },
                    color = LossRed,
                    modifier = Modifier.weight(0.8f).testTag("end_session")
                )
            }
        }
        item(key = "reuse") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Dùng lại thông số", onClick = { onReuse(session) }, modifier = Modifier.weight(1f).testTag("reuse_button"))
                SecondaryButton(
                    if (session.note.isEmpty()) "Thêm ghi chú" else "Sửa ghi chú",
                    onClick = { editingNote = true },
                    modifier = Modifier.weight(1f).testTag("note_button")
                )
            }
        }
        item(key = "log_title") {
            SectionTitle("Nhật ký lệnh")
            if (session.trades.isEmpty()) Caption("Chưa có lệnh nào đóng. App tự ghi khi chiến lược vào và ra lệnh giả lập.")
        }
        items(session.trades, key = { "${session.id}-${it.entryTime}" }) { TradeLogItem(it) }
        item(key = "gemini") {
            GeminiPanel(
                text = state.analyses[session.id],
                isAnalyzing = state.analyzingSessionId == session.id,
                canAnalyze = state.analyzingSessionId == null && session.trades.isNotEmpty(),
                onAnalyze = { onAnalyze(session) }
            )
        }
    }

    if (editingNote && session != null) {
        NoteDialog(session.note, onSave = { onSaveNote(session.id, it) }, onDismiss = { editingNote = false })
    }
    if (confirming && session != null) {
        ConfirmDialog(
            title = if (session.isRunning) "Dừng phiên?" else "Xóa phiên?",
            text = if (session.isRunning) "Phiên đã dừng không chạy tiếp được. Kết quả vẫn được giữ lại." else "Nhật ký ${session.closedCount} lệnh của phiên này sẽ mất.",
            confirmLabel = if (session.isRunning) "Dừng" else "Xóa",
            onConfirm = { if (session.isRunning) onStop(session.id) else onDelete(session.id) },
            onDismiss = { confirming = false }
        )
    }
}

@Composable
private fun SessionList(sessions: List<PaperSession>, selectedId: Long?, onSelect: (Long) -> Unit) {
    Panel {
        SectionTitle("Phiên mô phỏng")
        if (sessions.isEmpty()) {
            Caption("Chưa có phiên nào. Ở tab Phân tích, chạy backtest rồi nhấn Chạy mô phỏng.")
            return@Panel
        }
        val running = sessions.filter { it.isRunning }
        if (running.size > 1) {
            val capital = running.sumOf { it.capital }
            val change = capital / running.sumOf { it.startCapital } - 1.0
            StatRow("Tổng ${running.size} phiên đang chạy", "${money(capital)} (${signedPercent(change)})", if (change >= 0.0) WinGreen else LossRed)
        }
        sessions.sortedByDescending { it.isRunning }.forEach { session ->
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = BorderColor)
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(session.id) }.padding(top = 8.dp).testTag("session_${session.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${session.instId} · ${session.bar}",
                        color = if (session.id == selectedId) Accent else TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Caption("${session.strategy.label} · ${session.closedCount} lệnh · ${if (session.isRunning) "đang chạy" else "đã dừng"}")
                }
                val change = session.capital / session.startCapital - 1.0
                Text(
                    signedPercent(change, 2),
                    color = if (change > 0.0) WinGreen else if (change < 0.0) LossRed else TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun NoteDialog(note: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ghi chú phiên") },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), maxLines = 6) },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(text)
                    onDismiss()
                }
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

@Composable
private fun GeminiPanel(text: String?, isAnalyzing: Boolean, canAnalyze: Boolean, onAnalyze: () -> Unit) {
    Panel {
        SectionTitle("Nhận xét của Gemini")
        Caption(text ?: "Cần có lệnh đã đóng và Gemini API key trong Cài đặt. Số liệu của phiên sẽ được gửi tới Google.")
        Spacer(modifier = Modifier.height(8.dp))
        SecondaryButton(if (isAnalyzing) "Đang phân tích…" else "Phân tích", onClick = onAnalyze, enabled = canAnalyze, modifier = Modifier.fillMaxWidth())
    }
}
