package com.example.okxkelly.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.okxkelly.alerts.AppNotifications
import com.example.okxkelly.alerts.BackgroundMonitor
import com.example.okxkelly.alerts.scanScope
import com.example.okxkelly.data.AppStores
import com.example.okxkelly.data.Backup
import com.example.okxkelly.data.CachedCandles
import com.example.okxkelly.data.MarketRepository
import com.example.okxkelly.data.MarketSnapshot
import com.example.okxkelly.data.PaperSessionStore
import com.example.okxkelly.data.PriceAlertStore
import com.example.okxkelly.data.ScanResult
import com.example.okxkelly.data.SecretStore
import com.example.okxkelly.data.SimMode
import com.example.okxkelly.data.StrategyConfig
import com.example.okxkelly.data.api.NetworkClients
import com.example.okxkelly.data.api.OkxHistoryStopReason
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.data.api.loadOkxCandleHistory
import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.GeminiContent
import com.example.okxkelly.data.model.GeminiPart
import com.example.okxkelly.data.model.GeminiRequest
import com.example.okxkelly.data.model.OkxTicker
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.data.number
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.ExitGrid
import com.example.okxkelly.domain.ExitGridRow
import com.example.okxkelly.domain.KellyStrategy
import com.example.okxkelly.domain.MonteCarlo
import com.example.okxkelly.domain.MonteCarloResult
import com.example.okxkelly.domain.PaperEnd
import com.example.okxkelly.domain.PaperSession
import com.example.okxkelly.domain.PerformanceReport
import com.example.okxkelly.domain.PositionSizer
import com.example.okxkelly.domain.PriceAlert
import com.example.okxkelly.domain.StrategyComparison
import com.example.okxkelly.domain.StrategyEvaluation
import com.example.okxkelly.domain.StrategyEvaluator
import com.example.okxkelly.domain.TradePlan
import com.example.okxkelly.domain.Verdict
import com.example.okxkelly.widget.PaperWidget
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.math.BigDecimal
import java.math.MathContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MIN_BACKTEST_CANDLES = 50
private const val EVALUATE_DELAY_MS = 400L
private const val SESSION_POLL_MS = 5_000L
private const val PRICE_POLL_MS = 60_000L
private const val CHECKED_PAIRS = 8
private const val CHECK_CANDLES = 1_000
private const val CHECK_PAUSE_MS = 150L
private const val MAX_NOTE_LENGTH = 2_000
private const val MAX_BACKUP_BYTES = 20_000_000

/** Everything computed from one set of candles and settings, so the parts can never disagree. */
data class BacktestView(
    val evaluation: StrategyEvaluation,
    val comparison: List<StrategyComparison>,
    val monteCarlo: MonteCarloResult?,
    val report: PerformanceReport?,
    val verdict: Verdict,
    /** Capital share lost per losing trade after Kelly sizing and the no-leverage cap. */
    val risk: Double,
    val impliedLeverage: Double?
)

data class PairCheckRow(val instId: String, val metrics: SimMetrics)

/** The current settings on other pairs. [failedPairs] had too few candles or could not be read. */
data class PairCheck(val rows: List<PairCheckRow>, val failedPairs: List<String>)

data class SimulatorUiState(
    val config: StrategyConfig = StrategyConfig(),
    val candles: List<Candle> = emptyList(),
    val backtest: BacktestView? = null,
    val isLoadingCandles: Boolean = false,
    val loadProgress: String? = null,
    val exitGrid: List<ExitGridRow>? = null,
    val isTryingExits: Boolean = false,
    val pairCheck: PairCheck? = null,
    val pairCheckProgress: String? = null,
    val market: MarketSnapshot? = null,
    val isLoadingMarket: Boolean = false,
    val pairs: List<OkxTicker> = emptyList(),
    val scan: ScanResult? = null,
    val isScanning: Boolean = false,
    val scanProgress: String? = null,
    val sessions: List<PaperSession> = emptyList(),
    val selectedSessionId: Long? = null,
    val priceAlerts: List<PriceAlert> = emptyList(),
    val analyzingSessionId: Long? = null,
    val analyses: Map<Long, String> = emptyMap(),
    val geminiApiKey: String = "",
    val userNotice: String? = null
) {
    val selectedSession: PaperSession?
        get() = sessions.firstOrNull { it.id == selectedSessionId } ?: sessions.firstOrNull()

    /** What to buy at the latest price. Null without market data, valid inputs or a positive Kelly fraction. */
    val tradePlan: TradePlan?
        get() {
            val price = market?.let { it.asks?.firstOrNull()?.price ?: it.reading.close } ?: return null
            val inputs = config.inputs ?: return null
            val kelly = backtest?.evaluation?.training?.kellyFraction ?: return null
            return PositionSizer.plan(inputs.capital, price, inputs.tpRatio, inputs.slRatio, inputs.costPerSide, kelly * config.kellyMultiplier)
        }
}

class SimulatorViewModel(application: Application) : AndroidViewModel(application) {
    private val stores = AppStores.get(application)
    private val secrets = SecretStore(application)
    private val repository = MarketRepository(NetworkClients.okxService)
    private val monitor = BackgroundMonitor(application)

    private val _uiState = MutableStateFlow(
        stores.config.load().let { SimulatorUiState(config = it.copy(alertsEnabled = it.alertsEnabled && AppNotifications.canNotify(application))) }
    )
    val uiState: StateFlow<SimulatorUiState> = _uiState.asStateFlow()

    private var candlesJob: Job? = null
    private var evaluateJob: Job? = null
    private var researchJob: Job? = null
    private var pairCheckJob: Job? = null
    private var marketJob: Job? = null
    private var scanJob: Job? = null

    init {
        viewModelScope.launch { _uiState.map { it.config }.distinctUntilChanged().collect(stores.config::save) }
        viewModelScope.launch {
            combine(stores.paper.sessions, stores.priceAlerts.alerts) { sessions, alerts -> sessions to alerts }
                .collect { (sessions, alerts) -> _uiState.update { it.copy(sessions = sessions, priceAlerts = alerts) } }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val key = secrets.geminiKey()
            _uiState.update { it.copy(geminiApiKey = key) }
            BackgroundMonitor.sync(application)
        }
        viewModelScope.launch { poll(SESSION_POLL_MS, "phiên mô phỏng", monitor::advanceSessions) }
        viewModelScope.launch { poll(PRICE_POLL_MS, "cảnh báo giá", monitor::checkPriceAlerts) }
        restoreLastBacktest()
    }

    /** Covers the time the app is alive; the background worker covers the rest. */
    private suspend fun poll(periodMillis: Long, subject: String, step: suspend () -> Unit) {
        var failing = false
        while (true) {
            try {
                step()
                failing = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Missed candles are read again on the next success, so an outage loses nothing. Say it once.
                if (!failing) notify("Chưa cập nhật được $subject, sẽ tự thử lại: ${e.reason()}")
                failing = true
            }
            delay(periodMillis)
        }
    }

    // region Settings

    /** Applies a settings change and refreshes whatever depends on it. */
    fun updateConfig(transform: (StrategyConfig) -> StrategyConfig) {
        val old = _uiState.value.config
        val new = transform(old)
        if (new == old) return
        _uiState.update { it.copy(config = new) }
        if (!new.givesSameBacktestAs(old)) clearResearch(keepExits = new == old.copy(tpPercent = new.tpPercent, slPercent = new.slPercent, kellyMultiplier = new.kellyMultiplier))
        if (!new.needsSameCandlesAs(old)) {
            candlesJob?.cancel()
            evaluateJob?.cancel()
            marketJob?.cancel()
            _uiState.update {
                it.copy(candles = emptyList(), backtest = null, market = null, isLoadingCandles = false, loadProgress = null, isLoadingMarket = false)
            }
        } else if (!new.givesSameBacktestAs(old) || new.kellyMultiplier != old.kellyMultiplier) {
            if (new.strategy != old.strategy || new.regimeFilter != old.regimeFilter) {
                marketJob?.cancel()
                _uiState.update { it.copy(market = null, isLoadingMarket = false) }
            }
            // The candles are still right, so the result can follow the input without a download.
            if (_uiState.value.candles.isNotEmpty()) evaluate(EVALUATE_DELAY_MS)
        }
        if (new.scanScope != old.scanScope || new.strategy != old.strategy || new.bar != old.bar || new.regimeFilter != old.regimeFilter) {
            scanJob?.cancel()
            _uiState.update { it.copy(scan = null, isScanning = false, scanProgress = null) }
        }
    }

    /** The exit grid does not depend on the chosen TP/SL, so it survives picking one of its rows. */
    private fun clearResearch(keepExits: Boolean) {
        pairCheckJob?.cancel()
        _uiState.update { it.copy(pairCheck = null, pairCheckProgress = null) }
        if (keepExits) return
        researchJob?.cancel()
        _uiState.update { it.copy(exitGrid = null, isTryingExits = false) }
    }

    fun toggleWatch(instId: String) = updateConfig {
        it.copy(watchlist = if (instId in it.watchlist) it.watchlist - instId else it.watchlist + instId)
    }

    fun saveGeminiKey(key: String) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { secrets.saveGeminiKey(key.trim()) }
            _uiState.update { it.copy(geminiApiKey = if (saved) key.trim() else it.geminiApiKey) }
            notify(if (saved) "Đã lưu khóa Gemini." else "Máy không cho lưu khóa an toàn nên khóa chưa được lưu.")
        }
    }

    fun notify(message: String) = _uiState.update { it.copy(userNotice = message) }

    fun clearNotice() = _uiState.update { it.copy(userNotice = null) }

    // endregion
    // region Backtest

    private fun restoreLastBacktest() {
        candlesJob = viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { stores.candles.read() } ?: return@launch
            val config = _uiState.value.config
            if (cached.instId != config.instId || cached.bar != config.bar || cached.historyLimit != config.historyLimit) return@launch
            _uiState.update { it.copy(candles = cached.candles) }
            evaluate()
        }
    }

    fun runBacktest() {
        if (_uiState.value.isLoadingCandles) return
        val config = _uiState.value.config
        if (config.inputs == null) {
            notify("Kiểm tra lại các ô nhập: vốn phải lớn hơn 0, TP và SL từ 0,01% đến 50%, tổng phí và trượt giá tối đa 5%.")
            return
        }
        candlesJob?.cancel()
        _uiState.update { it.copy(isLoadingCandles = true, loadProgress = null) }
        candlesJob = viewModelScope.launch {
            try {
                val candles = loadCandles(config)
                clearResearch(keepExits = false)
                _uiState.update { it.copy(candles = candles, isLoadingCandles = false, loadProgress = null) }
                evaluate()
                refreshMarket()
                withContext(Dispatchers.IO) {
                    try {
                        stores.candles.write(CachedCandles(config.instId, config.bar, config.historyLimit, candles))
                    } catch (_: IOException) {
                        // Only the shortcut for the next launch is lost.
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoadingCandles = false, loadProgress = null) }
                notify("Backtest thất bại: ${e.reason()}")
            }
        }
    }

    private suspend fun loadCandles(config: StrategyConfig): List<Candle> {
        val history = loadOkxCandleHistory(
            targetCount = config.historyLimit,
            fetchPage = { limit, after -> NetworkClients.okxService.getHistoryCandles(config.instId, config.bar, limit, after) },
            onProgress = { loaded, target, _ -> _uiState.update { it.copy(loadProgress = "$loaded/$target") } }
        )
        when (history.stopReason) {
            OkxHistoryStopReason.TARGET_REACHED, OkxHistoryStopReason.NO_MORE_DATA -> Unit
            OkxHistoryStopReason.CURSOR_STALLED -> error("OKX trả lịch sử không đầy đủ, hãy thử lại")
            OkxHistoryStopReason.PAGE_LIMIT_REACHED -> error("chỉ nhận được ${history.candles.size}/${config.historyLimit} nến, hãy giảm số nến")
        }
        val candles = KellyStrategy.normalizeCandles(history.candles)
        if (candles.size < MIN_BACKTEST_CANDLES) error("OKX chỉ có ${candles.size} nến cho cặp này, cần ít nhất $MIN_BACKTEST_CANDLES")
        return candles
    }

    /** Recomputes the result from the loaded candles. */
    private fun evaluate(delayMillis: Long = 0L) {
        evaluateJob?.cancel()
        evaluateJob = viewModelScope.launch {
            delay(delayMillis)
            val state = _uiState.value
            val inputs = state.config.inputs
            if (inputs == null || state.candles.isEmpty()) {
                _uiState.update { it.copy(backtest = null) }
                return@launch
            }
            try {
                val view = withContext(Dispatchers.Default) { backtestView(state.candles, state.config) }
                _uiState.update { it.copy(backtest = view) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(backtest = null) }
                notify("Backtest thất bại: ${e.reason()}")
            }
        }
    }

    fun tryExits() {
        val state = _uiState.value
        val inputs = state.config.inputs ?: return notify("Kiểm tra lại các ô nhập.")
        val interval = OkxIntervals.intervalMillis(state.config.bar) ?: return
        if (state.isTryingExits || state.candles.isEmpty()) return
        _uiState.update { it.copy(isTryingExits = true) }
        researchJob = viewModelScope.launch {
            try {
                val rows = withContext(Dispatchers.Default) {
                    ExitGrid.run(state.candles, interval, inputs.costPerSide, state.config.regimeFilter, state.config.strategy, state.config.exits) {
                        ensureActive()
                    }
                }
                _uiState.update { it.copy(exitGrid = rows, isTryingExits = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isTryingExits = false) }
                notify("Không thử được TP/SL: ${e.reason()}")
            }
        }
    }

    fun useExits(row: ExitGridRow) = updateConfig { it.copy(tpPercent = row.tpRatio.asPercentText(), slPercent = row.slRatio.asPercentText()) }

    fun checkOtherPairs() {
        val config = _uiState.value.config
        val inputs = config.inputs ?: return notify("Kiểm tra lại các ô nhập.")
        val interval = OkxIntervals.intervalMillis(config.bar) ?: return
        if (_uiState.value.pairCheckProgress != null) return
        _uiState.update { it.copy(pairCheckProgress = "") }
        pairCheckJob = viewModelScope.launch {
            try {
                val pairs = repository.pairs().map { it.instId }.filter { it != config.instId }.take(CHECKED_PAIRS)
                val failed = mutableListOf<String>()
                val rows = pairs.mapIndexedNotNull { index, instId ->
                    _uiState.update { it.copy(pairCheckProgress = "${index + 1}/${pairs.size}") }
                    delay(CHECK_PAUSE_MS)
                    try {
                        val candles = loadOkxCandleHistory(
                            minOf(config.historyLimit, CHECK_CANDLES),
                            { limit, after -> NetworkClients.okxService.getHistoryCandles(instId, config.bar, limit, after) }
                        ).candles
                        if (candles.size < MIN_BACKTEST_CANDLES) error("quá ít nến")
                        withContext(Dispatchers.Default) {
                            val trades = KellyStrategy.backtestDetailed(
                                candles, inputs.tpRatio, inputs.slRatio, interval, inputs.costPerSide, config.regimeFilter, config.strategy, config.exits
                            ).closedTrades
                            PairCheckRow(instId, KellyStrategy.computeMetrics(trades, inputs.tpRatio, inputs.slRatio, inputs.costPerSide))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed += instId
                        null
                    }
                }
                _uiState.update { it.copy(pairCheck = PairCheck(rows, failed), pairCheckProgress = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(pairCheckProgress = null) }
                notify("Không thử được cặp khác: ${e.reason()}")
            }
        }
    }

    fun refreshMarket() {
        marketJob?.cancel()
        val config = _uiState.value.config
        _uiState.update { it.copy(isLoadingMarket = true) }
        marketJob = viewModelScope.launch {
            try {
                val snapshot = repository.snapshot(config.instId, config.bar, config.regimeFilter, config.strategy)
                _uiState.update { it.copy(market = snapshot, isLoadingMarket = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(market = null, isLoadingMarket = false) }
                notify("Không tải được thị trường: ${e.reason()}")
            }
        }
    }

    fun loadPairs() {
        viewModelScope.launch {
            try {
                val pairs = repository.pairs()
                _uiState.update { it.copy(pairs = pairs) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notify("Không tải được danh sách cặp: ${e.reason()}")
            }
        }
    }

    fun scanMarket() {
        if (_uiState.value.isScanning) return
        val config = _uiState.value.config
        _uiState.update { it.copy(isScanning = true, scan = null, scanProgress = null) }
        scanJob = viewModelScope.launch {
            try {
                val result = repository.scan(config.bar, config.regimeFilter, config.strategy, config.scanScope) { done, total ->
                    _uiState.update { it.copy(scanProgress = "$done/$total") }
                }
                _uiState.update { it.copy(scan = result, isScanning = false, scanProgress = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isScanning = false, scanProgress = null) }
                notify("Quét thất bại: ${e.reason()}")
            }
        }
    }

    /** Opens a pair and backtests it straight away. */
    fun analyze(instId: String, bar: String? = null, strategy: EntryStrategy? = null) {
        updateConfig { it.copy(instId = instId, bar = bar ?: it.bar, strategy = strategy ?: it.strategy) }
        if (_uiState.value.candles.isEmpty()) runBacktest()
    }

    fun open(link: AppLink) {
        link.sessionId?.let(::selectSession)
        link.instId?.let { analyze(it, link.bar, link.strategy) }
    }

    // endregion
    // region Paper sessions

    fun startSession() {
        val state = _uiState.value
        val inputs = state.config.inputs ?: return notify("Kiểm tra lại các ô nhập trước khi chạy mô phỏng.")
        val backtest = state.backtest ?: return notify("Hãy chạy backtest trước.")
        val training = backtest.evaluation.training
        if (backtest.risk <= 0.0) return notify("Backtest không cho thấy lợi thế (Kelly = 0) nên không có số vốn nào để mô phỏng.")
        val session = PaperSession(
            id = System.currentTimeMillis(),
            instId = state.config.instId,
            bar = state.config.bar,
            tpRatio = inputs.tpRatio,
            slRatio = inputs.slRatio,
            costPerSide = inputs.costPerSide,
            regimeFilter = state.config.regimeFilter,
            positionShare = backtest.risk / training.averageLossRatio,
            tradeLimit = when (state.config.simMode) {
                SimMode.CONTINUOUS -> null
                SimMode.SINGLE -> 1
                SimMode.LIMITED -> state.config.maxTrades
            },
            startCapital = inputs.capital,
            backtestWinRate = training.winRate,
            backtestExpectancy = training.expectancy,
            strategy = state.config.strategy,
            exits = state.config.exits,
            maxLossRatio = state.config.maxLossPercent.takeIf { it > 0 }?.div(100.0)
        )
        changeStores {
            if (stores.paper.start(session)) {
                selectSession(session.id)
                "Đã bắt đầu mô phỏng ${session.instId} · ${session.bar}. Phiên chạy tiếp khi bạn đóng app."
            } else {
                "Đang chạy ${PaperSessionStore.MAX_RUNNING} phiên, hãy dừng bớt trước khi thêm."
            }
        }
    }

    fun selectSession(id: Long) = _uiState.update { it.copy(selectedSessionId = id) }

    /** Puts a session's rules back into the analysis form. Fees stay as they are now. */
    fun reuseSettings(session: PaperSession) {
        updateConfig {
            it.copy(
                instId = session.instId, bar = session.bar, strategy = session.strategy, regimeFilter = session.regimeFilter,
                trailingStop = session.exits.trailingStop, maxHoldBars = session.exits.maxBars ?: 0,
                tpPercent = session.tpRatio.asPercentText(), slPercent = session.slRatio.asPercentText()
            )
        }
        if (_uiState.value.candles.isEmpty()) runBacktest()
    }

    fun saveNote(id: Long, note: String) = changeStores {
        stores.paper.annotate(id, note.trim().take(MAX_NOTE_LENGTH))
        "Đã lưu ghi chú."
    }

    fun stopSession(id: Long) = changeStores {
        stores.paper.update(id) { it.copy(end = PaperEnd.STOPPED) }
        "Đã dừng phiên mô phỏng."
    }

    fun deleteSession(id: Long) = changeStores {
        stores.paper.delete(id)
        "Đã xóa phiên."
    }

    /** Runs a stored change off the main thread, then updates what is shown or scheduled outside the app. */
    private fun changeStores(change: () -> String) {
        viewModelScope.launch(Dispatchers.IO) {
            val notice = try {
                change()
            } catch (e: IOException) {
                "Không lưu được: ${e.reason()}"
            }
            BackgroundMonitor.sync(getApplication())
            PaperWidget.refresh(getApplication())
            notify(notice)
        }
    }

    fun shareCsv(session: PaperSession) = share("text/csv") { Sharing.writeCsv(getApplication(), session) }

    fun shareImage(session: PaperSession, image: Bitmap) = share("image/png") { Sharing.writeImage(getApplication(), session, image) }

    fun shareBackup() = share("application/json") {
        Sharing.writeBackup(getApplication(), Backup(_uiState.value.config, stores.paper.sessions.value, stores.priceAlerts.alerts.value))
    }

    /** Adds what the file holds to what is here, and takes over its settings. */
    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            val backup = try {
                withContext(Dispatchers.IO) {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readAtMost(MAX_BACKUP_BYTES) }
                    Backup.parse(bytes?.decodeToString() ?: throw IOException("không mở được file"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalArgumentException) {
                return@launch notify("File này không phải bản sao lưu của app.")
            } catch (e: Exception) {
                return@launch notify("Không đọc được file: ${e.reason()}")
            }
            val canNotify = AppNotifications.canNotify(getApplication())
            // Saving and loading replaces values this version does not offer.
            stores.config.save(
                backup.config.copy(
                    onboarded = true,
                    alertsEnabled = backup.config.alertsEnabled && canNotify,
                    weeklyReport = backup.config.weeklyReport && canNotify
                )
            )
            updateConfig { stores.config.load() }
            changeStores {
                val added = stores.paper.restore(backup.sessions)
                stores.priceAlerts.restore(backup.priceAlerts)
                "Đã khôi phục thông số và $added phiên mô phỏng."
            }
        }
    }

    /** The screen opens the share sheet, because that needs an activity. */
    data class ShareRequest(val file: File, val mimeType: String)

    private val _shareRequest = MutableStateFlow<ShareRequest?>(null)
    val shareRequest: StateFlow<ShareRequest?> = _shareRequest.asStateFlow()

    fun shareHandled() {
        _shareRequest.value = null
    }

    private fun share(mimeType: String, write: () -> File) {
        viewModelScope.launch {
            try {
                _shareRequest.value = ShareRequest(withContext(Dispatchers.IO) { write() }, mimeType)
            } catch (e: IOException) {
                notify("Không tạo được file: ${e.reason()}")
            }
        }
    }

    // endregion
    // region Alerts

    /** Call with true only after the notification permission has been requested. */
    fun setAlertsEnabled(enabled: Boolean) = setNotifying(enabled) { it.copy(alertsEnabled = enabled) }

    fun setWeeklyReport(enabled: Boolean) {
        if (enabled) stores.config.lastReportAt = System.currentTimeMillis()
        setNotifying(enabled) { it.copy(weeklyReport = enabled) }
    }

    private fun setNotifying(enabled: Boolean, transform: (StrategyConfig) -> StrategyConfig) {
        if (enabled && !AppNotifications.canNotify(getApplication())) return notify(BLOCKED_NOTICE)
        updateConfig(transform)
        // The worker may start immediately and reads this setting from storage.
        stores.config.save(_uiState.value.config)
        BackgroundMonitor.sync(getApplication())
    }

    fun addPriceAlert(instId: String, priceText: String, repeats: Boolean) {
        val target = priceText.number()?.takeIf { it > 0.0 } ?: return notify("Mức giá không hợp lệ.")
        val now = _uiState.value.pairs.firstOrNull { it.instId == instId }?.last?.toDoubleOrNull()
            ?: return notify("Chưa có giá hiện tại của $instId, hãy thử lại.")
        if (target == now) return notify("Mức giá đang bằng giá hiện tại.")
        changeStores {
            val added = stores.priceAlerts.add(PriceAlert(System.currentTimeMillis(), instId, target, above = target > now, repeats = repeats))
            when {
                !added -> "Tối đa ${PriceAlertStore.MAX_ALERTS} cảnh báo giá, hãy xóa bớt."
                AppNotifications.canNotify(getApplication()) -> "Đã đặt cảnh báo giá $instId."
                else -> BLOCKED_NOTICE
            }
        }
    }

    fun deletePriceAlert(id: Long) = changeStores {
        stores.priceAlerts.delete(id)
        "Đã xóa cảnh báo giá."
    }

    // endregion

    fun analyzeWithGemini(session: PaperSession) {
        val state = _uiState.value
        if (state.analyzingSessionId != null) return
        _uiState.update { it.copy(analyzingSessionId = session.id) }
        viewModelScope.launch {
            try {
                val request = GeminiRequest(listOf(GeminiContent(listOf(GeminiPart(geminiPrompt(session))))))
                val text = NetworkClients.geminiService.generateContent(apiKey = state.geminiApiKey, request = request)
                    .candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: error("Gemini không trả lời")
                _uiState.update { it.copy(analyses = it.analyses + (session.id to text)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notify("Lỗi khi gọi Gemini: ${e.reason()}")
            } finally {
                _uiState.update { it.copy(analyzingSessionId = null) }
            }
        }
    }

    private companion object {
        const val BLOCKED_NOTICE = "Android đang chặn thông báo của ứng dụng. Hãy bật trong Cài đặt hệ thống."
    }
}

/** Settings must be valid. Shared by the app and its tests. */
internal fun backtestView(candles: List<Candle>, config: StrategyConfig): BacktestView {
    val inputs = config.inputs ?: error("Thông số không hợp lệ")
    val interval = OkxIntervals.intervalMillis(config.bar) ?: error("Khung nến không hợp lệ")
    val evaluation = StrategyEvaluator.evaluate(
        candles, inputs.tpRatio, inputs.slRatio, interval, inputs.costPerSide, config.regimeFilter, config.strategy, config.exits
    )
    val training = evaluation.training
    val lossRatio = training.averageLossRatio
    val wanted = training.kellyFraction * config.kellyMultiplier
    val risk = PositionSizer.affordableRisk(wanted, lossRatio)
    val report = if (risk > 0.0) PerformanceReport.of(evaluation.validationTrades, risk, lossRatio) else null
    return BacktestView(
        evaluation = evaluation,
        comparison = StrategyEvaluator.compare(candles, inputs.tpRatio, inputs.slRatio, interval, inputs.costPerSide, config.regimeFilter, config.exits),
        monteCarlo = if (risk > 0.0) MonteCarlo.simulate(evaluation.closedTrades, risk, lossRatio) else null,
        report = report,
        verdict = Verdict.of(evaluation, report?.totalReturn),
        risk = risk,
        impliedLeverage = if (lossRatio > 0.0) wanted / lossRatio else null
    )
}

/** 0.015 becomes "1.5", the form the input fields use. */
internal fun Double.asPercentText(): String =
    BigDecimal(this * 100).round(MathContext(6)).stripTrailingZeros().toPlainString()

private fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return out.toByteArray()
        out.write(buffer, 0, count)
        if (out.size() > limit) throw IOException("file quá lớn")
    }
}

private fun Exception.reason(): String = when (this) {
    is java.net.UnknownHostException -> "không có mạng"
    is java.net.SocketTimeoutException -> "mạng quá chậm"
    is retrofit2.HttpException -> "máy chủ báo lỗi ${code()}"
    else -> localizedMessage ?: "lỗi không rõ"
}
