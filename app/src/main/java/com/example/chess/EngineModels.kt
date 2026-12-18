package com.example.chess

import com.kalab.chess.enginesupport.ChessEngine
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

data class ChessEngineInfo(
    val id: String,
    val name: String,
    val author: String,
    val packageName: String? = null,
    val executablePath: String? = null,
    val builtIn: Boolean = false,
    val version: String = "",
    val authority: String? = null,
    val fileName: String? = null,
    val versionCode: Int = 0,
    val targetAbi: String? = null,
    val licenseCheckActivity: String? = null,
    val nativeExecutable: Boolean = false,
    val oexEngine: ChessEngine? = null
)

data class EngineOptions(
    val skillLevel: Int = 12, // 1..20
    val searchDepth: Int = 0, // 0 = Auto (by think time), 1..24 = explicit depth cap
    val moveTimeMs: Int = 650, // 150..5000
    val threads: Int = 2, // 1..4
    val hashMb: Int = 32 // 8..256
)

data class EngineEvaluation(
    val depth: Int = 0,
    val scoreCp: Int? = 0, // Always normalized to White's perspective
    val mateIn: Int? = null, // Positive = White mates in N, Negative = Black mates in N
    val nodes: Long = 0L,
    val nps: Long = 0L,
    val pvUci: List<String> = emptyList(),
    val bestMoveUci: String? = null,
    val engineName: String = "Staunton Engine"
) {
    fun formatScore(): String {
        if (mateIn != null) {
            if (mateIn == 0) return if ((scoreCp ?: 0) >= 0) "1-0" else "0-1"
            val sign = if (mateIn > 0) "+" else "-"
            return "${sign}M${abs(mateIn)}"
        }
        val cp = scoreCp ?: 0
        if (abs(cp) < 5) return "0.0"
        val pawns = cp / 100.0
        val sign = if (cp > 0) "+" else ""
        return String.format(Locale.US, "%s%.1f", sign, pawns)
    }

    fun effectiveCp(): Int {
        if (mateIn != null) {
            val whiteWins = if (mateIn == 0) (scoreCp ?: 0) >= 0 else mateIn > 0
            return if (whiteWins) 2000 else -2000
        }
        return (scoreCp ?: 0).coerceIn(-2000, 2000)
    }

    /**
     * Smooth 0.04..0.96 fill ratio for White on the evaluation gauge (1.0/0.0 on checkmate).
     */
    fun whiteGaugeFraction(): Float {
        if (mateIn != null) {
            if (mateIn == 0) return if ((scoreCp ?: 0) >= 0) 1.0f else 0.0f
            return if (mateIn > 0) 0.96f else 0.04f
        }
        val cp = (scoreCp ?: 0).coerceIn(-1500, 1500)
        val winProb = 1.0 / (1.0 + 10.0.pow(-cp / 400.0))
        return winProb.toFloat().coerceIn(0.05f, 0.95f)
    }
}

fun classifyMove(
    cpBeforeWhite: Int,
    cpAfterWhite: Int,
    byWhite: Boolean,
    inOpeningBook: Boolean,
    playedUci: String,
    bestUci: String?
): MoveClassification {
    if (inOpeningBook) return MoveClassification.BOOK
    if (bestUci != null && playedUci.equals(bestUci, ignoreCase = true)) return MoveClassification.BEST
    val loss = if (byWhite) (cpBeforeWhite - cpAfterWhite) else (cpAfterWhite - cpBeforeWhite)
    return when {
        loss <= 25 -> MoveClassification.BEST
        loss <= 65 -> MoveClassification.GOOD
        loss <= 130 -> MoveClassification.INACCURACY
        loss <= 260 -> MoveClassification.MISTAKE
        else -> MoveClassification.BLUNDER
    }
}

fun computeAccuracyPercent(lossesCp: List<Int>): Double {
    if (lossesCp.isEmpty()) return 100.0
    val avgLoss = lossesCp.map { it.coerceAtLeast(0).coerceAtMost(600) }.average()
    val raw = 103.1668 * kotlin.math.exp(-0.004354 * avgLoss) - 3.1669
    return raw.coerceIn(0.0, 100.0)
}
