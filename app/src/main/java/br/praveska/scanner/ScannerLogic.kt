package br.praveska.scanner

import kotlin.math.hypot

/**
 * Lógica pura do scanner (testável na JVM): estabilidade do enquadramento
 * para a captura automática e o cartão editável da tela de revisão.
 * A fase 3 reaproveita isto com cartões gerados por avaliação.
 */

/**
 * Decide a captura automática: os marcadores precisam estar detectados e
 * praticamente parados (deslocamento médio abaixo de [maxMoveFraction] da
 * largura do quadro) por [requiredStableMs] contínuos. Qualquer perda de
 * detecção ou movimento maior zera o relógio.
 */
class StabilityTracker(
    private val requiredStableMs: Long = 700,
    private val maxMoveFraction: Double = 0.012,
) {
    private var lastCenters: List<DoubleArray>? = null
    private var stableSinceMs: Long = -1

    /** [centers] normalizados 0..1; devolve true quando deve capturar. */
    fun onFrame(centers: List<DoubleArray>?, nowMs: Long): Boolean {
        if (centers.isNullOrEmpty() || centers.size != 4) {
            reset()
            return false
        }
        val last = lastCenters
        lastCenters = centers.map { it.copyOf() }
        if (last == null) {
            stableSinceMs = nowMs
            return false
        }
        val move = centers.indices.map { i ->
            hypot(centers[i][0] - last[i][0], centers[i][1] - last[i][1])
        }.average()
        if (move > maxMoveFraction) {
            stableSinceMs = nowMs
            return false
        }
        return nowMs - stableSinceMs >= requiredStableMs
    }

    fun reset() {
        lastCenters = null
        stableSinceMs = -1
    }
}

/** Respostas editáveis de um cartão lido (correção manual por toque). */
class EditableCard(val reading: CardReading) {
    var version: Int = reading.version.answer
    val code: IntArray = IntArray(4) { reading.code[it].answer }
    val mc: IntArray = IntArray(20) { reading.mc[it].answer }
    val vf: IntArray = IntArray(10) { reading.vf[it].answer }

    fun mcCorrect(): Int = (0 until 20).count { mc[it] == Geometry.GABARITO_MC[it] }
    fun vfCorrect(): Int = (0 until 10).count { vf[it] == Geometry.GABARITO_VF[it] }
    fun codeString(): String =
        code.joinToString("") { if (it in 0..9) it.toString() else "?" }
    fun versionString(): String =
        if (version in 0..3) Geometry.VERSION_LABELS[version] else "?"

    companion object {
        /** Alterna entre em branco (-1) e as opções 0..options-1. */
        fun cycle(current: Int, options: Int): Int =
            if (current + 1 >= options) -1 else current + 1
    }
}
