package br.praveska

import br.praveska.html.HtmlGenerator
import br.praveska.model.Alternative
import br.praveska.model.Assessment
import br.praveska.model.CorrectionResult
import br.praveska.model.ExamStyle
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.RowAnswer
import br.praveska.model.TfItem
import br.praveska.model.VersionGenerator
import br.praveska.model.applyTemplate
import br.praveska.model.builtinTemplates
import br.praveska.model.contentOf
import br.praveska.model.sampleAssessment
import br.praveska.scanner.CardArt
import br.praveska.scanner.CardLayout
import br.praveska.scanner.CardLayoutEngine
import br.praveska.scanner.DrawCmd
import br.praveska.scanner.Geometry
import br.praveska.scanner.GrayImage
import br.praveska.scanner.GroupStatus
import br.praveska.scanner.Omr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import kotlin.math.hypot
import kotlin.math.max

/**
 * Testes da R4 (prova impressa): modelos novos e padrão, temas no HTML,
 * clássico intocado, geometria do cartão idêntica entre temas e leitura
 * sintética do cartão com o entorno novo.
 */
class PhaseR4Test {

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

    private fun assessmentWith(style: ExamStyle): Assessment = Assessment(
        id = "r4-teste",
        title = "Prova R4",
        school = "Escola Teste",
        subject = "Matemática",
        className = "9º A",
        style = style,
        questions = (1..12).map { mc("q$it", 5, it % 5) } + Question(
            id = "q13",
            type = QuestionType.TRUE_FALSE,
            content = contentOf("Julgue os itens."),
            tfItems = listOf(
                TfItem(id = "q13-i1", content = contentOf("Item um."), answer = true),
                TfItem(id = "q13-i2", content = contentOf("Item dois."), answer = false),
            ),
        ) + Question(
            id = "q14",
            type = QuestionType.DISCURSIVE,
            content = contentOf("Explique com suas palavras."),
            discursiveLines = 6,
        ),
    )

    private fun template(name: String) = builtinTemplates().first { it.name == name }

    // ------------------------------------------------------------- modelos

    @Test
    fun modelosNovosEPadrao() {
        val templates = builtinTemplates()
        assertEquals(
            listOf(
                "Expressiva", "Expressiva econômica", "ENEM clássica",
                "Escolar acolhedora", "ENEM", "Escolar", "Concurso C/E",
                "Fonte ampliada", "Alto contraste",
            ),
            templates.map { it.name },
        )
        assertEquals("expressiva", template("Expressiva").style.printTheme)
        assertEquals("#4B44A6", template("Expressiva").style.accentColor)
        assertEquals("economica", template("Expressiva econômica").style.printTheme)
        assertEquals("#000000", template("Expressiva econômica").style.accentColor)
        // Econômica com as métricas do ENEM atual (empatar páginas).
        val enem = template("ENEM").style
        val eco = template("Expressiva econômica").style
        assertEquals(enem.columns, eco.columns)
        assertEquals(enem.fontFamily, eco.fontFamily)
        assertEquals(enem.baseFontSizePt, eco.baseFontSizePt, 0.001)
        assertEquals(enem.marginLeftMm, eco.marginLeftMm, 0.001)
        assertEquals(enem.questionSpacingMm, eco.questionSpacingMm, 0.001)
        assertEquals("enem-classica", template("ENEM clássica").style.printTheme)
        assertEquals("acolhedora", template("Escolar acolhedora").style.printTheme)
        assertEquals(1, template("Escolar acolhedora").style.columns)
        // Atuais clássicos intactos; mantidos com hierarquia revisada.
        assertEquals("classico", template("ENEM").style.printTheme)
        assertEquals("classico", template("Escolar").style.printTheme)
        for (name in listOf("Concurso C/E", "Fonte ampliada", "Alto contraste")) {
            assertEquals(name, "expressiva", template(name).style.printTheme)
        }
        // Margens seguras nos modelos novos (nada essencial a < 8 mm).
        for (t in templates.take(4)) {
            assertTrue(t.name, t.style.marginTopMm >= 8.0)
            assertTrue(t.name, t.style.marginBottomMm >= 8.0)
            assertTrue(t.name, t.style.marginLeftMm >= 8.0)
            assertTrue(t.name, t.style.marginRightMm >= 8.0)
        }
        // Avaliação nova nasce Expressiva; ExamStyle puro continua clássico.
        val fresh = Assessment()
        assertEquals("Expressiva", fresh.appliedTemplateName)
        assertEquals(template("Expressiva").style, fresh.style)
        assertEquals("classico", ExamStyle().printTheme)
        assertEquals(0.0, ExamStyle().correctorMarginMm, 0.001)
    }

    @Test
    fun jsonAntigoLeClassicoENovoFazIdaEVolta() {
        // JSON de estilo anterior à R4 (sem printTheme/correctorMarginMm).
        val old = ExamStyle.fromJson(
            mapOf("columns" to 2, "accentColor" to "#1a3a5c", "marginMm" to 15.0),
        )
        assertEquals("classico", old.printTheme)
        assertEquals(0.0, old.correctorMarginMm, 0.001)
        // Ida e volta dos campos novos.
        val style = template("Expressiva").style
        val back = ExamStyle.fromJson(style.toJson())
        assertEquals(style, back)
        // Avaliação antiga gravada não muda de tema ao reler.
        val stored = assessmentWith(ExamStyle())
            .copy(appliedTemplateName = "").toJsonString()
        val reread = Assessment.fromJsonString(stored)
        assertEquals("classico", reread.style.printTheme)
        assertEquals("", reread.appliedTemplateName)
    }

    // ---------------------------------------------------------------- HTML

    @Test
    fun classicoSemTemaNovoEExpressivaComTema() {
        val generator = HtmlGenerator { null }
        val classic = assessmentWith(template("ENEM").style)
        val classicHtml = generator.render(
            classic, VersionGenerator.generate(classic, "A"),
            teacher = false, preview = false,
        )
        assertFalse(classicHtml.contains("themed"))
        assertFalse(classicHtml.contains("theme-"))
        assertFalse(classicHtml.contains("corrector-margin"))
        assertFalse(classicHtml.contains("version-seal"))

        val expressiva = assessmentWith(template("Expressiva").style)
        val html = generator.render(
            expressiva, VersionGenerator.generate(expressiva, "A"),
            teacher = false, preview = false,
        )
        assertTrue(html.contains("themed theme-expressiva"))
        assertTrue(html.contains("corrector-margin"))
        // Personalização continua: colunas e acento do modelo no CSS.
        assertTrue(html.contains("column-count: 2"))
        assertTrue(html.contains("#4B44A6"))

        // Econômica: preto e branco puro no tema (sem violeta da marca).
        val eco = assessmentWith(template("Expressiva econômica").style)
        val ecoHtml = generator.render(
            eco, VersionGenerator.generate(eco, "A"),
            teacher = false, preview = false,
        )
        assertTrue(ecoHtml.contains("theme-economica"))
        assertFalse(ecoHtml.contains("#4B44A6"))
        assertFalse(ecoHtml.lowercase().contains("#4b44a6"))

        // Professor nos temas novos: gabarito com selo de versão.
        val teacherHtml = generator.render(
            expressiva, VersionGenerator.generate(expressiva, "A"),
            teacher = true, preview = false,
        )
        assertTrue(teacherHtml.contains("version-seal"))
        assertTrue(teacherHtml.contains("Gabarito"))
    }

    @Test
    fun relatorioNovoComHeroiEBarras() {
        val generator = HtmlGenerator { null }
        val a = assessmentWith(template("Expressiva").style)
        val exam = VersionGenerator.generate(a, "A")
        val rows = CardLayoutEngine.rowsFor(exam)
        val results = (1..3).map { s ->
            CorrectionResult(
                assessmentId = a.id, version = "A",
                studentName = "Aluno $s", studentCode = "100$s",
                answers = rows.map { row ->
                    RowAnswer(
                        questionId = row.questionId, itemId = row.itemId,
                        selectedAltIds = row.correctAltIds,
                        selectedValue = row.correctIndices.firstOrNull() ?: -1,
                    )
                },
            )
        }
        val html = generator.renderReport(a, results, preview = false)
        assertTrue(html.contains("report-hero"))
        assertTrue(html.contains("bar-fill"))
        // Clássico: relatório anterior, sem herói nem barras.
        val classic = assessmentWith(ExamStyle())
        val classicHtml = generator.renderReport(classic, results, preview = false)
        assertFalse(classicHtml.contains("report-hero"))
        assertFalse(classicHtml.contains("bar-fill"))
    }

    // --------------------------------------------------------------- cartão

    @Test
    fun geometriaDoCartaoIdenticaEntreTemas() {
        val classic = assessmentWith(template("ENEM").style)
        val expressiva = assessmentWith(template("Expressiva").style)
        val examC = VersionGenerator.generate(classic, "B")
        val examE = VersionGenerator.generate(expressiva, "B")
        val layoutC = CardLayoutEngine.layouts(classic, examC).single()
        val layoutE = CardLayoutEngine.layouts(expressiva, examE).single()
        // Bolhas, código, versão, QR e payload: idênticos.
        assertEquals(layoutC.bubbles, layoutE.bubbles)
        assertEquals(layoutC.codeBubbles, layoutE.codeBubbles)
        assertEquals(layoutC.versionBubbles, layoutE.versionBubbles)
        assertTrue(layoutC.qrRect.contentEquals(layoutE.qrRect))
        assertEquals(layoutC.payload, layoutE.payload)
        assertEquals(layoutC.rows.size, layoutE.rows.size)
        // Marcadores aprovados, nos dois temas.
        for (layout in listOf(layoutC, layoutE)) {
            val markers = layout.drawCommands.filterIsInstance<DrawCmd.FillRect>()
                .filter { it.colorHex == null }
            for (m in Geometry.MARKERS) {
                assertTrue(
                    "marcador ${m.cx},${m.cy}",
                    markers.any {
                        it.x == m.cx - m.size / 2 && it.y == m.cy - m.size / 2 &&
                            it.w == m.size && it.h == m.size
                    },
                )
            }
        }
        // Clássico sem nenhum comando colorido/arredondado (desenho antigo).
        assertTrue(layoutC.drawCommands.all { cmd ->
            when (cmd) {
                is DrawCmd.FillRect -> cmd.colorHex == null && cmd.cornerRadius == 0.0
                is DrawCmd.StrokeRect -> cmd.colorHex == null && cmd.cornerRadius == 0.0
                is DrawCmd.StrokeCircle -> cmd.colorHex == null && cmd.fillColorHex == null
                is DrawCmd.Line -> cmd.colorHex == null
                is DrawCmd.Text -> cmd.colorHex == null
            }
        })
        // Entorno novo existe e o exemplo certo/errado está rotulado.
        val texts = layoutE.drawCommands.filterIsInstance<DrawCmd.Text>().map { it.text }
        assertTrue(texts.contains("CARTÃO-RESPOSTA"))
        assertTrue(texts.contains("certo"))
        assertTrue(texts.contains("errado"))
        assertTrue(layoutE.drawCommands.any {
            it is DrawCmd.FillRect && it.colorHex != null
        })
        // Nenhum elemento novo dentro da área dos marcadores: comandos
        // coloridos ficam longe dos quadrados dos cantos.
        for (cmd in layoutE.drawCommands) {
            val (x, y, w, h) = when (cmd) {
                is DrawCmd.FillRect -> listOf(cmd.x, cmd.y, cmd.w, cmd.h)
                is DrawCmd.StrokeRect -> listOf(cmd.x, cmd.y, cmd.w, cmd.h)
                else -> continue
            }
            val colored = when (cmd) {
                is DrawCmd.FillRect -> cmd.colorHex != null
                is DrawCmd.StrokeRect -> cmd.colorHex != null
                else -> false
            }
            if (!colored) continue
            for (m in Geometry.MARKERS) {
                val overlapX = x < m.cx + m.size / 2 + 4 && x + w > m.cx - m.size / 2 - 4
                val overlapY = y < m.cy + m.size / 2 + 4 && y + h > m.cy - m.size / 2 - 4
                assertFalse("entorno encosta no marcador", overlapX && overlapY)
            }
        }
    }

    @Test
    fun leituraSinteticaComEntornoNovo() {
        val a = assessmentWith(template("Expressiva").style)
        val exam = VersionGenerator.generate(a, "B")
        val layout = CardLayoutEngine.layouts(a, exam).single()
        val fills = mutableListOf<Geometry.Bubble>()
        layout.rows.forEachIndexed { index, row ->
            if (index > 0) fills += layout.bubbles[index][row.correctIndices[0]]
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
        assertEquals(1, reading.version.answer)
        assertEquals(listOf(1, 2, 3, 4), reading.code.map { it.answer })
        assertEquals(GroupStatus.BLANK, reading.rows[0].status)
        for (index in 1 until layout.rows.size) {
            assertEquals(
                "linha ${layout.rows[index].label}",
                layout.rows[index].correctIndices[0],
                reading.rows[index].answer,
            )
            assertEquals(GroupStatus.OK, reading.rows[index].status)
        }
    }

    @Test
    fun amostraAplicaModelosNovos() {
        val sample = sampleAssessment(now = 42L)
        for (name in listOf(
            "Expressiva", "Expressiva econômica", "ENEM clássica",
            "Escolar acolhedora",
        )) {
            val applied = sample.applyTemplate(template(name))
            assertEquals(name, applied.appliedTemplateName)
            assertEquals(template(name).style, applied.style)
        }
    }

    // ---------- rasterização com cor virando cinza (luminância) ----------

    private fun renderCard(
        layout: CardLayout,
        fills: List<Geometry.Bubble>,
    ): GrayImage {
        val scale = 2.0
        val w = (Geometry.CARD_W * scale).toInt()
        val h = (Geometry.CARD_H * scale).toInt()
        val img = GrayImage(w, h, IntArray(w * h) { 248 })
        fun set(x: Int, y: Int, gray: Int) {
            if (x in 0 until img.width && y in 0 until img.height) {
                val idx = y * img.width + x
                if (gray < img.px[idx]) img.px[idx] = gray
            }
        }
        fun fillRect(x: Double, y: Double, rw: Double, rh: Double, gray: Int) {
            for (yy in y.toInt()..(y + rh).toInt()) {
                for (xx in x.toInt()..(x + rw).toInt()) set(xx, yy, gray)
            }
        }
        fun disc(cx: Double, cy: Double, r: Double, gray: Int) {
            for (yy in (cy - r).toInt()..(cy + r).toInt()) {
                for (xx in (cx - r).toInt()..(cx + r).toInt()) {
                    if (hypot(xx - cx, yy - cy) <= r) set(xx, yy, gray)
                }
            }
        }
        for (cmd in layout.drawCommands) {
            when (cmd) {
                is DrawCmd.FillRect -> fillRect(
                    cmd.x * scale, cmd.y * scale, cmd.w * scale, cmd.h * scale,
                    CardArt.grayOfHex(cmd.colorHex) ?: 25,
                )
                is DrawCmd.StrokeRect -> {
                    val t = max(1.0, cmd.lineWidth * scale)
                    val gray = CardArt.grayOfHex(cmd.colorHex) ?: 40
                    fillRect(cmd.x * scale, cmd.y * scale, cmd.w * scale, t, gray)
                    fillRect(
                        cmd.x * scale, (cmd.y + cmd.h) * scale - t,
                        cmd.w * scale, t, gray,
                    )
                    fillRect(cmd.x * scale, cmd.y * scale, t, cmd.h * scale, gray)
                    fillRect(
                        (cmd.x + cmd.w) * scale - t, cmd.y * scale,
                        t, cmd.h * scale, gray,
                    )
                }
                is DrawCmd.StrokeCircle -> {
                    cmd.fillColorHex?.let {
                        disc(
                            cmd.cx * scale, cmd.cy * scale, cmd.r * scale,
                            CardArt.grayOfHex(it) ?: 25,
                        )
                    }
                    val thickness = max(1.2, cmd.lineWidth * scale)
                    val gray = CardArt.grayOfHex(cmd.colorHex) ?: 40
                    val extent = cmd.r * scale + thickness
                    for (yy in (cmd.cy * scale - extent).toInt()..
                        (cmd.cy * scale + extent).toInt()) {
                        for (xx in (cmd.cx * scale - extent).toInt()..
                            (cmd.cx * scale + extent).toInt()) {
                            val d = hypot(xx - cmd.cx * scale, yy - cmd.cy * scale)
                            if (d in (cmd.r * scale - thickness / 2)..
                                (cmd.r * scale + thickness / 2)
                            ) {
                                set(xx, yy, gray)
                            }
                        }
                    }
                }
                is DrawCmd.Line -> {
                    val gray = CardArt.grayOfHex(cmd.colorHex) ?: 60
                    val len = hypot(cmd.x2 - cmd.x1, cmd.y2 - cmd.y1)
                    val steps = max(1.0, len * 2).toInt()
                    for (i in 0..steps) {
                        val t = i.toDouble() / steps
                        if (cmd.dashed && (t * len % 14) > 8) continue
                        disc(
                            (cmd.x1 + (cmd.x2 - cmd.x1) * t) * scale,
                            (cmd.y1 + (cmd.y2 - cmd.y1) * t) * scale,
                            max(1.0, cmd.lineWidth * scale) / 2, gray,
                        )
                    }
                }
                is DrawCmd.Text -> {
                    val gray = CardArt.grayOfHex(cmd.colorHex)
                        ?: if (cmd.gray > 0) cmd.gray else 45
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
                        if (ch != ' ') {
                            fillRect(x, yTop, charW * 0.72, size * 0.72, gray)
                        }
                        x += charW
                    }
                }
            }
        }
        for (bubble in fills) {
            disc(bubble.x * scale, bubble.y * scale, bubble.r * scale * 0.92, 45)
        }
        return img
    }
}
