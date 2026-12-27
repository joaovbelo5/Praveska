package br.praveska

import br.praveska.eq.EqNode
import br.praveska.eq.nodeAt
import br.praveska.eq.replaceAt
import br.praveska.html.HtmlGenerator
import br.praveska.model.Alternative
import br.praveska.model.Assessment
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.Segment
import br.praveska.model.TfItem
import br.praveska.model.VersionGenerator
import br.praveska.model.contentOf
import br.praveska.model.sampleAssessment
import br.praveska.ui.PdfExportLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PraveskaTest {

    private fun mcQuestion(correctIndex: Int, alts: Int = 5): Question = Question(
        type = QuestionType.MULTIPLE_CHOICE,
        content = contentOf("Questão de teste"),
        alternatives = List(alts) { i ->
            Alternative(content = contentOf("alternativa $i"), correct = i == correctIndex)
        },
    )

    @Test
    fun embaralhamentoMantemCorretaCorreta() {
        val assessment = Assessment(
            questions = (0 until 12).map { mcQuestion(it % 5) } + listOf(
                Question(
                    type = QuestionType.TRUE_FALSE,
                    content = contentOf("Julgue"),
                    tfItems = listOf(
                        TfItem(content = contentOf("a"), answer = true),
                        TfItem(content = contentOf("b"), answer = false),
                        TfItem(content = contentOf("c"), answer = true),
                    ),
                ),
                Question(type = QuestionType.DISCURSIVE, content = contentOf("Explique")),
            ),
        )
        for (version in VersionGenerator.VERSIONS) {
            val exam = VersionGenerator.generate(assessment, version)
            assertEquals(assessment.questions.size, exam.questions.size)
            // Discursiva sempre por último.
            assertEquals(QuestionType.DISCURSIVE, exam.questions.last().question.type)
            for (sq in exam.questions) {
                when (sq.question.type) {
                    QuestionType.MULTIPLE_CHOICE -> {
                        val originalCorrect = sq.question.alternatives
                            .filter { it.correct }.map { it.id }.toSet()
                        val shuffledCorrect = sq.alternatives
                            .filter { it.correct }.map { it.id }.toSet()
                        assertEquals(originalCorrect, shuffledCorrect)
                        assertEquals(
                            sq.question.alternatives.map { it.id }.toSet(),
                            sq.alternatives.map { it.id }.toSet(),
                        )
                        // A letra do gabarito aponta para a alternativa correta.
                        val letters = sq.correctLetters()
                        assertEquals(1, letters.size)
                        val idx = letters[0][0] - 'A'
                        assertTrue(sq.alternatives[idx].correct)
                    }
                    QuestionType.TRUE_FALSE -> {
                        assertEquals(
                            sq.question.tfItems.map { it.id }.toSet(),
                            sq.tfItems.map { it.id }.toSet(),
                        )
                        val key = sq.answerKeyText().split(" ")
                        sq.tfItems.forEachIndexed { i, item ->
                            assertEquals(
                                if (item.answer) "C" else "E", key[i],
                            )
                        }
                    }
                    QuestionType.DISCURSIVE -> Unit
                }
            }
        }
    }

    @Test
    fun embaralhamentoDeterministicoPorSemente() {
        val assessment = Assessment(questions = (0 until 15).map { mcQuestion(it % 5) })
        val a1 = VersionGenerator.generate(assessment, "B")
        val a2 = VersionGenerator.generate(assessment, "B")
        assertEquals(
            a1.questions.map { it.question.id },
            a2.questions.map { it.question.id },
        )
        assertEquals(
            a1.questions.map { sq -> sq.alternatives.map { it.id } },
            a2.questions.map { sq -> sq.alternatives.map { it.id } },
        )
        // Versões diferentes embaralham diferente (com 15 questões, é o esperado).
        val c = VersionGenerator.generate(assessment, "C")
        assertNotEquals(
            a1.questions.map { it.question.id },
            c.questions.map { it.question.id },
        )
        // Original não embaralha.
        val original = VersionGenerator.generate(assessment, VersionGenerator.ORIGINAL)
        assertEquals(
            assessment.questions.map { it.id },
            original.questions.map { it.question.id },
        )
    }

    @Test
    fun serializacaoIdaEVoltaCompleta() {
        val original = sampleAssessment(now = 123456789L)
        val restored = Assessment.fromJsonString(original.toJsonString())
        assertEquals(original, restored)
        // Duplicar gera ids novos e mantém o conteúdo.
        val copy = original.duplicated(now = 999L)
        assertNotEquals(original.id, copy.id)
        assertEquals(original.questions.size, copy.questions.size)
        assertTrue(copy.title.endsWith("(cópia)"))
        assertNotEquals(original.questions[0].id, copy.questions[0].id)
    }

    @Test
    fun serializacaoToleraCamposFuturos() {
        val json = """
            {"id":"x1","schemaVersion":1,"title":"T","campoFuturo":{"a":1},
             "style":{"columns":1,"modeloFuturo":"enem"},
             "questions":[{"type":"MULTIPLE_CHOICE","content":[],
               "alternatives":[{"content":[],"correct":true}]}]}
        """.trimIndent()
        val restored = Assessment.fromJsonString(json)
        assertEquals("T", restored.title)
        assertEquals(1, restored.style.columns)
        // Campos desconhecidos sobrevivem à regravacão.
        val again = Assessment.fromJsonString(restored.toJsonString())
        assertEquals(restored, again)
        assertTrue(restored.toJsonString().contains("campoFuturo"))
        assertTrue(restored.toJsonString().contains("modeloFuturo"))
    }

    @Test
    fun editorVisualGeraLatex() {
        val frac = EqNode.Frac(EqNode.Text("-b"), EqNode.Text("2a"))
        assertEquals("\\frac{-b}{2a}", frac.toLatex())

        val sup = EqNode.Sup(EqNode.Text("x"), EqNode.Text("2"))
        assertEquals("{x}^{2}", sup.toLatex())

        val sqrt = EqNode.Sqrt(EqNode.Text("2"), EqNode.Text("3"))
        assertEquals("\\sqrt[3]{2}", sqrt.toLatex())

        val sum = EqNode.BigOp("\\sum", EqNode.Text("i=1"), EqNode.Text("n"), EqNode.Text("i"))
        assertEquals("\\sum_{i=1}^{n} i", sum.toLatex())

        val lim = EqNode.BigOp("\\lim", EqNode.Text("x \\to 0"), EqNode.Text(), EqNode.Text("f(x)"))
        assertEquals("\\lim\\limits_{x \\to 0} f(x)", lim.toLatex())

        val matrix = EqNode.Matrix(
            2, 2,
            listOf(EqNode.Text("1"), EqNode.Text("2"), EqNode.Text("3"), EqNode.Text("4")),
        )
        assertEquals(
            "\\begin{pmatrix} 1 & 2 \\\\ 3 & 4 \\end{pmatrix}",
            matrix.toLatex(),
        )

        val system = EqNode.SystemEq(listOf(EqNode.Text("x+y=1"), EqNode.Text("x-y=0")))
        assertEquals("\\begin{cases} x+y=1 \\\\ x-y=0 \\end{cases}", system.toLatex())

        // Espaço vazio vira quadradinho visível, nunca some.
        assertEquals("\\frac{\\square}{\\square}", EqNode.Frac().toLatex())

        // Árvore serializa e volta igual; replaceAt/nodeAt funcionam.
        val tree = EqNode.Row(listOf(EqNode.Text("x ="), frac))
        val restored = EqNode.fromJsonString(tree.toJsonString())
        assertEquals(tree, restored)
        assertEquals(frac, tree.nodeAt(listOf(1)))
        val changed = tree.replaceAt(listOf(1, 0), EqNode.Text("b"))
        assertEquals("x = \\frac{b}{2a}", changed.toLatex())
    }

    @Test
    fun htmlEscapaTextoEGeraEstrutura() {
        val assessment = Assessment(
            title = "Prova <script>alert(1)</script>",
            school = "Escola & Cia",
            subject = "Matemática",
            instructions = contentOf("Use **caneta** azul.\n- Item um\n- Item dois"),
            questions = listOf(
                Question(
                    type = QuestionType.MULTIPLE_CHOICE,
                    content = listOf(
                        Segment.Text("Quanto é "),
                        Segment.Equation("2+2"),
                        Segment.Text("? <b>não é HTML</b>"),
                    ),
                    alternatives = listOf(
                        Alternative(content = contentOf("3")),
                        Alternative(content = contentOf("4"), correct = true),
                    ),
                    resolution = contentOf("2+2 = **4**."),
                ),
                Question(
                    type = QuestionType.DISCURSIVE,
                    content = contentOf("Explique."),
                    discursiveLines = 6,
                ),
            ),
            essay = sampleAssessment().essay,
        )
        val generator = HtmlGenerator { null }
        val exam = VersionGenerator.generate(assessment, "A")

        val student = generator.render(assessment, exam, teacher = false, preview = false)
        // Texto do usuário escapado, sem injeção de HTML/script.
        assertFalse(student.contains("<script>alert"))
        assertTrue(student.contains("&lt;script&gt;"))
        assertTrue(student.contains("Escola &amp; Cia"))
        assertTrue(student.contains("&lt;b&gt;não é HTML&lt;/b&gt;"))
        // Marcação leve vira HTML.
        assertTrue(student.contains("<strong>caneta</strong>"))
        assertTrue(student.contains("<li>Item um</li>"))
        // Equação vai como data-latex para o KaTeX.
        assertTrue(student.contains("data-latex=\"2+2\""))
        // Capa, versão, colunas e redação.
        assertTrue(student.contains("Versão A"))
        assertTrue(student.contains("column-count: 2"))
        assertTrue(student.contains("Proposta de redação"))
        assertTrue(student.contains("Folha de rascunho"))
        assertTrue(student.contains("Folha definitiva"))
        // Aluno não vê gabarito nem resolução.
        assertFalse(student.contains("Gabarito"))
        assertFalse(student.contains("Resolução"))
        assertFalse(student.contains("class=\"correct-mark\""))

        val teacher = generator.render(assessment, exam, teacher = true, preview = false)
        assertTrue(teacher.contains("VERSÃO DO PROFESSOR"))
        // R4: avaliação nova nasce no tema Expressiva, gabarito com selo.
        assertTrue(teacher.contains("Gabarito"))
        assertTrue(teacher.contains("version-seal"))
        assertTrue(teacher.contains("Resolução"))
        assertTrue(teacher.contains("class=\"correct-mark\""))

        // Pré-visualização pagina; impressão usa CSS de página.
        val preview = generator.render(assessment, exam, teacher = false, preview = true)
        assertTrue(preview.contains("paginate()"))
        assertTrue(student.contains("@page"))
    }

    @Test
    fun htmlDaAvaliacaoDeExemplo() {
        val assessment = sampleAssessment()
        val generator = HtmlGenerator { id -> "file:///imagens/$id.jpg" }
        val exam = VersionGenerator.generate(assessment, "A")
        val html = generator.render(assessment, exam, teacher = true, preview = false)
        assertTrue(html.contains("fórmula de Bhaskara"))
        assertTrue(html.contains("exemplo-grafico.jpg"))
        assertTrue(html.contains("Quantidade de alunos por nota"))
        assertTrue(html.contains("O uso do celular na sala de aula"))
        // Equação visual da amostra gera o LaTeX da fração.
        assertTrue(html.contains("\\frac{-b"))
    }

    @Test
    fun exportacaoPdfFatiaFolhasEPreparaHtml() {
        // Folha exatamente A4 (210x297mm em px CSS): uma fatia só.
        val a4 = PdfExportLogic.CssRect(0.0, 0.0, 793.7, 1122.5)
        val single = PdfExportLogic.slicesForPage(0, a4)
        assertEquals(1, single.size)
        assertEquals(1122.5, single[0].heightCss, 0.01)

        // Folha alta (2,5x o A4): três fatias, a última com metade da altura.
        val tall = PdfExportLogic.CssRect(0.0, 0.0, 793.7, 1122.5 * 2.5)
        val slices = PdfExportLogic.slicesForPage(2, tall)
        assertEquals(3, slices.size)
        assertTrue(slices.all { it.pageIndex == 2 })
        assertEquals(0.0, slices[0].topCss, 0.01)
        assertEquals(1122.5, slices[1].topCss, 1.0)
        assertEquals(1122.5 / 2, slices[2].heightCss, 1.0)
        // As fatias cobrem a folha inteira sem buraco.
        assertEquals(tall.height, slices.sumOf { it.heightCss }, 0.01)

        // Bitmap da fatia inteira é ~300 dpi; meia fatia, metade da altura.
        val (fullW, fullH) = PdfExportLogic.bitmapSizeForSlice(793.7, 1122.5)
        assertEquals(2480, fullW)
        assertEquals(3508, fullH)
        val (_, halfH) = PdfExportLogic.bitmapSizeForSlice(793.7, 1122.5 / 2)
        assertEquals(1754, halfH)
        assertEquals(842f, PdfExportLogic.destHeightPt(3508), 0.01f)
        assertEquals(421f, PdfExportLogic.destHeightPt(1754), 0.01f)

        // Nome de arquivo seguro, sempre .pdf.
        assertEquals(
            "Prova de Matemática — Versão A.pdf",
            PdfExportLogic.sanitizePdfFileName("Prova de Matemática — Versão A"),
        )
        assertEquals(
            "a b c.pdf",
            PdfExportLogic.sanitizePdfFileName("a/b\\c.pdf"),
        )
        assertEquals("Praveska.pdf", PdfExportLogic.sanitizePdfFileName("  ///  "))

        // HTML de exportação: viewport fixa no A4 e sem fundo/sombra da prévia.
        val prepared = PdfExportLogic.prepareExportHtml(
            "<html><head><meta name=\"viewport\" " +
                "content=\"width=device-width, initial-scale=1\"></head>" +
                "<body class=\"preview\"></body></html>",
        )
        assertTrue(prepared.contains("width=794, initial-scale=1"))
        assertFalse(prepared.contains("width=device-width"))
        assertTrue(prepared.contains("box-shadow:none"))
        assertTrue(prepared.indexOf("box-shadow:none") < prepared.indexOf("</head>"))

        // Cabeçalho/rodapé aparecem também nas folhas da pré-visualização
        // (é delas que o PDF salvo/compartilhado é desenhado).
        val assessment = sampleAssessment().copy(
            style = sampleAssessment().style.copy(
                headerText = "Cabeçalho {disciplina}",
                footerText = "Rodapé da prova",
            ),
        )
        val preview = HtmlGenerator { null }.render(
            assessment,
            VersionGenerator.generate(assessment, "A"),
            teacher = false,
            preview = true,
        )
        assertTrue(preview.contains("data-header=\"Cabeçalho"))
        assertTrue(preview.contains("data-footer=\"Rodapé da prova\""))
        assertTrue(preview.contains("export-header"))

        // Documentos de folha única (correção da 0.2.2): um documento por
        // fatia, na ordem, cada um contendo só a sua folha — a captura
        // sequencial nunca desenha a folha errada nem repete a última.
        val head = "<title>Prova</title><style>.page{width:210mm}</style>"
        val sheets = listOf(
            "<div class=\"page\">folha-um</div>",
            "<div class=\"page tall\">folha-dois</div>",
        )
        val docSlices = PdfExportLogic.slicesForPages(
            listOf(
                PdfExportLogic.CssRect(0.0, 0.0, 793.7, 1122.5),
                PdfExportLogic.CssRect(0.0, 1122.5, 793.7, 1122.5 * 2.5),
            ),
        )
        val docs = PdfExportLogic.singleSheetDocuments(head, sheets, docSlices)
        // Folha normal (1 fatia) + folha alta de 2,5x (3 fatias).
        assertEquals(4, docs.size)
        assertEquals(listOf(0, 1, 1, 1), docSlices.map { it.pageIndex })
        assertTrue(docs[0].contains("folha-um"))
        assertFalse(docs[0].contains("folha-dois"))
        docs.drop(1).forEach { doc ->
            assertTrue(doc.contains("folha-dois"))
            assertFalse(doc.contains("folha-um"))
        }
        // Cada documento reaproveita o head e sinaliza quando está pronto.
        docs.forEach { doc ->
            assertTrue(doc.contains("<title>Prova</title>"))
            assertTrue(doc.contains("width=794, initial-scale=1"))
            assertTrue(doc.contains("__praveskaSheetReady"))
        }
        // Primeira fatia sem deslocamento; fatias seguintes da folha alta
        // deslocadas para cima na proporção do A4.
        assertTrue(docs[0].contains("translateY(-0.00px)"))
        assertTrue(docs[1].contains("translateY(-0.00px)"))
        assertTrue(docs[2].contains("translateY(-1122."))
        assertTrue(docs[3].contains("translateY(-2245."))
    }
}
