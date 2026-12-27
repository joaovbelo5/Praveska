package br.praveska

import br.praveska.model.CorrectionAssessmentRef
import br.praveska.model.CorrectionHeroKind
import br.praveska.model.CorrectionResult
import br.praveska.model.CorrectionResultRef
import br.praveska.model.RowAnswer
import br.praveska.model.accuracyFraction
import br.praveska.model.barFraction
import br.praveska.model.batchSummary
import br.praveska.model.cardQueueLabel
import br.praveska.model.correctionHero
import br.praveska.model.distributionFractions
import br.praveska.model.doubtSummary
import br.praveska.model.missingParts
import br.praveska.model.readingStatusLabel
import br.praveska.model.sortedStudentResults
import br.praveska.model.topDistractors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testes da R3 (correção): dúvidas, herói, barras, lote e ordenações. */
class PhaseR3Test {

    private fun answer(status: String) =
        RowAnswer(questionId = "q", status = status)

    // ---------------------------------------------------------------- dúvidas

    @Test
    fun duvidasVaziasQuandoTudoOk() {
        val summary = doubtSummary(listOf(answer("OK"), answer("OK")))
        assertTrue(summary.isEmpty)
        assertEquals(0, summary.total)
        assertEquals(emptyList<Int>(), summary.indices)
        assertEquals("Nenhuma resposta para conferir", summary.headline())
        assertTrue(doubtSummary(emptyList()).isEmpty)
    }

    @Test
    fun duvidasTodasQuandoNadaOk() {
        val summary = doubtSummary(
            listOf(answer("BLANK"), answer("DOUBLE"), answer("DOUBTFUL")),
        )
        assertEquals(listOf(0, 1, 2), summary.indices)
        assertEquals(1, summary.blank)
        assertEquals(1, summary.double)
        assertEquals(1, summary.doubtful)
        assertEquals("3 respostas para conferir", summary.headline())
    }

    @Test
    fun duvidasMisturadasMantemOrdemEContagens() {
        val summary = doubtSummary(
            listOf(
                answer("OK"), answer("DOUBTFUL"), answer("OK"),
                answer("BLANK"), answer("BLANK"), answer("DOUBLE"),
                answer("DESCONHECIDO"),
            ),
        )
        assertEquals(listOf(1, 3, 4, 5), summary.indices)
        assertEquals(2, summary.blank)
        assertEquals(1, summary.double)
        assertEquals(1, summary.doubtful)
        assertEquals(4, summary.total)
    }

    @Test
    fun duvidaUnicaNoSingularERotulos() {
        val summary = doubtSummary(listOf(answer("OK"), answer("DOUBLE")))
        assertEquals("1 resposta para conferir", summary.headline())
        assertEquals("em branco", readingStatusLabel("BLANK"))
        assertEquals("dupla", readingStatusLabel("DOUBLE"))
        assertEquals("duvidosa", readingStatusLabel("DOUBTFUL"))
        assertEquals("", readingStatusLabel("OK"))
    }

    // ------------------------------------------------------------------ herói

    private fun assessment(id: String, updatedAt: Long = 0L) =
        CorrectionAssessmentRef(id = id, updatedAt = updatedAt)

    private fun result(
        id: String,
        assessmentId: String,
        createdAt: Long = 0L,
        updatedAt: Long = 0L,
    ) = CorrectionResultRef(
        id = id,
        assessmentId = assessmentId,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    @Test
    fun heroiSemAvaliacoesENone() {
        val hero = correctionHero(emptyList(), emptyList(), null)
        assertEquals(CorrectionHeroKind.NONE, hero.kind)
        assertNull(hero.assessmentId)
        assertNull(hero.resultId)
    }

    @Test
    fun heroiSelecionadaSemResultadosEProxima() {
        val hero = correctionHero(
            assessments = listOf(assessment("a"), assessment("b")),
            results = listOf(result("r1", "b", updatedAt = 10L)),
            selectedAssessmentId = "a",
        )
        assertEquals(CorrectionHeroKind.NEXT_TO_CORRECT, hero.kind)
        assertEquals("a", hero.assessmentId)
        assertEquals(0, hero.assessmentResultCount)
        assertEquals(1, hero.totalResultCount)
    }

    @Test
    fun heroiUltimaCorrecaoMaisRecente() {
        val hero = correctionHero(
            assessments = listOf(assessment("a"), assessment("b")),
            results = listOf(
                result("r1", "a", createdAt = 100L, updatedAt = 100L),
                result("r2", "b", createdAt = 50L, updatedAt = 200L),
                result("r3", "a", createdAt = 300L, updatedAt = 150L),
            ),
            selectedAssessmentId = "a",
        )
        assertEquals(CorrectionHeroKind.LAST_CORRECTION, hero.kind)
        assertEquals("r2", hero.resultId)
        assertEquals("b", hero.assessmentId)
        assertEquals(1, hero.assessmentResultCount)
        assertEquals(3, hero.totalResultCount)
    }

    @Test
    fun heroiUltimaCorrecaoDesempataPorCriacaoEOrdem() {
        val hero = correctionHero(
            assessments = listOf(assessment("a")),
            results = listOf(
                result("r1", "a", createdAt = 10L, updatedAt = 100L),
                result("r2", "a", createdAt = 20L, updatedAt = 100L),
            ),
            selectedAssessmentId = "a",
        )
        assertEquals("r2", hero.resultId)
    }

    @Test
    fun heroiSemSelecaoESemResultadosEscolheMenosCorrigidaRecente() {
        val hero = correctionHero(
            assessments = listOf(
                assessment("antiga", updatedAt = 10L),
                assessment("recente", updatedAt = 99L),
            ),
            results = emptyList(),
            selectedAssessmentId = null,
        )
        assertEquals(CorrectionHeroKind.NEXT_TO_CORRECT, hero.kind)
        assertEquals("recente", hero.assessmentId)
    }

    @Test
    fun heroiSemSelecaoComResultadosMostraUltima() {
        val hero = correctionHero(
            assessments = listOf(assessment("a"), assessment("b")),
            results = listOf(result("r1", "b", updatedAt = 5L)),
            selectedAssessmentId = "inexistente",
        )
        assertEquals(CorrectionHeroKind.LAST_CORRECTION, hero.kind)
        assertEquals("r1", hero.resultId)
    }

    // ----------------------------------------------------------------- barras

    @Test
    fun barraFracaoBasicaELimites() {
        assertEquals(0.5, barFraction(5.0, 10.0), 0.0001)
        assertEquals(1.0, barFraction(10.0, 10.0), 0.0001)
        assertEquals(1.0, barFraction(25.0, 10.0), 0.0001)
        assertEquals(0.0, barFraction(0.0, 10.0), 0.0001)
        assertEquals(0.0, barFraction(-3.0, 10.0), 0.0001)
    }

    @Test
    fun barraComZeroEMaximoInvalidoNaoQuebra() {
        assertEquals(0.0, barFraction(5.0, 0.0), 0.0001)
        assertEquals(0.0, barFraction(5.0, -10.0), 0.0001)
        assertEquals(0.0, barFraction(Double.NaN, 10.0), 0.0001)
        assertEquals(0.0, barFraction(5.0, Double.POSITIVE_INFINITY), 0.0001)
        assertEquals(0.0, accuracyFraction(Double.NaN), 0.0001)
        assertEquals(1.0, accuracyFraction(1.4), 0.0001)
        assertEquals(0.75, accuracyFraction(0.75), 0.0001)
    }

    @Test
    fun distribuicaoRelativaAFaixaMaisCheia() {
        val fractions = distributionFractions(
            listOf("0–25%" to 2, "25–50%" to 4, "50–75%" to 1, "75–100%" to 0),
        )
        assertEquals(listOf(0.5, 1.0, 0.25, 0.0), fractions)
    }

    @Test
    fun distribuicaoTodaVaziaZeraBarras() {
        val fractions = distributionFractions(
            listOf("0–25%" to 0, "25–50%" to 0),
        )
        assertEquals(listOf(0.0, 0.0), fractions)
        assertEquals(emptyList<Double>(), distributionFractions(emptyList()))
    }

    @Test
    fun distratoresMaisMarcadasSemZeros() {
        val top = topDistractors(
            listOf("A" to 1, "B" to 5, "C" to 0, "D" to 5, "E" to 2),
        )
        // Empate B/D mantém a ordem original; C (zero) sai; limite 3.
        assertEquals(listOf("B" to 5, "D" to 5, "E" to 2), top)
        assertEquals(
            emptyList<Pair<String, Int>>(),
            topDistractors(listOf("A" to 0, "B" to 0)),
        )
        assertEquals(
            listOf("B" to 5),
            topDistractors(listOf("A" to 1, "B" to 5), limit = 1),
        )
    }

    // ------------------------------------------------------- lote/fila/ordem

    @Test
    fun resumoDoLoteSoQuandoHouveCorrecao() {
        assertNull(batchSummary(0))
        assertNull(batchSummary(-2))
        assertEquals(
            "Lote encerrado: 1 cartão corrigido",
            batchSummary(1)?.title,
        )
        val summary = batchSummary(12)
        assertEquals("Lote encerrado: 12 cartões corrigidos", summary?.title)
        assertEquals(12, summary?.count)
        assertTrue(summary!!.message.isNotBlank())
    }

    @Test
    fun rotuloDaFilaDaFoto() {
        assertNull(cardQueueLabel(1, 1))
        assertNull(cardQueueLabel(1, 0))
        assertEquals("Cartão 1 de 2 na foto", cardQueueLabel(1, 2))
        assertEquals("Cartão 2 de 2 na foto", cardQueueLabel(2, 2))
        assertEquals("Cartão 2 de 2 na foto", cardQueueLabel(9, 2))
        assertEquals("Cartão 1 de 3 na foto", cardQueueLabel(0, 3))
    }

    @Test
    fun alunosOrdenadosPorNomeSemNomePorUltimo() {
        val results = listOf(
            CorrectionResult(id = "1", studentName = "carlos", studentCode = "2"),
            CorrectionResult(id = "2", studentName = "", studentCode = "9"),
            CorrectionResult(id = "3", studentName = "Ana", studentCode = "7"),
            CorrectionResult(id = "4", studentName = "ana", studentCode = "3"),
        )
        assertEquals(
            listOf("4", "3", "1", "2"),
            sortedStudentResults(results).map { it.id },
        )
    }

    @Test
    fun partesFaltantesDoCartao() {
        assertEquals(
            emptyList<Int>(),
            missingParts(CorrectionResult(scannedParts = listOf(1), totalParts = 1)),
        )
        assertEquals(
            listOf(2, 4),
            missingParts(
                CorrectionResult(scannedParts = listOf(1, 3), totalParts = 4),
            ),
        )
    }
}
