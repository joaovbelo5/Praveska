package br.praveska.model

import java.io.ByteArrayOutputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max

/**
 * Correção, notas e relatórios (Fase 3).
 *
 * Regras de nota (decisões documentadas):
 * - Múltipla escolha com 1 alternativa correta: vale o valor cheio somente
 *   quando exatamente a correta está marcada; dupla (2+ marcadas), branco
 *   ou alternativa errada valem 0.
 * - Múltipla escolha com várias corretas: fração proporcional
 *   `max(0, (acertos - erros) / nº de corretas)` do valor da questão.
 * - Verdadeiro/falso: o valor é dividido igualmente entre os itens; cada
 *   item certo ganha a sua fração, item errado ou em branco ganha 0.
 * - Discursiva e redação: nota lançada manualmente, com clamp entre 0 e o
 *   valor; não lançada vale 0.
 * - [CorrectionResult.finalOverride], quando presente, substitui a soma
 *   (nota final editável pelo professor), com clamp apenas `>= 0`.
 * - O [RowAnswer.status] da leitura (OK/BLANK/DOUBLE/DOUBTFUL) não altera a
 *   nota por si só: vale o que está marcado, segundo as regras acima (a
 *   dupla já zera a questão de 1 correta). É a revisão manual, antes de
 *   salvar, que confirma ou corrige uma leitura duvidosa.
 *
 * Como as respostas guardam ids de alternativas/itens (e não letras), a
 * nota independe da versão embaralhada (A/B/C/D) do aluno.
 */

/** Resposta de uma linha do cartão: questão MC ou um item V/F. */
data class RowAnswer(
    val questionId: String,
    /** Item V/F respondido; null = questão de múltipla escolha. */
    val itemId: String? = null,
    /** MC: ids das alternativas marcadas. */
    val selectedAltIds: List<String> = emptyList(),
    /** V/F: 0 = rótulo verdadeiro, 1 = rótulo falso, -1 = branco. */
    val selectedValue: Int = -1,
    /** Classificação da leitura: OK | BLANK | DOUBLE | DOUBTFUL. */
    val status: String = "OK",
) {
    fun toJson(): Map<String, Any?> = mapOf(
        "questionId" to questionId,
        "itemId" to itemId,
        "selectedAltIds" to selectedAltIds,
        "selectedValue" to selectedValue,
        "status" to status,
    )

    companion object {
        fun fromJson(raw: Any?): RowAnswer {
            val m = raw.asMap()
            return RowAnswer(
                questionId = m.str("questionId"),
                itemId = m.strOrNull("itemId"),
                selectedAltIds = m["selectedAltIds"].asList()
                    .mapNotNull { it as? String },
                selectedValue = m.int("selectedValue", -1),
                status = m.str("status", "OK").ifBlank { "OK" },
            )
        }
    }
}

/**
 * Uma correção salva: respostas lidas do cartão (ou lançadas à mão), notas
 * manuais de discursivas/redação e identificação do aluno. Pode ser avulsa
 * ([studentId] nulo, só nome/código lidos) ou ligada a um aluno de turma.
 * Cartões em partes (avaliação longa) registram [scannedParts] de
 * [totalParts]; campos desconhecidos são preservados em [extra].
 */
data class CorrectionResult(
    val id: String = newId(),
    val assessmentId: String = "",
    /** Versão da prova do aluno: A/B/C/D/Original. */
    val version: String = "A",
    val classId: String? = null,
    val studentId: String? = null,
    val studentName: String = "",
    val studentCode: String = "",
    val answers: List<RowAnswer> = emptyList(),
    /** Notas das discursivas, por id da questão. */
    val manualGrades: Map<String, Double> = emptyMap(),
    val essayGrade: Double? = null,
    /** Nota final editada à mão; substitui a soma quando presente. */
    val finalOverride: Double? = null,
    /** Partes do cartão já escaneadas (1-based). */
    val scannedParts: List<Int> = listOf(1),
    val totalParts: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Campos desconhecidos preservados na leitura (formato evolui sem perda). */
    val extra: Map<String, Any?> = emptyMap(),
) {
    fun toJson(): Map<String, Any?> = extra + mapOf(
        "id" to id,
        "assessmentId" to assessmentId,
        "version" to version,
        "classId" to classId,
        "studentId" to studentId,
        "studentName" to studentName,
        "studentCode" to studentCode,
        "answers" to answers.map { it.toJson() },
        "manualGrades" to manualGrades,
        "essayGrade" to essayGrade,
        "finalOverride" to finalOverride,
        "scannedParts" to scannedParts,
        "totalParts" to totalParts,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
    )

    fun toJsonString(): String = Json.stringify(toJson())

    companion object {
        private val KNOWN = setOf(
            "id", "assessmentId", "version", "classId", "studentId",
            "studentName", "studentCode", "answers", "manualGrades",
            "essayGrade", "finalOverride", "scannedParts", "totalParts",
            "createdAt", "updatedAt",
        )

        fun fromJson(raw: Any?): CorrectionResult {
            val m = raw.asMap()
            val now = System.currentTimeMillis()
            return CorrectionResult(
                id = m.str("id").ifBlank { newId() },
                assessmentId = m.str("assessmentId"),
                version = m.str("version", "A").ifBlank { "A" },
                classId = m.strOrNull("classId"),
                studentId = m.strOrNull("studentId"),
                studentName = m.str("studentName"),
                studentCode = m.str("studentCode"),
                answers = m["answers"].asList().map { RowAnswer.fromJson(it) },
                manualGrades = m["manualGrades"].asMap()
                    .mapValues { (_, v) -> (v as? Number)?.toDouble() ?: 0.0 },
                // Ausente/nulo = não lançada; 0 lançado continua sendo 0.
                essayGrade = (m["essayGrade"] as? Number)?.toDouble(),
                finalOverride = (m["finalOverride"] as? Number)?.toDouble(),
                scannedParts = m["scannedParts"].asList()
                    .mapNotNull { (it as? Number)?.toInt() }
                    .ifEmpty { listOf(1) },
                totalParts = m.int("totalParts", 1).coerceAtLeast(1),
                createdAt = m.long("createdAt", now),
                updatedAt = m.long("updatedAt", now),
                extra = m.filterKeys { it !in KNOWN },
            )
        }

        fun fromJsonString(text: String): CorrectionResult = fromJson(Json.parse(text))
    }
}

/** Nome comparável: sem acento, minúsculo, espaços colapsados. */
private fun normalizeName(name: String): String {
    val semAcento = Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
    return semAcento.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
}

/** Código comparável: aparado e sem diferenciar maiúsculas. */
private fun normalizeCode(code: String): String = code.trim().lowercase(Locale.ROOT)

/** Nota saneada: NaN/infinito viram 0, negativo vira 0. */
private fun sane(value: Double): Double =
    if (value.isNaN() || value.isInfinite()) 0.0 else max(0.0, value)

object Grading {

    /** Nota de UMA questão objetiva (MC ou V/F) a partir das respostas. */
    fun questionScore(question: Question, answers: List<RowAnswer>): Double {
        val value = sane(question.value)
        if (value == 0.0) return 0.0
        return when (question.type) {
            QuestionType.MULTIPLE_CHOICE -> {
                val correctIds = question.alternatives
                    .filter { it.correct }.map { it.id }.toSet()
                if (correctIds.isEmpty()) return 0.0
                // Uma linha por questão; se houver mais de uma, une as marcações.
                val selected = answers
                    .filter { it.questionId == question.id && it.itemId == null }
                    .flatMap { it.selectedAltIds }
                    .toSet()
                if (correctIds.size == 1) {
                    if (selected == correctIds) value else 0.0
                } else {
                    val hits = selected.count { it in correctIds }
                    val errors = selected.size - hits
                    value * max(0, hits - errors).toDouble() / correctIds.size
                }
            }
            QuestionType.TRUE_FALSE -> {
                if (question.tfItems.isEmpty()) return 0.0
                val perItem = value / question.tfItems.size
                question.tfItems.sumOf { item ->
                    val row = answers.firstOrNull {
                        it.questionId == question.id && it.itemId == item.id
                    }
                    val selected = row?.selectedValue ?: -1
                    // 0 = rótulo verdadeiro, 1 = rótulo falso, -1 = branco.
                    val correct = (selected == 0 && item.answer) ||
                        (selected == 1 && !item.answer)
                    if (correct) perItem else 0.0
                }
            }
            // Discursiva é nota manual, não objetiva.
            QuestionType.DISCURSIVE -> 0.0
        }
    }

    /** Soma das questões objetivas (MC + V/F). */
    fun objectiveScore(assessment: Assessment, result: CorrectionResult): Double =
        assessment.questions
            .filter { it.type != QuestionType.DISCURSIVE }
            .sumOf { questionScore(it, result.answers) }

    /** Discursivas + redação lançadas, cada uma com clamp 0..valor. */
    fun manualScore(assessment: Assessment, result: CorrectionResult): Double {
        val discursive = assessment.questions
            .filter { it.type == QuestionType.DISCURSIVE }
            .sumOf { q ->
                (result.manualGrades[q.id] ?: 0.0)
                    .let { if (it.isNaN() || it.isInfinite()) 0.0 else it }
                    .coerceIn(0.0, sane(q.value))
            }
        val essay = if (assessment.essay.enabled) {
            (result.essayGrade ?: 0.0)
                .let { if (it.isNaN() || it.isInfinite()) 0.0 else it }
                .coerceIn(0.0, sane(assessment.essay.value))
        } else {
            0.0
        }
        return discursive + essay
    }

    /** Nota final: [CorrectionResult.finalOverride] ou objetiva + manual. */
    fun finalScore(assessment: Assessment, result: CorrectionResult): Double =
        sane(
            result.finalOverride
                ?: (objectiveScore(assessment, result) + manualScore(assessment, result)),
        )

    /** Valor máximo da avaliação (questões + redação, se habilitada). */
    fun maxScore(assessment: Assessment): Double =
        assessment.questions.sumOf { sane(it.value) } +
            if (assessment.essay.enabled) sane(assessment.essay.value) else 0.0

    /** Todas as partes do cartão (1..totalParts) já foram escaneadas. */
    fun isComplete(result: CorrectionResult): Boolean =
        (1..result.totalParts).all { it in result.scannedParts }

    /**
     * Mesmo aluno na mesma avaliação, com id diferente: casa por
     * [CorrectionResult.studentId], ou por código não-vazio, ou por nome
     * normalizado (sem acento/caixa). Devolve o primeiro que casar.
     */
    fun findDuplicate(
        results: List<CorrectionResult>,
        candidate: CorrectionResult,
    ): CorrectionResult? {
        val candidateName = normalizeName(candidate.studentName)
        val candidateCode = normalizeCode(candidate.studentCode)
        return results.firstOrNull { other ->
            other.id != candidate.id &&
                other.assessmentId == candidate.assessmentId &&
                (
                    (!candidate.studentId.isNullOrBlank() &&
                        other.studentId == candidate.studentId) ||
                        (candidateCode.isNotEmpty() &&
                            normalizeCode(other.studentCode) == candidateCode) ||
                        (candidateName.isNotEmpty() &&
                            normalizeName(other.studentName) == candidateName)
                    )
        }
    }

    /**
     * Liga resultados avulsos (sem [CorrectionResult.studentId]) a alunos da
     * turma, por código não-vazio ou por nome normalizado; devolve lista
     * nova. Quem já tem aluno não é tocado; nome/código em branco são
     * preenchidos a partir do aluno encontrado.
     */
    fun adoptLoose(
        results: List<CorrectionResult>,
        schoolClass: SchoolClass,
    ): List<CorrectionResult> = results.map { result ->
        if (!result.studentId.isNullOrBlank()) {
            result
        } else {
            val code = normalizeCode(result.studentCode)
            val name = normalizeName(result.studentName)
            val student = schoolClass.students.firstOrNull {
                code.isNotEmpty() && normalizeCode(it.code) == code
            } ?: schoolClass.students.firstOrNull {
                name.isNotEmpty() && normalizeName(it.name) == name
            }
            if (student == null) {
                result
            } else {
                result.copy(
                    studentId = student.id,
                    classId = schoolClass.id,
                    studentName = result.studentName.ifBlank { student.name },
                    studentCode = result.studentCode.ifBlank { student.code },
                )
            }
        }
    }

    /**
     * Número em pt-BR sem zeros inúteis: "7,5", "10", "0". Arredonda para
     * no máximo 2 casas decimais (precisão de nota em tela/planilha).
     */
    fun fmt(value: Double): String {
        val clean = if (value.isNaN() || value.isInfinite()) 0.0 else value
        var text = String.format(Locale.forLanguageTag("pt-BR"), "%.2f", clean)
        if ("," in text) text = text.trimEnd('0').trimEnd(',')
        return if (text == "-0") "0" else text
    }
}

// ---------------------------------------------------------------- relatórios

data class QuestionStat(
    val questionId: String,
    /** Número da questão na ordem original da avaliação (1-based). */
    val number: Int,
    /** Correções consideradas. */
    val attempts: Int,
    /** Quantas tiraram o valor cheio da questão. */
    val fullCorrect: Int,
    /** Fração média da nota da questão, 0..1. */
    val avgFraction: Double,
    /**
     * Distratores: texto da alternativa (plainText; letra original se o
     * texto estiver vazio) -> vezes marcada, na ordem original, incluindo
     * zeros. Em V/F: os dois rótulos (verdadeiro/falso) -> vezes marcados
     * somando todos os itens.
     */
    val distractors: List<Pair<String, Int>>,
)

data class ReportData(
    val count: Int,
    val mean: Double,
    val median: Double,
    val min: Double,
    val max: Double,
    /** Faixas percentuais do valor máximo: "0–25%", "25–50%", "50–75%", "75–100%". */
    val distribution: List<Pair<String, Int>>,
    val questionStats: List<QuestionStat>,
)

object Reports {

    private val BANDS = listOf("0–25%", "25–50%", "50–75%", "75–100%")

    private fun objectiveQuestions(assessment: Assessment): List<Pair<Int, Question>> =
        assessment.questions.withIndex()
            .filter { it.value.type != QuestionType.DISCURSIVE }
            .map { (it.index + 1) to it.value }

    /** Percentual da nota final sobre o valor máximo (0 se máximo for 0). */
    private fun percent(assessment: Assessment, result: CorrectionResult): Double {
        val maxScore = Grading.maxScore(assessment)
        return if (maxScore > 0.0) Grading.finalScore(assessment, result) / maxScore * 100.0
        else 0.0
    }

    fun build(assessment: Assessment, results: List<CorrectionResult>): ReportData {
        val finals = results.map { Grading.finalScore(assessment, it) }
        val sorted = finals.sorted()
        val median = when {
            sorted.isEmpty() -> 0.0
            sorted.size % 2 == 1 -> sorted[sorted.size / 2]
            else -> (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        }
        val bands = IntArray(BANDS.size)
        for (result in results) {
            val pct = percent(assessment, result)
            val band = when {
                pct < 25.0 -> 0
                pct < 50.0 -> 1
                pct < 75.0 -> 2
                else -> 3 // inclui acima de 100% (nota final editada)
            }
            bands[band]++
        }
        val stats = objectiveQuestions(assessment).map { (number, question) ->
            val value = sane(question.value)
            val scores = results.map { Grading.questionScore(question, it.answers) }
            QuestionStat(
                questionId = question.id,
                number = number,
                attempts = results.size,
                fullCorrect = if (value > 0.0) {
                    scores.count { it >= value - 1e-9 }
                } else {
                    0
                },
                avgFraction = if (value > 0.0 && scores.isNotEmpty()) {
                    (scores.average() / value).coerceIn(0.0, 1.0)
                } else {
                    0.0
                },
                distractors = distractors(question, results),
            )
        }
        return ReportData(
            count = results.size,
            mean = if (finals.isEmpty()) 0.0 else finals.average(),
            median = median,
            min = sorted.firstOrNull() ?: 0.0,
            max = sorted.lastOrNull() ?: 0.0,
            distribution = BANDS.mapIndexed { i, label -> label to bands[i] },
            questionStats = stats,
        )
    }

    private fun distractors(
        question: Question,
        results: List<CorrectionResult>,
    ): List<Pair<String, Int>> = when (question.type) {
        QuestionType.MULTIPLE_CHOICE -> question.alternatives.mapIndexed { i, alt ->
            val label = alt.content.plainText().ifBlank { ('A' + i).toString() }
            val count = results.count { result ->
                result.answers.any {
                    it.questionId == question.id && it.itemId == null &&
                        alt.id in it.selectedAltIds
                }
            }
            label to count
        }
        QuestionType.TRUE_FALSE -> listOf(
            question.tfTrueLabel to results.sumOf { result ->
                result.answers.count {
                    it.questionId == question.id && it.itemId != null &&
                        it.selectedValue == 0
                }
            },
            question.tfFalseLabel to results.sumOf { result ->
                result.answers.count {
                    it.questionId == question.id && it.itemId != null &&
                        it.selectedValue == 1
                }
            },
        )
        QuestionType.DISCURSIVE -> emptyList()
    }

    /**
     * Resposta em texto comparável entre versões: MC como letra(s) na
     * ordem ORIGINAL das alternativas (A = primeira cadastrada), V/F como
     * sequência de rótulos na ordem original dos itens; "-" = branco.
     */
    private fun answerText(question: Question, result: CorrectionResult): String =
        when (question.type) {
            QuestionType.MULTIPLE_CHOICE -> {
                val selected = result.answers
                    .filter { it.questionId == question.id && it.itemId == null }
                    .flatMap { it.selectedAltIds }.toSet()
                question.alternatives.mapIndexedNotNull { i, alt ->
                    if (alt.id in selected) ('A' + i).toString() else null
                }.joinToString("").ifEmpty { "-" }
            }
            QuestionType.TRUE_FALSE -> question.tfItems.joinToString("") { item ->
                val row = result.answers.firstOrNull {
                    it.questionId == question.id && it.itemId == item.id
                }
                when (row?.selectedValue) {
                    0 -> question.tfTrueLabel
                    1 -> question.tfFalseLabel
                    else -> "-"
                }
            }.ifEmpty { "-" }
            QuestionType.DISCURSIVE -> "-"
        }

    private fun header(assessment: Assessment): List<String> =
        listOf(
            "Código", "Nome", "Versão", "Nota objetiva", "Nota manual",
            "Nota final", "Valor máximo", "%",
        ) + objectiveQuestions(assessment).map { (number, _) -> "Q$number" }

    // ------------------------------------------------------------ CSV

    /**
     * CSV pt-BR para planilha: separador ";", BOM UTF-8 no início (Excel
     * reconhece os acentos), notas com vírgula decimal e uma coluna por
     * questão objetiva (Q<número original>) com a resposta em letras da
     * ordem original das alternativas — comparável entre versões.
     */
    fun csv(assessment: Assessment, results: List<CorrectionResult>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(header(assessment).joinToString(";") { csvEscape(it) }).append("\r\n")
        val maxScore = Grading.maxScore(assessment)
        for (result in results) {
            val cells = listOf(
                result.studentCode,
                result.studentName,
                result.version,
                Grading.fmt(Grading.objectiveScore(assessment, result)),
                Grading.fmt(Grading.manualScore(assessment, result)),
                Grading.fmt(Grading.finalScore(assessment, result)),
                Grading.fmt(maxScore),
                Grading.fmt(percent(assessment, result)),
            ) + objectiveQuestions(assessment).map { (_, q) -> answerText(q, result) }
            sb.append(cells.joinToString(";") { csvEscape(it) }).append("\r\n")
        }
        return sb.toString()
    }

    private fun csvEscape(text: String): String =
        if (text.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + text.replace("\"", "\"\"") + "\""
        } else {
            text
        }

    // ------------------------------------------------------------ XLSX

    /**
     * XLSX (OOXML) mínimo gerado à mão com java.util.zip, sem biblioteca:
     * aba "Resultados" (mesmas colunas do CSV, notas como números) e aba
     * "Questões" (% de acerto médio e distratores por questão objetiva).
     * Texto vai como inlineStr; números como números.
     */
    fun xlsx(assessment: Assessment, results: List<CorrectionResult>): ByteArray {
        val report = build(assessment, results)
        val maxScore = Grading.maxScore(assessment)

        val resultRows = ArrayList<List<Any?>>()
        resultRows.add(header(assessment))
        for (result in results) {
            resultRows.add(
                listOf<Any?>(
                    result.studentCode,
                    result.studentName,
                    result.version,
                    Grading.objectiveScore(assessment, result),
                    Grading.manualScore(assessment, result),
                    Grading.finalScore(assessment, result),
                    maxScore,
                    percent(assessment, result),
                ) + objectiveQuestions(assessment).map { (_, q) -> answerText(q, result) },
            )
        }

        val questionRows = ArrayList<List<Any?>>()
        questionRows.add(
            listOf(
                "Questão", "Enunciado", "Tipo", "Valor", "Tentativas",
                "Acertos completos", "% de acerto médio", "Distratores",
            ),
        )
        val byId = assessment.questions.associateBy { it.id }
        for (stat in report.questionStats) {
            val question = byId[stat.questionId]
            questionRows.add(
                listOf<Any?>(
                    "Q${stat.number}",
                    question?.content?.plainText() ?: "",
                    when (question?.type) {
                        QuestionType.TRUE_FALSE -> "Verdadeiro ou falso"
                        else -> "Múltipla escolha"
                    },
                    question?.let { sane(it.value) } ?: 0.0,
                    stat.attempts.toDouble(),
                    stat.fullCorrect.toDouble(),
                    stat.avgFraction * 100.0,
                    stat.distractors.joinToString("; ") { (label, count) -> "$label: $count" },
                ),
            )
        }

        val parts = linkedMapOf(
            "[Content_Types].xml" to """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>
            """.trimIndent(),
            "_rels/.rels" to """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>
            """.trimIndent(),
            "xl/workbook.xml" to """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Resultados" sheetId="1" r:id="rId1"/><sheet name="Questões" sheetId="2" r:id="rId2"/></sheets></workbook>
            """.trimIndent(),
            "xl/_rels/workbook.xml.rels" to """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/></Relationships>
            """.trimIndent(),
            "xl/worksheets/sheet1.xml" to sheetXml(resultRows),
            "xl/worksheets/sheet2.xml" to sheetXml(questionRows),
        )

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in parts) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun sheetXml(rows: List<List<Any?>>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        sb.append("<sheetData>")
        rows.forEachIndexed { rowIndex, row ->
            sb.append("<row r=\"").append(rowIndex + 1).append("\">")
            row.forEachIndexed { colIndex, cell ->
                val ref = columnName(colIndex) + (rowIndex + 1)
                when (cell) {
                    is Number -> {
                        val d = cell.toDouble()
                        val clean = if (d.isNaN() || d.isInfinite()) 0.0 else d
                        sb.append("<c r=\"").append(ref).append("\"><v>")
                            .append(clean.toString()).append("</v></c>")
                    }
                    null -> Unit // célula vazia: nem entra no XML
                    else -> sb.append("<c r=\"").append(ref)
                        .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(xmlEscape(cell.toString()))
                        .append("</t></is></c>")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    /** 0 -> A, 25 -> Z, 26 -> AA... */
    private fun columnName(index: Int): String {
        var n = index
        val sb = StringBuilder()
        do {
            sb.append('A' + n % 26)
            n = n / 26 - 1
        } while (n >= 0)
        return sb.reverse().toString()
    }

    private fun xmlEscape(text: String): String = buildString {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                // Caracteres de controle inválidos no XML 1.0 são descartados.
                else -> if (c == '\t' || c == '\n' || c == '\r' || c >= ' ') append(c)
            }
        }
    }

    // ------------------------------------------------- importar alunos

    /**
     * Importa alunos colando texto: um nome por linha, ou CSV/TSV com
     * ";", "," ou tabulação (campos entre aspas são respeitados, então
     * nome com vírgula funciona no CSV com ";").
     *
     * - Com cabeçalho (nome/código/matrícula/aluno...), usa as colunas dele.
     * - Sem cabeçalho, o campo só de dígitos é o código e o outro é o nome;
     *   linha só com nome gera código vazio (nunca sequencial inventado).
     * - Linhas vazias e duplicados exatos (nome + código) são removidos.
     */
    fun parseStudents(text: String): List<Student> {
        val lines = text.split(Regex("\r\n|\r|\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        val parsed = lines.map { line -> line to splitFields(line) }

        // Cabeçalho: só a primeira linha, e só se algum campo for um rótulo
        // conhecido de nome/código.
        var nameCol = -1
        var codeCol = -1
        var firstData = 0
        val headerFields = parsed[0].second
        headerFields.forEachIndexed { i, field ->
            val label = normalizeName(field)
            when {
                label == "nome" || label.startsWith("nome ") ||
                    label == "aluno" || label == "aluna" ||
                    label == "estudante" || label == "name" ->
                    if (nameCol < 0) nameCol = i
                label == "codigo" || label.startsWith("codigo ") ||
                    label == "matricula" || label.startsWith("matricula ") ||
                    label == "numero" || label == "id" || label == "ra" ->
                    if (codeCol < 0) codeCol = i
            }
        }
        val hasHeader = nameCol >= 0 || codeCol >= 0
        if (hasHeader) firstData = 1

        val students = ArrayList<Student>()
        val seen = HashSet<Pair<String, String>>()
        for (index in firstData until parsed.size) {
            val (line, rawFields) = parsed[index]
            val fields = rawFields.map { it.trim() }
            var name = ""
            var code = ""
            if (hasHeader) {
                if (nameCol >= 0) name = fields.getOrElse(nameCol) { "" }
                if (codeCol >= 0) code = fields.getOrElse(codeCol) { "" }
                // Cabeçalho só de código ou só de nome: completa com o
                // outro campo quando ele é inequívoco.
                if (name.isEmpty()) {
                    name = fields.filterIndexed { i, f -> i != codeCol && f.isNotEmpty() }
                        .maxByOrNull { it.length } ?: ""
                }
                if (code.isEmpty() && codeCol < 0) {
                    code = fields.firstOrNull { it.isDigitsOnly() } ?: ""
                    if (name == code) name = ""
                }
            } else {
                val nonEmpty = fields.filter { it.isNotEmpty() }
                when {
                    nonEmpty.isEmpty() -> Unit
                    nonEmpty.size == 1 -> name = nonEmpty[0]
                    else -> {
                        val digitField = nonEmpty.firstOrNull { it.isDigitsOnly() }
                        if (digitField != null) {
                            code = digitField
                            // Nome: campo não-dígito mais longo (sobra
                            // turma/turno etc. em colunas extras).
                            name = nonEmpty.filter { it !== digitField && !it.isDigitsOnly() }
                                .maxByOrNull { it.length } ?: ""
                        } else if (delimiterOf(line) == ',') {
                            // Sem código e com vírgula: provavelmente nome
                            // "Sobrenome, Nome" colado como lista simples.
                            name = line
                        } else {
                            name = nonEmpty.maxByOrNull { it.length } ?: ""
                        }
                    }
                }
            }
            name = name.trim().trim('"').trim()
            code = code.trim().trim('"').trim()
            if (name.isEmpty()) continue
            if (!seen.add(name to code)) continue
            students.add(Student(name = name, code = code))
        }
        return students
    }

    private fun String.isDigitsOnly(): Boolean =
        isNotEmpty() && all { it in '0'..'9' }

    /** Delimitador da linha, fora de aspas: tab > ";" > ",". */
    private fun delimiterOf(line: String): Char? {
        var inQuotes = false
        var found: Char? = null
        for (c in line) {
            when {
                c == '"' -> inQuotes = !inQuotes
                !inQuotes && c == '\t' -> return '\t'
                !inQuotes && c == ';' -> found = ';'
                !inQuotes && c == ',' && found == null -> found = ','
            }
        }
        return found
    }

    /** Divide a linha pelo delimitador, respeitando campos entre aspas. */
    private fun splitFields(line: String): List<String> {
        val delimiter = delimiterOf(line) ?: return listOf(line.trim().trim('"'))
        val fields = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == delimiter && !inQuotes -> {
                    fields.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(c)
            }
            i++
        }
        fields.add(current.toString())
        return fields
    }
}
