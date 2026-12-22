package com.example.okxkelly.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.ui.theme.BorderDark
import com.example.okxkelly.ui.theme.LimeAccent
import com.example.okxkelly.ui.theme.SurfaceDark
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .background(SurfaceDark, RoundedCornerShape(12.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
internal fun SectionTitle(text: String) {
    Text(text, color = LimeAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
internal fun Caption(text: String) {
    Text(text, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
}

@Composable
internal fun StatRow(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(label, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

internal fun percent(ratio: Double, decimals: Int = 1): String = String.format(Locale.US, "%.${decimals}f%%", ratio * 100)

internal fun signedPercent(ratio: Double, decimals: Int = 1): String = String.format(Locale.US, "%+.${decimals}f%%", ratio * 100)

internal fun money(value: Double): String = String.format(Locale.US, "$%,.2f", value)

/** Six significant digits, so both BTC and sub-cent tokens stay readable. */
internal fun price(value: Double): String =
    BigDecimal(value).round(MathContext(if (value >= 100_000) 7 else 6)).stripTrailingZeros().toPlainString()
