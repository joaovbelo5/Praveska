package br.praveska

import br.praveska.model.AutosaveState
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.Segment
import br.praveska.model.autosaveState
import br.praveska.model.dragSwap
import br.praveska.model.formatPoints
import br.praveska.model.formatState
import br.praveska.model.moveItem
import br.praveska.model.questionPreview
import br.praveska.model.questionSeals
import br.praveska.model.removeQuestion
import br.praveska.model.restoreQuestion
import br.praveska.model.toggleExpanded
import br.praveska.model.toggleLinePrefix
import br.praveska.model.toggleWrap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testes da R2 (editor): reordenação, desfazer, selos, formatação, autosave. */
class PhaseR2Test {

    private fun question(id: String) = Question(id = id)

    // ------------------------------------------------------------ reordenar

    @Test
    fun moverItemReordenaELimitaIndices() {
        assertEquals(listOf("b", "c", "a"), moveItem(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("c", "a", "b"), moveItem(listOf("a", "b", "c"), 2, 0))
        assertEquals(listOf("a", "b", "c"), moveItem(listOf("a", "b", "c"), 1, 1))
        assertEquals(listOf("b", "a"), moveItem(listOf("a", "b"), -5, 99))
        assertEquals(emptyList<String>(), moveItem(emptyList<String>(), 0, 0))
    }

    @Test
    fun arrastarTrocaAoPassarDoCentroDoVizinho() {
        val heights = listOf(100f, 100f, 100f)
        // Deslocamento pequeno: fica.
        assertEquals(0 to 40f, dragSwap(0, 40f, heights, 8f))
        // Passou do centro do vizinho (distância 108): troca e compensa.
        val (index, offset) = dragSwap(0, 130f, heights, 8f)
        assertEquals(1, index)
        assertEquals(22f, offset, 0.01f)
        // Arrasto rápido pula dois de uma vez.
        assertEquals(2, dragSwap(0, 300f, heights, 8f).first)
        // Para cima, simétrico.
        val (upIndex, upOffset) = dragSwap(2, -130f, heights, 8f)
        assertEquals(1, upIndex)
        assertEquals(-22f, upOffset, 0.01f)
        // Nas pontas, não sai da lista.
        assertEquals(0, dragSwap(0, -500f, heights, 8f).first)
        assertEquals(2, dragSwap(2, 500f, heights, 8f).first)
    }

    @Test
    fun arrastarComAlturasDiferentes() {
        // Cartão expandido (300) sobre recolhido (80): distância = 190 + gap.
        val heights = listOf(300f, 80f, 80f)
        assertEquals(0, dragSwap(0, 190f, heights, 10f).first)
        assertEquals(1, dragSwap(0, 201f, heights, 10f).first)
        // E o recolhido subindo sobre o expandido usa a mesma distância.
        assertEquals(0, dragSwap(1, -201f, heights, 10f).first)
    }

    // ----------------------------------------------------- excluir/desfazer

    @Test
    fun excluirEDesfazerRestauraNaPosicaoOriginal() {
        val questions = listOf(question("a"), question("b"), question("c"))
        val (without, deleted) = removeQuestion(questions, 1)
        assertEquals(listOf("a", "c"), without.map { it.id })
        val restored = restoreQuestion(without, deleted!!)
        assertEquals(listOf("a", "b", "c"), restored.map { it.id })
        // Desfazer duas vezes não duplica.
        assertEquals(restored, restoreQuestion(restored, deleted))
        // Índice fora da lista não remove nada.
        val (same, none) = removeQuestion(questions, 9)
        assertEquals(questions, same)
        assertNull(none)
    }

    @Test
    fun desfazerComListaMenorLimitaAPosicao() {
        val questions = listOf(question("a"), question("b"), question("c"))
        val (_, deleted) = removeQuestion(questions, 2)
        val restored = restoreQuestion(listOf(question("a")), deleted!!)
        assertEquals(listOf("a", "c"), restored.map { it.id })
    }

    @Test
    fun expandirRecolherTrocaOCartaoAberto() {
        assertEquals("a", toggleExpanded(null, "a"))
        assertNull(toggleExpanded("a", "a"))
        assertEquals("b", toggleExpanded("a", "b"))
    }

    // ---------------------------------------------------------- selos/resumo

    @Test
    fun selosDaQuestaoEmTexto() {
        val q = Question(
            type = QuestionType.TRUE_FALSE,
            value = 0.5,
            subject = "História",
            difficulty = "Média",
            section = "Humanas",
            bankId = "banco-1",
        )
        assertEquals(
            listOf(
                "Verdadeiro/falso", "0,5 pontos", "História", "Média",
                "Seção: Humanas", "Do banco",
            ),
            questionSeals(q),
        )
        assertEquals(
            listOf("Múltipla escolha", "1 ponto"),
            questionSeals(Question()),
        )
        assertEquals("2 pontos", formatPoints(2.0))
        assertEquals("1,25 pontos", formatPoints(1.25))
    }

    @Test
    fun previaDoEnunciadoLimpaECorta() {
        assertEquals("(sem enunciado)", questionPreview(Question()))
        val q = Question(content = listOf(Segment.Text("**Qual** é a  capital?")))
        assertEquals("Qual é a capital?", questionPreview(q))
        val long = Question(content = listOf(Segment.Text("x".repeat(200))))
        val preview = questionPreview(long, maxChars = 50)
        assertEquals(51, preview.length)
        assertTrue(preview.endsWith("…"))
    }

    // ------------------------------------------------------------ formatação

    @Test
    fun negritoLigaEDesligaMantendoSelecao() {
        val on = toggleWrap("ola mundo", 4, 9, "**")
        assertEquals("ola **mundo**", on.text)
        assertEquals(6 to 11, on.selectionStart to on.selectionEnd)
        val off = toggleWrap(on.text, on.selectionStart, on.selectionEnd, "**")
        assertEquals("ola mundo", off.text)
        assertEquals(4 to 9, off.selectionStart to off.selectionEnd)
    }

    @Test
    fun formatacaoSemSelecaoInsereParComCursorNoMeio() {
        val result = toggleWrap("abc", 1, 1, "__")
        assertEquals("a____bc", result.text)
        assertEquals(3, result.selectionStart)
        assertEquals(3, result.selectionEnd)
    }

    @Test
    fun italicoNaoConfundeComNegrito() {
        // Seleção dentro de **mundo**: itálico não está ativo, negrito está.
        val state = formatState("ola **mundo**", 6, 11)
        assertTrue(state.bold)
        assertFalse(state.italic)
        val italic = formatState("ola *mundo*", 5, 10)
        assertTrue(italic.italic)
        assertFalse(italic.bold)
    }

    @Test
    fun listaECitacaoLigamEDesligamNaLinha() {
        val on = toggleLinePrefix("primeira\nsegunda", 10, 10, "- ")
        assertEquals("primeira\n- segunda", on.text)
        assertEquals(12, on.selectionStart)
        val off = toggleLinePrefix(on.text, on.selectionStart, on.selectionEnd, "- ")
        assertEquals("primeira\nsegunda", off.text)
        assertEquals(10, off.selectionStart)
        val state = formatState("> citado", 3, 3)
        assertTrue(state.quote)
        assertFalse(state.list)
    }

    // --------------------------------------------------------------- autosave

    @Test
    fun autosaveCalmoSemPiscar() {
        assertEquals(AutosaveState.SAVED, autosaveState(null, 10_000))
        assertEquals(AutosaveState.SAVING, autosaveState(10_000, 10_300))
        assertEquals(AutosaveState.SAVED, autosaveState(10_000, 11_200))
    }
}
