package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.okxkelly.data.number
import com.example.okxkelly.domain.KellyCalculator
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.WinGreen

/** Kelly for figures the user types in, independent of any backtest. */
@Composable
fun KellyCalculatorCard(modifier: Modifier = Modifier) {
    var winRate by rememberSaveable { mutableStateOf("45") }
    var win by rememberSaveable { mutableStateOf("2") }
    var loss by rememberSaveable { mutableStateOf("1") }
    Panel(modifier) {
        SectionTitle("Máy tính Kelly")
        Caption("Nhập số liệu của riêng bạn, đã trừ phí. Không liên quan đến backtest ở trên.")
        NumberField("Tỷ lệ thắng (%)", winRate, { winRate = it }, "calc_win_rate", Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField("Lãi khi thắng (%)", win, { win = it }, "calc_win", Modifier.weight(1f))
            NumberField("Lỗ khi thua (%)", loss, { loss = it }, "calc_loss", Modifier.weight(1f))
        }
        val result = KellyCalculator.of(winRate.number(), win.number(), loss.number())
        if (result == null) {
            Caption("Tỷ lệ thắng từ 0 đến 100, lãi và lỗ phải lớn hơn 0, lỗ tối đa 100.")
            return@Panel
        }
        StatRow("Lãi TB mỗi lệnh", signedPercent(result.expectancy, 2), if (result.expectancy > 0.0) WinGreen else LossRed, Term.EXPECTANCY)
        StatRow("Full Kelly, vốn chịu lỗ mỗi lệnh", percent(result.riskShare), term = Term.KELLY)
        StatRow("Vốn đem mua, 0.25x Kelly", percent(result.positionShare(0.25)), term = Term.KELLY_MULTIPLIER)
        StatRow("Vốn đem mua, 0.5x Kelly", percent(result.positionShare(0.5)))
        StatRow("Vốn đem mua, 1x Kelly", percent(result.positionShare(1.0)))
        if (result.riskShare == 0.0) Caption("Không có lợi thế, không nên vào lệnh.")
    }
}
