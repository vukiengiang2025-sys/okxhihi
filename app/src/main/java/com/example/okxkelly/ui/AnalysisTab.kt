package com.example.okxkelly.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.okxkelly.data.HISTORY_LIMIT_OPTIONS
import com.example.okxkelly.data.KELLY_OPTIONS
import com.example.okxkelly.data.MAX_HOLD_OPTIONS
import com.example.okxkelly.data.MAX_LOSS_OPTIONS
import com.example.okxkelly.data.RiskPreset
import com.example.okxkelly.data.SimMode
import com.example.okxkelly.data.StrategyConfig
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.data.number
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.ExitGridRow
import com.example.okxkelly.ui.components.CandleChartCard
import com.example.okxkelly.ui.components.Caption
import com.example.okxkelly.ui.components.DropdownField
import com.example.okxkelly.ui.components.EquityChart
import com.example.okxkelly.ui.components.EvaluationCard
import com.example.okxkelly.ui.components.ExitGridCard
import com.example.okxkelly.ui.components.KellyCalculatorCard
import com.example.okxkelly.ui.components.MetricsCard
import com.example.okxkelly.ui.components.NumberField
import com.example.okxkelly.ui.components.PairCheckCard
import com.example.okxkelly.ui.components.Panel
import com.example.okxkelly.ui.components.PickerButton
import com.example.okxkelly.ui.components.PrimaryButton
import com.example.okxkelly.ui.components.SectionTitle
import com.example.okxkelly.ui.components.StrategyComparisonCard
import com.example.okxkelly.ui.components.SwitchRow
import com.example.okxkelly.ui.components.TradePlanCard
import com.example.okxkelly.ui.components.VerdictCard

internal val TAB_PADDING = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)

@Composable
fun AnalysisTab(
    state: SimulatorUiState,
    onConfigChange: ((StrategyConfig) -> StrategyConfig) -> Unit,
    onPickPair: () -> Unit,
    onRunBacktest: () -> Unit,
    onRefreshMarket: () -> Unit,
    onStartSession: () -> Unit,
    onTryExits: () -> Unit,
    onUseExits: (ExitGridRow) -> Unit,
    onCheckPairs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = state.config
    val backtest = state.backtest
    val evaluation = backtest?.evaluation
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("analysis_list"),
        contentPadding = TAB_PADDING,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "settings") {
            StrategySettings(config, onConfigChange, onPickPair) {
                PrimaryButton(
                    text = if (state.isLoadingCandles) "Đang tải ${state.loadProgress.orEmpty()}" else if (backtest == null) "Backtest" else "Tải dữ liệu mới",
                    onClick = onRunBacktest,
                    enabled = !state.isLoadingCandles,
                    modifier = Modifier.fillMaxWidth().testTag("backtest_button")
                )
            }
        }
        if (backtest != null && evaluation != null) {
            item(key = "verdict") {
                VerdictCard(backtest.verdict, evaluation.strategy.label, canStart = backtest.risk > 0.0, onStart = onStartSession)
            }
        }
        item(key = "chart") {
            val trades = remember(evaluation) { evaluation?.let { it.closedTrades + listOfNotNull(it.openTrade) }.orEmpty() }
            CandleChartCard(
                candles = state.candles,
                trades = trades,
                tpRatio = evaluation?.tpRatio ?: 0.0,
                slRatio = evaluation?.slRatio ?: 0.0,
                instId = config.instId,
                bar = config.bar,
                strategy = evaluation?.strategy ?: config.strategy,
                isLoading = state.isLoadingCandles
            )
        }
        if (backtest != null && evaluation != null) {
            item(key = "comparison") {
                StrategyComparisonCard(backtest.comparison, config.strategy, onSelect = { strategy -> onConfigChange { it.copy(strategy = strategy) } })
            }
            item(key = "metrics") { MetricsCard(evaluation.training) }
        }
        item(key = "plan") {
            TradePlanCard(
                instId = config.instId,
                market = state.market,
                plan = state.tradePlan,
                hasBacktest = backtest != null,
                validationExpectancy = evaluation?.validation?.takeIf { it.totalTrades > 0 }?.expectancy,
                assumedSlippage = config.slippageRatio,
                isLoading = state.isLoadingMarket,
                onRefresh = onRefreshMarket
            )
        }
        if (backtest != null) item(key = "pair_check") { PairCheckCard(state.pairCheck, state.pairCheckProgress, onCheckPairs) }
        if (backtest != null && config.advanced) {
            backtest.report?.takeIf { it.trades > 0 }?.let { report ->
                item(key = "equity") {
                    val capital = config.inputs?.capital ?: 1.0
                    EquityChart(
                        report.curve.map { it * capital }, report.curve.last() * capital, capital, Modifier.height(260.dp),
                        title = "Vốn qua 30% sau của backtest"
                    )
                }
            }
            item(key = "exit_grid") { ExitGridCard(state.exitGrid, state.isTryingExits, onTryExits, onUseExits) }
            item(key = "evaluation") {
                EvaluationCard(backtest.evaluation, backtest.monteCarlo, backtest.report, backtest.impliedLeverage)
            }
            item(key = "calculator") { KellyCalculatorCard() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrategySettings(
    config: StrategyConfig,
    onChange: ((StrategyConfig) -> StrategyConfig) -> Unit,
    onPickPair: () -> Unit,
    action: @Composable () -> Unit
) {
    Panel {
        SectionTitle("Thông số")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PickerButton("Cặp", config.instId, onPickPair, Modifier.weight(1.3f).testTag("pair_button"))
            DropdownField(
                label = "Khung nến",
                selected = config.bar,
                options = OkxIntervals.supportedBars.map { it to it },
                onSelect = { bar -> onChange { it.copy(bar = bar) } },
                modifier = Modifier.weight(1f).testTag("bar_dropdown")
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        DropdownField(
            label = "Chiến lược",
            selected = config.strategy,
            options = EntryStrategy.entries.map { it to it.label },
            onSelect = { strategy -> onChange { it.copy(strategy = strategy) } },
            modifier = Modifier.testTag("strategy_dropdown")
        )
        Caption("Mua khi: ${config.strategy.rule}", Modifier.padding(top = 4.dp))
        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RiskPreset.entries.forEach { preset ->
                FilterChip(
                    selected = config.preset == preset,
                    onClick = { onChange { it.with(preset) } },
                    label = { Text(preset.label) },
                    modifier = Modifier.testTag("preset_${preset.name}")
                )
            }
        }
        Caption("TP ${config.tpPercent}% · SL ${config.slPercent}% · ${config.kellyMultiplier}x Kelly")
        Spacer(modifier = Modifier.height(6.dp))
        NumberField(
            "Vốn mô phỏng (USD)", config.startCapital, { text -> onChange { it.copy(startCapital = text) } }, "input_start_capital",
            Modifier.fillMaxWidth(), isError = (config.startCapital.number() ?: 0.0) <= 0.0
        )
        SwitchRow(
            title = "Chế độ nâng cao",
            caption = "Hiện thêm phí, bộ lọc, số nến và thống kê chi tiết",
            checked = config.advanced,
            onChange = { on -> onChange { it.copy(advanced = on) } },
            tag = "advanced_switch"
        )
        if (config.advanced) AdvancedSettings(config, onChange)
        if (config.inputs == null) {
            Caption("Có ô nhập chưa hợp lệ: vốn phải lớn hơn 0, TP và SL từ 0,01% đến 50%, phí và trượt giá tổng tối đa 5%.")
        }
        Spacer(modifier = Modifier.height(8.dp))
        action()
    }
}

@Composable
private fun AdvancedSettings(config: StrategyConfig, onChange: ((StrategyConfig) -> StrategyConfig) -> Unit) {
    val half = Arrangement.spacedBy(10.dp)
    Row(horizontalArrangement = half) {
        NumberField("Take profit (%)", config.tpPercent, { text -> onChange { it.copy(tpPercent = text) } }, "input_tp", Modifier.weight(1f))
        NumberField("Stop loss (%)", config.slPercent, { text -> onChange { it.copy(slPercent = text) } }, "input_sl", Modifier.weight(1f))
    }
    Row(horizontalArrangement = half) {
        NumberField("Phí mỗi chiều (%)", config.feePercent, { text -> onChange { it.copy(feePercent = text) } }, "input_fee", Modifier.weight(1f))
        NumberField("Trượt giá (%)", config.slippagePercent, { text -> onChange { it.copy(slippagePercent = text) } }, "input_slippage", Modifier.weight(1f))
    }
    Spacer(modifier = Modifier.height(10.dp))
    Row(horizontalArrangement = half) {
        DropdownField(
            label = "Số nến",
            selected = config.historyLimit,
            options = HISTORY_LIMIT_OPTIONS.map { it to it.toString() },
            onSelect = { limit -> onChange { it.copy(historyLimit = limit) } },
            modifier = Modifier.weight(1f).testTag("history_dropdown")
        )
        DropdownField(
            label = "Mức Kelly",
            selected = config.kellyMultiplier,
            options = KELLY_OPTIONS.map { it to "${it}x" },
            onSelect = { multiplier -> onChange { it.copy(kellyMultiplier = multiplier) } },
            modifier = Modifier.weight(1f).testTag("kelly_dropdown")
        )
    }
    SwitchRow(
        title = "Lọc theo regime",
        caption = "Chỉ vào lệnh khi thị trường ${if (config.strategy.followsTrend) "có xu hướng" else "đi ngang"}; cần hơn 200 nến",
        checked = config.regimeFilter,
        onChange = { on -> onChange { it.copy(regimeFilter = on) } },
        tag = "regime_filter_switch"
    )
    Row(horizontalArrangement = half) {
        DropdownField(
            label = "Phiên mô phỏng dừng sau",
            selected = config.simMode,
            options = SimMode.entries.map { it to if (it == SimMode.CONTINUOUS) "Không dừng" else it.label },
            onSelect = { mode -> onChange { it.copy(simMode = mode) } },
            modifier = Modifier.weight(1f)
        )
        if (config.simMode == SimMode.LIMITED) {
            DropdownField(
                label = "Số lệnh",
                selected = config.maxTrades,
                options = listOf(5, 10, 30, 50, 100).map { it to it.toString() },
                onSelect = { count -> onChange { it.copy(maxTrades = count) } },
                modifier = Modifier.weight(1f)
            )
        }
    }
    SwitchRow(
        title = "Trailing stop",
        caption = "SL dời lên theo đỉnh giá kể từ khi vào lệnh, luôn cách đỉnh đúng mức SL",
        checked = config.trailingStop,
        onChange = { on -> onChange { it.copy(trailingStop = on) } },
        tag = "trailing_switch"
    )
    DropdownField(
        label = "Thoát lệnh sau",
        selected = config.maxHoldBars,
        options = MAX_HOLD_OPTIONS.map { it to if (it == 0) "Chỉ khi chạm TP hoặc SL" else "$it nến" },
        onSelect = { bars -> onChange { it.copy(maxHoldBars = bars) } },
        modifier = Modifier.testTag("max_hold_dropdown")
    )
    Spacer(modifier = Modifier.height(10.dp))
    DropdownField(
        label = "Phiên tự dừng khi lỗ",
        selected = config.maxLossPercent,
        options = MAX_LOSS_OPTIONS.map { it to if (it == 0) "Không dừng" else "$it% vốn ban đầu" },
        onSelect = { percent -> onChange { it.copy(maxLossPercent = percent) } },
        modifier = Modifier.testTag("max_loss_dropdown")
    )
}
