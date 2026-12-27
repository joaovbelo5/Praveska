package br.praveska

import br.praveska.model.Alternative
import br.praveska.model.AnswerSheetConfig
import br.praveska.model.Assessment
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.Student
import br.praveska.model.TfItem
import br.praveska.model.VersionGenerator
import br.praveska.model.contentOf
import br.praveska.scanner.CardArt
import br.praveska.scanner.CardLayout
import br.praveska.scanner.CardLayoutEngine
import br.praveska.scanner.DrawCmd
import br.praveska.scanner.Geometry
import br.praveska.scanner.GrayImage
import br.praveska.scanner.GroupStatus
import br.praveska.scanner.Omr
import br.praveska.scanner.Qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import kotlin.math.hypot
import kotlin.math.max

/**
 * Testes do motor do cartão-resposta gerado por avaliação (Fase 3):
 * linhas dinâmicas, capacidade/partes, payload/QR, SVG e a ida-e-volta
 * completa (desenha o cartão, preenche como caneta, fotografa com
 * perspectiva leve e lê com [Omr.readLayout]).
 */
class Phase3CardTest {

    // ---------- construção de avaliações sintéticas ----------

    private fun mc(id: String, alternatives: Int, correct: Int): Question = Question(
        id = id,
        type = QuestionType.MULTIPLE_CHOICE,
        content = contentOf("Questão $id"),
        alternatives = (0 until alternatives).map { i ->
            Alternative(
                id = "$id-alt$i",
                content = contentOf("Alternativa $i"),
                correct = i == correct,
            )
        },
    )

    private fun vf(id: String, answers: List<Boolean>): Question = Question(
        id = id,
        type = QuestionType.TRUE_FALSE,
        content = contentOf("Questão $id"),
        tfItems = answers.mapIndexed { i, answer ->
            TfItem(id = "$id-item$i", content = contentOf("Item $i"), answer = answer)
        },
        tfTrueLabel = "C",
        tfFalseLabel = "E",
    )

    private fun assessment(
        questions: List<Question>,
        config: AnswerSheetConfig = AnswerSheetConfig(),
        title: String = "Prova de História",
    ): Assessment = Assessment(
        id = "avaliacao-teste-1",
        title = title,
        school = "Escola Exemplo",
        subject = "História",
        className = "3A",
        questions = questions,
        answerSheet = config,
    )

    // ---------- rowsFor ----------

    @Test
    fun linhasMcVariadasEVfPorItem() {
        val a = assessment(
            listOf(
                mc("q1", 2, 1),
                mc("q2", 8, 7),
                vf("q3", listOf(true, false, true)),
                Question(id = "q4", type = QuestionType.DISCURSIVE),
                mc("q5", 5, 0),
            ),
        )
        val rows = CardLayoutEngine.rowsFor(VersionGenerator.generate(a, "Original"))
        // 2 MC + 3 itens V/F + 1 MC; a discursiva não vira linha.
        assertEquals(6, rows.size)

        assertEquals(1, rows[0].questionNumber)
        assertEquals("1.", rows[0].label)
        assertEquals(listOf("A", "B"), rows[0].optionLabels)
        assertEquals(listOf(1), rows[0].correctIndices)
        assertEquals(listOf("q1-alt0", "q1-alt1"), rows[0].altIds)
        assertEquals(listOf("q1-alt1"), rows[0].correctAltIds)
        assertNull(rows[0].itemId)

        assertEquals((0..7).map { ('A' + it).toString() }, rows[1].optionLabels)
        assertEquals(listOf(7), rows[1].correctIndices)
        assertEquals(listOf("q2-alt7"), rows[1].correctAltIds)

        // V/F: uma linha por item, rótulos configurados, sem altIds.
        assertEquals(listOf("3.1", "3.2", "3.3"), rows.subList(2, 5).map { it.label })
        assertEquals(listOf("C", "E"), rows[2].optionLabels)
        assertEquals(listOf(0), rows[2].correctIndices) // certo
        assertEquals(listOf(1), rows[3].correctIndices) // errado
        assertEquals("q3-item0", rows[2].itemId)
        assertTrue(rows[2].altIds.isEmpty())
        assertTrue(rows[2].correctAltIds.isEmpty())

        // Número impresso é a posição na prova (discursiva conta).
        assertEquals(5, rows[5].questionNumber)
        assertEquals("5.", rows[5].label)
    }

    @Test
    fun gabaritoContinuaCorretoNaVersaoEmbaralhada() {
        val questions = (1..12).map { mc("q$it", 5, it % 5) } +
            vf("q13", listOf(true, false, false, true))
        val a = assessment(questions)
        val exam = VersionGenerator.generate(a, "B")
        val rows = CardLayoutEngine.rowsFor(exam)
        assertEquals(16, rows.size)
        for (row in rows) {
            val shuffled = exam.questions.first { it.question.id == row.questionId }
            if (row.itemId == null) {
                // A alternativa correta continua correta após embaralhar,
                // e altIds/correctAltIds acompanham a ordem impressa.
                assertEquals(shuffled.alternatives.map { it.id }, row.altIds)
                assertEquals(1, row.correctIndices.size)
                val correctAlt = shuffled.alternatives[row.correctIndices[0]]
                assertTrue(correctAlt.correct)
                assertEquals(listOf(correctAlt.id), row.correctAltIds)
                assertEquals(
                    shuffled.alternatives.filter { it.correct }.map { it.id },
                    row.correctAltIds,
                )
            } else {
                val item = shuffled.tfItems.first { it.id == row.itemId }
                assertEquals(if (item.answer) 0 else 1, row.correctIndices[0])
            }
        }
    }

    // ---------- capacidade e partes ----------

    @Test
    fun capacidadePratica() {
        val matricula4 = AnswerSheetConfig(idMode = "bubbles", digits = 4)
        val preImpresso = AnswerSheetConfig(idMode = "preprinted")
        // Faixa combinada: 30-40 linhas com 5 alternativas e matrícula de 4.
        assertEquals(36, CardLayoutEngine.capacity(matricula4, 5))
        assertTrue(CardLayoutEngine.capacity(matricula4, 5) in 30..40)
        assertEquals(48, CardLayoutEngine.capacity(preImpresso, 5))
        assertEquals(24, CardLayoutEngine.capacity(matricula4, 8))
        assertEquals(72, CardLayoutEngine.capacity(matricula4, 2))
        assertEquals(84, CardLayoutEngine.capacity(preImpresso, 2))
        // Mais dígitos de matrícula = menos espaço para questões.
        assertTrue(
            CardLayoutEngine.capacity(AnswerSheetConfig(digits = 8), 5) <
                CardLayoutEngine.capacity(matricula4, 5),
        )
    }

    @Test
    fun provaPequenaUmCartaoProvaGrandeVariasPartes() {
        val pequena = assessment((1..10).map { mc("q$it", 5, it % 5) })
        val layoutsPequena = CardLayoutEngine.layouts(
            pequena, VersionGenerator.generate(pequena, "A"),
        )
        assertEquals(1, layoutsPequena.size)
        assertEquals(10, layoutsPequena[0].rows.size)
        assertEquals(1, layoutsPequena[0].totalParts)
        // Matrícula de 4 dígitos: 4 colunas de 10 bolhas.
        assertEquals(4, layoutsPequena[0].codeBubbles.size)
        assertTrue(layoutsPequena[0].codeBubbles.all { it.size == 10 })
        assertEquals(5, layoutsPequena[0].versionBubbles.size)

        val grande = assessment((1..80).map { mc("q$it", 5, it % 5) })
        val layouts = CardLayoutEngine.layouts(
            grande, VersionGenerator.generate(grande, "C"),
        )
        assertTrue("várias partes", layouts.size >= 3)
        // Todas as linhas presentes exatamente uma vez, na ordem.
        val allRows = layouts.flatMap { it.rows }
        assertEquals(80, allRows.size)
        assertEquals(
            (1..80).map { "q$it" }.toSet(),
            allRows.map { it.questionId }.toSet(),
        )
        assertEquals(
            CardLayoutEngine.rowsFor(VersionGenerator.generate(grande, "C"))
                .map { it.questionId },
            allRows.map { it.questionId },
        )
        layouts.forEachIndexed { index, layout ->
            assertEquals(index + 1, layout.part)
            assertEquals(layouts.size, layout.totalParts)
            val payload = CardLayoutEngine.parsePayload(layout.payload)
            assertNotNull(payload)
            assertEquals(index + 1, payload!!.part)
            assertEquals(layouts.size, payload.totalParts)
            assertEquals("C", payload.version)
            assertBolhasValidas(layout)
        }
    }

    @Test
    fun preImpressoTemNomeECodigoESemPainel() {
        val a = assessment(
            (1..10).map { mc("q$it", 5, it % 5) },
            config = AnswerSheetConfig(idMode = "preprinted"),
        )
        val aluno = Student(id = "aluno-1", name = "Maria Silva", code = "1234")
        val layout = CardLayoutEngine.layouts(
            a, VersionGenerator.generate(a, "D"), aluno,
        ).single()
        assertTrue(layout.codeBubbles.isEmpty())
        val texts = layout.drawCommands.filterIsInstance<DrawCmd.Text>().map { it.text }
        assertTrue(texts.any { it.contains("Maria Silva") })
        assertTrue(texts.any { it.contains("1234") })
        assertTrue(texts.any { it.contains("VERSÃO D") })
        val payload = CardLayoutEngine.parsePayload(layout.payload)!!
        assertEquals("aluno-1", payload.studentId)
        assertEquals("1234", payload.studentCode)
    }

    /** Bolhas dentro do cartão e sem sobreposição grosseira entre si. */
    private fun assertBolhasValidas(layout: CardLayout) {
        val all = layout.bubbles.flatten() + layout.codeBubbles.flatten() +
            layout.versionBubbles
        for (b in all) {
            assertTrue("bolha dentro do cartão: $b", b.x - b.r >= 0 && b.x + b.r <= 1000)
            assertTrue("bolha dentro do cartão: $b", b.y - b.r >= 0 && b.y + b.r <= 707)
            assertTrue("raio legível: $b", b.r in 12.0..14.0)
        }
        for (i in all.indices) {
            for (j in i + 1 until all.size) {
                val d = hypot(all[i].x - all[j].x, all[i].y - all[j].y)
                assertTrue(
                    "bolhas sobrepostas: ${all[i]} e ${all[j]} (d=$d)",
                    d >= all[i].r + all[j].r,
                )
            }
        }
        // QR sem colidir com bolhas nem marcadores.
        val (qx, qy, qs) = Triple(layout.qrRect[0], layout.qrRect[1], layout.qrRect[2])
        for (b in all) {
            val insideQr = b.x + b.r > qx - 8 && b.x - b.r < qx + qs + 8 &&
                b.y + b.r > qy - 8 && b.y - b.r < qy + qs + 8
            assertFalse("bolha dentro do QR/quiet zone: $b", insideQr)
        }
        for (m in Geometry.MARKERS) {
            val overlap = qx < m.cx + m.size / 2 && qx + qs > m.cx - m.size / 2 &&
                qy < m.cy + m.size / 2 && qy + qs > m.cy - m.size / 2
            assertFalse("QR sobre marcador", overlap)
        }
    }

    // ---------- payload e QR ----------

    @Test
    fun payloadIdaEVoltaERejeitaEstranho() {
        val aluno = Student(id = "aluno|1", name = "Maria", code = "12|34")
        val text = CardLayoutEngine.payload("avaliacao-9", "Original", 2, 3, aluno)
        val parsed = CardLayoutEngine.parsePayload(text)!!
        assertEquals("avaliacao-9", parsed.assessmentId)
        assertEquals("Original", parsed.version)
        assertEquals(2, parsed.part)
        assertEquals(3, parsed.totalParts)
        assertEquals("aluno|1", parsed.studentId)
        assertEquals("12|34", parsed.studentCode)

        val generico = CardLayoutEngine.parsePayload(
            CardLayoutEngine.payload("avaliacao-9", "A", 1, 1, null),
        )!!
        assertNull(generico.studentId)
        assertNull(generico.studentCode)

        assertNull(CardLayoutEngine.parsePayload("https://exemplo.com/qr"))
        assertNull(CardLayoutEngine.parsePayload(""))
        assertNull(CardLayoutEngine.parsePayload("PRAVESKA1|só|três"))
        assertNull(CardLayoutEngine.parsePayload("PRAVESKA1|id|A|2|1||")) // parte > total
        assertNull(CardLayoutEngine.parsePayload("PRAVESKA1||A|1|1||")) // sem id
        assertNull(CardLayoutEngine.parsePayload("PRAVESKA2|id|A|1|1||"))
    }

    @Test
    fun qrMatrizDecodificaDeVolta() {
        val payload = CardLayoutEngine.payload(
            "123e4567-e89b-12d3-a456-426614174000", "B", 1, 2,
            Student(id = "123e4567-e89b-12d3-a456-426614174001", name = "Maria", code = "1234"),
        )
        val matrix = Qr.matrix(payload)
        // Desenha a matriz com quiet zone e lê de volta.
        val scale = 10
        val quiet = 40
        val size = matrix.size * scale + 2 * quiet
        val img = GrayImage(size, size, IntArray(size * size) { 255 })
        for (y in matrix.indices) {
            for (x in matrix[y].indices) {
                if (!matrix[y][x]) continue
                for (dy in 0 until scale) {
                    for (dx in 0 until scale) {
                        img.px[(quiet + y * scale + dy) * size + quiet + x * scale + dx] = 0
                    }
                }
            }
        }
        val decoded = Qr.decode(img)
        assertEquals(1, decoded.size)
        assertEquals(payload, decoded[0].first)
        assertNotNull(decoded[0].second)
        // Imagem sem QR: lista vazia, sem exceção.
        assertTrue(Qr.decode(GrayImage(200, 200, IntArray(200 * 200) { 240 })).isEmpty())
    }

    // ---------- SVG ----------

    @Test
    fun svgTemMarcadoresQrEEscapaTitulo() {
        val a = assessment(
            (1..5).map { mc("q$it", 5, 0) },
            title = "Prova <Especial> & Cia",
        )
        val layout = CardLayoutEngine.layouts(
            a, VersionGenerator.generate(a, "A"),
        ).single()
        val svg = layout.toSvg()
        assertTrue(svg.contains("viewBox=\"0 0 1000 707\""))
        // Marcador superior esquerdo (maior): 56x56 em (20,20).
        assertTrue(svg.contains("<rect x=\"20\" y=\"20\" width=\"56\" height=\"56\""))
        // Módulos do QR como retângulos pretos.
        assertTrue(svg.split("<rect").size > 100)
        // Título escapado, nunca cru.
        assertTrue(svg.contains("Prova &lt;Especial&gt; &amp; Cia"))
        assertFalse(svg.contains("<Especial>"))
        // Bolhas desenhadas na mesma geometria amostrada.
        val first = layout.bubbles[0][0]
        assertTrue(svg.contains("cx=\"${trimNum(first.x)}\" cy=\"${trimNum(first.y)}\""))
    }

    private fun trimNum(v: Double): String {
        val s = String.format(java.util.Locale.US, "%.2f", v)
        return s.trimEnd('0').trimEnd('.')
    }

    // ---------- ida-e-volta completa ----------

    @Test
    fun idaEVoltaCartaoPreenchidoFotografado() {
        val questions = (1..15).map { mc("q$it", 5, it % 5) } +
            vf("q16", listOf(true, false, true, false))
        val a = assessment(questions)
        val exam = VersionGenerator.generate(a, "B")
        val layout = CardLayoutEngine.layouts(a, exam).single()
        assertEquals(19, layout.rows.size) // 15 MC + 4 itens V/F

        // Preenche as corretas, menos a 1ª linha (branco) e a 2ª (dupla).
        val fills = mutableListOf<Geometry.Bubble>()
        layout.rows.forEachIndexed { index, row ->
            when (index) {
                0 -> Unit // em branco
                1 -> {
                    fills += layout.bubbles[index][row.correctIndices[0]]
                    fills += layout.bubbles[index][(row.correctIndices[0] + 1) % row.optionLabels.size]
                }
                else -> fills += layout.bubbles[index][row.correctIndices[0]]
            }
        }
        fills += layout.versionBubbles[1] // versão B
        listOf(1, 2, 3, 4).forEachIndexed { digit, value ->
            fills += layout.codeBubbles[digit][value]
        }

        val card = renderCard(layout, fills)
        val photo = Synthetic.photograph(
            card, 1800, 1350,
            listOf(
                doubleArrayOf(120.0, 80.0), doubleArrayOf(1700.0, 130.0),
                doubleArrayOf(1650.0, 1280.0), doubleArrayOf(90.0, 1230.0),
            ),
            gradient = 0.18, noise = 6, seed = 11,
        )

        val readings = Omr.readLayout(photo, layout)
        assertEquals(1, readings.size)
        val reading = readings[0]
        assertEquals("versão B", 1, reading.version.answer)
        assertEquals(
            "código 1234",
            listOf(1, 2, 3, 4),
            reading.code.map { it.answer },
        )
        assertEquals(GroupStatus.BLANK, reading.rows[0].status)
        assertEquals(-1, reading.rows[0].answer)
        assertEquals(GroupStatus.DOUBLE, reading.rows[1].status)
        assertEquals(-1, reading.rows[1].answer)
        for (index in 2 until layout.rows.size) {
            assertEquals(
                "linha ${layout.rows[index].label}",
                layout.rows[index].correctIndices[0],
                reading.rows[index].answer,
            )
            assertEquals(GroupStatus.OK, reading.rows[index].status)
        }

        // O QR da foto identifica avaliação/versão/parte.
        val decoded = Qr.decode(photo).map { it.first }
        assertTrue("QR lido da foto: $decoded", layout.payload in decoded)
    }

    @Test
    fun folhaComDoisCartoesGerados() {
        val questions = (1..10).map { mc("q$it", 5, it % 5) }
        val a = assessment(questions)
        val layoutA = CardLayoutEngine.layouts(
            a, VersionGenerator.generate(a, "A"),
        ).single()
        val layoutB = CardLayoutEngine.layouts(
            a, VersionGenerator.generate(a, "B"),
        ).single()

        fun fillsFor(layout: CardLayout, versionIndex: Int, code: List<Int>) =
            layout.rows.mapIndexed { i, row -> layout.bubbles[i][row.correctIndices[0]] } +
                layout.versionBubbles[versionIndex] +
                code.mapIndexed { digit, value -> layout.codeBubbles[digit][value] }

        // Dois cartões empilhados numa folha (mesma geometria, layout da
        // versão A para amostrar os dois: as bolhas coincidem).
        val top = renderCard(layoutA, fillsFor(layoutA, 0, listOf(1, 1, 1, 1)))
        val bottom = renderCard(layoutB, fillsFor(layoutB, 1, listOf(2, 2, 2, 2)))
        val gap = 60
        val sheet = GrayImage(
            top.width, top.height * 2 + gap,
            IntArray(top.width * (top.height * 2 + gap)) { 248 },
        )
        top.px.copyInto(sheet.px, 0)
        bottom.px.copyInto(sheet.px, top.width * (top.height + gap))
        val photo = Synthetic.photograph(
            sheet, 1500, 2200,
            listOf(
                doubleArrayOf(110.0, 70.0), doubleArrayOf(1400.0, 100.0),
                doubleArrayOf(1370.0, 2140.0), doubleArrayOf(90.0, 2110.0),
            ),
            gradient = 0.15, noise = 5, seed = 5,
        )

        val readings = Omr.readLayout(photo, layoutA)
        assertEquals(2, readings.size)
        assertEquals(0, readings[0].version.answer)
        assertEquals(listOf(1, 1, 1, 1), readings[0].code.map { it.answer })
        assertEquals(1, readings[1].version.answer)
        assertEquals(listOf(2, 2, 2, 2), readings[1].code.map { it.answer })
        // Linhas do cartão de cima conferem com o gabarito da versão A.
        layoutA.rows.forEachIndexed { i, row ->
            assertEquals(row.correctIndices[0], readings[0].rows[i].answer)
        }
    }

    // ---------- letras dentro das bolhas (0.4.1) ----------

    @Test
    fun letrasEDigitosDentroDasBolhas() {
        val a = assessment(
            (1..6).map { mc("q$it", 5, it % 5) } +
                vf("q7", listOf(true, false)),
        )
        val layout = CardLayoutEngine.layouts(
            a, VersionGenerator.generate(a, "Original"),
        ).single()
        val texts = layout.drawCommands.filterIsInstance<DrawCmd.Text>()
        val inside = texts.filter { it.gray > 0 }

        // Cada bolha de resposta tem seu rótulo centrado dentro dela.
        layout.rows.forEachIndexed { i, row ->
            row.optionLabels.forEachIndexed { option, label ->
                val b = layout.bubbles[i][option]
                assertTrue(
                    "rótulo $label dentro da bolha da linha ${row.label}",
                    inside.any {
                        it.text == label && it.x == b.x &&
                            it.y > b.y && it.y < b.y + b.r
                    },
                )
            }
        }
        // Dígitos da matrícula dentro das bolhas do painel.
        for (digit in layout.codeBubbles) {
            digit.forEachIndexed { value, b ->
                assertTrue(
                    "dígito $value dentro da bolha",
                    inside.any { it.text == value.toString() && it.x == b.x },
                )
            }
        }
        // Versão: A-D dentro; Original leva "O" dentro e a palavra acima.
        listOf("A", "B", "C", "D", "O").forEachIndexed { i, label ->
            val b = layout.versionBubbles[i]
            assertTrue(
                "versão $label dentro da bolha",
                inside.any { it.text == label && it.x == b.x },
            )
        }
        assertTrue(texts.any { it.text == "Original" && it.gray == 0 })
        // Nenhum rótulo de opção repetido acima das bolhas (grade limpa).
        val rowBubbles = layout.bubbles.flatten()
        assertFalse(
            texts.any { t ->
                t.gray == 0 && t.text.length == 1 &&
                    rowBubbles.any { b -> t.x == b.x && t.y < b.y }
            },
        )
        // A letra sai em cinza escuro no SVG (#444444).
        assertTrue(layout.toSvg().contains("fill=\"#444444\""))
    }

    @Test
    fun leituraComLetraDentroECartaoAntigoSemLetra() {
        val questions = (1..12).map { mc("q$it", 5, it % 5) } +
            vf("q13", listOf(true, false, true))
        val a = assessment(questions)
        val layout = CardLayoutEngine.layouts(
            a, VersionGenerator.generate(a, "C"),
        ).single()

        // Linha 0 em branco (só a letra), 1 dupla, 2 fraca (duvidosa),
        // demais corretas; versão C e código 4321 preenchidos.
        val fills = mutableListOf<Geometry.Bubble>()
        layout.rows.forEachIndexed { index, row ->
            when (index) {
                0, 2 -> Unit
                1 -> {
                    fills += layout.bubbles[index][row.correctIndices[0]]
                    fills += layout.bubbles[index][
                        (row.correctIndices[0] + 1) % row.optionLabels.size
                    ]
                }
                else -> fills += layout.bubbles[index][row.correctIndices[0]]
            }
        }
        fills += layout.versionBubbles[2]
        listOf(4, 3, 2, 1).forEachIndexed { digit, value ->
            fills += layout.codeBubbles[digit][value]
        }
        val light = listOf(layout.bubbles[2][layout.rows[2].correctIndices[0]])

        fun photographAndRead(insideLabels: Boolean): br.praveska.scanner.GenericCardReading {
            val card = renderCard(layout, fills, light, insideLabels)
            val photo = Synthetic.photograph(
                card, 1800, 1350,
                listOf(
                    doubleArrayOf(140.0, 90.0), doubleArrayOf(1690.0, 150.0),
                    doubleArrayOf(1640.0, 1270.0), doubleArrayOf(100.0, 1220.0),
                ),
                gradient = 0.22, noise = 7, seed = 23,
            )
            val readings = Omr.readLayout(photo, layout)
            assertEquals(1, readings.size)
            return readings[0]
        }

        // Cartão novo (letra dentro) e cartão antigo impresso na 0.4.0
        // (sem letra dentro) leem igual pelo mesmo critério.
        for (insideLabels in listOf(true, false)) {
            val reading = photographAndRead(insideLabels)
            assertEquals("versão C", 2, reading.version.answer)
            assertEquals(
                "código 4321", listOf(4, 3, 2, 1),
                reading.code.map { it.answer },
            )
            assertEquals(GroupStatus.BLANK, reading.rows[0].status)
            assertEquals(GroupStatus.DOUBLE, reading.rows[1].status)
            assertEquals(GroupStatus.DOUBTFUL, reading.rows[2].status)
            // Bolha vazia (com ou sem letra) pontua abaixo do limiar de
            // dúvida; bolha preenchida, acima do limiar de marcação.
            assertTrue(
                "vazia não vira dúvida: ${reading.rows[0].scores.toList()}",
                reading.rows[0].scores.all { it < Omr.DOUBTFUL_MIN },
            )
            for (index in 3 until layout.rows.size) {
                assertEquals(
                    "linha ${layout.rows[index].label}",
                    layout.rows[index].correctIndices[0],
                    reading.rows[index].answer,
                )
                assertEquals(GroupStatus.OK, reading.rows[index].status)
                assertTrue(
                    reading.rows[index].scores[reading.rows[index].answer] >=
                        Omr.MARKED_MIN,
                )
            }
        }
    }

    // ---------- rasterização do cartão para os testes ----------

    /**
     * Desenha os comandos do layout e preenche [fills] como caneta
     * ([lightFills] = preenchimento fraco). Com [insideLabels] falso,
     * omite os rótulos de dentro das bolhas, simulando o cartão impresso
     * na 0.4.0 (compatibilidade de leitura).
     */
    private fun renderCard(
        layout: CardLayout,
        fills: List<Geometry.Bubble>,
        lightFills: List<Geometry.Bubble> = emptyList(),
        insideLabels: Boolean = true,
    ): GrayImage {
        val scale = 2.0
        val w = (Geometry.CARD_W * scale).toInt()
        val h = (Geometry.CARD_H * scale).toInt()
        val img = GrayImage(w, h, IntArray(w * h) { 248 })
        for (cmd in layout.drawCommands) {
            if (!insideLabels && cmd is DrawCmd.Text && cmd.gray > 0) continue
            when (cmd) {
                // R4: cor do entorno vira cinza pela luminância (preenchimento
                // tonal claro continua claro, como na impressão).
                is DrawCmd.FillRect -> fillRect(
                    img, cmd.x * scale, cmd.y * scale, cmd.w * scale, cmd.h * scale,
                    CardArt.grayOfHex(cmd.colorHex) ?: 25,
                )
                is DrawCmd.StrokeRect -> {
                    val t = max(1.0, cmd.lineWidth * scale)
                    val gray = CardArt.grayOfHex(cmd.colorHex) ?: 40
                    fillRect(img, cmd.x * scale, cmd.y * scale, cmd.w * scale, t, gray)
                    fillRect(img, cmd.x * scale, (cmd.y + cmd.h) * scale - t, cmd.w * scale, t, gray)
                    fillRect(img, cmd.x * scale, cmd.y * scale, t, cmd.h * scale, gray)
                    fillRect(img, (cmd.x + cmd.w) * scale - t, cmd.y * scale, t, cmd.h * scale, gray)
                }
                is DrawCmd.StrokeCircle -> {
                    cmd.fillColorHex?.let {
                        fillDisc(
                            img, cmd.cx * scale, cmd.cy * scale, cmd.r * scale,
                            CardArt.grayOfHex(it) ?: 25,
                        )
                    }
                    ring(
                        img, cmd.cx * scale, cmd.cy * scale, cmd.r * scale,
                        max(1.2, cmd.lineWidth * scale),
                        CardArt.grayOfHex(cmd.colorHex) ?: 40,
                    )
                }
                is DrawCmd.Line -> line(
                    img, cmd.x1 * scale, cmd.y1 * scale, cmd.x2 * scale, cmd.y2 * scale,
                    max(1.0, cmd.lineWidth * scale), cmd.dashed,
                    CardArt.grayOfHex(cmd.colorHex) ?: 60,
                )
                is DrawCmd.Text -> fakeText(img, cmd, scale)
            }
        }
        for (bubble in fills) {
            fillDisc(img, bubble.x * scale, bubble.y * scale, bubble.r * scale * 0.92, 45)
        }
        for (bubble in lightFills) {
            fillDisc(img, bubble.x * scale, bubble.y * scale, bubble.r * scale * 0.95, 175)
        }
        return img
    }

    private fun set(img: GrayImage, x: Int, y: Int, gray: Int) {
        if (x in 0 until img.width && y in 0 until img.height) {
            val idx = y * img.width + x
            if (gray < img.px[idx]) img.px[idx] = gray
        }
    }

    private fun fillRect(img: GrayImage, x: Double, y: Double, w: Double, h: Double, gray: Int) {
        for (yy in y.toInt()..(y + h).toInt()) {
            for (xx in x.toInt()..(x + w).toInt()) set(img, xx, yy, gray)
        }
    }

    private fun fillDisc(img: GrayImage, cx: Double, cy: Double, r: Double, gray: Int) {
        for (yy in (cy - r).toInt()..(cy + r).toInt()) {
            for (xx in (cx - r).toInt()..(cx + r).toInt()) {
                if (hypot(xx - cx, yy - cy) <= r &&
                    xx in 0 until img.width && yy in 0 until img.height
                ) {
                    img.px[yy * img.width + xx] = gray
                }
            }
        }
    }

    private fun ring(img: GrayImage, cx: Double, cy: Double, r: Double, thickness: Double, gray: Int) {
        val extent = r + thickness
        for (yy in (cy - extent).toInt()..(cy + extent).toInt()) {
            for (xx in (cx - extent).toInt()..(cx + extent).toInt()) {
                val d = hypot(xx - cx, yy - cy)
                if (d in (r - thickness / 2)..(r + thickness / 2)) set(img, xx, yy, gray)
            }
        }
    }

    private fun line(
        img: GrayImage, x1: Double, y1: Double, x2: Double, y2: Double,
        thickness: Double, dashed: Boolean, gray: Int,
    ) {
        val len = hypot(x2 - x1, y2 - y1)
        val steps = max(1.0, len * 2).toInt()
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            if (dashed && (t * len % 14) > 8) continue
            val cx = x1 + (x2 - x1) * t
            val cy = y1 + (y2 - y1) * t
            val r = thickness / 2
            for (yy in (cy - r).toInt()..(cy + r).toInt()) {
                for (xx in (cx - r).toInt()..(cx + r).toInt()) set(img, xx, yy, gray)
            }
        }
    }

    /** Texto simulado: barrinhas por caractere, como em [Synthetic]. */
    private fun fakeText(img: GrayImage, cmd: DrawCmd.Text, scale: Double) {
        val size = cmd.size * scale
        val charW = size * 0.52
        val totalW = charW * cmd.text.length
        var x = when (cmd.align) {
            DrawCmd.Align.LEFT -> cmd.x * scale
            DrawCmd.Align.CENTER -> cmd.x * scale - totalW / 2
            DrawCmd.Align.RIGHT -> cmd.x * scale - totalW
        }
        val yTop = cmd.y * scale - size * 0.72
        for (ch in cmd.text) {
            if (ch != ' ') fillRect(
                img, x, yTop, charW * 0.72, size * 0.72,
                CardArt.grayOfHex(cmd.colorHex) ?: if (cmd.gray > 0) cmd.gray else 45,
            )
            x += charW
        }
    }
}
