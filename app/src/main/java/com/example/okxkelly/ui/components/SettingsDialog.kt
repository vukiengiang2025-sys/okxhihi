package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.okxkelly.data.ThemeMode

@Composable
fun SettingsDialog(
    theme: ThemeMode,
    geminiApiKey: String,
    onThemeChange: (ThemeMode) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onShowGuide: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit
) {
    var key by remember(geminiApiKey) { mutableStateOf(geminiApiKey) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cài đặt") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                DropdownField(
                    label = "Giao diện",
                    selected = theme,
                    options = ThemeMode.entries.map { it to it.label },
                    onSelect = onThemeChange,
                    modifier = Modifier.testTag("theme_dropdown")
                )
                TextButton(onClick = onShowGuide) { Text("Xem lại hướng dẫn") }
                Spacer(modifier = Modifier.height(8.dp))
                SectionTitle("Sao lưu")
                Caption("Lưu thông số, phiên mô phỏng và cảnh báo giá ra file để chuyển máy hoặc cài lại app. Không gồm khóa Gemini.")
                Row {
                    TextButton(onClick = onBackup) { Text("Tạo file") }
                    TextButton(onClick = onRestore) { Text("Khôi phục") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                SectionTitle("Gemini (tùy chọn)")
                Caption("Chỉ dùng để nhận xét phiên mô phỏng. Dữ liệu OKX không cần API key.")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Gemini API key cá nhân") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Caption("Khóa được mã hóa trên máy và chỉ gửi tới Google khi bạn nhấn phân tích, kèm số liệu của phiên. Khóa vẫn có thể bị trích xuất từ thiết bị, nên hãy dùng khóa có giới hạn và thu hồi được.")
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (key.trim() != geminiApiKey) onSaveGeminiKey(key)
                    onDismiss()
                }
            ) { Text("Xong") }
        }
    )
}
