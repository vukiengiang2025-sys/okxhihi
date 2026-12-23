package com.example.okxkelly.ui

import android.app.Application
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.okxkelly.alerts.AppNotifications
import com.example.okxkelly.alerts.PaperTrading
import com.example.okxkelly.alerts.SignalAlerts
import com.example.okxkelly.data.MarketRepository
import com.example.okxkelly.data.MarketSnapshot
import com.example.okxkelly.data.ScanResult
import com.example.okxkelly.data.StrategyConfig
import com.example.okxkelly.data.StrategyConfigStore
import com.example.okxkelly.data.api.NetworkClients
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.data.api.OkxHistoryStopReason
import com.example.okxkelly.data.api.loadOkxCandleHistory
import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.GeminiContent
import com.example.okxkelly.data.model.GeminiPart
import com.example.okxkelly.data.model.GeminiRequest
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.KellyStrategy
import com.example.okxkelly.domain.MonteCarlo
import com.example.okxkelly.domain.MonteCarloResult
import com.example.okxkelly.domain.PaperEnd
import com.example.okxkelly.domain.PaperSession
import com.example.okxkelly.domain.PerformanceReport
import com.example.okxkelly.domain.PositionSizer
import com.example.okxkelly.domain.StrategyComparison
import com.example.okxkelly.domain.StrategyEvaluation
import com.example.okxkelly.domain.StrategyEvaluator
import com.example.okxkelly.domain.TradePlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

internal val HISTORY_LIMIT_OPTIONS = listOf(100, 300, 1_000, 5_000, 10_000)

data class SimulatorUiState(
    val instId: String = "BTC-USDT",
    val strategy: EntryStrategy = EntryStrategy.RSI_REVERSAL,
    val bar: String = "1H",
    val historyLimit: Int = 1_000,
    val startCapital: Double = 1000.0,
    val tpPercentStr: String = "2.0",
    val slPercentStr: String = "1.0",
    val feePercentStr: String = "0.10",
    val slippagePercentStr: String = "0.02",
    val regimeFilter: Boolean = false,
    val kellyMultiplier: Double = 0.5,
    val simMode: String = "continuous", // "continuous", "single", "limited"
    val maxTrades: Int = 5,
    val metrics: SimMetrics? = null,
    val evaluation: StrategyEvaluation? = null,
    val comparison: List<StrategyComparison> = emptyList(),
    val monteCarlo: MonteCarloResult? = null,
    val report: PerformanceReport? = null,
    val market: MarketSnapshot? = null,
    val isLoadingMarket: Boolean = false,
    val scan: ScanResult? = null,
    val isScanning: Boolean = false,
    val scanProgress: String? = null,
    val alertsEnabled: Boolean = false,
    val session: PaperSession? = null,
    val liveCandles: List<Candle> = emptyList(),
    val isCalibrating: Boolean = false,
    val isAnalyzing: Boolean = false,
    val aiAnalysis: String? = null,
    val userNotice: String? = null,
    val showSettings: Boolean = false,
    val geminiApiKey: String = ""
) {
    /** Fee plus slippage per side as a ratio, or null when either input is invalid. */
    val costPerSide: Double?
        get() {
            val fee = feePercentStr.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
            val slippage = slippagePercentStr.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
            return ((fee + slippage) / 100.0).takeIf { it <= KellyStrategy.MAX_COST_PER_SIDE }
        }

    /** Position notional divided by capital implied by the current Kelly sizing. */
    val impliedLeverage: Double?
        get() = metrics?.takeIf { it.averageLossRatio > 0.0 }?.let { it.kellyFraction * kellyMultiplier / it.averageLossRatio }

    /** What to buy at the latest price. Null without market data, valid inputs or a positive Kelly fraction. */
    val tradePlan: TradePlan?
        get() {
            val price = market?.let { it.asks?.firstOrNull()?.price ?: it.reading.close } ?: return null
            val tp = tpPercentStr.toDoubleOrNull()?.takeIf { it in 0.01..50.0 } ?: return null
            val sl = slPercentStr.toDoubleOrNull()?.takeIf { it in 0.01..50.0 } ?: return null
            val kelly = metrics?.kellyFraction ?: return null
            return PositionSizer.plan(startCapital, price, tp / 100.0, sl / 100.0, costPerSide ?: return null, kelly * kellyMultiplier)
        }

    fun toConfig() = StrategyConfig(
        instId = instId, strategy = strategy, bar = bar, historyLimit = historyLimit, startCapital = startCapital,
        tpPercent = tpPercentStr, slPercent = slPercentStr, feePercent = feePercentStr, slippagePercent = slippagePercentStr,
        regimeFilter = regimeFilter, kellyMultiplier = kellyMultiplier, simMode = simMode, maxTrades = maxTrades,
        alertsEnabled = alertsEnabled
    )

    fun hasSameBacktestConfig(other: SimulatorUiState): Boolean =
        instId == other.instId && strategy == other.strategy && bar == other.bar && historyLimit == other.historyLimit &&
            tpPercentStr == other.tpPercentStr && slPercentStr == other.slPercentStr &&
            feePercentStr == other.feePercentStr && slippagePercentStr == other.slippagePercentStr &&
            regimeFilter == other.regimeFilter
}

class SimulatorViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = EncryptedSharedPreferences.create(
        application,
        "okx_kelly_secure_prefs",
        MasterKey.Builder(application).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    private val configStore = StrategyConfigStore(application)
    private val repository = MarketRepository(NetworkClients.okxService)
    private val paperStore = PaperTrading.store(application)
    init {
        val legacyPrefs = application.getSharedPreferences("okx_kelly_prefs", android.content.Context.MODE_PRIVATE)
        val legacyGeminiKey = legacyPrefs.getString("gemini_api_key", null)
        val existingGeminiKey = prefs.getString("gemini_api_key", null)
        var migrationSucceeded = true
        if (!legacyGeminiKey.isNullOrBlank() && existingGeminiKey.isNullOrBlank()) {
            migrationSucceeded = prefs.edit().putString("gemini_api_key", legacyGeminiKey).commit()
        }
        // Retire unused OKX credentials and clear legacy storage only after Gemini migration succeeds.
        prefs.edit()
            .remove("okx_api_key")
            .remove("okx_api_secret")
            .remove("okx_api_passphrase")
            .commit()
        if (migrationSucceeded) legacyPrefs.edit().clear().commit()
    }
    private val _uiState = MutableStateFlow(
        configStore.load().let { saved ->
            SimulatorUiState(
                instId = saved.instId,
                strategy = saved.strategy,
                bar = saved.bar.takeIf { it in OkxIntervals.supportedBars } ?: "1H",
                historyLimit = saved.historyLimit.takeIf { it in HISTORY_LIMIT_OPTIONS } ?: 1_000,
                startCapital = saved.startCapital,
                tpPercentStr = saved.tpPercent,
                slPercentStr = saved.slPercent,
                feePercentStr = saved.feePercent,
                slippagePercentStr = saved.slippagePercent,
                regimeFilter = saved.regimeFilter,
                kellyMultiplier = saved.kellyMultiplier,
                simMode = saved.simMode,
                maxTrades = saved.maxTrades,
                alertsEnabled = saved.alertsEnabled && AppNotifications.canNotify(application),
                geminiApiKey = prefs.getString("gemini_api_key", "") ?: "",
                session = paperStore.session.value
            )
        }
    )
    val uiState: StateFlow<SimulatorUiState> = _uiState.asStateFlow()

    private var calibrationJob: Job? = null
    private var analysisJob: Job? = null
    private var riskJob: Job? = null
    private var marketJob: Job? = null
    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            _uiState.map { it.toConfig() }.distinctUntilChanged().collect(configStore::save)
        }
        viewModelScope.launch {
            paperStore.session.collect { session -> _uiState.update { it.copy(session = session) } }
        }
        viewModelScope.launch {
            paperStore.session.map { session -> session?.takeIf { it.isRunning }?.let { it.id to it.bar } }
                .distinctUntilChanged()
                .collectLatest { running -> if (running != null) followSession(running.second) }
        }
    }

    private fun invalidateCalibration(transform: (SimulatorUiState) -> SimulatorUiState) {
        val wasCalibrating = _uiState.value.isCalibrating
        if (wasCalibrating) calibrationJob?.cancel()
        riskJob?.cancel()
        marketJob?.cancel()
        _uiState.update { current ->
            transform(current).copy(
                report = null,
                market = null,
                isLoadingMarket = false,
                metrics = null,
                evaluation = null,
                comparison = emptyList(),
                monteCarlo = null,
                liveCandles = emptyList(),
                isCalibrating = false,
                userNotice = if (wasCalibrating) {
                    "Cấu hình đã đổi; đã hủy lượt tải lịch sử cũ. Hãy chạy backtest lại."
                } else {
                    "Thông số đã đổi; kết quả cũ đã xóa. Hãy chạy Backtest OKX lại."
                }
            )
        }
    }
    fun updateInstId(newInstId: String) = invalidateCalibration { it.copy(instId = newInstId.trim()) }

    fun updateStrategy(strategy: EntryStrategy) = invalidateCalibration { it.copy(strategy = strategy) }

    /** Switches from the comparison table, where the user expects the new strategy's result straight away. */
    fun switchStrategy(strategy: EntryStrategy) {
        updateStrategy(strategy)
        autoCalibrate()
    }

    fun updateBar(newBar: String) {
        if (newBar in OkxIntervals.supportedBars) invalidateCalibration { it.copy(bar = newBar) }
    }

    fun updateHistoryLimit(limit: Int) {
        if (limit in HISTORY_LIMIT_OPTIONS) invalidateCalibration { it.copy(historyLimit = limit) }
    }

    fun updateStartCapital(value: Double) {
        _uiState.update { it.copy(startCapital = value) }
    }

    fun updateTpPercent(value: String) = invalidateCalibration { it.copy(tpPercentStr = value) }

    fun updateSlPercent(value: String) = invalidateCalibration { it.copy(slPercentStr = value) }

    fun updateFeePercent(value: String) = invalidateCalibration { it.copy(feePercentStr = value) }

    fun updateSlippagePercent(value: String) = invalidateCalibration { it.copy(slippagePercentStr = value) }

    fun updateRegimeFilter(enabled: Boolean) = invalidateCalibration { it.copy(regimeFilter = enabled) }

    fun updateKellyMultiplier(value: Double) {
        if (value.isFinite() && value in 0.0..1.0) {
            _uiState.update { it.copy(kellyMultiplier = value) }
            refreshRisk()
        }
    }

    private fun refreshRisk() {
        riskJob?.cancel()
        val state = _uiState.value
        val evaluation = state.evaluation
        _uiState.update { it.copy(monteCarlo = null, report = null) }
        if (evaluation == null) return
        riskJob = viewModelScope.launch {
            val lossRatio = evaluation.training.averageLossRatio
            val risk = PositionSizer.affordableRisk(evaluation.training.kellyFraction * state.kellyMultiplier, lossRatio)
            if (risk <= 0.0) return@launch
            val (simulation, report) = withContext(Dispatchers.Default) {
                MonteCarlo.simulate(evaluation.closedTrades, risk, lossRatio) to
                    PerformanceReport.of(evaluation.validationTrades, risk, lossRatio)
            }
            _uiState.update { if (it.evaluation === evaluation) it.copy(monteCarlo = simulation, report = report) else it }
        }
    }

    fun refreshMarket() {
        marketJob?.cancel()
        val state = _uiState.value
        _uiState.update { it.copy(isLoadingMarket = true) }
        marketJob = viewModelScope.launch {
            try {
                val snapshot = repository.snapshot(state.instId, state.bar, state.regimeFilter, state.strategy)
                _uiState.update { if (it.hasSameBacktestConfig(state)) it.copy(market = snapshot, isLoadingMarket = false) else it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(market = null, isLoadingMarket = false, userNotice = "Không tải được thị trường: ${e.localizedMessage ?: "hãy kiểm tra kết nối"}")
                }
            }
        }
    }

    fun scanMarket() {
        if (_uiState.value.isScanning) return
        val state = _uiState.value
        _uiState.update { it.copy(isScanning = true, scan = null, scanProgress = null) }
        scanJob = viewModelScope.launch {
            try {
                val result = repository.scan(state.bar, state.regimeFilter, state.strategy) { done, total ->
                    _uiState.update { it.copy(scanProgress = "$done/$total") }
                }
                _uiState.update { it.copy(scan = result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(userNotice = "Quét thất bại: ${e.localizedMessage ?: "hãy kiểm tra kết nối"}") }
            } finally {
                _uiState.update { it.copy(isScanning = false, scanProgress = null) }
            }
        }
    }

    /** Opens a scanned pair for analysis with the timeframe it was scanned on. */
    fun analyzePair(instId: String, bar: String) {
        invalidateCalibration { it.copy(instId = instId, bar = bar) }
        autoCalibrate()
    }

    /** Call with true only after the notification permission has been requested. */
    fun setAlertsEnabled(enabled: Boolean) {
        val context = getApplication<Application>()
        val allowed = !enabled || AppNotifications.canNotify(context)
        _uiState.update {
            it.copy(
                alertsEnabled = enabled && allowed,
                userNotice = when {
                    !allowed -> "Android đang chặn thông báo của ứng dụng. Hãy bật trong Cài đặt hệ thống."
                    enabled -> "Đã bật cảnh báo. Android có thể gửi trễ khi máy tiết kiệm pin."
                    else -> "Đã tắt cảnh báo."
                }
            )
        }
        // The worker may start immediately and reads this setting from storage.
        configStore.save(_uiState.value.toConfig())
        SignalAlerts.setEnabled(context, enabled && allowed)
    }

    fun updateSimMode(mode: String) {
        _uiState.update { it.copy(simMode = mode) }
    }

    fun updateMaxTrades(count: Int) {
        if (count > 0) _uiState.update { it.copy(maxTrades = count) }
    }

    fun setShowSettings(show: Boolean) {
        _uiState.update { it.copy(showSettings = show) }
    }

    fun clearNotice() {
        _uiState.update { it.copy(userNotice = null) }
    }

    fun saveSettings(geminiKey: String) {
        prefs.edit().putString("gemini_api_key", geminiKey.trim()).apply()
        _uiState.update {
            it.copy(
                geminiApiKey = geminiKey.trim(),
                showSettings = false,
                userNotice = "Đã lưu khóa Gemini trên thiết bị. Khóa dùng cho Gemini AI, không cần cho dữ liệu OKX."
            )
        }
    }
    fun autoCalibrate() {
        if (_uiState.value.isCalibrating) return
        calibrationJob = viewModelScope.launch {
            val state = _uiState.value
            _uiState.update {
                it.copy(
                    isCalibrating = true,
                    metrics = null,
                    evaluation = null,
                    comparison = emptyList(),
                    monteCarlo = null,
                    liveCandles = emptyList(),
                    userNotice = "Đang tải ${state.historyLimit} nến lịch sử công khai từ OKX..."
                )
            }
            try {
                val history = loadOkxCandleHistory(
                    targetCount = state.historyLimit,
                    fetchPage = { limit, after ->
                        NetworkClients.okxService.getHistoryCandles(
                            instId = state.instId,
                            bar = state.bar,
                            limit = limit,
                            after = after
                        )
                    },
                    onProgress = { loaded, target, pages ->
                        _uiState.update {
                            it.copy(userNotice = "Đang tải lịch sử OKX: $loaded/$target nến đã xác nhận (trang $pages)...")
                        }
                    }
                )
                when (history.stopReason) {
                    OkxHistoryStopReason.TARGET_REACHED,
                    OkxHistoryStopReason.NO_MORE_DATA -> Unit
                    OkxHistoryStopReason.CURSOR_STALLED -> error("OKX cursor không tiến; dữ liệu lịch sử chưa đầy đủ nên không chạy backtest.")
                    OkxHistoryStopReason.PAGE_LIMIT_REACHED -> error("Đã chạm giới hạn an toàn ${history.pagesFetched} trang, mới nhận ${history.candles.size}/${state.historyLimit} nến; hãy giảm cỡ mẫu.")
                }
                val candles = KellyStrategy.normalizeCandles(history.candles)
                val latestState = _uiState.value
                if (!latestState.hasSameBacktestConfig(state)) {
                    _uiState.update { it.copy(isCalibrating = false, userNotice = "Cấu hình đã thay đổi trong lúc tải; kết quả cũ bị bỏ qua. Hãy chạy lại.") }
                    return@launch
                }
                _uiState.update { it.copy(liveCandles = candles) }

                if (candles.size < 50) {
                    _uiState.update {
                        it.copy(
                            isCalibrating = false,
                            userNotice = "Không đủ nến đã xác nhận để đánh giá (nhận ${candles.size}/${state.historyLimit}); cần tối thiểu 50."
                        )
                    }
                    return@launch
                }

                val tpPct = state.tpPercentStr.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.01..50.0 }
                    ?: error("Take profit phải nằm trong khoảng 0,01%–50%")
                val slPct = state.slPercentStr.toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.01..50.0 }
                    ?: error("Stop loss phải nằm trong khoảng 0,01%–50%")
                val expectedInterval = OkxIntervals.intervalMillis(state.bar) ?: error("Khung nến không hợp lệ")
                val costPerSide = state.costPerSide ?: error("Phí và trượt giá phải từ 0%, tổng tối đa 5% mỗi chiều")
                val (evaluation, comparison) = withContext(Dispatchers.Default) {
                    val tp = tpPct / 100.0
                    val sl = slPct / 100.0
                    StrategyEvaluator.evaluate(candles, tp, sl, expectedInterval, costPerSide, state.regimeFilter, state.strategy) to
                        StrategyEvaluator.compare(candles, tp, sl, expectedInterval, costPerSide, state.regimeFilter)
                }
                val metrics = evaluation.training
                val current = _uiState.value
                if (!current.hasSameBacktestConfig(state)) {
                    _uiState.update { it.copy(isCalibrating = false, metrics = null, userNotice = "Thông số đã đổi trong lúc hiệu chuẩn; hãy chạy lại.") }
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        isCalibrating = false,
                        metrics = metrics,
                        evaluation = evaluation,
                        comparison = comparison,
                        userNotice = buildString {
                            if (metrics.totalTrades == 0) {
                                append("Backtest hoàn tất nhưng phần tính Kelly (70% đầu của ${candles.size} nến) không có lệnh đóng nào; Kelly=0 nên không thể chạy mô phỏng. Hãy thử khung thời gian khác hoặc chạy lại sau.")
                            } else {
                                append("Backtest hoàn tất từ ${metrics.totalTrades} lệnh đóng, đã trừ phí: WinRate ${(metrics.winRate * 100).toInt()}%, Kelly ${String.format(Locale.US, "%.1f", metrics.kellyFraction * 100)}%.")
                                if (evaluation.validation.totalTrades == 0) {
                                    append(" Phần kiểm chứng không có lệnh nào nên chưa thể đánh giá.")
                                } else if (evaluation.validation.expectancy <= 0.0) {
                                    append(" CẢNH BÁO: chiến lược lỗ trên phần kiểm chứng, lợi thế có thể chỉ là ngẫu nhiên.")
                                }
                                if (metrics.totalTrades < 30) append(" Mẫu dưới 30 lệnh nên ước lượng Kelly rất nhiễu; chỉ xem là tham khảo.")
                                if (evaluation.openTrade != null) append(" Còn 1 lệnh chưa đóng ở cuối mẫu; lệnh này không nằm trong Kelly.")
                            }
                            append(" Mẫu dữ liệu: ${candles.size}/${state.historyLimit} nến.")
                            if (history.historyExhausted && candles.size < state.historyLimit) {
                                append(" OKX không trả đủ lịch sử yêu cầu; kết quả chỉ dùng số nến thực nhận.")
                            }
                        }
                    )
                }
                refreshRisk()
                refreshMarket()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isCalibrating = false,
                        userNotice = "Backtest thất bại: ${e.localizedMessage ?: "không thể lấy hoặc xác thực dữ liệu OKX"}"
                    )
                }
            } finally {
                // A cancelled run may finish after its replacement has started; only the current run owns the flag.
                if (calibrationJob === coroutineContext[Job]) _uiState.update { it.copy(isCalibrating = false) }
            }
        }
    }

    fun startSimulation() {
        val state = _uiState.value
        if (state.session?.isRunning == true) return
        if (state.isCalibrating) {
            _uiState.update { it.copy(userNotice = "Đợi backtest tải và kiểm tra dữ liệu xong trước khi bắt đầu mô phỏng.") }
            return
        }
        val metrics = state.metrics
        val tpPct = state.tpPercentStr.toDoubleOrNull()
        val slPct = state.slPercentStr.toDoubleOrNull()
        if (state.startCapital <= 0.0 || !state.startCapital.isFinite() || tpPct == null || tpPct !in 0.01..50.0 || slPct == null || slPct !in 0.01..50.0 || state.costPerSide == null || !state.kellyMultiplier.isFinite() || state.kellyMultiplier <= 0.0 || state.kellyMultiplier > 1.0) {
            _uiState.update { it.copy(userNotice = "Vui lòng kiểm tra vốn, TP/SL (0,01%–50%), phí/trượt giá và hệ số Kelly trước khi chạy.") }
            return
        }
        if (metrics == null || !metrics.kellyFraction.isFinite() || metrics.kellyFraction !in 0.0000001..1.0) {
            _uiState.update {
                it.copy(userNotice = "Vui lòng Đánh giá chiến lược và đảm bảo Kelly > 0 trước khi chạy giả lập.")
            }
            return
        }

        val costPerSide = state.costPerSide ?: return
        val lossRatio = metrics.averageLossRatio
        val session = PaperSession(
            id = System.currentTimeMillis(),
            instId = state.instId,
            bar = state.bar,
            tpRatio = tpPct / 100.0,
            slRatio = slPct / 100.0,
            costPerSide = costPerSide,
            regimeFilter = state.regimeFilter,
            positionShare = PositionSizer.affordableRisk(metrics.kellyFraction * state.kellyMultiplier, lossRatio) / lossRatio,
            tradeLimit = when (state.simMode) {
                "single" -> 1
                "limited" -> state.maxTrades
                else -> null
            },
            startCapital = state.startCapital,
            backtestWinRate = metrics.winRate,
            backtestExpectancy = metrics.expectancy,
            strategy = state.strategy
        )
        changeSession("Đã bắt đầu phiên mô phỏng ${session.instId} · ${session.bar}. Phiên tiếp tục khi bạn đóng app.") {
            paperStore.start(session)
        }
    }

    fun stopSimulation() {
        val session = _uiState.value.session?.takeIf { it.isRunning } ?: return
        changeSession("Đã dừng phiên mô phỏng.") {
            paperStore.update(session.id) { it.copy(end = PaperEnd.STOPPED) }
            PaperTrading.cancelWork(getApplication())
        }
    }

    private fun changeSession(successNotice: String, change: () -> Unit) {
        viewModelScope.launch {
            val notice = try {
                withContext(Dispatchers.IO) { change() }
                successNotice
            } catch (e: IOException) {
                "Không lưu được phiên mô phỏng: ${e.localizedMessage ?: "hãy kiểm tra bộ nhớ máy"}"
            }
            _uiState.update { it.copy(aiAnalysis = null, userNotice = notice) }
        }
    }

    /** Polls while the app is alive; the background worker covers the rest. Cancelled when the session ends. */
    private suspend fun followSession(bar: String) {
        val interval = OkxIntervals.intervalMillis(bar) ?: return
        PaperTrading.schedule(getApplication())
        var failing = false
        while (true) {
            try {
                PaperTrading.advance(getApplication())
                failing = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The missed candles are replayed on the next success, so an outage never ends the session.
                if (!failing) {
                    _uiState.update { it.copy(userNotice = "Chưa cập nhật được phiên mô phỏng, sẽ tự thử lại: ${e.localizedMessage ?: "hãy kiểm tra kết nối"}") }
                }
                failing = true
            }
            delay(OkxIntervals.livePollingDelayMillis(interval))
        }
    }

    fun runAIAnalysis() {
        val state = _uiState.value
        val effectiveGeminiKey = state.geminiApiKey.trim()

        if (effectiveGeminiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    showSettings = true,
                    userNotice = "Vui lòng nhập Gemini API Key trong Cài đặt để kích hoạt AI Evaluation."
                )
            }
            return
        }

        val session = state.session
        if (session == null || session.trades.isEmpty()) {
            _uiState.update {
                it.copy(userNotice = "Cần có ít nhất 1 lệnh đã hoàn thành để AI đánh giá. Hãy khởi chạy giả lập trước.")
            }
            return
        }

        if (_uiState.value.isAnalyzing) return
        analysisJob = viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, aiAnalysis = null, userNotice = null) }
            try {

                val prompt = """
                Bạn là chuyên gia phân tích định lượng (Quantitative Analyst). Hãy đánh giá kết quả của chiến lược giao dịch tự động dựa trên công thức Kelly:
                
                Thông số giả lập:
                - Cặp giao dịch: ${session.instId} (Khung: ${session.bar})
                - Chiến lược vào lệnh: ${session.strategy.label} (${session.strategy.rule})
                - Vốn ban đầu: $${String.format(Locale.US, "%.2f", session.startCapital)}
                - Vốn hiện tại: $${String.format(Locale.US, "%.2f", session.capital)}
                - Lãi/Lỗ ròng: $${String.format(Locale.US, "%.2f", session.capital - session.startCapital)}
                - Tổng số lệnh: ${session.closedCount}
                - Lệnh Thắng / Thua: ${session.winCount} / ${session.closedCount - session.winCount}
                - Tỷ lệ Thắng (Win Rate): ${String.format(Locale.US, "%.1f", (session.winRate ?: 0.0) * 100)}%
                - Vốn dùng mỗi lệnh theo Kelly: ${String.format(Locale.US, "%.1f", session.positionShare * 100)}%
                - Take Profit / Stop Loss: ${String.format(Locale.US, "%.2f%% / %.2f%%", session.tpRatio * 100, session.slRatio * 100)}
                - Phí + trượt giá mỗi chiều: ${String.format(Locale.US, "%.3f", session.costPerSide * 100)}% (lãi/lỗ đã trừ)
                - Lãi trung bình mỗi lệnh, mô phỏng so với backtest: ${String.format(Locale.US, "%.3f%% so với %.3f%%", (session.expectancy ?: 0.0) * 100, session.backtestExpectancy * 100)}
                
                Yêu cầu:
                1. Đánh giá mức độ hiệu quả của phương pháp Kelly trong đợt giả lập này. (Công thức có phát huy tác dụng bảo vệ vốn / tối ưu lợi nhuận không?)
                2. Nhận xét về Tỷ lệ Thắng và Mức Rủi Ro.
                3. Đề xuất cải tiến (ví dụ: nên đổi khung thời gian, hay giảm/tăng hệ số Kelly, điều chỉnh Take Profit / Stop Loss).
                Trả lời ngắn gọn, súc tích, mang tính chuyên môn cao, chia làm 3 đoạn văn nhỏ tương ứng 3 yêu cầu, viết bằng tiếng Việt.
                """.trimIndent()

                val request = GeminiRequest(
                    contents = listOf(
                        GeminiContent(parts = listOf(GeminiPart(text = prompt)))
                    )
                )

                val response = NetworkClients.geminiService.generateContent(
                    apiKey = effectiveGeminiKey,
                    request = request
                )

                val analysisText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: "Không nhận được phản hồi từ mô hình AI."

                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        aiAnalysis = analysisText,
                        userNotice = "Đã phân tích xong kết quả từ Gemini AI"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        userNotice = "Lỗi khi gọi Gemini AI: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            } finally {
                _uiState.update { if (it.isAnalyzing) it.copy(isAnalyzing = false) else it }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        calibrationJob?.cancel()
        analysisJob?.cancel()
        riskJob?.cancel()
        marketJob?.cancel()
        scanJob?.cancel()
    }
}
