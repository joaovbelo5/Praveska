package br.praveska.html

import br.praveska.model.Assessment
import br.praveska.model.Content
import br.praveska.model.PageSizes
import br.praveska.model.QuestionType
import br.praveska.model.Segment
import br.praveska.model.ShuffledExam
import br.praveska.model.ShuffledQuestion
import br.praveska.model.CorrectionResult
import br.praveska.model.Grading
import br.praveska.model.ReportData
import br.praveska.model.Reports
import br.praveska.model.Student
import br.praveska.model.VersionGenerator
import br.praveska.scanner.CardLayout
import br.praveska.scanner.CardLayoutEngine
import kotlin.math.roundToInt

/**
 * Gera o HTML da prova (capa, caderno, redação, versão do professor)
 * refletindo todos os parâmetros do modelo (Fase 2: página, margens,
 * colunas, fontes embutidas/importadas, capa reordenável, questões,
 * alternativas, cabeçalho/rodapé com variáveis, cores, marca d'água,
 * bordas e numeração de páginas).
 *
 * A MESMA renderização alimenta a pré-visualização no app e o PDF: na
 * pré-visualização um script pagina os blocos em folhas do tamanho
 * configurado (é dessas folhas que salvar/compartilhar desenha o PDF);
 * na impressão quem pagina é o CSS (@page + colunas + break-inside).
 *
 * [imageResolver] devolve a URL da imagem ou null. [fontUrlResolver]
 * devolve a URL de um arquivo de fonte: famílias embutidas recebem a
 * chave e o nome do arquivo em assets/fonts; fonte importada recebe
 * "custom:<id>" e nome vazio. O padrão resolve relativo à base
 * file:///android_asset/katex/ das WebViews do app.
 */
class HtmlGenerator(
    private val fontUrlResolver: (familyKey: String, fileName: String) -> String? =
        { _, fileName -> if (fileName.isEmpty()) null else "../fonts/$fileName" },
    private val imageResolver: (String) -> String?,
) {

    /**
     * Tema impresso (R4): "classico" — ou valor desconhecido — renderiza
     * exatamente como antes (mesmo HTML, mesmo CSS, nenhum elemento ou
     * classe extra). Os temas novos são uma camada de hierarquia sobre
     * os mesmos parâmetros: capa reordenável, colunas, fontes, tamanhos,
     * cor de acento do usuário, marcadores, numeração e variáveis de
     * cabeçalho/rodapé continuam mandando.
     */
    private fun themeOf(a: Assessment): String =
        a.style.printTheme.takeIf {
            it in setOf("expressiva", "economica", "enem-classica", "acolhedora")
        } ?: "classico"

    private fun themed(a: Assessment): Boolean = themeOf(a) != "classico"

    /** Classe do body: a do tema só entra nos temas novos. */
    private fun bodyClass(a: Assessment, preview: Boolean): String {
        val base = if (preview) "preview" else "print"
        return if (themed(a)) "$base themed theme-${themeOf(a)}" else base
    }

    fun render(
        assessment: Assessment,
        exam: ShuffledExam,
        teacher: Boolean,
        preview: Boolean,
        /** Alunos da turma para cartões pré-impressos (null = genérico). */
        answerSheetStudents: List<Student>? = null,
        /** Só as folhas de gabarito (pilha de cartões da turma). */
        cardsOnly: Boolean = false,
        includeAnswerSheet: Boolean = true,
    ): String {
        val style = assessment.style
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        sb.append("<title>").append(esc(assessment.title)).append("</title>")
        sb.append("<link rel=\"stylesheet\" href=\"katex.min.css\">")
        sb.append("<style>").append(css(assessment, preview)).append("</style></head>")
        sb.append("<body class=\"").append(bodyClass(assessment, preview)).append("\"")
        // Geometria e textos por página em atributos: o script de paginação
        // coloca cabeçalho, rodapé, numeração e marca d'água em cada folha,
        // substituindo {pagina}/{total_paginas} folha a folha.
        sb.append(" data-page-width-mm=\"").append(style.pageWidthMm).append("\"")
        sb.append(" data-page-height-mm=\"").append(style.pageHeightMm).append("\"")
        sb.append(" data-columns=\"").append(style.columns).append("\"")
        sb.append(" data-column-gap-mm=\"").append(style.columnGapMm).append("\"")
        sb.append(" data-margin-top-mm=\"").append(style.marginTopMm).append("\"")
        sb.append(" data-margin-bottom-mm=\"").append(style.marginBottomMm).append("\"")
        sb.append(" data-margin-left-mm=\"").append(style.marginLeftMm).append("\"")
        sb.append(" data-margin-right-mm=\"").append(style.marginRightMm).append("\"")
        sb.append(" data-question-spacing-mm=\"").append(style.questionSpacingMm).append("\"")
        if (preview && style.headerText.isNotBlank()) {
            sb.append(" data-header=\"")
                .append(escAttr(fillVars(style.headerText, assessment, exam))).append("\"")
        }
        if (preview && style.footerText.isNotBlank()) {
            sb.append(" data-footer=\"")
                .append(escAttr(fillVars(style.footerText, assessment, exam))).append("\"")
        }
        if (preview && style.pageNumberEnabled) {
            sb.append(" data-page-num-format=\"")
                .append(escAttr(fillVars(style.pageNumberFormat, assessment, exam))).append("\"")
            sb.append(" data-page-num-position=\"")
                .append(escAttr(style.pageNumberPosition)).append("\"")
        }
        if (preview && style.watermarkText.isNotBlank()) {
            sb.append(" data-watermark=\"")
                .append(escAttr(fillVars(style.watermarkText, assessment, exam))).append("\"")
        }
        sb.append(">")
        if (!preview) {
            // Impressão: cabeçalho/rodapé/marca d'água/moldura fixos repetem
            // em cada página pelo CSS. {pagina}/{total_paginas} não têm como
            // ser contados pelo CSS de impressão do WebView e saem vazios
            // (o arquivo salvo/compartilhado numera folha a folha).
            if (style.watermarkText.isNotBlank()) {
                sb.append("<div class=\"watermark\">")
                    .append(esc(fillVarsPrint(style.watermarkText, assessment, exam)))
                    .append("</div>")
            }
            if (style.headerText.isNotBlank()) {
                sb.append("<div class=\"page-header\">")
                    .append(esc(fillVarsPrint(style.headerText, assessment, exam)))
                    .append("</div>")
            }
            if (style.footerText.isNotBlank()) {
                sb.append("<div class=\"page-footer\">")
                    .append(esc(fillVarsPrint(style.footerText, assessment, exam)))
                    .append("</div>")
            }
            if (style.borderStyle in setOf("simple", "double", "topBand")) {
                sb.append("<div class=\"page-frame\"></div>")
            }
        }
        sb.append("<div id=\"doc\">")
        val cardSheets = if (includeAnswerSheet && !teacher) {
            answerSheetSheets(assessment, exam, answerSheetStudents)
        } else {
            emptyList()
        }
        if (cardsOnly) {
            cardSheets.forEach { sb.append(cardSheetBlock(it, assessment)) }
            sb.append("</div>")
            sb.append("<script src=\"katex.min.js\"></script>")
            sb.append("<script>").append(script(preview)).append("</script>")
            sb.append("</body></html>")
            return sb.toString()
        }
        if (style.showCover) sb.append(cover(assessment, exam, teacher))
        if (assessment.answerSheet.placement == "separate") {
            cardSheets.forEach { sb.append(cardSheetBlock(it, assessment)) }
        }
        if (teacher) sb.append(answerKeyBlock(assessment, exam))
        sb.append("<main class=\"questions\">")
        var currentSection: String? = null
        exam.questions.forEachIndexed { i, sq ->
            val section = sq.question.section.trim()
            if (section.isNotEmpty() && section != currentSection) {
                sb.append(sectionHeader(assessment, section))
            }
            if (section.isNotEmpty()) currentSection = section
            sb.append(questionBlock(assessment, sq, i + 1, teacher))
        }
        sb.append("</main>")
        if (assessment.essay.enabled) sb.append(essayBlocks(assessment, teacher))
        if (assessment.answerSheet.placement != "separate") {
            cardSheets.forEach { sb.append(cardSheetBlock(it, assessment)) }
        }
        sb.append("</div>")
        sb.append("<script src=\"katex.min.js\"></script>")
        sb.append("<script>").append(script(preview)).append("</script>")
        sb.append("</body></html>")
        return sb.toString()
    }


    // ------------------------------------------------------- folha de gabarito

    /**
     * Folhas de gabarito (Fase 3): cada folha é uma lista de cartões
     * (1 ou 2 por folha A4, conforme a configuração). Genérico: um cartão
     * por parte (duplicado quando 2 por folha, para recortar). Pré-impresso
     * com turma: um cartão por aluno e parte, agrupados de 2 em 2.
     * Na última página do caderno o cartão é sempre genérico (cada caderno
     * vai para um aluno ainda desconhecido na impressão).
     */
    private fun answerSheetSheets(
        assessment: Assessment,
        exam: ShuffledExam,
        students: List<Student>?,
    ): List<List<CardLayout>> {
        val config = assessment.answerSheet
        if (!config.enabled) return emptyList()
        if (CardLayoutEngine.rowsFor(exam).isEmpty()) return emptyList()
        val preprinted = config.idMode == "preprinted" &&
            config.placement == "separate" && !students.isNullOrEmpty()
        val layouts: List<CardLayout> = if (preprinted) {
            students!!.flatMap { student ->
                CardLayoutEngine.layouts(assessment, exam, student)
            }
        } else {
            CardLayoutEngine.layouts(assessment, exam, null)
        }
        if (layouts.isEmpty()) return emptyList()
        return if (config.perSheet == 2) {
            if (preprinted) {
                layouts.chunked(2)
            } else {
                layouts.map { listOf(it, it) }
            }
        } else {
            layouts.map { listOf(it) }
        }
    }

    private fun cardSheetBlock(cards: List<CardLayout>, a: Assessment): String {
        val sb = StringBuilder()
        sb.append("<section class=\"block answer-card-page\" data-fullwidth=\"1\">")
        cards.forEachIndexed { i, layout ->
            if (i > 0) {
                if (themed(a)) {
                    // Linha de recorte elegante dos temas novos; no
                    // clássico continua a div vazia de sempre.
                    sb.append("<div class=\"card-cut themed\">")
                        .append("<span>✂ recorte aqui</span></div>")
                } else {
                    sb.append("<div class=\"card-cut\"></div>")
                }
            }
            sb.append("<div class=\"answer-card\">").append(layout.toSvg()).append("</div>")
        }
        sb.append("</section>")
        return sb.toString()
    }

    /** PDF/HTML de resultados da correção (relatório da Fase 3). */
    fun renderReport(
        assessment: Assessment,
        results: List<CorrectionResult>,
        preview: Boolean,
    ): String {
        val report = Reports.build(assessment, results)
        val sorted = results.sortedBy { it.studentName.lowercase() }
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        sb.append("<title>Resultados — ").append(esc(assessment.title)).append("</title>")
        sb.append("<link rel=\"stylesheet\" href=\"katex.min.css\">")
        sb.append("<style>").append(css(assessment, preview)).append(reportCss())
        if (themed(assessment)) sb.append(reportThemeCss(assessment))
        sb.append("</style></head>")
        sb.append("<body class=\"").append(bodyClass(assessment, preview)).append("\"")
        sb.append(" data-page-width-mm=\"").append(assessment.style.pageWidthMm).append("\"")
        sb.append(" data-page-height-mm=\"").append(assessment.style.pageHeightMm).append("\"")
        sb.append(" data-columns=\"1\" data-column-gap-mm=\"8\"")
        sb.append(" data-margin-top-mm=\"").append(assessment.style.marginTopMm).append("\"")
        sb.append(" data-margin-bottom-mm=\"").append(assessment.style.marginBottomMm).append("\"")
        sb.append(" data-margin-left-mm=\"").append(assessment.style.marginLeftMm).append("\"")
        sb.append(" data-margin-right-mm=\"").append(assessment.style.marginRightMm).append("\"")
        sb.append(" data-question-spacing-mm=\"4\">")
        sb.append("<div id=\"doc\">")
        if (themed(assessment)) {
            // Relatório dos temas novos: média como número-herói,
            // mediana/mín/máx em cartões tonais e barras simples. O
            // clássico segue pelo caminho antigo, idêntico ao de sempre.
            sb.append(themedReportBody(assessment, report, sorted))
            sb.append("</div>")
            sb.append("<script src=\"katex.min.js\"></script>")
            sb.append("<script>").append(script(preview)).append("</script>")
            sb.append("</body></html>")
            return sb.toString()
        }
        sb.append("<section class=\"block report\" data-fullwidth=\"1\">")
        sb.append("<h1>Resultados — ").append(esc(assessment.title)).append("</h1>")
        val meta = listOf(
            assessment.school, assessment.subject, assessment.className,
            assessment.term, assessment.date,
        ).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) {
            sb.append("<div class=\"cover-info\">").append(esc(meta)).append("</div>")
        }
        sb.append("<p><strong>").append(report.count).append("</strong> correção(ões) · ")
        sb.append("média <strong>").append(Grading.fmt(report.mean)).append("</strong> · ")
        sb.append("mediana ").append(Grading.fmt(report.median)).append(" · ")
        sb.append("mín. ").append(Grading.fmt(report.min)).append(" · ")
        sb.append("máx. ").append(Grading.fmt(report.max)).append(" de ")
        sb.append(Grading.fmt(Grading.maxScore(assessment))).append("</p>")
        sb.append("<table class=\"report-table\"><tr><th>Código</th><th>Nome</th>")
        sb.append("<th>Versão</th><th>Objetivas</th><th>Discursivas/Redação</th><th>Nota final</th></tr>")
        for (r in sorted) {
            sb.append("<tr><td>").append(esc(r.studentCode)).append("</td><td>")
            sb.append(esc(r.studentName)).append("</td><td>").append(esc(r.version))
            sb.append("</td><td>").append(Grading.fmt(Grading.objectiveScore(assessment, r)))
            sb.append("</td><td>").append(Grading.fmt(Grading.manualScore(assessment, r)))
            sb.append("</td><td><strong>").append(Grading.fmt(Grading.finalScore(assessment, r)))
            sb.append("</strong></td></tr>")
        }
        sb.append("</table>")
        sb.append("<h2>Distribuição das notas</h2><table class=\"report-table\">")
        for ((label, count) in report.distribution) {
            sb.append("<tr><td>").append(esc(label)).append("</td><td>")
                .append(count).append("</td></tr>")
        }
        sb.append("</table>")
        sb.append("<h2>Acerto por questão</h2>")
        sb.append("<table class=\"report-table\"><tr><th>Questão</th><th>Respostas</th>")
        sb.append("<th>Acerto total</th><th>Aproveitamento médio</th><th>Alternativas mais marcadas</th></tr>")
        for (stat in report.questionStats) {
            sb.append("<tr><td>").append(stat.number).append("</td><td>")
                .append(stat.attempts).append("</td><td>").append(stat.fullCorrect)
                .append("</td><td>")
                .append(Grading.fmt(stat.avgFraction * 100)).append("%</td><td>")
                .append(esc(stat.distractors.joinToString(" · ") { "${it.first}: ${it.second}" }))
                .append("</td></tr>")
        }
        sb.append("</table></section></div>")
        sb.append("<script src=\"katex.min.js\"></script>")
        sb.append("<script>").append(script(preview)).append("</script>")
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun reportCss(): String = """
        .report h1 { font-size: 16pt; }
        table.report-table { border-collapse: collapse; width: 100%; margin: 3mm 0 6mm; }
        table.report-table th, table.report-table td {
            border: 1px solid #bbb; padding: 1.4mm 2mm; text-align: left; }
        table.report-table th { background: #eee; }
    """.trimIndent()

    /**
     * Corpo do relatório nos temas novos (R4): mesma informação do
     * clássico, com a média como número-herói, mediana/mín/máx em
     * cartões tonais e distribuição/acerto por questão em barras
     * simples (largura em %). Cor nunca carrega informação sozinha:
     * cada barra leva o número ao lado.
     */
    private fun themedReportBody(
        assessment: Assessment,
        report: ReportData,
        sorted: List<CorrectionResult>,
    ): String {
        val sb = StringBuilder()
        sb.append("<section class=\"block report\" data-fullwidth=\"1\">")
        sb.append("<div class=\"report-eyebrow\">Relatório de resultados</div>")
        sb.append("<h1>").append(esc(assessment.title)).append("</h1>")
        val meta = listOf(
            assessment.school, assessment.subject, assessment.className,
            assessment.term, assessment.date,
        ).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) {
            sb.append("<div class=\"cover-info\">").append(esc(meta)).append("</div>")
        }
        sb.append("<div class=\"report-hero\">")
        sb.append("<div class=\"hero-main\"><span class=\"hero-label\">Média da turma</span>")
        sb.append("<span class=\"hero-number\">").append(Grading.fmt(report.mean)).append("</span>")
        sb.append("<span class=\"hero-max\">de ")
            .append(Grading.fmt(Grading.maxScore(assessment))).append("</span></div>")
        sb.append("<div class=\"stat-cards\">")
        fun statCard(label: String, value: String) {
            sb.append("<div class=\"stat-card\"><span class=\"stat-label\">")
                .append(label).append("</span><strong>").append(value)
                .append("</strong></div>")
        }
        statCard("Correções", report.count.toString())
        statCard("Mediana", Grading.fmt(report.median))
        statCard("Mínima", Grading.fmt(report.min))
        statCard("Máxima", Grading.fmt(report.max))
        sb.append("</div></div>")

        sb.append("<h2>Alunos</h2>")
        sb.append("<table class=\"report-table\"><tr><th>Código</th><th>Nome</th>")
        sb.append("<th>Versão</th><th>Objetivas</th><th>Discursivas/Redação</th><th>Nota final</th></tr>")
        for (r in sorted) {
            sb.append("<tr><td>").append(esc(r.studentCode)).append("</td><td>")
            sb.append(esc(r.studentName)).append("</td><td>").append(esc(r.version))
            sb.append("</td><td>").append(Grading.fmt(Grading.objectiveScore(assessment, r)))
            sb.append("</td><td>").append(Grading.fmt(Grading.manualScore(assessment, r)))
            sb.append("</td><td class=\"final-score\"><strong>")
                .append(Grading.fmt(Grading.finalScore(assessment, r)))
                .append("</strong></td></tr>")
        }
        sb.append("</table>")

        sb.append("<h2>Distribuição das notas</h2>")
        val maxBand = report.distribution.maxOfOrNull { it.second } ?: 0
        for ((label, count) in report.distribution) {
            val pct = if (maxBand > 0) (count * 100.0 / maxBand).roundToInt() else 0
            sb.append("<div class=\"bar-row\"><span class=\"bar-label\">")
                .append(esc(label)).append("</span>")
            sb.append("<span class=\"bar-track\"><span class=\"bar-fill\" style=\"width:")
                .append(pct.coerceIn(0, 100)).append("%\"></span></span>")
            sb.append("<span class=\"bar-count\">").append(count).append("</span></div>")
        }

        sb.append("<h2>Acerto por questão</h2>")
        sb.append("<table class=\"report-table\"><tr><th>Questão</th><th>Respostas</th>")
        sb.append("<th>Acerto total</th><th>Aproveitamento médio</th><th>Alternativas mais marcadas</th></tr>")
        for (stat in report.questionStats) {
            val pct = (stat.avgFraction * 100).roundToInt().coerceIn(0, 100)
            sb.append("<tr><td><strong>").append(stat.number).append("</strong></td><td>")
                .append(stat.attempts).append("</td><td>").append(stat.fullCorrect)
                .append("</td><td><span class=\"bar-track inline\">")
                .append("<span class=\"bar-fill\" style=\"width:").append(pct)
                .append("%\"></span></span> ")
                .append(Grading.fmt(stat.avgFraction * 100)).append("%</td><td>")
                .append(esc(stat.distractors.joinToString(" · ") { "${it.first}: ${it.second}" }))
                .append("</td></tr>")
        }
        sb.append("</table></section>")
        return sb.toString()
    }

    // ------------------------------------------------------------------ capa

    private fun sectionHeader(a: Assessment, section: String): String {
        val cls = when (a.style.sectionHeaderStyle) {
            "underline" -> "section-header underline"
            "plain" -> "section-header plain"
            else -> "section-header band"
        }
        return "<div class=\"block $cls\" data-fullwidth=\"1\">" + esc(section) + "</div>"
    }

    /**
     * Capa montada dos elementos do modelo, na ordem e visibilidade
     * configuradas. Elemento desligado não aparece em lugar nenhum.
     */
    private fun cover(a: Assessment, exam: ShuffledExam, teacher: Boolean): String {
        val sb = StringBuilder()
        sb.append("<section class=\"block cover\" data-fullwidth=\"1\">")
        for (element in a.style.coverElements) {
            if (!element.visible) continue
            when (element.kind) {
                "logo" -> a.logoImageId?.let { id ->
                    imageResolver(id)?.let { url ->
                        sb.append("<img class=\"logo\" src=\"").append(escAttr(url)).append("\">")
                    }
                }
                "school" -> if (a.school.isNotBlank()) {
                    sb.append("<div class=\"school\">").append(esc(a.school)).append("</div>")
                }
                "title" -> {
                    sb.append("<h1>").append(esc(a.title)).append("</h1>")
                    if (teacher) {
                        sb.append("<div class=\"teacher-badge\">")
                            .append("VERSÃO DO PROFESSOR — COM GABARITO</div>")
                    }
                }
                "version" -> if (exam.version != VersionGenerator.ORIGINAL) {
                    sb.append("<div class=\"version-badge\">Versão ")
                        .append(esc(exam.version)).append("</div>")
                }
                "meta" -> {
                    val meta = listOf(
                        "Disciplina" to a.subject, "Turma" to a.className,
                        "Série" to a.grade, "Período" to a.term, "Data" to a.date,
                        "Duração" to a.duration, "Professor(a)" to a.teacher,
                    ).filter { it.second.isNotBlank() }
                    if (meta.isNotEmpty()) sb.append(metaTable(meta, "meta"))
                }
                "studentFields" -> {
                    val st = a.style
                    val fields = mutableListOf<String>()
                    if (st.studentNameField) {
                        fields.add("<div class=\"field grow\">Nome do aluno: <span class=\"line\"></span></div>")
                    }
                    if (st.studentClassField) {
                        fields.add("<div class=\"field\">Turma: <span class=\"line short\"></span></div>")
                    }
                    if (st.studentNumberField) {
                        fields.add("<div class=\"field\">Número: <span class=\"line short\"></span></div>")
                    }
                    if (st.studentDateField) {
                        fields.add("<div class=\"field\">Data: <span class=\"line short\"></span></div>")
                    }
                    if (st.studentSignatureField) {
                        fields.add("<div class=\"field grow\">Assinatura: <span class=\"line\"></span></div>")
                    }
                    if (fields.isNotEmpty()) {
                        sb.append("<div class=\"student-fields\">")
                        fields.forEach { sb.append(it) }
                        sb.append("</div>")
                    }
                }
                "info" -> {
                    sb.append("<div class=\"cover-info\">")
                        .append(exam.questions.size).append(" questões")
                    if (a.essay.enabled) sb.append(" + redação")
                    sb.append(" · Valor total: ").append(fmtNum(a.totalValue))
                        .append(" pontos</div>")
                }
                "customFields" -> {
                    val filled = a.customFields.filterValues { it.isNotBlank() }
                        .map { it.key to it.value }
                    if (filled.isNotEmpty()) sb.append(metaTable(filled, "meta custom-fields"))
                }
                "instructions" -> if (a.instructions.isNotEmpty()) {
                    sb.append("<div class=\"instructions\"><h2>Instruções</h2>")
                        .append(contentHtml(a.instructions)).append("</div>")
                }
            }
        }
        sb.append("</section>")
        return sb.toString()
    }

    private fun metaTable(rows: List<Pair<String, String>>, cls: String): String {
        val sb = StringBuilder()
        sb.append("<table class=\"").append(cls).append("\">")
        for ((k, v) in rows) {
            sb.append("<tr><th>").append(esc(k)).append("</th><td>")
                .append(esc(v)).append("</td></tr>")
        }
        sb.append("</table>")
        return sb.toString()
    }

    private fun answerKeyBlock(a: Assessment, exam: ShuffledExam): String {
        val sb = StringBuilder()
        sb.append("<section class=\"block answer-key\" data-fullwidth=\"1\">")
        if (themed(a)) {
            // Selo de versão em destaque (forma-assinatura via CSS).
            sb.append("<h2>Gabarito <span class=\"version-seal\">Versão ")
                .append(esc(exam.version)).append("</span></h2>")
        } else {
            sb.append("<h2>Gabarito — Versão ").append(esc(exam.version)).append("</h2>")
        }
        sb.append("<table class=\"key-table\"><tr>")
        exam.answerKey().forEachIndexed { i, (num, answer) ->
            if (i > 0 && i % 10 == 0) sb.append("</tr><tr>")
            sb.append("<td><b>").append(num).append("</b><br>").append(esc(answer)).append("</td>")
        }
        sb.append("</tr></table>")
        sb.append("<p class=\"key-note\">Questões discursivas e redação: critérios junto de cada questão.</p>")
        sb.append("</section>")
        return sb.toString()
    }

    // -------------------------------------------------------------- questões

    private fun questionNumberText(a: Assessment, number: Int): String =
        when (a.style.questionNumberStyle) {
            "dot" -> "$number."
            "q" -> "Q$number"
            "plain" -> "$number"
            else -> "${a.style.questionLabel} $number"
        }

    private fun altMarker(a: Assessment, index: Int): String {
        val letter = ('A' + index).toString()
        return when (a.style.alternativeMarker) {
            "circle" -> "<span class=\"alt-letter circle\">$letter</span>"
            "box" -> "<span class=\"alt-letter box\">$letter</span>"
            "none" -> ""
            else -> "<span class=\"alt-letter\">$letter)</span>"
        }
    }

    private fun questionBlock(
        a: Assessment,
        sq: ShuffledQuestion,
        number: Int,
        teacher: Boolean,
    ): String {
        val q = sq.question
        val sb = StringBuilder()
        val breakAttr = if (a.style.pageBreakPerQuestion) " data-pagebreak=\"1\"" else ""
        sb.append("<article class=\"block question sep-")
            .append(escAttr(a.style.questionSeparator)).append("\"")
            .append(breakAttr).append(">")
        sb.append("<div class=\"q-head\"><span class=\"q-label\">")
            .append(esc(questionNumberText(a, number))).append("</span>")
        if (a.style.showQuestionValue) {
            sb.append("<span class=\"q-value\">(").append(fmtNum(q.value))
                .append(if (q.value == 1.0) " ponto)" else " pontos)").append("</span>")
        }
        sb.append("</div>")
        if (teacher) {
            val tags = listOf(q.subject, q.topic, q.skill, q.difficulty)
                .filter { it.isNotBlank() }
            if (tags.isNotEmpty()) {
                sb.append("<div class=\"q-tags\">").append(esc(tags.joinToString(" · "))).append("</div>")
            }
        }
        sb.append("<div class=\"q-content\">").append(contentHtml(q.content)).append("</div>")
        if (q.source.isNotBlank()) {
            sb.append("<div class=\"q-source\">Fonte: ").append(esc(q.source)).append("</div>")
        }
        when (q.type) {
            QuestionType.MULTIPLE_CHOICE -> {
                sb.append("<ol class=\"alternatives layout-")
                    .append(escAttr(a.style.alternativeLayout)).append("\">")
                sq.alternatives.forEachIndexed { i, alt ->
                    val correct = teacher && alt.correct
                    sb.append("<li class=\"alternative").append(if (correct) " correct" else "").append("\">")
                    sb.append(altMarker(a, i))
                    sb.append("<span class=\"alt-body\">").append(contentHtml(alt.content)).append("</span>")
                    if (correct) sb.append("<span class=\"correct-mark\">✓</span>")
                    sb.append("</li>")
                }
                sb.append("</ol>")
            }
            QuestionType.TRUE_FALSE -> {
                sb.append("<div class=\"tf-items\">")
                sq.tfItems.forEach { item ->
                    sb.append("<div class=\"tf-item\">")
                    sb.append("<span class=\"tf-box\">( &nbsp; ) ").append(esc(q.tfTrueLabel)).append("</span>")
                    sb.append("<span class=\"tf-box\">( &nbsp; ) ").append(esc(q.tfFalseLabel)).append("</span>")
                    if (teacher) {
                        sb.append("<span class=\"tf-answer\">→ ")
                            .append(esc(if (item.answer) q.tfTrueLabel else q.tfFalseLabel))
                            .append("</span>")
                    }
                    sb.append("<span class=\"tf-body\">").append(contentHtml(item.content)).append("</span>")
                    sb.append("</div>")
                }
                sb.append("</div>")
            }
            QuestionType.DISCURSIVE -> {
                sb.append(
                    ruledArea(
                        a, q.discursiveLines, q.discursiveStyle,
                        numbered = false, corrector = true,
                    ),
                )
                if (teacher && q.gradingCriteria.isNotEmpty()) {
                    sb.append("<div class=\"resolution\"><h3>Critério de correção</h3>")
                        .append(contentHtml(q.gradingCriteria)).append("</div>")
                }
            }
        }
        if (teacher && q.resolution.isNotEmpty()) {
            sb.append("<div class=\"resolution\"><h3>Resolução</h3>")
                .append(contentHtml(q.resolution)).append("</div>")
        }
        sb.append("</article>")
        return sb.toString()
    }

    // --------------------------------------------------------------- redação

    private fun essayBlocks(a: Assessment, teacher: Boolean): String {
        val e = a.essay
        val sb = StringBuilder()
        sb.append("<section class=\"block essay-proposal\" data-fullwidth=\"1\">")
        sb.append("<h2>Proposta de redação</h2>")
        e.motivatingTexts.forEachIndexed { i, mt ->
            sb.append("<div class=\"motivating\"><h3>Texto ").append(i + 1).append("</h3>")
            sb.append(contentHtml(mt.content))
            if (mt.source.isNotBlank()) {
                sb.append("<div class=\"q-source\">Fonte: ").append(esc(mt.source)).append("</div>")
            }
            sb.append("</div>")
        }
        if (e.instructions.isNotEmpty()) {
            sb.append("<div class=\"instructions\">").append(contentHtml(e.instructions)).append("</div>")
        }
        sb.append("<div class=\"essay-theme\">Tema: ").append(contentHtml(e.theme)).append("</div>")
        sb.append("</section>")

        sb.append("<section class=\"block essay-sheet\" data-fullwidth=\"1\">")
        sb.append("<div class=\"sheet-head\"><span>Nome: <span class=\"line\"></span></span>")
            .append("<span>Turma: <span class=\"line short\"></span></span></div>")
        sb.append("<h2>Folha de rascunho</h2>")
        sb.append(ruledArea(a, e.draftLines, a.style.essayRuledStyle, numbered = false))
        sb.append("</section>")

        sb.append("<section class=\"block essay-sheet\" data-fullwidth=\"1\">")
        sb.append("<div class=\"sheet-head\"><span>Nome: <span class=\"line\"></span></span>")
            .append("<span>Turma: <span class=\"line short\"></span></span></div>")
        sb.append("<h2>Folha definitiva</h2>")
        sb.append(ruledArea(a, e.finalLines, a.style.essayRuledStyle, numbered = true))
        sb.append("</section>")
        return sb.toString()
    }

    private fun ruledArea(
        a: Assessment,
        lines: Int,
        style: String,
        numbered: Boolean,
        /** Margem do corretor ao lado da pauta (só discursiva). */
        corrector: Boolean = false,
    ): String {
        val n = lines.coerceIn(1, 60)
        val sb = StringBuilder()
        if (numbered) {
            sb.append("<div class=\"ruled numbered\">")
            for (i in 1..n) {
                sb.append("<div class=\"ruled-line\"><span class=\"line-num\">")
                    .append(i).append("</span></div>")
            }
            sb.append("</div>")
            return sb.toString()
        }
        val cls = when (style) {
            "grid" -> "ruled grid"
            "blank" -> "ruled blank"
            else -> "ruled"
        }
        val heightMm = n * a.style.ruledLineHeightMm
        // Margem do corretor (R4): coluna lateral rotulada ao lado da
        // pauta, sem mudar o número de linhas. Com correctorMarginMm = 0
        // nada muda — a pauta é exatamente a de sempre.
        val correctorMm = if (corrector) a.style.correctorMarginMm else 0.0
        if (correctorMm > 0) {
            sb.append("<div class=\"ruled-wrap\">")
            sb.append("<div class=\"").append(cls).append("\" style=\"height:")
                .append(heightMm).append("mm\"></div>")
            sb.append("<div class=\"corrector-margin\" style=\"width:")
                .append(correctorMm.coerceIn(8.0, 60.0)).append("mm\">")
                .append("<span>Correção</span></div>")
            sb.append("</div>")
            return sb.toString()
        }
        sb.append("<div class=\"").append(cls).append("\" style=\"height:")
            .append(heightMm).append("mm\"></div>")
        return sb.toString()
    }

    // -------------------------------------------------------------- conteúdo

    fun contentHtml(content: Content): String {
        val sb = StringBuilder()
        for (seg in content) {
            when (seg) {
                is Segment.Text -> sb.append(markupHtml(seg.text))
                is Segment.Equation -> {
                    if (seg.display) {
                        sb.append("<div class=\"eq-display eq\" data-display=\"1\" data-latex=\"")
                            .append(escAttr(seg.latex)).append("\"></div>")
                    } else {
                        sb.append("<span class=\"eq\" data-display=\"0\" data-latex=\"")
                            .append(escAttr(seg.latex)).append("\"></span>")
                    }
                }
                is Segment.Image -> sb.append(imageHtml(seg))
            }
        }
        return sb.toString()
    }

    private fun imageHtml(seg: Segment.Image): String {
        val url = imageResolver(seg.imageId)
        val width = when (seg.size) {
            "small" -> "35%"
            "large" -> "85%"
            "full" -> "100%"
            else -> "60%"
        }
        val margin = when (seg.align) {
            "left" -> "margin-right:auto"
            "right" -> "margin-left:auto"
            else -> "margin-left:auto;margin-right:auto"
        }
        val sb = StringBuilder()
        sb.append("<figure class=\"content-image\" style=\"width:").append(width)
            .append(";").append(margin).append("\">")
        if (url != null) {
            sb.append("<img src=\"").append(escAttr(url)).append("\">")
        } else {
            sb.append("<div class=\"image-missing\">[imagem não encontrada]</div>")
        }
        val caption = listOf(seg.caption, seg.source.takeIf { it.isNotBlank() }?.let { "Fonte: $it" })
            .filterNotNull().filter { it.isNotBlank() }.joinToString(" — ")
        if (caption.isNotBlank()) {
            sb.append("<figcaption>").append(esc(caption)).append("</figcaption>")
        }
        sb.append("</figure>")
        return sb.toString()
    }

    /**
     * Marcação leve: **negrito**, *itálico*, __sublinhado__, linhas "- "
     * viram lista, "> " citação, linha em branco separa parágrafos.
     * O texto do usuário é escapado ANTES de aplicar a marcação.
     */
    fun markupHtml(text: String): String {
        if (text.isBlank()) return ""
        val lines = text.split("\n")
        val isBlock = lines.size > 1 || lines.any { it.startsWith("- ") || it.startsWith("> ") }
        if (!isBlock) return inlineHtml(text)
        val sb = StringBuilder()
        var inList = false
        var inQuote = false
        fun closeList() { if (inList) { sb.append("</ul>"); inList = false } }
        fun closeQuote() { if (inQuote) { sb.append("</blockquote>"); inQuote = false } }
        for (line in lines) {
            when {
                line.startsWith("- ") -> {
                    closeQuote()
                    if (!inList) { sb.append("<ul>"); inList = true }
                    sb.append("<li>").append(inlineHtml(line.removePrefix("- "))).append("</li>")
                }
                line.startsWith("> ") -> {
                    closeList()
                    if (!inQuote) { sb.append("<blockquote>"); inQuote = true }
                    sb.append("<p>").append(inlineHtml(line.removePrefix("> "))).append("</p>")
                }
                line.isBlank() -> { closeList(); closeQuote() }
                else -> {
                    closeList(); closeQuote()
                    sb.append("<p>").append(inlineHtml(line)).append("</p>")
                }
            }
        }
        closeList(); closeQuote()
        return sb.toString()
    }

    private fun inlineHtml(text: String): String {
        var html = esc(text)
        html = html.replace(Regex("\\*\\*(.+?)\\*\\*"), "<strong>$1</strong>")
        html = html.replace(Regex("__(.+?)__"), "<u>$1</u>")
        html = html.replace(Regex("\\*(.+?)\\*"), "<em>$1</em>")
        return html
    }

    private fun fillVars(text: String, a: Assessment, exam: ShuffledExam): String =
        fillVariables(text, a, exam, page = null, totalPages = null)

    /** Na impressão {pagina}/{total_paginas} não são contáveis: saem vazios. */
    private fun fillVarsPrint(text: String, a: Assessment, exam: ShuffledExam): String =
        fillVariables(text, a, exam, page = "", totalPages = "")
            .replace(Regex("\\s*/\\s*$"), "").trim()

    // ------------------------------------------------------------------- CSS

    /** @font-face da família escolhida (embutida ou importada). */
    private fun fontFaceCss(a: Assessment): String {
        val key = a.style.fontFamily
        val files: List<Triple<String, String, String>> = when (key) {
            "sans" -> listOf(
                Triple("LiberationSans-Regular.ttf", "normal", "normal"),
                Triple("LiberationSans-Bold.ttf", "bold", "normal"),
                Triple("LiberationSans-Italic.ttf", "normal", "italic"),
                Triple("LiberationSans-BoldItalic.ttf", "bold", "italic"),
            )
            "accessible" -> listOf(
                Triple("AtkinsonHyperlegible-Regular.ttf", "normal", "normal"),
                Triple("AtkinsonHyperlegible-Bold.ttf", "bold", "normal"),
                Triple("AtkinsonHyperlegible-Italic.ttf", "normal", "italic"),
                Triple("AtkinsonHyperlegible-BoldItalic.ttf", "bold", "italic"),
            )
            else -> if (key.startsWith("custom:")) {
                emptyList()
            } else {
                listOf(
                    Triple("LiberationSerif-Regular.ttf", "normal", "normal"),
                    Triple("LiberationSerif-Bold.ttf", "bold", "normal"),
                    Triple("LiberationSerif-Italic.ttf", "normal", "italic"),
                    Triple("LiberationSerif-BoldItalic.ttf", "bold", "italic"),
                )
            }
        }
        val sb = StringBuilder()
        if (key.startsWith("custom:")) {
            fontUrlResolver(key, "")?.let { url ->
                sb.append("@font-face { font-family: 'PraveskaFont'; src: url(\"")
                    .append(escAttr(url)).append("\"); }\n")
            }
        } else {
            for ((file, weight, style) in files) {
                fontUrlResolver(key, file)?.let { url ->
                    sb.append("@font-face { font-family: 'PraveskaFont'; src: url(\"")
                        .append(escAttr(url)).append("\"); font-weight: ").append(weight)
                        .append("; font-style: ").append(style).append("; }\n")
                }
            }
        }
        return sb.toString()
    }

    private fun css(a: Assessment, preview: Boolean): String {
        val s = a.style
        val fallback = when (s.fontFamily) {
            "sans", "accessible" -> "'Segoe UI', Roboto, Arial, sans-serif"
            else -> "Georgia, 'Times New Roman', 'Noto Serif', serif"
        }
        val font = "'PraveskaFont', $fallback"
        val pageW = s.pageWidthMm
        val pageH = s.pageHeightMm
        val instructionsSize = if (s.instructionsSizePt > 0) s.instructionsSizePt else s.baseFontSizePt
        val questionSize = if (s.questionSizePt > 0) s.questionSizePt else s.baseFontSizePt
        val alternativesSize =
            if (s.alternativesSizePt > 0) s.alternativesSizePt else s.baseFontSizePt
        val questionLh = if (s.questionLineHeight > 0) s.questionLineHeight else s.lineHeight
        val alternativesLh =
            if (s.alternativesLineHeight > 0) s.alternativesLineHeight else s.lineHeight
        val columnRule = if (s.showColumnRule && s.columns == 2) "1px solid #ddd" else "none"
        val frameCss = when (s.borderStyle) {
            "simple" -> "border: 1.5px solid ${s.accentColor};"
            "double" -> "border: 4px double ${s.accentColor};"
            else -> ""
        }
        val bandCss = if (s.borderStyle == "topBand") {
            ".page::before, .page-frame::before { content: ''; position: absolute; " +
                "top: 0; left: 0; right: 0; height: 6mm; background: ${s.accentColor}; }"
        } else ""
        return fontFaceCss(a) + """
        @page { size: ${PageSizes.cssSize(s.pageSize, s.landscape)};
                margin: ${s.marginTopMm}mm ${s.marginRightMm}mm ${s.marginBottomMm}mm ${s.marginLeftMm}mm; }
        * { box-sizing: border-box; }
        body { font-family: $font; font-size: ${s.baseFontSizePt}pt;
               line-height: ${s.lineHeight}; color: ${s.textColor}; margin: 0;
               background: ${s.backgroundColor}; }
        body.preview { background: #5a5a5a; }
        body.preview #doc { padding: 10px 0 30px; }
        .page { width: ${pageW}mm; height: ${pageH}mm; background: ${s.backgroundColor};
                margin: 0 auto 14px; overflow: hidden; position: relative;
                padding: ${s.marginTopMm}mm ${s.marginRightMm}mm ${s.marginBottomMm}mm ${s.marginLeftMm}mm;
                box-shadow: 0 2px 14px rgba(0,0,0,.5); $frameCss }
        .page.tall { height: auto; min-height: ${pageH}mm; overflow: visible; }
        $bandCss
        .page-cols { display: flex; gap: ${s.columnGapMm}mm; height: 100%; }
        .page-col { flex: 1; min-width: 0; }
        .page-col + .page-col { border-left: $columnRule; padding-left: ${s.columnGapMm / 2}mm; }
        .page-num { position: absolute; font-size: 8.5pt; color: #666; }
        .page-num.bottom-right { bottom: 6mm; right: 10mm; }
        .page-num.bottom-center { bottom: 6mm; left: 0; right: 0; text-align: center; }
        .page-num.bottom-left { bottom: 6mm; left: 10mm; }
        .page-num.top-right { top: 6mm; right: 10mm; }
        .page-num.top-center { top: 6mm; left: 0; right: 0; text-align: center; }
        .page-num.top-left { top: 6mm; left: 10mm; }
        .export-header { position: absolute; top: 5mm; left: 10mm; right: 10mm;
                         text-align: center; font-size: 8.5pt; color: #555; }
        .export-footer { position: absolute; bottom: 5mm; left: 10mm; right: 10mm;
                         text-align: center; font-size: 8.5pt; color: #555; }
        .page-header { position: fixed; top: -9mm; left: 0; right: 0; text-align: center;
                       font-size: 8.5pt; color: #555; }
        .page-footer { position: fixed; bottom: -9mm; left: 0; right: 0; text-align: center;
                       font-size: 8.5pt; color: #555; }
        .page-frame { position: fixed; top: 0; left: 0; right: 0; bottom: 0;
                      pointer-events: none; $frameCss }
        .watermark { position: absolute; top: 50%; left: 50%;
                     transform: translate(-50%, -50%) rotate(-32deg);
                     font-size: 44pt; font-weight: bold; white-space: nowrap;
                     color: ${s.accentColor}; opacity: ${s.watermarkOpacity};
                     pointer-events: none; z-index: 0; }
        body.print > .watermark { position: fixed; }
        main.questions { column-count: ${s.columns}; column-gap: ${s.columnGapMm}mm;
                         column-rule: $columnRule; }
        .block { break-inside: avoid; position: relative; z-index: 1; }
        .cover, .essay-proposal, .essay-sheet, .answer-key, .answer-card-page, .report {
            break-before: page; break-inside: auto; }
        #doc > .cover:first-child { break-before: auto; }
        #doc > .answer-card-page:first-child, #doc > .report:first-child { break-before: auto; }
        .answer-card-page { text-align: center; }
        .answer-card svg { width: 100%; height: auto; display: block; }
        .card-cut { border-top: 1.5px dashed #999; margin: 4mm 0; }
        .section-header { break-before: auto; margin: 4mm 0 3mm; font-weight: bold;
                          font-size: 1.15em; }
        .section-header.band { background: ${s.accentColor}; color: #fff;
                               padding: 1.6mm 3mm; }
        .section-header.underline { color: ${s.accentColor};
                                    border-bottom: 2px solid ${s.accentColor};
                                    padding-bottom: 1mm; }
        .section-header.plain { color: ${s.accentColor}; }
        .cover { text-align: center; padding-top: 10mm; }
        .cover .logo { max-height: 28mm; max-width: 60mm; }
        .cover .school { font-size: 13pt; letter-spacing: .04em; text-transform: uppercase;
                         color: ${s.accentColor}; font-weight: bold; }
        .cover h1 { font-size: ${s.coverTitleSizePt}pt; margin: 8mm 0 4mm; color: ${s.accentColor}; }
        .teacher-badge { display: inline-block; border: 2px solid #c0392b; color: #c0392b;
                         font-weight: bold; padding: 2mm 4mm; margin: 2mm; }
        .version-badge { display: inline-block; border: 2px solid ${s.accentColor};
                         color: ${s.accentColor}; font-weight: bold; font-size: 14pt;
                         padding: 2mm 5mm; margin: 2mm; }
        table.meta { margin: 6mm auto; border-collapse: collapse; text-align: left; }
        table.meta th { padding: 1.2mm 4mm 1.2mm 0; color: ${s.accentColor}; }
        table.meta td { padding: 1.2mm 0; }
        .student-fields { display: flex; gap: 6mm; margin: 10mm 0 4mm; text-align: left;
                          flex-wrap: wrap; }
        .student-fields .field { display: flex; align-items: flex-end; gap: 2mm; }
        .student-fields .grow { flex: 1; min-width: 70mm; }
        .line { display: inline-block; border-bottom: 1px solid #333; flex: 1;
                min-width: 30mm; height: 1.1em; }
        .line.short { min-width: 22mm; flex: none; width: 26mm; }
        .cover-info { color: #444; margin: 4mm 0; }
        .instructions { text-align: left; border: 1px solid #bbb; padding: 3mm 4mm;
                        margin: 5mm 0; font-size: ${instructionsSize}pt; }
        .instructions h2 { font-size: 11pt; margin: 0 0 2mm; color: ${s.accentColor}; }
        h2 { font-size: 13pt; color: ${s.accentColor}; }
        .question { margin-bottom: ${s.questionSpacingMm}mm;
                    font-size: ${questionSize}pt; line-height: $questionLh; }
        .question[data-pagebreak="1"] { break-before: page; }
        .question.sep-box { border: 1px solid ${s.accentColor}; padding: 3mm; }
        .q-head { display: flex; justify-content: space-between; align-items: baseline;
                  padding-bottom: .8mm; margin-bottom: 2mm; }
        .sep-line .q-head { border-bottom: 1.5px solid ${s.accentColor}; }
        .sep-double .q-head { border-bottom: 4px double ${s.accentColor}; }
        .q-label { font-weight: bold; color: ${s.accentColor}; font-size: 1.05em; }
        .q-value { color: #555; font-size: .9em; }
        .q-tags { color: #777; font-size: .82em; margin-bottom: 1mm; }
        .q-source { color: #555; font-size: .85em; font-style: italic; margin-top: 1mm; }
        p { margin: 0 0 1.6mm; text-align: justify; }
        ul { margin: 0 0 1.6mm; padding-left: 6mm; }
        blockquote { margin: 0 0 2mm; padding: 1mm 0 1mm 4mm;
                     border-left: 3px solid #ccc; color: #333; font-style: italic; }
        ol.alternatives { list-style: none; margin: 2mm 0 0; padding: 0;
                          font-size: ${alternativesSize}pt; line-height: $alternativesLh; }
        ol.alternatives.layout-grid2, ol.alternatives.layout-grid3 {
            display: grid; column-gap: 6mm; }
        ol.alternatives.layout-grid2 { grid-template-columns: 1fr 1fr; }
        ol.alternatives.layout-grid3 { grid-template-columns: 1fr 1fr 1fr; }
        li.alternative { display: flex; gap: 2.5mm; margin-bottom: ${s.alternativeSpacingMm}mm;
                         align-items: flex-start; }
        .alt-letter { font-weight: bold; min-width: 7mm; }
        .alt-letter.circle { border: 1.5px solid ${s.accentColor}; border-radius: 50%;
                             width: 1.7em; height: 1.7em; line-height: 1.55em;
                             text-align: center; flex: none; }
        .alt-letter.box { border: 1.5px solid ${s.accentColor}; width: 1.7em;
                          height: 1.7em; line-height: 1.55em; text-align: center;
                          flex: none; }
        .alt-body { flex: 1; }
        li.alternative.correct { background: #e4f3e4; outline: 1px solid #4a9e4a;
                                 padding: 1mm; }
        .correct-mark { color: #2e7d2e; font-weight: bold; }
        .tf-item { display: flex; gap: 3mm; margin-bottom: 2mm; align-items: flex-start; }
        .tf-box { white-space: nowrap; font-weight: bold; }
        .tf-answer { color: #2e7d2e; font-weight: bold; white-space: nowrap; }
        .tf-body { flex: 1; }
        .ruled { border: 1px solid #bbb; margin-top: 2mm;
                 background-image: linear-gradient(
                   to bottom, transparent calc(100% - 1px), #aaa calc(100% - 1px));
                 background-size: 100% ${s.ruledLineHeightMm}mm; background-repeat: repeat-y; }
        .ruled.grid { background-image:
            linear-gradient(to bottom, transparent calc(100% - 1px), #bbb calc(100% - 1px)),
            linear-gradient(to right, transparent calc(100% - 1px), #ddd calc(100% - 1px));
            background-size: 100% ${s.ruledLineHeightMm}mm, ${s.ruledLineHeightMm}mm 100%;
            background-repeat: repeat-y, repeat-x; }
        .ruled.blank { background: none; }
        .ruled.numbered { border: none; background: none; }
        .ruled-line { height: ${s.ruledLineHeightMm}mm; border-bottom: 1px solid #aaa;
                      position: relative; }
        .line-num { position: absolute; left: -7mm; top: 1mm; font-size: 7.5pt; color: #888; }
        .resolution { background: #f4f8f4; border-left: 3px solid #4a9e4a;
                      padding: 2mm 3mm; margin-top: 3mm; }
        .resolution h3 { margin: 0 0 1mm; font-size: .95em; color: #2e7d2e; }
        .answer-key h2 { margin-bottom: 3mm; }
        table.key-table { border-collapse: collapse; width: 100%; }
        table.key-table td { border: 1px solid #bbb; text-align: center;
                             padding: 1.6mm; font-size: 1.05em; }
        .key-note { color: #555; font-style: italic; margin-top: 3mm; }
        .motivating { margin-bottom: 5mm; }
        .motivating h3 { font-size: 1em; color: ${s.accentColor}; margin: 0 0 1.5mm; }
        .essay-theme { border: 2px solid ${s.accentColor}; padding: 4mm;
                       text-align: center; font-weight: bold; font-size: 1.1em;
                       margin-top: 6mm; }
        .sheet-head { display: flex; gap: 8mm; margin-bottom: 4mm; }
        .sheet-head span { display: flex; align-items: flex-end; gap: 2mm; flex: 1; }
        figure.content-image { margin: 2mm auto; text-align: center; }
        figure.content-image img { max-width: 100%; }
        figure.content-image figcaption { font-size: .85em; color: #555;
                                         font-style: italic; margin-top: 1mm; }
        .image-missing { border: 1px dashed #c0392b; color: #c0392b; padding: 6mm; }
        .eq-display { text-align: center; margin: 2.5mm 0; overflow-x: auto; }
        .katex { font-size: 1.04em; }
        """.trimIndent() + themeCss(a) + correctorCss(a)
    }

    // ------------------------------------------------- temas impressos (R4)

    /**
     * Paleta do tema derivada do acento do estilo (a cor do usuário
     * continua mandando). Econômica é preto e branco puro com traços
     * finos, mesmo se o acento configurado for colorido. Tonais são
     * claríssimos (fotocopiam bem) e cor nunca carrega informação
     * sozinha: selos, ✓ e números acompanham.
     */
    private data class PrintPalette(
        val accent: String,
        val tonal: String,
        val tonal2: String,
        val soft: String,
        val line: String,
        val onAccent: String,
        val radius: String,
        val radiusSm: String,
        val sealRadius: String,
        val economica: Boolean,
    )

    private fun paletteOf(a: Assessment): PrintPalette {
        val theme = themeOf(a)
        if (theme == "economica") {
            return PrintPalette(
                accent = "#111111", tonal = "#f4f4f4", tonal2 = "#e9e9e9",
                soft = "#b5b5b5", line = "#8a8a8a", onAccent = "#ffffff",
                radius = "2.4mm", radiusSm = "1.6mm",
                sealRadius = "58% 42% 55% 45% / 55% 58% 42% 45%",
                economica = true,
            )
        }
        val accent = validHex(a.style.accentColor) ?: "#4b44a6"
        val tonalWhite = when (theme) {
            "acolhedora" -> 0.92
            "enem-classica" -> 0.95
            else -> 0.94
        }
        return PrintPalette(
            accent = accent,
            tonal = mixWithWhite(accent, tonalWhite),
            tonal2 = mixWithWhite(accent, 0.86),
            soft = mixWithWhite(accent, 0.58),
            line = mixWithWhite(accent, 0.34),
            onAccent = if (luminance(accent) > 0.62) "#111111" else "#ffffff",
            radius = when (theme) {
                "acolhedora" -> "5mm"
                "enem-classica" -> "2mm"
                else -> "4mm"
            },
            radiusSm = when (theme) {
                "acolhedora" -> "3mm"
                "enem-classica" -> "1.4mm"
                else -> "2.4mm"
            },
            // Forma-assinatura (cookie/trevo) traduzida para border-radius
            // assimétrico no selo de versão; ENEM clássica é contida.
            sealRadius = if (theme == "enem-classica") {
                "2.5mm"
            } else {
                "58% 42% 55% 45% / 55% 58% 42% 45%"
            },
            economica = false,
        )
    }

    private fun validHex(hex: String): String? =
        hex.trim().takeIf { it.matches(Regex("#[0-9a-fA-F]{6}|#[0-9a-fA-F]{3}")) }
            ?.lowercase()

    private fun rgbOf(hex: String): Triple<Int, Int, Int> {
        val digits = hex.removePrefix("#").let {
            if (it.length == 3) it.map { ch -> "$ch$ch" }.joinToString("") else it
        }
        return Triple(
            digits.substring(0, 2).toInt(16),
            digits.substring(2, 4).toInt(16),
            digits.substring(4, 6).toInt(16),
        )
    }

    private fun luminance(hex: String): Double {
        val (r, g, b) = rgbOf(hex)
        return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
    }

    /** Mistura uma cor "#rrggbb" com branco ([whiteFraction] de branco). */
    private fun mixWithWhite(hex: String, whiteFraction: Double): String {
        val (r, g, b) = rgbOf(hex)
        fun mix(v: Int) = (v + (255 - v) * whiteFraction).toInt().coerceIn(0, 255)
        return "#%02x%02x%02x".format(mix(r), mix(g), mix(b))
    }

    /**
     * CSS extra dos temas novos (vazio no clássico). Traduz os tokens do
     * app para o papel: acento do estilo, raios arredondados, selo de
     * versão na forma-assinatura, hierarquia de capa/caderno/professor.
     * Sem degradê, sem sombra; paddings verticais contidos para a
     * densidade de prova (Expressiva no máximo +1 página vs ENEM atual,
     * econômica empatando). Personalização continua valendo: as regras
     * só reestilizam os elementos que o modelo já manda mostrar.
     */
    private fun themeCss(a: Assessment): String {
        if (!themed(a)) return ""
        val p = paletteOf(a)
        val theme = themeOf(a)
        val paper = a.style.backgroundColor
        // Econômica: selos e faixas em contorno preto, sem área cheia.
        val sealBg = if (p.economica) paper else p.accent
        val sealFg = if (p.economica) p.accent else p.onAccent
        val sealBorder = if (p.economica) "1.8px solid ${p.accent}" else "none"
        val bandBg = if (p.economica) paper else p.accent
        val bandFg = if (p.economica) p.accent else p.onAccent
        val bandBorder = if (p.economica) {
            "border-top: 1.4px solid ${p.accent}; border-bottom: .7px solid ${p.accent};"
        } else {
            ""
        }
        val coverBand = when (theme) {
            "economica" ->
                "height: 1.8mm; background: none; border-top: 2.4px solid ${p.accent}; " +
                    "border-bottom: .8px solid ${p.accent}; border-radius: 0;"
            "enem-classica" ->
                "height: 2.4mm; background: ${p.accent}; border-radius: 1mm;"
            "acolhedora" ->
                "height: 4mm; background: ${p.accent}; border-radius: 999px;"
            else ->
                "height: 3.2mm; background: ${p.accent}; border-radius: 999px;"
        }
        val correctBg = if (p.economica) "#f0f0f0" else "#e7f4e7"
        val correctLine = if (p.economica) "#111111" else "#4a9e4a"
        val correctFg = if (p.economica) "#111111" else "#2e7d2e"
        return """

        /* ---- tema impresso $theme (R4) ---- */
        body.themed .page { border-color: ${p.accent}; }
        body.themed .page::before, body.themed .page-frame::before {
            background: ${p.accent}; }
        body.themed .watermark { color: ${p.accent}; }
        body.themed .page-col + .page-col { border-left-color: ${p.soft}; }
        body.themed main.questions { column-rule-color: ${p.soft}; }
        body.themed .page-num { color: #555; font-weight: bold; }
        body.themed .export-header, body.themed .page-header {
            color: #555; letter-spacing: .02em;
            border-bottom: .7px solid ${p.soft}; padding-bottom: 1mm; }
        body.themed .export-footer, body.themed .page-footer {
            color: #555; letter-spacing: .02em;
            border-top: .7px solid ${p.soft}; padding-top: 1mm; }
        body.themed .answer-card { line-height: 0; }
        body.themed .card-cut.themed {
            border-top: 1.5px dashed ${p.soft}; margin: 1.6mm 0;
            text-align: center; line-height: 1; }
        body.themed .card-cut.themed span {
            position: relative; top: -2.1mm; background: $paper;
            padding: 0 3mm; font-size: 7.5pt; color: ${p.line};
            letter-spacing: .08em; }
        /* capa */
        body.themed .cover { padding-top: 4mm; }
        body.themed .cover::before {
            content: ''; display: block; margin: 0 0 5mm; $coverBand }
        body.themed .cover .logo { margin-bottom: 3mm; }
        body.themed .cover .school {
            color: ${p.accent}; font-size: 11.5pt; letter-spacing: .14em; }
        body.themed .cover h1 {
            color: ${p.accent}; margin: 5mm 0 3mm; line-height: 1.12;
            letter-spacing: -.01em; }
        body.themed .teacher-badge {
            border-radius: 999px; padding: 1.6mm 4.5mm;
            ${if (p.economica) "border-color: #111; color: #111;" else "background: #fbeeee;"} }
        body.themed .version-badge {
            background: $sealBg; color: $sealFg; border: $sealBorder;
            border-radius: ${p.sealRadius}; padding: 3mm 6.5mm;
            font-size: 15pt; letter-spacing: .02em; }
        body.themed table.meta {
            margin: 4mm auto; border-top: .7px solid ${p.soft};
            border-bottom: .7px solid ${p.soft}; }
        body.themed table.meta th {
            color: ${p.line}; font-size: .8em; letter-spacing: .07em;
            text-transform: uppercase; padding: 1.1mm 4mm 1.1mm 0; }
        body.themed table.meta td { padding: 1.1mm 0; font-weight: bold; }
        body.themed .student-fields {
            background: ${p.tonal}; border: .8px solid ${p.soft};
            border-radius: ${p.radius}; padding: 3.4mm 4mm;
            margin: 5mm 0 3mm; gap: 3.5mm 6mm; }
        body.themed .student-fields .field { font-weight: bold; }
        body.themed .line { border-bottom-color: ${p.line}; }
        body.themed .cover-info {
            display: inline-block; background: ${p.tonal}; color: #444;
            border-radius: 999px; padding: 1.2mm 4.5mm; margin: 3mm 0;
            font-weight: bold; }
        body.themed .instructions {
            background: ${p.tonal}; border: .8px solid ${p.soft};
            border-radius: ${p.radius}; padding: 3mm 4mm; margin: 4mm 0; }
        body.themed .instructions h2 {
            color: ${p.accent}; font-size: 10pt; letter-spacing: .1em;
            text-transform: uppercase; margin: 0 0 1.6mm; }
        body.themed h2 { color: ${p.accent}; }
        /* caderno */
        body.themed .section-header { margin: 3.5mm 0 2.5mm; break-after: avoid; }
        body.themed .section-header.band {
            background: $bandBg; color: $bandFg; $bandBorder
            border-radius: ${if (p.economica) "0" else p.radiusSm};
            padding: 1.4mm 3mm; letter-spacing: .02em; }
        body.themed .section-header.underline {
            color: ${p.accent}; border-bottom: 2.4px solid ${p.accent}; }
        body.themed .section-header.plain { color: ${p.accent}; }
        body.themed .question { break-inside: avoid; }
        body.themed .question.sep-box {
            border: .9px solid ${p.soft}; border-radius: ${p.radius};
            padding: 2.8mm; }
        body.themed .q-head {
            align-items: center; padding-bottom: 0; margin-bottom: 1.3mm;
            break-after: avoid; }
        body.themed .sep-line .q-head {
            border-bottom: .7px solid ${p.soft}; padding-bottom: 1.1mm; }
        body.themed .sep-double .q-head {
            border-bottom: 4px double ${p.accent}; padding-bottom: 1.1mm; }
        body.themed .q-label {
            display: inline-block; background: $sealBg; color: $sealFg;
            border: ${if (p.economica) "1.2px solid ${p.accent}" else "none"};
            border-radius: 999px; padding: .55mm 2.8mm; font-size: .98em;
            line-height: 1.15;
            letter-spacing: .01em; }
        body.themed .q-value {
            background: ${p.tonal}; color: #444; border-radius: 999px;
            padding: .5mm 2.4mm; font-size: .85em; font-weight: bold;
            line-height: 1.15;
            white-space: nowrap; }
        body.themed .q-tags {
            color: #666; text-transform: uppercase; letter-spacing: .05em;
            font-size: .76em; }
        body.themed .q-source, body.themed figure.content-image figcaption {
            color: #666; font-style: normal; font-size: .82em; }
        body.themed p { margin-bottom: 1.4mm; }
        body.themed ul { padding-left: 5.5mm; }
        body.themed blockquote {
            border-left: 1.1mm solid ${p.accent}; background: ${p.tonal};
            border-radius: 0 ${p.radiusSm} ${p.radiusSm} 0;
            padding: 1.3mm 3mm; color: #222; font-style: normal;
            break-inside: avoid; }
        body.themed figure.content-image { break-inside: avoid; }
        body.themed .eq-display { margin: 2.2mm 0; }
        body.themed ol.alternatives { margin-top: 1.6mm; break-inside: avoid; }
        body.themed li.alternative { gap: 2.2mm; break-inside: avoid; }
        body.themed .alt-letter { color: ${p.accent}; min-width: 6mm; }
        body.themed .alt-letter.circle {
            border: 1.4px solid ${p.accent}; background: ${p.tonal};
            min-width: 0; width: 1.45em; height: 1.45em; line-height: 1.32em;
            font-size: .9em; }
        body.themed .alt-letter.box {
            border: 1.4px solid ${p.accent}; background: ${p.tonal};
            border-radius: 1.4mm; min-width: 0; width: 1.45em; height: 1.45em;
            line-height: 1.32em; font-size: .9em; }
        body.themed li.alternative.correct {
            background: $correctBg; outline: 1px solid $correctLine;
            border-radius: ${p.radiusSm}; }
        body.themed .correct-mark {
            background: $correctFg; color: #fff; border-radius: 50%;
            width: 1.5em; height: 1.5em; line-height: 1.5em;
            text-align: center; flex: none; font-size: .9em; }
        body.themed .tf-item { gap: 2.2mm; margin-bottom: 1.1mm; break-inside: avoid; }
        body.themed .tf-box {
            border: .9px solid ${p.soft}; background: ${p.tonal};
            border-radius: 999px; padding: .35mm 2.6mm; color: #222;
            line-height: 1.2; }
        body.themed .tf-answer {
            background: $correctBg; color: $correctFg; border-radius: 999px;
            padding: .35mm 2.4mm; line-height: 1.2; }
        body.themed .ruled {
            border-color: ${p.soft}; border-radius: ${p.radiusSm}; }
        body.themed .ruled-line { border-bottom-color: #c4c4c4; }
        body.themed .line-num { color: ${p.line}; }
        body.themed .resolution {
            background: ${if (p.economica) "#f4f4f4" else "#eef6ee"};
            border-left: 1.1mm solid $correctLine;
            border-radius: 0 ${p.radiusSm} ${p.radiusSm} 0;
            padding: 2.2mm 3mm; break-inside: avoid; }
        body.themed .resolution h3 {
            color: $correctFg; text-transform: uppercase;
            letter-spacing: .07em; font-size: .85em; }
        /* professor */
        body.themed .answer-key h2 { margin-bottom: 3.5mm; }
        body.themed .version-seal {
            display: inline-block; background: $sealBg; color: $sealFg;
            border: $sealBorder; border-radius: ${p.sealRadius};
            padding: 1.4mm 4.5mm; font-size: .78em; vertical-align: middle;
            margin-left: 2mm; }
        body.themed table.key-table td {
            border-color: ${p.soft}; padding: 1.8mm; }
        body.themed table.key-table tr:nth-child(odd) td {
            background: ${p.tonal}; }
        body.themed table.key-table td b { color: ${p.accent}; font-size: 1.12em; }
        body.themed .key-note { color: #666; }
        /* redação */
        body.themed .essay-proposal h2 { letter-spacing: .01em; }
        body.themed .motivating {
            background: ${p.tonal}; border-radius: ${p.radius};
            padding: 2mm 3.4mm; margin-bottom: 2.6mm; break-inside: avoid; }
        body.themed .motivating h3 {
            color: ${p.accent}; text-transform: uppercase;
            letter-spacing: .08em; font-size: .85em; }
        body.themed .essay-theme {
            background: ${p.tonal2}; border: none;
            border-radius: ${p.radius}; padding: 3.4mm; color: ${p.accent};
            ${if (p.economica) "background: $paper; border: 1.4px solid ${p.accent}; color: ${p.accent};" else ""} }
        body.themed .sheet-head {
            background: ${p.tonal}; border-radius: ${p.radiusSm};
            padding: 2.2mm 3mm; margin-bottom: 2.5mm; font-weight: bold; }
        body.themed .essay-sheet h2 { margin: 1mm 0 2mm; }
        """.trimIndent()
    }

    /**
     * Margem do corretor ao lado da pauta discursiva. Só entra no CSS
     * quando configurada (correctorMarginMm > 0); nos temas novos ganha
     * o acabamento do tema por cima destas regras neutras.
     */
    private fun correctorCss(a: Assessment): String {
        if (a.style.correctorMarginMm <= 0) return ""
        val themedExtra = if (themed(a)) {
            val p = paletteOf(a)
            """
            body.themed .corrector-margin {
                border-color: ${p.soft}; border-radius: ${p.radiusSm};
                background-color: ${p.tonal}; }
            body.themed .corrector-margin span {
                color: ${p.accent}; background: ${p.tonal}; }
            """.trimIndent()
        } else {
            ""
        }
        return """

        /* margem do corretor (discursiva) */
        .ruled-wrap { display: flex; gap: 3mm; margin-top: 2mm; }
        .ruled-wrap .ruled { flex: 1; margin-top: 0; min-width: 0; }
        .corrector-margin {
            border: 1px solid #bbb; flex: none; position: relative;
            background-image: linear-gradient(
              to bottom, transparent calc(100% - 1px), #ccc calc(100% - 1px));
            background-size: 100% ${a.style.ruledLineHeightMm}mm;
            background-repeat: repeat-y; }
        .corrector-margin span {
            position: absolute; top: 1.2mm; left: 0; right: 0;
            text-align: center; font-size: 7pt; font-weight: bold;
            letter-spacing: .04em; text-transform: uppercase; color: #666;
            background: ${a.style.backgroundColor}; padding: .4mm 0; }
        """.trimIndent() + if (themedExtra.isEmpty()) "" else "\n" + themedExtra
    }

    /** CSS do relatório nos temas novos (média-herói, cartões, barras). */
    private fun reportThemeCss(a: Assessment): String {
        val p = paletteOf(a)
        val paper = a.style.backgroundColor
        val heroBg = if (p.economica) paper else p.accent
        val heroFg = if (p.economica) p.accent else p.onAccent
        val heroBorder = if (p.economica) "1.6px solid ${p.accent}" else "none"
        return """

        /* ---- relatório no tema impresso (R4) ---- */
        body.themed .report-eyebrow {
            color: ${p.accent}; font-size: 9pt; font-weight: bold;
            letter-spacing: .16em; text-transform: uppercase; }
        body.themed .report h1 {
            color: ${p.accent}; font-size: 19pt; margin: 1.5mm 0 1mm;
            line-height: 1.15; }
        body.themed .report-hero {
            display: flex; gap: 4mm; margin: 4mm 0 2mm; align-items: stretch; }
        body.themed .hero-main {
            background: $heroBg; color: $heroFg; border: $heroBorder;
            border-radius: ${p.radius}; padding: 3.6mm 5mm; flex: none;
            display: flex; flex-direction: column; justify-content: center; }
        body.themed .hero-label {
            font-size: 8.5pt; font-weight: bold; letter-spacing: .12em;
            text-transform: uppercase; }
        body.themed .hero-number {
            font-size: 30pt; font-weight: bold; line-height: 1.05; }
        body.themed .hero-max { font-size: 9.5pt; }
        body.themed .stat-cards { display: flex; gap: 3mm; flex: 1; }
        body.themed .stat-card {
            background: ${p.tonal}; border-radius: ${p.radius};
            padding: 3mm 3.4mm; flex: 1; display: flex;
            flex-direction: column; justify-content: center; }
        body.themed .stat-label {
            font-size: 8pt; font-weight: bold; letter-spacing: .1em;
            text-transform: uppercase; color: #666; }
        body.themed .stat-card strong { font-size: 16pt; color: ${p.accent}; }
        body.themed .report h2 {
            margin: 6mm 0 2.5mm; border-bottom: .8px solid ${p.soft};
            padding-bottom: 1.2mm; break-after: avoid; }
        body.themed table.report-table { margin: 2mm 0 4mm; }
        body.themed table.report-table th {
            background: ${p.tonal}; color: ${p.line}; border: none;
            border-bottom: 1.2px solid ${p.soft}; font-size: .8em;
            letter-spacing: .06em; text-transform: uppercase;
            padding: 1.6mm 2mm; }
        body.themed table.report-table td {
            border: none; border-bottom: .7px solid ${p.soft};
            padding: 1.6mm 2mm; }
        body.themed table.report-table tr:nth-child(even) td {
            background: ${p.tonal}; }
        body.themed table.report-table td.final-score strong {
            color: ${p.accent}; font-size: 1.08em; }
        body.themed .bar-row {
            display: flex; align-items: center; gap: 3mm; margin-bottom: 1.6mm; }
        body.themed .bar-label { width: 22mm; flex: none; font-weight: bold; }
        body.themed .bar-count { width: 10mm; flex: none; font-weight: bold; }
        body.themed .bar-track {
            display: inline-block; flex: 1; height: 3.4mm;
            background: ${p.tonal2}; border-radius: 999px; overflow: hidden;
            vertical-align: middle; }
        body.themed .bar-track.inline { flex: none; width: 26mm; height: 2.8mm; }
        body.themed .bar-fill {
            display: block; height: 100%; background: ${p.accent};
            border-radius: 999px; }
        """.trimIndent()
    }

    // ---------------------------------------------------------------- script

    /**
     * Paginação da pré-visualização: lê a geometria dos atributos do body
     * (tamanho da página, margens, colunas) e distribui os blocos em
     * folhas, colocando cabeçalho/rodapé/numeração/marca d'água em cada
     * uma com {pagina}/{total_paginas} substituídos.
     */
    private fun script(preview: Boolean): String {
        if (!preview) {
            // Impressão: só equações; quem pagina é o CSS.
            return """
            (function () {
              function ready() {
                document.querySelectorAll('.eq').forEach(function (el) {
                  try {
                    katex.render(el.getAttribute('data-latex') || '', el, {
                      displayMode: el.getAttribute('data-display') === '1',
                      throwOnError: false
                    });
                  } catch (e) { el.textContent = el.getAttribute('data-latex'); }
                });
                window.__praveskaReady = true;
              }
              if (document.readyState === 'complete') ready();
              else window.addEventListener('load', ready);
            })();
            """.trimIndent()
        }
        return """
        (function () {
          function renderEquations() {
            document.querySelectorAll('.eq').forEach(function (el) {
              try {
                katex.render(el.getAttribute('data-latex') || '', el, {
                  displayMode: el.getAttribute('data-display') === '1',
                  throwOnError: false
                });
              } catch (e) { el.textContent = el.getAttribute('data-latex'); }
            });
          }
          function numAttr(name, fallback) {
            var v = parseFloat(document.body.getAttribute(name));
            return isNaN(v) ? fallback : v;
          }
          function fillPageVars(text, page, total) {
            return text.split('{pagina}').join(String(page))
                       .split('{total_paginas}').join(String(total));
          }
          function paginate() {
            var MM = 96 / 25.4;
            var pageW = numAttr('data-page-width-mm', 210) * MM;
            var pageH = numAttr('data-page-height-mm', 297) * MM;
            var mT = numAttr('data-margin-top-mm', 15) * MM;
            var mB = numAttr('data-margin-bottom-mm', 15) * MM;
            var mL = numAttr('data-margin-left-mm', 15) * MM;
            var mR = numAttr('data-margin-right-mm', 15) * MM;
            var contentW = pageW - mL - mR;
            var contentH = pageH - mT - mB;
            var columns = Math.round(numAttr('data-columns', 2));
            var gap = numAttr('data-column-gap-mm', 8) * MM;
            var spacing = numAttr('data-question-spacing-mm', 6) * MM;
            var colW = columns === 2 ? (contentW - gap) / 2 : contentW;
            var doc = document.getElementById('doc');
            var blocks = Array.prototype.slice.call(
              doc.querySelectorAll(':scope > .block, :scope > main > .block'));
            var measure = document.createElement('div');
            measure.style.cssText = 'position:absolute;visibility:hidden;left:-9999px;top:0;';
            document.body.appendChild(measure);
            function heightOf(block, width) {
              measure.style.width = width + 'px';
              measure.innerHTML = '';
              var clone = block.cloneNode(true);
              clone.style.marginBottom = '0';
              measure.appendChild(clone);
              return clone.getBoundingClientRect().height;
            }
            var pages = [];
            var page = null;
            function newPage() {
              page = { cols: [], heights: [] };
              for (var i = 0; i < columns; i++) { page.cols.push([]); page.heights.push(0); }
              pages.push(page);
              return page;
            }
            function pageHasContent(p) {
              if (p.full) return true;
              return p.cols.some(function (c) { return c.length > 0; });
            }
            blocks.forEach(function (block) {
              var full = block.getAttribute('data-fullwidth') === '1';
              if (full) {
                var h = heightOf(block, contentW);
                var p = newPage();
                p.full = block; p.tall = h > contentH;
                page = null;
                return;
              }
              var bh = heightOf(block, colW) + spacing;
              if (block.getAttribute('data-pagebreak') === '1' && page &&
                  pageHasContent(page)) {
                page = null;
              }
              if (!page) newPage();
              var placed = false;
              for (var c = 0; c < columns; c++) {
                if (page.heights[c] + bh <= contentH) {
                  page.cols[c].push(block);
                  page.heights[c] += bh;
                  placed = true;
                  break;
                }
              }
              if (!placed) {
                if (bh > contentH) {
                  var p2 = newPage();
                  p2.full = block; p2.tall = true;
                  page = null;
                } else {
                  newPage();
                  page.cols[0].push(block);
                  page.heights[0] += bh;
                }
              }
            });
            document.body.removeChild(measure);
            var out = document.createElement('div');
            var total = pages.length;
            pages.forEach(function (p, idx) {
              var pageEl = document.createElement('div');
              pageEl.className = 'page' + (p.tall ? ' tall' : '');
              var watermarkText = document.body.getAttribute('data-watermark');
              if (watermarkText) {
                var wm = document.createElement('div');
                wm.className = 'watermark';
                wm.textContent = fillPageVars(watermarkText, idx + 1, total);
                pageEl.appendChild(wm);
              }
              var headerText = document.body.getAttribute('data-header');
              if (headerText) {
                var headerEl = document.createElement('div');
                headerEl.className = 'export-header';
                headerEl.textContent = fillPageVars(headerText, idx + 1, total);
                pageEl.appendChild(headerEl);
              }
              var footerText = document.body.getAttribute('data-footer');
              if (footerText) {
                var footerEl = document.createElement('div');
                footerEl.className = 'export-footer';
                footerEl.textContent = fillPageVars(footerText, idx + 1, total);
                pageEl.appendChild(footerEl);
              }
              if (p.full) {
                pageEl.appendChild(p.full);
              } else {
                var colsEl = document.createElement('div');
                colsEl.className = 'page-cols';
                p.cols.forEach(function (col) {
                  var colEl = document.createElement('div');
                  colEl.className = 'page-col';
                  col.forEach(function (b) { colEl.appendChild(b); });
                  colsEl.appendChild(colEl);
                });
                pageEl.appendChild(colsEl);
              }
              var numFormat = document.body.getAttribute('data-page-num-format');
              if (numFormat) {
                var num = document.createElement('div');
                num.className = 'page-num ' +
                  (document.body.getAttribute('data-page-num-position') || 'bottom-right');
                num.textContent = fillPageVars(numFormat, idx + 1, total);
                pageEl.appendChild(num);
              }
              out.appendChild(pageEl);
            });
            doc.innerHTML = '';
            doc.appendChild(out);
          }
          function ready() {
            renderEquations();
            if (${if (preview) "true" else "false"}) {
              try { paginate(); } catch (e) { /* mantém folha contínua */ }
            }
            window.__praveskaReady = true;
          }
          if (document.readyState === 'complete') ready();
          else window.addEventListener('load', ready);
        })();
        """.trimIndent()
    }

    companion object {
        fun esc(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

        fun escAttr(s: String): String = esc(s).replace("\"", "&quot;")

        /** Número em pt-BR: 2 -> "2", 1.5 -> "1,5". */
        fun fmtNum(v: Double): String {
            val s = if (v == v.toLong().toDouble()) v.toLong().toString()
            else "%.2f".format(v).trimEnd('0').trimEnd('.')
            return s.replace('.', ',')
        }

        /**
         * Variáveis de cabeçalho/rodapé/marca d'água/numeração:
         * {escola} {disciplina} {turma} {serie} {periodo} {professor}
         * {titulo} {versao} {data} {duracao}
         * {campo:Nome do campo personalizado} {pagina} {total_paginas}.
         * Com [page]/[totalPages] nulos, {pagina}/{total_paginas} ficam
         * para o script de paginação substituir folha a folha.
         */
        fun fillVariables(
            text: String,
            a: Assessment,
            exam: ShuffledExam,
            page: String? = null,
            totalPages: String? = null,
        ): String {
            var result = text
                .replace("{escola}", a.school)
                .replace("{disciplina}", a.subject)
                .replace("{turma}", a.className)
                .replace("{serie}", a.grade)
                .replace("{periodo}", a.term)
                .replace("{professor}", a.teacher)
                .replace("{titulo}", a.title)
                .replace("{versao}", exam.version)
                .replace("{data}", a.date)
                .replace("{duracao}", a.duration)
            result = Regex("\\{campo:([^}]+)\\}").replace(result) { match ->
                a.customFields[match.groupValues[1].trim()] ?: ""
            }
            if (page != null) result = result.replace("{pagina}", page)
            if (totalPages != null) {
                result = result.replace("{total_paginas}", totalPages)
            }
            return result
        }

        /** Lista de variáveis para documentar na interface. */
        const val VARIABLES_HELP =
            "{escola} {disciplina} {turma} {serie} {periodo} {professor} " +
                "{titulo} {versao} {data} {duracao} {pagina} {total_paginas} " +
                "e {campo:Nome} para campo personalizado"
    }
}
