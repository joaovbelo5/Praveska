package br.praveska.model

/**
 * Lógica pura da Correção redesenhada (fase R3): dúvidas da revisão,
 * herói da tela inicial, frações das barras do relatório, resumo do
 * lote e ordenações de apresentação.
 *
 * Nada aqui lê cartão, calcula nota nem grava dado: é só derivação
 * sobre o modelo existente, para a interface programar contra regras
 * testáveis sem Android/Compose. As regras de nota continuam em
 * [Grading] e a leitura em `scanner/Omr.kt`, intocadas.
 */

// ------------------------------------------------------------------ dúvidas

/** Status de leitura que pedem conferência humana na revisão. */
val DOUBTFUL_STATUSES: Set<String> = setOf("BLANK", "DOUBLE", "DOUBTFUL")

/** Resumo das respostas para conferir numa leitura. */
data class DoubtSummary(
    /** Índices (0-based, na ordem das linhas) das respostas duvidosas. */
    val indices: List<Int>,
    val blank: Int,
    val double: Int,
    val doubtful: Int,
) {
    val total: Int get() = indices.size
    val isEmpty: Boolean get() = indices.isEmpty()

    /** "3 respostas para conferir" / "1 resposta para conferir". */
    fun headline(): String = when (total) {
        0 -> "Nenhuma resposta para conferir"
        1 -> "1 resposta para conferir"
        else -> "$total respostas para conferir"
    }
}

/**
 * Agrupa as dúvidas de uma leitura: linhas em branco (BLANK), com
 * dupla marcação (DOUBLE) ou duvidosas (DOUBTFUL), na ordem em que
 * aparecem no cartão. Qualquer outro status (OK e desconhecidos) não
 * é dúvida.
 */
fun doubtSummary(answers: List<RowAnswer>): DoubtSummary {
    val indices = ArrayList<Int>()
    var blank = 0
    var double = 0
    var doubtful = 0
    answers.forEachIndexed { index, answer ->
        when (answer.status) {
            "BLANK" -> { indices.add(index); blank++ }
            "DOUBLE" -> { indices.add(index); double++ }
            "DOUBTFUL" -> { indices.add(index); doubtful++ }
        }
    }
    return DoubtSummary(indices, blank, double, doubtful)
}

/** Rótulo curto pt-BR de um status de leitura, ou "" quando é OK. */
fun readingStatusLabel(status: String): String = when (status) {
    "BLANK" -> "em branco"
    "DOUBLE" -> "dupla"
    "DOUBTFUL" -> "duvidosa"
    else -> ""
}

// ------------------------------------------------------- herói da Correção

/** Referência leve a uma avaliação, para o herói ser testável sem montar a prova. */
data class CorrectionAssessmentRef(
    val id: String,
    val updatedAt: Long = 0L,
)

/** Referência leve a uma correção salva. */
data class CorrectionResultRef(
    val id: String,
    val assessmentId: String,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

enum class CorrectionHeroKind {
    /** Nenhuma avaliação cadastrada: nada para mostrar como herói. */
    NONE,

    /** Avaliação ainda sem correções: o próximo trabalho é escanear. */
    NEXT_TO_CORRECT,

    /** Já há correções: a mais recente é o herói. */
    LAST_CORRECTION,
}

data class CorrectionHero(
    val kind: CorrectionHeroKind,
    /** Avaliação do herói (a próxima a corrigir ou a da última correção). */
    val assessmentId: String? = null,
    /** Correção do herói, quando [kind] é [CorrectionHeroKind.LAST_CORRECTION]. */
    val resultId: String? = null,
    /** Correções já salvas da avaliação do herói. */
    val assessmentResultCount: Int = 0,
    /** Total de correções salvas, de todas as avaliações. */
    val totalResultCount: Int = 0,
)

/**
 * Herói da tela de Correção, nesta ordem:
 * 1. sem avaliações -> [CorrectionHeroKind.NONE];
 * 2. a avaliação selecionada ainda não tem nenhuma correção -> ela é
 *    a próxima a corrigir (o trabalho que a pessoa veio fazer);
 * 3. havendo correções salvas, a mais recente (maior `updatedAt`,
 *    desempate por `createdAt` e depois pela ordem da lista) é o
 *    herói, mesmo que seja de outra avaliação;
 * 4. sem seleção e sem correções -> a avaliação com menos correções
 *    (todas zero; desempate pela mais recentemente editada e depois
 *    pela ordem da lista) é a próxima a corrigir.
 */
fun correctionHero(
    assessments: List<CorrectionAssessmentRef>,
    results: List<CorrectionResultRef>,
    selectedAssessmentId: String?,
): CorrectionHero {
    if (assessments.isEmpty()) {
        return CorrectionHero(
            kind = CorrectionHeroKind.NONE,
            totalResultCount = results.size,
        )
    }
    val counts = results.groupingBy { it.assessmentId }.eachCount()
    val selected = assessments.firstOrNull { it.id == selectedAssessmentId }
    if (selected != null && (counts[selected.id] ?: 0) == 0) {
        return CorrectionHero(
            kind = CorrectionHeroKind.NEXT_TO_CORRECT,
            assessmentId = selected.id,
            assessmentResultCount = 0,
            totalResultCount = results.size,
        )
    }
    val last = results.withIndex().maxWithOrNull(
        compareBy<IndexedValue<CorrectionResultRef>> { it.value.updatedAt }
            .thenBy { it.value.createdAt }
            .thenBy { it.index },
    )?.value
    if (last != null) {
        return CorrectionHero(
            kind = CorrectionHeroKind.LAST_CORRECTION,
            assessmentId = last.assessmentId,
            resultId = last.id,
            assessmentResultCount = counts[last.assessmentId] ?: 0,
            totalResultCount = results.size,
        )
    }
    val next = assessments.withIndex().minWithOrNull(
        compareBy<IndexedValue<CorrectionAssessmentRef>> {
            counts[it.value.id] ?: 0
        }.thenByDescending { it.value.updatedAt }
            .thenBy { it.index },
    )?.value ?: assessments.first()
    return CorrectionHero(
        kind = CorrectionHeroKind.NEXT_TO_CORRECT,
        assessmentId = next.id,
        assessmentResultCount = counts[next.id] ?: 0,
        totalResultCount = results.size,
    )
}

// ------------------------------------------------------------ barras/relatório

/**
 * Fração 0..1 de uma barra simples: [value] em relação a [max],
 * limitada ao intervalo. Máximo zero/negativo, valor negativo, NaN ou
 * infinito viram 0 — barra vazia, nunca desenho quebrado.
 */
fun barFraction(value: Double, max: Double): Double {
    if (value.isNaN() || value.isInfinite() || max.isNaN() || max.isInfinite()) {
        return 0.0
    }
    if (max <= 0.0 || value <= 0.0) return 0.0
    return (value / max).coerceIn(0.0, 1.0)
}

/**
 * Frações das barras da distribuição de notas: cada faixa em relação
 * à faixa mais cheia (a maior barra ocupa a largura toda). Todas as
 * faixas vazias -> todas as frações zero.
 */
fun distributionFractions(distribution: List<Pair<String, Int>>): List<Double> {
    val max = distribution.maxOfOrNull { it.second } ?: 0
    return distribution.map { barFraction(it.second.toDouble(), max.toDouble()) }
}

/** Fração 0..1 da barra de aproveitamento de uma questão. */
fun accuracyFraction(avgFraction: Double): Double = barFraction(avgFraction, 1.0)

/**
 * Distratores mais marcadas de uma questão: só as com marcação,
 * da mais marcada para a menos (empate mantém a ordem original das
 * alternativas), no máximo [limit].
 */
fun topDistractors(
    distractors: List<Pair<String, Int>>,
    limit: Int = 3,
): List<Pair<String, Int>> {
    if (limit <= 0) return emptyList()
    return distractors.withIndex()
        .filter { it.value.second > 0 }
        .sortedWith(
            compareByDescending<IndexedValue<Pair<String, Int>>> { it.value.second }
                .thenBy { it.index },
        )
        .take(limit)
        .map { it.value }
}

/**
 * Alunos do relatório/lista de resultados em ordem de apresentação:
 * nome (sem diferenciar caixa; sem nome vai para o fim), depois
 * código e id, para a ordem ser estável entre aberturas da tela.
 */
fun sortedStudentResults(results: List<CorrectionResult>): List<CorrectionResult> =
    results.sortedWith(
        compareBy<CorrectionResult> { it.studentName.isBlank() }
            .thenBy { it.studentName.lowercase() }
            .thenBy { it.studentCode.lowercase() }
            .thenBy { it.id },
    )

/** Partes do cartão que ainda faltam escanear (1-based, em ordem). */
fun missingParts(result: CorrectionResult): List<Int> =
    (1..result.totalParts).filter { it !in result.scannedParts }

// --------------------------------------------------------------------- lote

/** Resumo do lote encerrado, para o cartão dispensável da tela inicial. */
data class BatchSummary(
    val count: Int,
    val title: String,
    val message: String,
)

/**
 * Resumo ao voltar do scanner para a tela inicial: `null` quando nada
 * foi corrigido no lote (não há o que resumir).
 */
fun batchSummary(count: Int): BatchSummary? {
    if (count <= 0) return null
    return BatchSummary(
        count = count,
        title = if (count == 1) {
            "Lote encerrado: 1 cartão corrigido"
        } else {
            "Lote encerrado: $count cartões corrigidos"
        },
        message = "As notas já estão salvas nos resultados da avaliação. " +
            "Confira o relatório ou escaneie outro lote quando quiser.",
    )
}

/**
 * Rótulo da fila de cartões da mesma foto: "Cartão 1 de 2 na foto".
 * `null` quando a foto tinha um cartão só (não há fila para anunciar).
 * Posição fora do intervalo é limitada ao intervalo válido.
 */
fun cardQueueLabel(position: Int, total: Int): String? {
    if (total <= 1) return null
    return "Cartão ${position.coerceIn(1, total)} de $total na foto"
}
