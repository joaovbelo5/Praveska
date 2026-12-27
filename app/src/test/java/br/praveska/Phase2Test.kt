package br.praveska

import br.praveska.html.HtmlGenerator
import br.praveska.model.Alternative
import br.praveska.model.Assessment
import br.praveska.model.BankFilter
import br.praveska.model.BankQuestion
import br.praveska.model.CoverElement
import br.praveska.model.ExamStyle
import br.praveska.model.ExamTemplate
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.Segment
import br.praveska.model.TfItem
import br.praveska.model.Transfer
import br.praveska.model.VersionGenerator
import br.praveska.model.applyTemplate
import br.praveska.model.builtinTemplates
import br.praveska.model.contentOf
import br.praveska.model.filterBank
import br.praveska.model.sampleAssessment
import br.praveska.ui.PdfExportLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Testes da Fase 2 (personalização total). */
class Phase2Test {

    @Test
    fun jsonDaFase1MigraSemPerderNada() {
        // JSON exatamente como a Fase 1 gravava (schemaVersion 1, margem única).
        val fase1 = """
            {"id":"abc","schemaVersion":1,"title":"Prova antiga",
             "school":"Escola X","subject":"Matemática","className":"9A",
             "customFields":{"Coordenador":"Maria"},
             "style":{"columns":1,"fontFamily":"sans","baseFontSizePt":12.0,
               "lineHeight":1.4,"marginMm":20.0,"accentColor":"#14532d",
               "showCover":true,"questionLabel":"Item",
               "headerText":"{escola}","footerText":""},
             "questions":[{"id":"q1","type":"MULTIPLE_CHOICE",
               "content":[{"kind":"text","text":"2+2?"}],
               "alternatives":[{"id":"a1","content":[{"kind":"text","text":"4"}],
                 "correct":true}]}],
             "essay":{"enabled":false}}
        """.trimIndent()
        val restored = Assessment.fromJsonString(fase1)
        assertEquals("Prova antiga", restored.title)
        assertEquals(1, restored.style.columns)
        assertEquals("sans", restored.style.fontFamily)
        assertEquals(12.0, restored.style.baseFontSizePt, 0.001)
        // Margem única vira as quatro margens.
        assertEquals(20.0, restored.style.marginTopMm, 0.001)
        assertEquals(20.0, restored.style.marginBottomMm, 0.001)
        assertEquals(20.0, restored.style.marginLeftMm, 0.001)
        assertEquals(20.0, restored.style.marginRightMm, 0.001)
        // Parâmetros novos nos padrões que reproduzem o visual da Fase 1.
        assertEquals("a4", restored.style.pageSize)
        assertEquals(210.0, restored.style.pageWidthMm, 0.001)
        assertEquals(297.0, restored.style.pageHeightMm, 0.001)
        assertEquals(CoverElement.LABELS.size, restored.style.coverElements.size)
        assertTrue(restored.style.coverElements.all { it.visible })
        assertEquals("Maria", restored.customFields["Coordenador"])
        // Regravar e reler é estável.
        assertEquals(restored, Assessment.fromJsonString(restored.toJsonString()))
    }

    @Test
    fun estiloEModeLOSerializamIdaEVolta() {
        val style = ExamStyle(
            pageSize = "oficio", landscape = true, columns = 1,
            columnGapMm = 10.0, showColumnRule = false,
            marginTopMm = 10.0, marginBottomMm = 12.0,
            marginLeftMm = 14.0, marginRightMm = 16.0,
            fontFamily = "custom:fonte-1", customFontName = "Minha Fonte",
            baseFontSizePt = 13.0, coverTitleSizePt = 24.0,
            questionSizePt = 14.0, alternativesSizePt = 12.0,
            accentColor = "#7c2d12", textColor = "#222222",
            backgroundColor = "#f7f3e8",
            watermarkText = "RASCUNHO", watermarkOpacity = 0.12,
            borderStyle = "double",
            coverElements = listOf(
                CoverElement("title"), CoverElement("logo", visible = false),
                CoverElement("studentFields"), CoverElement("school"),
                CoverElement("version"), CoverElement("meta"),
                CoverElement("info"), CoverElement("customFields"),
                CoverElement("instructions"),
            ),
            studentNumberField = true, studentSignatureField = true,
            questionNumberStyle = "q", questionSeparator = "box",
            questionSpacingMm = 9.0, pageBreakPerQuestion = true,
            showQuestionValue = false, sectionHeaderStyle = "underline",
            alternativeMarker = "circle", alternativeLayout = "grid2",
            alternativeSpacingMm = 2.5,
            headerText = "{escola}", footerText = "{titulo}",
            pageNumberPosition = "bottom-center",
            pageNumberFormat = "Página {pagina} de {total_paginas}",
            ruledLineHeightMm = 9.0, essayRuledStyle = "grid",
        )
        val restored = ExamStyle.fromJson(
            br.praveska.model.Json.parse(
                br.praveska.model.Json.stringify(style.toJson()),
            ),
        )
        assertEquals(style, restored)
        assertEquals(330.2, style.pageWidthMm, 0.001) // ofício paisagem
        assertEquals(215.9, style.pageHeightMm, 0.001)

        val template = ExamTemplate(name = "Meu modelo", style = style)
        assertEquals(template, ExamTemplate.fromJsonString(template.toJsonString()))
        val copy = template.duplicated()
        assertNotEquals(template.id, copy.id)
        assertFalse(copy.builtin)
        assertEquals(style, copy.style)
    }

    @Test
    fun aplicarModeloCopiaParametrosSemAmarrar() {
        val template = builtinTemplates().first { it.name == "Fonte ampliada" }
        val assessment = Assessment(title = "Prova").applyTemplate(template)
        assertEquals(template.style, assessment.style)
        assertEquals("Fonte ampliada", assessment.appliedTemplateName)
        // Editar a avaliação depois não altera o modelo, e vice-versa.
        val edited = assessment.copy(
            style = assessment.style.copy(baseFontSizePt = 11.0),
        )
        assertEquals(16.0, template.style.baseFontSizePt, 0.001)
        assertEquals(11.0, edited.style.baseFontSizePt, 0.001)
        // Os nove modelos prontos existem e são distintos.
        val names = builtinTemplates().map { it.name }
        assertEquals(
            listOf(
                "Expressiva", "Expressiva econômica", "ENEM clássica",
                "Escolar acolhedora", "ENEM", "Escolar", "Concurso C/E",
                "Fonte ampliada", "Alto contraste",
            ),
            names,
        )
        assertTrue(builtinTemplates().all { it.builtin })
    }

    @Test
    fun variaveisDeCabecalhoRodape() {
        val assessment = Assessment(
            title = "Prova 1", school = "Escola X", subject = "História",
            className = "9A", grade = "9º ano", term = "2º bimestre",
            teacher = "João", date = "15/03/2027", duration = "50 min",
            customFields = mapOf("Coordenador" to "Maria", "Turno" to "Manhã"),
        )
        val exam = VersionGenerator.generate(assessment, "B")
        val filled = HtmlGenerator.fillVariables(
            "{escola} · {disciplina} · {turma} · {serie} · {periodo} · " +
                "{professor} · {titulo} · Versão {versao} · {data} · {duracao} · " +
                "{campo:Coordenador} · {campo:Turno} · {campo:Inexistente}",
            assessment, exam,
        )
        assertEquals(
            "Escola X · História · 9A · 9º ano · 2º bimestre · João · " +
                "Prova 1 · Versão B · 15/03/2027 · 50 min · Maria · Manhã · ",
            filled,
        )
        // {pagina}/{total_paginas} ficam para o script sem página definida…
        val pending = HtmlGenerator.fillVariables(
            "Página {pagina} de {total_paginas}", assessment, exam,
        )
        assertEquals("Página {pagina} de {total_paginas}", pending)
        // …e são substituídos quando a página é conhecida.
        assertEquals(
            "Página 3 de 7",
            HtmlGenerator.fillVariables(
                "Página {pagina} de {total_paginas}", assessment, exam,
                page = "3", totalPages = "7",
            ),
        )
    }

    @Test
    fun bancoBuscaFiltraECopiaIndependente() {
        fun bankQ(
            text: String, subject: String, grade: String,
            difficulty: String, tags: List<String>,
            type: QuestionType = QuestionType.MULTIPLE_CHOICE,
        ) = BankQuestion(
            question = Question(
                type = type, content = contentOf(text), subject = subject,
                skill = "EF09MA01", difficulty = difficulty,
                alternatives = listOf(
                    Alternative(content = contentOf("sim"), correct = true),
                    Alternative(content = contentOf("não")),
                ),
            ),
            tags = tags, grade = grade,
        )
        val bank = listOf(
            bankQ("Resolva a equação do segundo grau", "Matemática", "9º ano",
                "média", listOf("equações", "revisão")),
            bankQ("Quem proclamou a República?", "História", "8º ano",
                "fácil", listOf("brasil")),
            bankQ("Explique a fotossíntese", "Ciências", "7º ano",
                "média", listOf("plantas"), QuestionType.DISCURSIVE),
        )
        assertEquals(1, bank.filterBank(BankFilter(search = "equação")).size)
        assertEquals(1, bank.filterBank(BankFilter(subject = "matem")).size)
        assertEquals(1, bank.filterBank(BankFilter(grade = "8º")).size)
        assertEquals(2, bank.filterBank(BankFilter(difficulty = "média")).size)
        assertEquals(1, bank.filterBank(BankFilter(tag = "revisão")).size)
        assertEquals(
            1,
            bank.filterBank(BankFilter(type = QuestionType.DISCURSIVE)).size,
        )
        assertEquals(3, bank.filterBank(BankFilter(skill = "EF09")).size)
        assertEquals(0, bank.filterBank(BankFilter(search = "geografia")).size)

        // Inserir cria cópia independente ligada ao original.
        val original = bank[0]
        val copy = original.copyForAssessment()
        assertNotEquals(original.question.id, copy.id)
        assertEquals(original.id, copy.bankId)
        assertNotEquals(
            original.question.alternatives[0].id, copy.alternatives[0].id,
        )
        assertEquals(original.question.content, copy.content)

        // Enviar ao banco também copia (ids novos, sem bankId).
        val sent = BankQuestion.fromQuestion(copy, listOf("nova"), "9º ano")
        assertNotEquals(copy.id, sent.question.id)
        assertEquals(null, sent.question.bankId)
        assertEquals(listOf("nova"), sent.tags)
        assertEquals(sent, BankQuestion.fromJsonString(sent.toJsonString()))
    }

    @Test
    fun exportarImportarAvaliacaoComImagemEFonte() {
        val assessment = sampleAssessment(now = 42L).copy(
            style = sampleAssessment().style.copy(
                fontFamily = "custom:fonte-1", customFontName = "Minha Fonte",
            ),
        )
        val imageIds = Transfer.referencedImageIds(assessment)
        assertTrue(imageIds.isNotEmpty())
        val media = imageIds.associateWith { byteArrayOf(1, 2, 3, 4) }
        val fonts = mapOf("fonte-1" to ("ttf" to byteArrayOf(0, 1, 0, 0, 9)))
        val bytes = Transfer.exportAssessment(assessment, media, fonts, exportedAt = 7L)
        assertEquals(Transfer.FORMAT_ASSESSMENT, Transfer.peekFormat(bytes))

        val bundle = Transfer.importAssessment(bytes)
        assertEquals(assessment, bundle.assessment)
        assertEquals(media.keys, bundle.media.keys)
        assertTrue(bundle.media.values.all { it.contentEquals(byteArrayOf(1, 2, 3, 4)) })
        assertEquals("ttf", bundle.fonts["fonte-1"]?.first)
        assertTrue(
            bundle.fonts["fonte-1"]!!.second.contentEquals(byteArrayOf(0, 1, 0, 0, 9)),
        )
        assertEquals("fonte-1", Transfer.referencedFontId(bundle.assessment.style))
    }

    @Test
    fun exportarImportarModeloComFonte() {
        val template = ExamTemplate(
            name = "Modelo da escola",
            style = ExamStyle(fontFamily = "custom:f2", customFontName = "Fonte X"),
        )
        val bytes = Transfer.exportTemplate(
            template, mapOf("f2" to ("otf" to byteArrayOf(5, 6, 7))),
        )
        assertEquals(Transfer.FORMAT_TEMPLATE, Transfer.peekFormat(bytes))
        val bundle = Transfer.importTemplate(bytes)
        assertEquals(template, bundle.template)
        assertEquals("otf", bundle.fonts["f2"]?.first)
    }

    @Test
    fun importarArquivoInvalidoOuFuturoDaErroAmigavel() {
        // Não é zip.
        try {
            Transfer.importAssessment("isto não é um arquivo".toByteArray())
            fail("deveria recusar arquivo que não é do Praveska")
        } catch (e: Transfer.TransferException) {
            assertTrue(e.message!!.contains("não é um arquivo do Praveska"))
        }
        // Modelo importado como avaliação (e vice-versa) orienta a tela certa.
        val templateBytes = Transfer.exportTemplate(ExamTemplate(name = "M"))
        try {
            Transfer.importAssessment(templateBytes)
            fail("deveria recusar modelo como avaliação")
        } catch (e: Transfer.TransferException) {
            assertTrue(e.message!!.contains("tela de Modelos"))
        }
        // Versão futura do formato.
        val future = Transfer.exportAssessment(Assessment(), emptyMap())
        val patched = patchManifestVersion(future, 99)
        try {
            Transfer.importAssessment(patched)
            fail("deveria recusar formato futuro")
        } catch (e: Transfer.TransferException) {
            assertTrue(e.message!!.contains("versão mais nova"))
        }
    }

    /** Reescreve o manifesto do zip com outra versão de formato. */
    private fun patchManifestVersion(bytes: ByteArray, version: Int): ByteArray {
        val entries = mutableMapOf<String, ByteArray>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes()
                entry = zip.nextEntry
            }
        }
        val manifest = String(entries["manifest.json"]!!, Charsets.UTF_8)
            .replace("\"formatVersion\":1", "\"formatVersion\":$version")
        entries["manifest.json"] = manifest.toByteArray(Charsets.UTF_8)
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun htmlRefleteParametrosDoModelo() {
        val assessment = Assessment(
            title = "Prova", school = "Escola X", subject = "Matemática",
            customFields = mapOf("Coordenador" to "Maria"),
            style = ExamStyle(
                pageSize = "letter", columns = 1,
                fontFamily = "accessible", baseFontSizePt = 16.0,
                watermarkText = "RASCUNHO {escola}",
                borderStyle = "topBand",
                coverElements = listOf(
                    CoverElement("title"),
                    CoverElement("school", visible = false),
                    CoverElement("logo", visible = false),
                    CoverElement("version"),
                    CoverElement("meta"),
                    CoverElement("studentFields"),
                    CoverElement("info"),
                    CoverElement("customFields"),
                    CoverElement("instructions", visible = false),
                ),
                studentNumberField = true,
                questionNumberStyle = "q",
                alternativeMarker = "circle",
                alternativeLayout = "grid2",
                headerText = "{escola} — página {pagina}",
                pageNumberFormat = "Página {pagina} de {total_paginas}",
                pageNumberPosition = "bottom-center",
            ),
            questions = listOf(
                Question(
                    type = QuestionType.MULTIPLE_CHOICE,
                    section = "Linguagens",
                    content = contentOf("Um?"),
                    alternatives = listOf(
                        Alternative(content = contentOf("a"), correct = true),
                        Alternative(content = contentOf("b")),
                    ),
                ),
                Question(
                    type = QuestionType.TRUE_FALSE,
                    section = "Linguagens",
                    content = contentOf("Julgue"),
                    tfItems = listOf(TfItem(content = contentOf("x"), answer = true)),
                ),
                Question(
                    type = QuestionType.DISCURSIVE,
                    section = "Matemática",
                    content = contentOf("Explique"),
                ),
            ),
        )
        val generator = HtmlGenerator { null }
        val exam = VersionGenerator.generate(assessment, "A")
        val preview = generator.render(assessment, exam, teacher = false, preview = true)

        // Página Carta, 1 coluna, fonte acessível embutida.
        assertTrue(preview.contains("data-page-width-mm=\"215.9\""))
        assertTrue(preview.contains("data-columns=\"1\""))
        assertTrue(preview.contains("column-count: 1"))
        assertTrue(preview.contains("AtkinsonHyperlegible-Regular.ttf"))
        assertTrue(preview.contains("font-size: 16.0pt"))
        // Capa: escola e instruções desligadas não aparecem; coordenador sim.
        assertFalse(preview.contains("class=\"school\""))
        assertFalse(preview.contains("<div class=\"instructions\">"))
        assertTrue(preview.contains("Coordenador"))
        assertTrue(preview.contains("Maria"))
        assertTrue(preview.contains("Número:"))
        // Questões: Q1, círculo, grade, seções uma vez cada.
        assertTrue(preview.contains("Q1"))
        assertTrue(preview.contains("alt-letter circle"))
        assertTrue(preview.contains("layout-grid2"))
        assertEquals(1, preview.split(">Linguagens</div>").size - 1)
        assertEquals(1, preview.split(">Matemática</div>").size - 1)
        assertTrue(preview.contains(">Linguagens</div>"))
        assertTrue(preview.contains(">Matemática</div>"))
        // Marca d'água, faixa, cabeçalho e numeração com variáveis pendentes.
        assertTrue(preview.contains("data-watermark=\"RASCUNHO Escola X\""))
        assertTrue(preview.contains("page::before"))
        assertTrue(preview.contains("data-header=\"Escola X — página {pagina}\""))
        assertTrue(preview.contains("data-page-num-format=\"Página {pagina} de {total_paginas}\""))
        assertTrue(preview.contains("data-page-num-position=\"bottom-center\""))

        // Impressão: @page Carta, marca d'água fixa, sem {pagina} literal.
        val print = generator.render(assessment, exam, teacher = false, preview = false)
        assertTrue(print.contains("size: Letter"))
        assertTrue(print.contains("class=\"watermark\""))
        assertTrue(print.contains("RASCUNHO Escola X"))
        assertFalse(print.contains("{pagina}"))
    }

    @Test
    fun geometriaDePaginaParaExportacao() {
        val oficio = PdfExportLogic.PageGeometry(215.9, 330.2)
        assertEquals(2550, oficio.bitmapWidthPx)
        assertEquals(3900, oficio.bitmapHeightPx)
        assertEquals(612, oficio.widthPt)
        assertEquals(936, oficio.heightPt)

        // A4 continua exatamente como na Fase 1 (não regredir o PDF).
        val a4 = PdfExportLogic.PageGeometry()
        assertEquals(PdfExportLogic.TARGET_BITMAP_WIDTH_PX, a4.bitmapWidthPx)
        assertEquals(PdfExportLogic.TARGET_BITMAP_HEIGHT_PX, a4.bitmapHeightPx)
        assertEquals(PdfExportLogic.A4_WIDTH_PT, a4.widthPt)
        assertEquals(PdfExportLogic.A4_HEIGHT_PT, a4.heightPt)
        assertEquals(794, a4.cssWidthPx)

        // Geometria lida do HTML gerado; sem atributos, A4.
        val html = "<body data-page-width-mm=\"215.9\" data-page-height-mm=\"279.4\">"
        val letter = PdfExportLogic.pageGeometryFromHtml(html)
        assertEquals(215.9, letter.widthMm, 0.001)
        assertEquals(279.4, letter.heightMm, 0.001)
        assertEquals(210.0, PdfExportLogic.pageGeometryFromHtml("<body>").widthMm, 0.001)

        // Fatias respeitam a proporção da página configurada.
        val slices = PdfExportLogic.slicesForPage(
            0,
            PdfExportLogic.CssRect(0.0, 0.0, 816.0, 1056.0),
            pageWidthMm = 215.9, pageHeightMm = 279.4,
        )
        assertEquals(1, slices.size)
        val (w, h) = PdfExportLogic.bitmapSizeForSlice(816.0, 1056.0, letter)
        assertEquals(letter.bitmapWidthPx, w)
        assertEquals(letter.bitmapHeightPx, h)
    }
}
