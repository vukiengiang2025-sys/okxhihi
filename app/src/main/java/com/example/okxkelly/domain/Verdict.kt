package com.example.okxkelly.domain

import kotlin.math.sqrt

enum class VerdictLevel { TRY_ON_PAPER, INCONCLUSIVE, AVOID }

data class Verdict(val level: VerdictLevel, val title: String, val reason: String) {
    companion object {
        const val MIN_TRADES = 30
        const val MIN_VALIDATION_TRADES = 10
        private const val ONE_SIDED_95 = 1.645

        /** The best outcome is only a reason to keep testing: a backtest never justifies real money by itself. */
        fun of(evaluation: StrategyEvaluation, validationReturn: Double?): Verdict {
            val ratios = evaluation.closedTrades.mapNotNull { it.profitRatio }
            val training = evaluation.training
            val validation = evaluation.validation
            return when {
                ratios.size < MIN_TRADES || validation.totalTrades < MIN_VALIDATION_TRADES -> inconclusive(
                    "Mới có ${ratios.size} lệnh, trong đó ${validation.totalTrades} lệnh kiểm chứng. Cần ít nhất $MIN_TRADES và $MIN_VALIDATION_TRADES. Hãy tăng số nến."
                )
                training.expectancy <= 0.0 -> avoid("Chiến lược lỗ sau phí trên 70% dữ liệu đầu.")
                validation.expectancy <= 0.0 -> avoid("Có lãi ở 70% đầu nhưng lỗ ở 30% sau, nên lợi thế có thể chỉ là may rủi.")
                !isClearlyPositive(ratios) -> inconclusive("Có lãi ở cả hai phần, nhưng mức lãi còn nhỏ so với dao động nên chưa loại trừ được may rủi.")
                else -> Verdict(
                    VerdictLevel.TRY_ON_PAPER,
                    "Đáng chạy mô phỏng",
                    "Có lãi sau phí ở cả hai phần dữ liệu." +
                        if (validationReturn != null && validationReturn < evaluation.validationBuyAndHold) " Tuy vậy, 30% sau vẫn kém mua và giữ." else ""
                )
            }
        }

        private fun avoid(reason: String) = Verdict(VerdictLevel.AVOID, "Đừng vào lệnh", reason)

        private fun inconclusive(reason: String) = Verdict(VerdictLevel.INCONCLUSIVE, "Chưa đủ dữ liệu để kết luận", reason)

        private fun isClearlyPositive(ratios: List<Double>): Boolean {
            val mean = ratios.average()
            val deviation = sqrt(ratios.sumOf { (it - mean) * (it - mean) } / (ratios.size - 1))
            return mean > ONE_SIDED_95 * deviation / sqrt(ratios.size.toDouble())
        }
    }
}
