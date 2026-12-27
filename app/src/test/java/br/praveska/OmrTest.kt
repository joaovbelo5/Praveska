package br.praveska

import br.praveska.scanner.*

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testes do núcleo OMR com imagens sintéticas da mesma geometria do cartão. */
class OmrTest {

    private fun assertReading(
        reading: CardReading, version: Int, code: IntArray,
        mc: IntArray, vf: IntArray
    ) {
        assertEquals("versão", version, reading.version.answer)
        assertEquals("código", code.joinToString(""), reading.codeString())
        for (q in 0 until 20) {
            assertEquals("questão ${q + 1}", mc[q], reading.mc[q].answer)
        }
        for (i in 0 until 10) {
            assertEquals("item V/F ${i + 1}", vf[i], reading.vf[i].answer)
        }
    }

    @Test
    fun cartaoRetoPreenchidoComGabarito() {
        val page = Synthetic.renderPage(
            listOf(
                Synthetic.fillsFor(
                    version = 1, code = intArrayOf(1, 2, 3, 4),
                    mc = Geometry.GABARITO_MC, vf = Geometry.GABARITO_VF
                )
            )
        )
        val photo = Synthetic.photograph(
            page, 1400, 1900,
            listOf(
                doubleArrayOf(90.0, 70.0), doubleArrayOf(1310.0, 70.0),
                doubleArrayOf(1310.0, 1830.0), doubleArrayOf(90.0, 1830.0)
            )
        )
        val readings = Omr.read(photo)
        assertEquals(1, readings.size)
        assertReading(readings[0], 1, intArrayOf(1, 2, 3, 4),
            Geometry.GABARITO_MC, Geometry.GABARITO_VF)
    }

    @Test
    fun cartaoRotacionado180() {
        val mc = IntArray(20) { (it * 2 + 1) % 5 }
        val vf = IntArray(10) { it % 2 }
        val page = Synthetic.renderPage(
            listOf(Synthetic.fillsFor(2, intArrayOf(9, 8, 7, 6), mc, vf))
        )
        // Folha de cabeça para baixo na foto.
        val photo = Synthetic.photograph(
            page, 1400, 1900,
            listOf(
                doubleArrayOf(1310.0, 1830.0), doubleArrayOf(90.0, 1830.0),
                doubleArrayOf(90.0, 70.0), doubleArrayOf(1310.0, 70.0)
            )
        )
        val readings = Omr.read(photo)
        assertEquals(1, readings.size)
        assertReading(readings[0], 2, intArrayOf(9, 8, 7, 6), mc, vf)
    }

    @Test
    fun perspectivaComGradienteDeIluminacaoERuido() {
        val mc = IntArray(20) { (it + 3) % 5 }
        val vf = IntArray(10) { (it + 1) % 2 }
        val page = Synthetic.renderPage(
            listOf(Synthetic.fillsFor(0, intArrayOf(0, 4, 2, 0), mc, vf))
        )
        val photo = Synthetic.photograph(
            page, 1600, 1900,
            listOf(
                doubleArrayOf(260.0, 120.0), doubleArrayOf(1420.0, 260.0),
                doubleArrayOf(1280.0, 1780.0), doubleArrayOf(140.0, 1620.0)
            ),
            gradient = 0.38, noise = 9, seed = 7
        )
        val readings = Omr.read(photo)
        assertEquals(1, readings.size)
        assertReading(readings[0], 0, intArrayOf(0, 4, 2, 0), mc, vf)
    }

    @Test
    fun bolhaDuplaEmBrancoEDuvidosa() {
        val mc = Geometry.GABARITO_MC.copyOf()
        val vf = Geometry.GABARITO_VF.copyOf()
        // Q1: dupla (gabarito + outra). Q2: em branco. Q3: preenchimento fraco.
        val extra = listOf(
            Synthetic.Fill(Geometry.MC_BUBBLES[0][(mc[0] + 1) % 5]),
            Synthetic.Fill(Geometry.MC_BUBBLES[2][mc[2]], gray = 175, radiusFactor = 0.95)
        )
        mc[2] = -1 // não preenche forte; só o fraco acima
        val fills = Synthetic.fillsFor(3, intArrayOf(5, 5, 5, 5), mc, vf, extra)
            .filterNot { it.bubble == Geometry.MC_BUBBLES[1][Geometry.GABARITO_MC[1]] }
        val page = Synthetic.renderPage(listOf(fills))
        val photo = Synthetic.photograph(
            page, 1400, 1900,
            listOf(
                doubleArrayOf(90.0, 70.0), doubleArrayOf(1310.0, 70.0),
                doubleArrayOf(1310.0, 1830.0), doubleArrayOf(90.0, 1830.0)
            )
        )
        val readings = Omr.read(photo)
        assertEquals(1, readings.size)
        val r = readings[0]
        assertEquals(GroupStatus.DOUBLE, r.mc[0].status)
        assertEquals(-1, r.mc[0].answer)
        assertEquals(GroupStatus.BLANK, r.mc[1].status)
        assertEquals(-1, r.mc[1].answer)
        // 0.4.1: a letra impressa dentro da bolha vazia não vira dúvida.
        assertTrue(
            "letra dentro não marca: ${r.mc[1].scores.toList()}",
            r.mc[1].scores.all { it < Omr.DOUBTFUL_MIN }
        )
        assertEquals(GroupStatus.DOUBTFUL, r.mc[2].status)
        // As demais questões continuam lidas corretamente.
        for (q in 3 until 20) {
            assertEquals("questão ${q + 1}", Geometry.GABARITO_MC[q], r.mc[q].answer)
        }
        assertEquals("5555", r.codeString())
        assertEquals(3, r.version.answer)
    }

    @Test
    fun folhaComDoisCartoes() {
        val mc1 = Geometry.GABARITO_MC
        val vf1 = Geometry.GABARITO_VF
        val mc2 = IntArray(20) { (it * 3) % 5 }
        val vf2 = IntArray(10) { (it + 1) % 2 }
        val page = Synthetic.renderPage(
            listOf(
                Synthetic.fillsFor(0, intArrayOf(1, 1, 1, 1), mc1, vf1),
                Synthetic.fillsFor(3, intArrayOf(2, 2, 2, 2), mc2, vf2)
            )
        )
        val photo = Synthetic.photograph(
            page, 1500, 2000,
            listOf(
                doubleArrayOf(150.0, 90.0), doubleArrayOf(1380.0, 60.0),
                doubleArrayOf(1350.0, 1920.0), doubleArrayOf(120.0, 1950.0)
            ),
            gradient = 0.2, noise = 6, seed = 3
        )
        val readings = Omr.read(photo)
        assertEquals(2, readings.size)
        assertReading(readings[0], 0, intArrayOf(1, 1, 1, 1), mc1, vf1)
        assertReading(readings[1], 3, intArrayOf(2, 2, 2, 2), mc2, vf2)
    }

    /**
     * Regressão do relato do João na 0.3.0: cartão de teste exibido na tela
     * de outro celular foi lido como "2 cartões", com um segundo conjunto
     * girado em diagonal sobre o cartão de verdade (código ????). Aqui um
     * cartão válido é cercado por elementos espúrios escuros — moldura de
     * celular (barras grandes) e quadrados falsos do tamanho dos
     * marcadores formando um quadrilátero diagonal sobreposto — e a
     * leitura tem que ser exatamente 1 cartão, correto.
     */
    @Test
    fun molduraDeCelularNaoCriaSegundoCartao() {
        val page = Synthetic.renderPage(
            listOf(
                Synthetic.fillsFor(
                    version = 1, code = intArrayOf(1, 2, 3, 4),
                    mc = Geometry.GABARITO_MC, vf = Geometry.GABARITO_VF
                )
            )
        )
        val photo = Synthetic.photograph(
            page, 1400, 1900,
            listOf(
                doubleArrayOf(180.0, 260.0), doubleArrayOf(1220.0, 260.0),
                doubleArrayOf(1220.0, 1640.0), doubleArrayOf(180.0, 1640.0)
            )
        )
        fun fillRect(x: Int, y: Int, w: Int, h: Int, gray: Int = 18) {
            for (yy in y until y + h) for (xx in x until x + w) {
                if (xx in 0 until photo.width && yy in 0 until photo.height) {
                    photo.px[yy * photo.width + xx] = gray
                }
            }
        }
        // Moldura/tela do outro celular: barra superior escura com ícones,
        // laterais e base.
        fillRect(0, 0, 1400, 150)
        fillRect(0, 1750, 1400, 150)
        fillRect(0, 0, 70, 1900)
        fillRect(1330, 0, 70, 1900)
        fillRect(1150, 45, 55, 55, 240) // ícone claro na barra
        fillRect(1240, 45, 55, 55, 240)
        // Quadrados falsos do tamanho dos marcadores (maior + 3 menores)
        // formando um quadrilátero girado sobre o cartão de verdade.
        fillRect(330, 560, 62, 62)   // "maior" do conjunto espúrio
        fillRect(1020, 700, 46, 46)
        fillRect(880, 1240, 46, 46)
        fillRect(300, 1120, 46, 46)
        // Mais blocos escuros soltos ao redor.
        fillRect(120, 900, 40, 40)
        fillRect(1250, 1000, 40, 40)

        val readings = Omr.read(photo)
        assertEquals("um cartão só, sem falso segundo", 1, readings.size)
        assertReading(readings[0], 1, intArrayOf(1, 2, 3, 4),
            Geometry.GABARITO_MC, Geometry.GABARITO_VF)
        // A detecção ao vivo usa o mesmo critério.
        assertEquals(1, Omr.detect(photo).size)
    }

    @Test
    fun semMarcadoresNaoInventaResultado() {
        val blank = GrayImage(800, 1000, IntArray(800 * 1000) { 240 })
        assertTrue(Omr.read(blank).isEmpty())
    }
}
