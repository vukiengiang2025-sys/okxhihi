package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.domain.PriceAlert
import com.example.okxkelly.ui.theme.BorderColor
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import com.example.okxkelly.ui.theme.WinGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Form for a new price alert, and the alerts set so far. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PriceAlertsPanel(
    instId: String,
    currentPrice: Double?,
    alerts: List<PriceAlert>,
    onPickPair: () -> Unit,
    onAdd: (price: String, repeats: Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var target by rememberSaveable(instId) { mutableStateOf("") }
    var repeats by rememberSaveable { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    Panel(modifier) {
        SectionTitle("Cảnh báo theo mức giá")
        Caption("Kiểm tra mỗi phút khi mở app, khoảng 15 phút một lần khi đóng app.")
        Spacer(modifier = Modifier.height(8.dp))
        PickerButton("Cặp", instId + (currentPrice?.let { " · ${price(it)}" } ?: ""), onPickPair)
        Spacer(modifier = Modifier.height(4.dp))
        if (currentPrice != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(-5, -2, 2, 5).forEach { percent ->
                    SecondaryButton("%+d%%".format(percent), onClick = { target = price(currentPrice * (1.0 + percent / 100.0)) })
                }
            }
        }
        NumberField("Báo khi giá chạm", target, { target = it }, "alert_price", Modifier.fillMaxWidth())
        SwitchRow(
            title = "Báo lại",
            caption = if (repeats) "Báo mỗi lần giá chạm, sau khi đã rời mức đó ít nhất 1%" else "Chỉ báo một lần",
            checked = repeats,
            onChange = { repeats = it },
            tag = "repeat_switch"
        )
        PrimaryButton(
            "Thêm cảnh báo",
            onClick = {
                onAdd(target, repeats)
                target = ""
            },
            enabled = target.isNotBlank() && currentPrice != null,
            modifier = Modifier.fillMaxWidth()
        )
        alerts.forEach { alert ->
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = BorderColor)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${alert.instId} ${if (alert.above) "lên tới" else "xuống tới"} ${price(alert.price)}",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val triggered = alert.triggeredAt
                    Text(
                        when {
                            triggered == null -> if (alert.repeats) "Đang chờ, có báo lại" else "Đang chờ"
                            alert.repeats -> "Báo lần cuối ${timeFormat.format(Date(triggered))}, vẫn theo dõi"
                            else -> "Đã chạm, phát hiện lúc ${timeFormat.format(Date(triggered))}"
                        },
                        color = if (triggered == null) TextSecondary else WinGreen,
                        fontSize = 13.sp
                    )
                }
                IconButton(onClick = { onDelete(alert.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Xóa cảnh báo ${alert.instId} ${price(alert.price)}", tint = TextSecondary)
                }
            }
        }
    }
}
