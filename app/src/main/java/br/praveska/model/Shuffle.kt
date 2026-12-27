package br.praveska.model

import kotlin.random.Random

/**
 * Versões embaralhadas (tipos A/B/C/D).
 *
 * Decisões documentadas:
 * - Semente determinística derivada do id da avaliação + letra da versão:
 *   gerar de novo a mesma versão produz exatamente a mesma prova e o mesmo
 *   gabarito, em qualquer aparelho.
 * - Questões objetivas (múltipla escolha e V/F) são embaralhadas entre si;
 *   as alternativas de cada questão e os itens de cada V/F também.
 * - Discursivas mantêm a ordem relativa e vão depois das objetivas;
 *   a redação é sempre a última parte.
 * - A versão "Original" (sem embaralhar) existe para conferência do
 *   professor; as versões impressas para alunos são A, B, C e D.
 */

data class ShuffledQuestion(
    val question: Question,
    /** Alternativas na ordem impressa (múltipla escolha). */
    val alternatives: List<Alternative> = question.alternatives,
    /** Itens na ordem impressa (verdadeiro/falso). */
    val tfItems: List<TfItem> = question.tfItems,
) {
    /** Letras (A, B, C...) das alternativas corretas na ordem impressa. */
    fun correctLetters(): List<String> =
        alternatives.mapIndexedNotNull { i, alt ->
            if (alt.correct) ('A' + i).toString() else null
        }

    /** Gabarito textual da questão nesta versão. */
    fun answerKeyText(): String = when (question.type) {
        QuestionType.MULTIPLE_CHOICE ->
            correctLetters().joinToString(", ").ifEmpty { "—" }
        QuestionType.TRUE_FALSE -> tfItems.joinToString(" ") { item ->
            if (item.answer) question.tfTrueLabel else question.tfFalseLabel
        }
        QuestionType.DISCURSIVE -> "discursiva"
    }
}

data class ShuffledExam(
    /** "A", "B", "C", "D" ou "Original". */
    val version: String,
    val questions: List<ShuffledQuestion>,
) {
    /** Gabarito completo: número da questão (1-based) -> resposta. */
    fun answerKey(): List<Pair<Int, String>> =
        questions.mapIndexed { i, sq -> (i + 1) to sq.answerKeyText() }
}

object VersionGenerator {

    val VERSIONS = listOf("A", "B", "C", "D")
    const val ORIGINAL = "Original"

    /** Semente estável entre execuções e aparelhos (FNV-1a 64 bits). */
    fun seedFor(assessmentId: String, version: String): Long {
        var hash = -3750763034362895579L // offset basis FNV-1a 64
        val text = "$assessmentId|$version|praveska-v1"
        for (c in text) {
            hash = hash xor c.code.toLong()
            hash *= 1099511628211L // primo FNV
        }
        return hash
    }

    fun generate(assessment: Assessment, version: String): ShuffledExam {
        if (version == ORIGINAL) {
            return ShuffledExam(
                version,
                assessment.questions.map { ShuffledQuestion(it) },
            )
        }
        val rng = Random(seedFor(assessment.id, version))
        val objective = assessment.questions
            .filter { it.type != QuestionType.DISCURSIVE }
            .shuffled(rng)
        val discursive = assessment.questions
            .filter { it.type == QuestionType.DISCURSIVE }
        val ordered = (objective + discursive).map { q ->
            ShuffledQuestion(
                question = q,
                alternatives = if (q.type == QuestionType.MULTIPLE_CHOICE)
                    q.alternatives.shuffled(rng) else q.alternatives,
                tfItems = if (q.type == QuestionType.TRUE_FALSE)
                    q.tfItems.shuffled(rng) else q.tfItems,
            )
        }
        return ShuffledExam(version, ordered)
    }
}
