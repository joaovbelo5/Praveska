package br.praveska.model

/**
 * Motor de modelos (Fase 2): todo o visual da prova mora em [ExamStyle],
 * um objeto de parâmetros serializável e tolerante a campos futuros.
 * Um [ExamTemplate] é um estilo nomeado e reutilizável; aplicar um modelo
 * a uma avaliação COPIA os parâmetros para dentro dela — editar a avaliação
 * depois não altera o modelo, e editar o modelo não altera avaliações já
 * aplicadas. Os modelos prontos ([builtinTemplates]) são só ponto de
 * partida editável.
 *
 * Compatibilidade: o JSON da Fase 1 (columns/fontFamily/baseFontSizePt/
 * lineHeight/marginMm/accentColor/showCover/questionLabel/headerText/
 * footerText) lê igual, com os parâmetros novos nos padrões que reproduzem
 * o visual da Fase 1. Campos desconhecidos são preservados em [ExamStyle.extra].
 */

/** Elemento da capa, ligável/desligável e reordenável. */
data class CoverElement(
    val kind: String, // logo|school|title|version|meta|studentFields|info|customFields|instructions
    val visible: Boolean = true,
) {
    fun toJson() = mapOf("kind" to kind, "visible" to visible)

    companion object {
        fun fromJson(raw: Any?): CoverElement {
            val m = raw.asMap()
            return CoverElement(m.str("kind"), m.bool("visible", true))
        }

        val LABELS = linkedMapOf(
            "logo" to "Logo da escola",
            "school" to "Nome da escola",
            "title" to "Título da avaliação",
            "version" to "Versão da prova (A/B/C/D)",
            "meta" to "Dados da avaliação (disciplina, turma, data…)",
            "studentFields" to "Campos do aluno (nome, turma…)",
            "info" to "Resumo (nº de questões e valor total)",
            "customFields" to "Campos personalizados",
            "instructions" to "Instruções gerais",
        )

        fun defaults(): List<CoverElement> = LABELS.keys.map { CoverElement(it) }
    }
}

/** Dimensões físicas dos tamanhos de página suportados, em milímetros. */
object PageSizes {
    /** largura x altura em retrato. */
    fun dimsMm(pageSize: String, landscape: Boolean): Pair<Double, Double> {
        val (w, h) = when (pageSize) {
            "letter" -> 215.9 to 279.4
            "oficio" -> 215.9 to 330.2
            else -> 210.0 to 297.0 // A4
        }
        return if (landscape) h to w else w to h
    }

    fun cssSize(pageSize: String, landscape: Boolean): String {
        val base = when (pageSize) {
            "letter" -> "Letter"
            "oficio" -> "215.9mm 330.2mm"
            else -> "A4"
        }
        return if (landscape && pageSize != "oficio") "$base landscape" else base
    }
}

data class ExamStyle(
    // página
    val pageSize: String = "a4", // a4 | letter | oficio
    val landscape: Boolean = false,
    val marginTopMm: Double = 15.0,
    val marginBottomMm: Double = 15.0,
    val marginLeftMm: Double = 15.0,
    val marginRightMm: Double = 15.0,
    val columns: Int = 2,
    val columnGapMm: Double = 8.0,
    val showColumnRule: Boolean = true,
    val pageNumberEnabled: Boolean = true,
    val pageNumberPosition: String = "bottom-right", // bottom-right|bottom-center|bottom-left|top-right|top-center|top-left
    val pageNumberFormat: String = "{pagina} / {total_paginas}",
    // tipografia: serif | sans | accessible | custom:<fontId>
    val fontFamily: String = "serif",
    val customFontName: String = "",
    val baseFontSizePt: Double = 10.5,
    val lineHeight: Double = 1.35,
    val coverTitleSizePt: Double = 20.0,
    val instructionsSizePt: Double = 0.0, // 0 = tamanho base
    val questionSizePt: Double = 0.0,
    val alternativesSizePt: Double = 0.0,
    val questionLineHeight: Double = 0.0, // 0 = entrelinha base
    val alternativesLineHeight: Double = 0.0,
    // cores e identidade
    val accentColor: String = "#1a3a5c",
    val textColor: String = "#111111",
    val backgroundColor: String = "#ffffff",
    val watermarkText: String = "",
    val watermarkOpacity: Double = 0.08,
    val borderStyle: String = "none", // none | simple | double | topBand
    // tema impresso (R4): classico = visual anterior, renderiza igual;
    // os temas novos redesenham capa, caderno e cartão (entorno).
    val printTheme: String = "classico", // classico|expressiva|economica|enem-classica|acolhedora
    // capa
    val showCover: Boolean = true,
    val coverElements: List<CoverElement> = CoverElement.defaults(),
    val studentNameField: Boolean = true,
    val studentClassField: Boolean = true,
    val studentNumberField: Boolean = false,
    val studentDateField: Boolean = true,
    val studentSignatureField: Boolean = false,
    // questões
    val questionLabel: String = "Questão",
    val questionNumberStyle: String = "label", // label|dot|q|plain
    val questionSeparator: String = "line", // line|none|double|box
    val questionSpacingMm: Double = 6.0,
    val pageBreakPerQuestion: Boolean = false,
    val showQuestionValue: Boolean = true,
    val sectionHeaderStyle: String = "band", // band|underline|plain
    // alternativas
    val alternativeMarker: String = "paren", // paren|circle|box|none
    val alternativeLayout: String = "vertical", // vertical|grid2|grid3
    val alternativeSpacingMm: Double = 1.6,
    // cabeçalho/rodapé com variáveis
    val headerText: String = "",
    val footerText: String = "",
    // pautas (discursiva e redação)
    val ruledLineHeightMm: Double = 7.0,
    val essayRuledStyle: String = "lined", // lined|grid|blank
    val correctorMarginMm: Double = 0.0, // 0 = sem margem do corretor
    /** Parâmetros futuros, preservados na leitura/regravação. */
    val extra: Map<String, Any?> = emptyMap(),
) {
    val pageWidthMm: Double get() = PageSizes.dimsMm(pageSize, landscape).first
    val pageHeightMm: Double get() = PageSizes.dimsMm(pageSize, landscape).second

    fun toJson(): Map<String, Any?> = extra + mapOf(
        "pageSize" to pageSize,
        "landscape" to landscape,
        "marginTopMm" to marginTopMm,
        "marginBottomMm" to marginBottomMm,
        "marginLeftMm" to marginLeftMm,
        "marginRightMm" to marginRightMm,
        // Compatibilidade com a Fase 1 (margem única).
        "marginMm" to marginLeftMm,
        "columns" to columns,
        "columnGapMm" to columnGapMm,
        "showColumnRule" to showColumnRule,
        "pageNumberEnabled" to pageNumberEnabled,
        "pageNumberPosition" to pageNumberPosition,
        "pageNumberFormat" to pageNumberFormat,
        "fontFamily" to fontFamily,
        "customFontName" to customFontName,
        "baseFontSizePt" to baseFontSizePt,
        "lineHeight" to lineHeight,
        "coverTitleSizePt" to coverTitleSizePt,
        "instructionsSizePt" to instructionsSizePt,
        "questionSizePt" to questionSizePt,
        "alternativesSizePt" to alternativesSizePt,
        "questionLineHeight" to questionLineHeight,
        "alternativesLineHeight" to alternativesLineHeight,
        "accentColor" to accentColor,
        "textColor" to textColor,
        "backgroundColor" to backgroundColor,
        "watermarkText" to watermarkText,
        "watermarkOpacity" to watermarkOpacity,
        "borderStyle" to borderStyle,
        "printTheme" to printTheme,
        "showCover" to showCover,
        "coverElements" to coverElements.map { it.toJson() },
        "studentNameField" to studentNameField,
        "studentClassField" to studentClassField,
        "studentNumberField" to studentNumberField,
        "studentDateField" to studentDateField,
        "studentSignatureField" to studentSignatureField,
        "questionLabel" to questionLabel,
        "questionNumberStyle" to questionNumberStyle,
        "questionSeparator" to questionSeparator,
        "questionSpacingMm" to questionSpacingMm,
        "pageBreakPerQuestion" to pageBreakPerQuestion,
        "showQuestionValue" to showQuestionValue,
        "sectionHeaderStyle" to sectionHeaderStyle,
        "alternativeMarker" to alternativeMarker,
        "alternativeLayout" to alternativeLayout,
        "alternativeSpacingMm" to alternativeSpacingMm,
        "headerText" to headerText,
        "footerText" to footerText,
        "ruledLineHeightMm" to ruledLineHeightMm,
        "essayRuledStyle" to essayRuledStyle,
        "correctorMarginMm" to correctorMarginMm,
    )

    companion object {
        private val KNOWN = setOf(
            "pageSize", "landscape", "marginTopMm", "marginBottomMm",
            "marginLeftMm", "marginRightMm", "marginMm", "columns",
            "columnGapMm", "showColumnRule", "pageNumberEnabled",
            "pageNumberPosition", "pageNumberFormat", "fontFamily",
            "customFontName", "baseFontSizePt", "lineHeight",
            "coverTitleSizePt", "instructionsSizePt", "questionSizePt",
            "alternativesSizePt", "questionLineHeight",
            "alternativesLineHeight", "accentColor", "textColor",
            "backgroundColor", "watermarkText", "watermarkOpacity",
            "borderStyle", "printTheme", "showCover", "coverElements",
            "studentNameField",
            "studentClassField", "studentNumberField", "studentDateField",
            "studentSignatureField", "questionLabel", "questionNumberStyle",
            "questionSeparator", "questionSpacingMm", "pageBreakPerQuestion",
            "showQuestionValue", "sectionHeaderStyle", "alternativeMarker",
            "alternativeLayout", "alternativeSpacingMm", "headerText",
            "footerText", "ruledLineHeightMm", "essayRuledStyle",
            "correctorMarginMm",
        )

        fun fromJson(raw: Any?): ExamStyle {
            val m = raw.asMap()
            // Fase 1 tinha margem única (marginMm); ela vira as quatro.
            val legacyMargin = m.num("marginMm", 15.0)
            val cover = m["coverElements"].asList().map { CoverElement.fromJson(it) }
                .filter { it.kind in CoverElement.LABELS }
            // Elementos novos de versões futuras entram no fim, visíveis.
            val coverComplete = cover + CoverElement.LABELS.keys
                .filter { kind -> cover.none { it.kind == kind } }
                .map { CoverElement(it) }
            return ExamStyle(
                pageSize = m.str("pageSize", "a4"),
                landscape = m.bool("landscape"),
                marginTopMm = m.num("marginTopMm", legacyMargin),
                marginBottomMm = m.num("marginBottomMm", legacyMargin),
                marginLeftMm = m.num("marginLeftMm", legacyMargin),
                marginRightMm = m.num("marginRightMm", legacyMargin),
                columns = m.int("columns", 2).coerceIn(1, 2),
                columnGapMm = m.num("columnGapMm", 8.0),
                showColumnRule = m.bool("showColumnRule", true),
                pageNumberEnabled = m.bool("pageNumberEnabled", true),
                pageNumberPosition = m.str("pageNumberPosition", "bottom-right"),
                pageNumberFormat = m.str("pageNumberFormat", "{pagina} / {total_paginas}"),
                fontFamily = m.str("fontFamily", "serif"),
                customFontName = m.str("customFontName"),
                baseFontSizePt = m.num("baseFontSizePt", 10.5),
                lineHeight = m.num("lineHeight", 1.35),
                coverTitleSizePt = m.num("coverTitleSizePt", 20.0),
                instructionsSizePt = m.num("instructionsSizePt", 0.0),
                questionSizePt = m.num("questionSizePt", 0.0),
                alternativesSizePt = m.num("alternativesSizePt", 0.0),
                questionLineHeight = m.num("questionLineHeight", 0.0),
                alternativesLineHeight = m.num("alternativesLineHeight", 0.0),
                accentColor = m.str("accentColor", "#1a3a5c"),
                textColor = m.str("textColor", "#111111"),
                backgroundColor = m.str("backgroundColor", "#ffffff"),
                watermarkText = m.str("watermarkText"),
                watermarkOpacity = m.num("watermarkOpacity", 0.08),
                borderStyle = m.str("borderStyle", "none"),
                // JSON antigo sem o campo = visual clássico, igual ao anterior.
                printTheme = m.str("printTheme", "classico"),
                showCover = m.bool("showCover", true),
                coverElements = coverComplete,
                studentNameField = m.bool("studentNameField", true),
                studentClassField = m.bool("studentClassField", true),
                studentNumberField = m.bool("studentNumberField"),
                studentDateField = m.bool("studentDateField", true),
                studentSignatureField = m.bool("studentSignatureField"),
                questionLabel = m.str("questionLabel", "Questão"),
                questionNumberStyle = m.str("questionNumberStyle", "label"),
                questionSeparator = m.str("questionSeparator", "line"),
                questionSpacingMm = m.num("questionSpacingMm", 6.0),
                pageBreakPerQuestion = m.bool("pageBreakPerQuestion"),
                showQuestionValue = m.bool("showQuestionValue", true),
                sectionHeaderStyle = m.str("sectionHeaderStyle", "band"),
                alternativeMarker = m.str("alternativeMarker", "paren"),
                alternativeLayout = m.str("alternativeLayout", "vertical"),
                alternativeSpacingMm = m.num("alternativeSpacingMm", 1.6),
                headerText = m.str("headerText"),
                footerText = m.str("footerText"),
                ruledLineHeightMm = m.num("ruledLineHeightMm", 7.0),
                essayRuledStyle = m.str("essayRuledStyle", "lined"),
                correctorMarginMm = m.num("correctorMarginMm", 0.0),
                extra = m.filterKeys { it !in KNOWN },
            )
        }
    }
}

// ------------------------------------------------------------------ modelos

data class ExamTemplate(
    val id: String = newId(),
    val name: String = "Novo modelo",
    val description: String = "",
    val style: ExamStyle = ExamStyle(),
    val builtin: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val extra: Map<String, Any?> = emptyMap(),
) {
    fun toJson(): Map<String, Any?> = extra + mapOf(
        "id" to id,
        "name" to name,
        "description" to description,
        "style" to style.toJson(),
        "builtin" to builtin,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
    )

    fun toJsonString(): String = Json.stringify(toJson())

    /** Cópia editável com id novo (duplicar, inclusive modelo pronto). */
    fun duplicated(now: Long = System.currentTimeMillis()): ExamTemplate =
        fromJsonString(toJsonString()).copy(
            id = newId(),
            name = "$name (cópia)",
            builtin = false,
            createdAt = now,
            updatedAt = now,
        )

    companion object {
        private val KNOWN = setOf(
            "id", "name", "description", "style", "builtin",
            "createdAt", "updatedAt",
        )

        fun fromJson(raw: Any?): ExamTemplate {
            val m = raw.asMap()
            return ExamTemplate(
                id = m.str("id", newId()),
                name = m.str("name", "Modelo sem nome"),
                description = m.str("description"),
                style = ExamStyle.fromJson(m["style"]),
                builtin = m.bool("builtin"),
                createdAt = m.long("createdAt"),
                updatedAt = m.long("updatedAt"),
                extra = m.filterKeys { it !in KNOWN },
            )
        }

        fun fromJsonString(text: String): ExamTemplate = fromJson(Json.parse(text))
    }
}

/**
 * Aplica [template] a esta avaliação: copia os parâmetros do modelo para
 * dentro dela e registra de onde veio. Edições posteriores de um lado não
 * afetam o outro (o estilo é um valor imutável copiado).
 */
fun Assessment.applyTemplate(template: ExamTemplate): Assessment =
    copy(style = template.style, appliedTemplateName = template.name)

/**
 * Estilo do modelo Expressiva (R4), o padrão de avaliação nova.
 * Função (não val de topo) para o padrão de [Assessment] em Model.kt
 * não criar ciclo de inicialização entre os arquivos; [ExamStyle] puro
 * continua clássico, então modelo/avaliação antigos renderizam igual.
 */
fun expressiveStyle(): ExamStyle = ExamStyle(
    printTheme = "expressiva",
    columns = 2, fontFamily = "sans", baseFontSizePt = 10.0,
    lineHeight = 1.32,
    marginTopMm = 14.0, marginBottomMm = 14.0,
    marginLeftMm = 14.0, marginRightMm = 14.0,
    accentColor = "#4B44A6", alternativeMarker = "circle",
    questionNumberStyle = "label", questionSpacingMm = 5.0,
    alternativeSpacingMm = 1.4, coverTitleSizePt = 24.0,
    studentNumberField = true, correctorMarginMm = 16.0,
    headerText = "{escola} — {disciplina}",
    footerText = "{titulo} · Versão {versao}",
)

/** Modelos prontos: pontos de partida editáveis, nunca limites. */
fun builtinTemplates(): List<ExamTemplate> = listOf(
    ExamTemplate(
        id = "builtin-expressiva",
        name = "Expressiva",
        description = "Novo padrão: capa com faixa de acento e selo de versão, " +
            "2 colunas, letra em círculo e margem do corretor.",
        builtin = true,
        style = expressiveStyle(),
    ),
    ExamTemplate(
        id = "builtin-expressiva-economica",
        name = "Expressiva econômica",
        description = "A Expressiva em preto e branco puro e traços finos, " +
            "para fotocópia e impressora escolar, sem gastar páginas a mais.",
        builtin = true,
        style = ExamStyle(
            printTheme = "economica",
            columns = 2, fontFamily = "serif", baseFontSizePt = 10.5,
            lineHeight = 1.35,
            marginTopMm = 15.0, marginBottomMm = 15.0,
            marginLeftMm = 15.0, marginRightMm = 15.0,
            accentColor = "#000000", textColor = "#000000",
            alternativeMarker = "circle", questionSpacingMm = 6.0,
            alternativeSpacingMm = 1.6, coverTitleSizePt = 22.0,
            studentNumberField = true, correctorMarginMm = 14.0,
            headerText = "{escola} — {disciplina}",
            footerText = "{titulo} · Versão {versao}",
        ),
    ),
    ExamTemplate(
        id = "builtin-enem-classica",
        name = "ENEM clássica",
        description = "Cara de caderno oficial: 2 colunas, fonte serifada densa " +
            "e hierarquia revisada da capa ao cartão.",
        builtin = true,
        style = ExamStyle(
            printTheme = "enem-classica",
            columns = 2, fontFamily = "serif", baseFontSizePt = 10.5,
            lineHeight = 1.35,
            marginTopMm = 15.0, marginBottomMm = 15.0,
            marginLeftMm = 15.0, marginRightMm = 15.0,
            accentColor = "#1a3a5c", alternativeMarker = "paren",
            questionNumberStyle = "label", questionSpacingMm = 6.0,
            coverTitleSizePt = 20.0,
            headerText = "{escola} — {disciplina}",
            footerText = "{titulo} · Versão {versao}",
        ),
    ),
    ExamTemplate(
        id = "builtin-escolar-acolhedora",
        name = "Escolar acolhedora",
        description = "Fonte maior e mais respiro, uma coluna e caixa de " +
            "identificação simpática — anos iniciais e avaliações formativas.",
        builtin = true,
        style = ExamStyle(
            printTheme = "acolhedora",
            columns = 1, fontFamily = "sans", baseFontSizePt = 12.5,
            lineHeight = 1.5,
            marginTopMm = 18.0, marginBottomMm = 18.0,
            marginLeftMm = 18.0, marginRightMm = 18.0,
            accentColor = "#4B44A6", alternativeMarker = "circle",
            questionNumberStyle = "label", questionSpacingMm = 9.0,
            alternativeSpacingMm = 2.4, coverTitleSizePt = 26.0,
            studentNumberField = true, ruledLineHeightMm = 7.6,
            correctorMarginMm = 18.0,
            headerText = "{escola}",
            footerText = "{disciplina} · {turma}",
        ),
    ),
    ExamTemplate(
        id = "builtin-enem",
        name = "ENEM",
        description = "Caderno em 2 colunas, fonte serifada pequena, capa completa com versão.",
        builtin = true,
        style = ExamStyle(
            columns = 2, fontFamily = "serif", baseFontSizePt = 10.5,
            marginTopMm = 15.0, marginBottomMm = 15.0,
            marginLeftMm = 15.0, marginRightMm = 15.0,
            accentColor = "#1a3a5c", questionNumberStyle = "label",
            headerText = "{escola} — {disciplina}",
            footerText = "{titulo} · Versão {versao}",
        ),
    ),
    ExamTemplate(
        id = "builtin-escolar",
        name = "Escolar",
        description = "Uma coluna, fonte sem serifa maior, alternativas em caixa — prova de sala.",
        builtin = true,
        style = ExamStyle(
            columns = 1, fontFamily = "sans", baseFontSizePt = 12.0,
            lineHeight = 1.45,
            marginTopMm = 18.0, marginBottomMm = 18.0,
            marginLeftMm = 20.0, marginRightMm = 20.0,
            accentColor = "#14532d", questionNumberStyle = "dot",
            alternativeMarker = "box", questionSpacingMm = 8.0,
            studentNumberField = true,
            headerText = "{escola}",
            footerText = "{disciplina} · {turma}",
        ),
    ),
    ExamTemplate(
        id = "builtin-concurso-ce",
        name = "Concurso C/E",
        description = "Estilo banca: 2 colunas, numeração simples, marca d'água e faixa superior.",
        builtin = true,
        style = ExamStyle(
            printTheme = "expressiva",
            columns = 2, fontFamily = "sans", baseFontSizePt = 10.0,
            lineHeight = 1.3,
            marginTopMm = 14.0, marginBottomMm = 14.0,
            marginLeftMm = 13.0, marginRightMm = 13.0,
            accentColor = "#111111", questionNumberStyle = "plain",
            questionSeparator = "none", borderStyle = "topBand",
            watermarkText = "{escola}", watermarkOpacity = 0.05,
            headerText = "{titulo} — Versão {versao}",
            footerText = "{escola}",
            studentSignatureField = true,
        ),
    ),
    ExamTemplate(
        id = "builtin-fonte-ampliada",
        name = "Fonte ampliada",
        description = "Acessibilidade: fonte grande, uma coluna, espaçamentos generosos.",
        builtin = true,
        style = ExamStyle(
            printTheme = "expressiva",
            columns = 1, fontFamily = "accessible", baseFontSizePt = 16.0,
            lineHeight = 1.6, coverTitleSizePt = 26.0,
            marginTopMm = 18.0, marginBottomMm = 18.0,
            marginLeftMm = 18.0, marginRightMm = 18.0,
            accentColor = "#111111", questionNumberStyle = "label",
            questionSpacingMm = 10.0, alternativeSpacingMm = 3.0,
            alternativeMarker = "circle", ruledLineHeightMm = 10.0,
            pageNumberFormat = "Página {pagina} de {total_paginas}",
            pageNumberPosition = "bottom-center",
        ),
    ),
    ExamTemplate(
        id = "builtin-alto-contraste",
        name = "Alto contraste",
        description = "Acessibilidade: preto sobre branco, fonte acessível, bordas fortes.",
        builtin = true,
        style = ExamStyle(
            printTheme = "expressiva",
            columns = 1, fontFamily = "accessible", baseFontSizePt = 13.0,
            lineHeight = 1.55,
            marginTopMm = 16.0, marginBottomMm = 16.0,
            marginLeftMm = 16.0, marginRightMm = 16.0,
            accentColor = "#000000", textColor = "#000000",
            backgroundColor = "#ffffff", borderStyle = "double",
            questionNumberStyle = "label", questionSeparator = "double",
            alternativeMarker = "box", questionSpacingMm = 8.0,
            alternativeSpacingMm = 2.5, ruledLineHeightMm = 9.0,
        ),
    ),
)
