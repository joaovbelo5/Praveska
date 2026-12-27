package br.praveska

import br.praveska.scanner.Omr
import br.praveska.scanner.StabilityTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scanner nativo: estabilidade/captura automática e detecção ao vivo. */
class ScannerTest {

    private fun centers(dx: Double = 0.0, dy: Double = 0.0) = listOf(
        doubleArrayOf(0.1 + dx, 0.1 + dy),
        doubleArrayOf(0.9 + dx, 0.1 + dy),
        doubleArrayOf(0.9 + dx, 0.8 + dy),
        doubleArrayOf(0.1 + dx, 0.8 + dy),
    )

    @Test
    fun capturaAutomaticaExigeEnquadramentoEstavel() {
        val tracker = StabilityTracker(requiredStableMs = 700)
        // Sem detecção nunca captura.
        assertFalse(tracker.onFrame(null, 0))
        assertFalse(tracker.onFrame(emptyList(), 100))
        // Primeiro quadro com marcadores: começa a contar.
        assertFalse(tracker.onFrame(centers(), 200))
        assertFalse(tracker.onFrame(centers(0.002), 500))
        assertFalse(tracker.onFrame(centers(0.003), 899))
        // 700 ms parado: captura.
        assertTrue(tracker.onFrame(centers(0.003), 900))
    }

    @Test
    fun movimentoOuPerdaDeDeteccaoZeraORelogio() {
        val tracker = StabilityTracker(requiredStableMs = 700)
        assertFalse(tracker.onFrame(centers(), 0))
        assertFalse(tracker.onFrame(centers(), 600))
        // Movimento grande: recomeça a contagem.
        assertFalse(tracker.onFrame(centers(0.05), 650))
        assertFalse(tracker.onFrame(centers(0.05), 1300))
        assertTrue(tracker.onFrame(centers(0.05), 1350))
        // Perder os marcadores zera tudo.
        val tracker2 = StabilityTracker(requiredStableMs = 700)
        assertFalse(tracker2.onFrame(centers(), 0))
        assertFalse(tracker2.onFrame(null, 600))
        assertFalse(tracker2.onFrame(centers(), 650))
        assertFalse(tracker2.onFrame(centers(), 1300))
        assertTrue(tracker2.onFrame(centers(), 1350))
    }

    @Test
    fun deteccaoAoVivoEncontraMarcadoresSemLerBolhas() {
        val page = Synthetic.renderPage(
            listOf(
                Synthetic.fillsFor(
                    version = 0, code = intArrayOf(1, 2, 3, 4),
                    mc = IntArray(20) { it % 5 }, vf = IntArray(10) { it % 2 },
                ),
            ),
        )
        val image = Synthetic.photograph(
            page, 1400, 1900,
            listOf(
                doubleArrayOf(90.0, 70.0), doubleArrayOf(1310.0, 70.0),
                doubleArrayOf(1310.0, 1830.0), doubleArrayOf(90.0, 1830.0),
            ),
        )
        val found = Omr.detect(image)
        assertEquals(1, found.size)
        assertEquals(4, found[0].size)
        // Sem cartão, nada detectado (moldura continua branca).
        val blank = br.praveska.scanner.GrayImage(
            800, 600, IntArray(800 * 600) { 240 },
        )
        assertTrue(Omr.detect(blank).isEmpty())
    }
}
