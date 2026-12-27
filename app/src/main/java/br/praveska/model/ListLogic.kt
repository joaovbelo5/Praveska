package br.praveska.model

import java.text.Normalizer
import java.util.Locale

/**
 * Lógica pura das listas do redesign (fase R1: navegação e listas).
 *
 * Nada aqui grava nem muda formato de dados: é só leitura e derivação sobre
 * o modelo existente, para as telas novas (Avaliações com herói, busca e
 * filtros; Banco com seleção múltipla; Turmas com médias, histórico e
 * prévia de importação) programarem contra regras testáveis sem UI.
 *
 * Datas: o campo [Assessment.date] é texto livre; quando ele parseia nos
 * formatos aceitos por [parseAssessmentDate], o dia é tratado em UTC
 * (início do dia UTC) de forma consistente em status e herói. Texto livre
 * que não parseia simplesmente não participa das regras de data.
 */

// ------------------------------------------------------------------ status

/** Selo de status da avaliação na lista (cor + texto na interface). */
enum class AssessmentStatus(val label: String) {
    RASCUNHO("Rascunho"),
    PRONTA("Pronta"),
    APLICADA("Aplicada"),
    CORRIGIDA("Corrigida"),
}

private const val DAY_MS = 86_400_000L

/** Início do dia (UTC) que contém [now]. */
private fun startOfDayUtc(now: Long): Long = Math.floorDiv(now, DAY_MS) * DAY_MS

/**
 * Status derivado da avaliação, nesta ordem:
 * 1. existe correção salva para ela -> [AssessmentStatus.CORRIGIDA]
 *    (vence qualquer outro sinal, inclusive o status gravado);
 * 2. status gravado "pronta"/"aplicada"/"corrigida" (ignorando caixa e
 *    espaços ao redor) é respeitado como está;
 * 3. data parseada anterior a hoje e com questões -> [AssessmentStatus.APLICADA];
 * 4. com questões ou redação habilitada -> [AssessmentStatus.PRONTA];
 * 5. caso contrário -> [AssessmentStatus.RASCUNHO].
 *
 * O status gravado "rascunho" (padrão histórico) e valores desconhecidos
 * não travam a derivação: caem para as regras 3–5, para uma avaliação
 * antiga com questões não ficar eternamente como rascunho na lista nova.
 */
fun assessmentStatus(
    assessment: Assessment,
    results: List<CorrectionResult>,
    now: Long = System.currentTimeMillis(),
): AssessmentStatus {
    if (results.any { it.assessmentId == assessment.id }) {
        return AssessmentStatus.CORRIGIDA
    }
    when (assessment.status.trim().lowercase(Locale.ROOT)) {
        "pronta" -> return AssessmentStatus.PRONTA
        "aplicada" -> return AssessmentStatus.APLICADA
        "corrigida" -> return AssessmentStatus.CORRIGIDA
    }
    val parsedDate = parseAssessmentDate(assessment.date)
    if (parsedDate != null &&
        parsedDate < startOfDayUtc(now) &&
        assessment.questions.isNotEmpty()
    ) {
        return AssessmentStatus.APLICADA
    }
    if (assessment.questions.isNotEmpty() || assessment.essay.enabled) {
        return AssessmentStatus.PRONTA
    }
    return AssessmentStatus.RASCUNHO
}

// ------------------------------------------------------------------- datas

private val DATE_SLASH = Regex("""(\d{1,2})/(\d{1,2})/(\d{4}|\d{2})""")
private val DATE_DASH_DMY = Regex("""(\d{1,2})-(\d{1,2})-(\d{4})""")
private val DATE_DASH_YMD = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")

/**
 * Parseia a data livre da avaliação. Aceita `dd/MM/yyyy`, `dd/MM/yy`,
 * `dd-MM-yyyy` e `yyyy-MM-dd`, com espaços ao redor (dia e mês podem ter
 * um ou dois dígitos; ano de dois dígitos é lido como 2000–2099).
 * Devolve o epoch millis do início do dia em UTC, ou null para texto
 * livre e para dia/mês inexistentes (31/02, 29/02 em ano não bissexto,
 * mês 13 etc. são validados de verdade).
 */
fun parseAssessmentDate(text: String): Long? {
    val trimmed = text.trim()
    val (day, month, year) = when {
        DATE_SLASH.matches(trimmed) -> {
            val (d, m, y) = DATE_SLASH.matchEntire(trimmed)!!.destructured
            Triple(d.toInt(), m.toInt(), if (y.length == 2) 2000 + y.toInt() else y.toInt())
        }
        DATE_DASH_DMY.matches(trimmed) -> {
            val (d, m, y) = DATE_DASH_DMY.matchEntire(trimmed)!!.destructured
            Triple(d.toInt(), m.toInt(), y.toInt())
        }
        DATE_DASH_YMD.matches(trimmed) -> {
            val (y, m, d) = DATE_DASH_YMD.matchEntire(trimmed)!!.destructured
            Triple(d.toInt(), m.toInt(), y.toInt())
        }
        else -> return null
    }
    if (month !in 1..12 || day !in 1..daysInMonth(year, month)) return null
    return daysFromCivil(year, month, day) * DAY_MS
}

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    else -> if (isLeapYear(year)) 29 else 28 // fevereiro
}

private fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

/** Dias desde 1970-01-01 (algoritmo civil de Howard Hinnant, gregoriano). */
private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    var y = year.toLong()
    if (month <= 2) y -= 1
    val era = Math.floorDiv(y, 400L)
    val yearOfEra = y - era * 400 // [0, 399]
    val monthPrime = ((month + 9) % 12).toLong() // março = 0 ... fevereiro = 11
    val dayOfYear = (153 * monthPrime + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * 146_097 + dayOfEra - 719_468
}

// ------------------------------------------------------------------- herói

/**
 * Avaliação-herói da tela inicial: a próxima a aplicar — menor data
 * parseada de hoje em diante entre as ainda não corrigidas (status
 * derivado diferente de [AssessmentStatus.CORRIGIDA]); empate de data vai
 * para a editada mais recentemente e, persistindo o empate, para a
 * primeira da lista. Sem próxima (todas passadas, corrigidas ou sem data
 * parseável), a mais recentemente editada (maior [Assessment.updatedAt];
 * empate -> primeira da lista). Lista vazia -> null.
 */
fun heroAssessment(
    assessments: List<Assessment>,
    results: List<CorrectionResult>,
    now: Long = System.currentTimeMillis(),
): Assessment? {
    if (assessments.isEmpty()) return null
    val today = startOfDayUtc(now)
    var hero: Assessment? = null
    var heroDate = Long.MAX_VALUE
    for (assessment in assessments) {
        val date = parseAssessmentDate(assessment.date) ?: continue
        if (date < today) continue
        if (assessmentStatus(assessment, results, now) == AssessmentStatus.CORRIGIDA) {
            continue
        }
        val current = hero
        if (current == null ||
            date < heroDate ||
            (date == heroDate && assessment.updatedAt > current.updatedAt)
        ) {
            hero = assessment
            heroDate = date
        }
    }
    if (hero != null) return hero
    var mostRecent = assessments[0]
    for (assessment in assessments) {
        if (assessment.updatedAt > mostRecent.updatedAt) mostRecent = assessment
    }
    return mostRecent
}

// ----------------------------------------------------------------- filtros

/** Filtros da lista de avaliações; campo vazio/nulo não filtra. */
data class AssessmentFilter(
    val search: String = "",
    val subject: String = "",
    val className: String = "",
    val status: AssessmentStatus? = null,
)

/**
 * Filtra as avaliações preservando a ordem de entrada. A busca é por
 * termos: todos precisam aparecer (sem diferenciar caixa) no conjunto de
 * título, escola, disciplina, turma, professor e enunciados das questões
 * ([Content.plainText]). [AssessmentFilter.subject] e
 * [AssessmentFilter.className] casam por igualdade ignorando caixa e
 * espaços (ao redor e repetidos por dentro); [AssessmentFilter.status]
 * usa o status derivado de [assessmentStatus].
 */
fun filterAssessments(
    assessments: List<Assessment>,
    results: List<CorrectionResult>,
    filter: AssessmentFilter,
    now: Long = System.currentTimeMillis(),
): List<Assessment> {
    val terms = filter.search.lowercase(Locale.ROOT)
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
    return assessments.filter { assessment ->
        if (filter.subject.isNotBlank() &&
            facetKey(assessment.subject) != facetKey(filter.subject)
        ) {
            return@filter false
        }
        if (filter.className.isNotBlank() &&
            facetKey(assessment.className) != facetKey(filter.className)
        ) {
            return@filter false
        }
        if (filter.status != null &&
            assessmentStatus(assessment, results, now) != filter.status
        ) {
            return@filter false
        }
        if (terms.isNotEmpty()) {
            val haystack = buildList {
                add(assessment.title)
                add(assessment.school)
                add(assessment.subject)
                add(assessment.className)
                add(assessment.teacher)
                assessment.questions.forEach { add(it.content.plainText()) }
            }.joinToString(" ").lowercase(Locale.ROOT)
            if (!terms.all { it in haystack }) return@filter false
        }
        true
    }
}

/** Chave comparável de faceta: sem caixa, espaços aparados e colapsados. */
private fun facetKey(value: String): String =
    value.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

/**
 * Valores de faceta para os chips de filtro: distintos ignorando caixa
 * (vale a primeira grafia encontrada, já aparada), não-vazios e ordenados
 * sem diferenciar caixa.
 */
private fun facetValues(values: List<String>): List<String> {
    val byKey = LinkedHashMap<String, String>()
    for (value in values) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) continue
        val key = trimmed.lowercase(Locale.ROOT)
        if (key !in byKey) byKey[key] = trimmed
    }
    return byKey.values.sortedWith(String.CASE_INSENSITIVE_ORDER)
}

/** Disciplinas presentes nas avaliações, para o filtro em chips. */
fun assessmentSubjects(assessments: List<Assessment>): List<String> =
    facetValues(assessments.map { it.subject })

/** Turmas presentes nas avaliações, para o filtro em chips. */
fun assessmentClasses(assessments: List<Assessment>): List<String> =
    facetValues(assessments.map { it.className })

/** Status derivados presentes, na ordem do enum, para o filtro em chips. */
fun assessmentStatusesPresent(
    assessments: List<Assessment>,
    results: List<CorrectionResult>,
    now: Long = System.currentTimeMillis(),
): List<AssessmentStatus> {
    val present = assessments
        .map { assessmentStatus(it, results, now) }
        .toSet()
    return AssessmentStatus.entries.filter { it in present }
}

// ------------------------------------------------- banco: seleção múltipla

/**
 * Alterna [id] na seleção do banco, devolvendo um conjunto novo (o
 * original não é tocado): selecionado sai, não selecionado entra.
 */
fun toggleBankSelection(selected: Set<String>, id: String): Set<String> =
    if (id in selected) selected - id else selected + id

/**
 * Questões selecionadas na ordem do banco (não na ordem em que foram
 * tocadas); ids selecionados que não existem mais no banco são ignorados.
 */
fun bankSelectionInOrder(
    bank: List<BankQuestion>,
    selected: Set<String>,
): List<BankQuestion> = bank.filter { it.id in selected }

/**
 * Cópias independentes das selecionadas para inserir numa avaliação, na
 * ordem do banco: cada cópia tem ids novos e [Question.bankId] apontando
 * para a questão original do banco (ver [BankQuestion.copyForAssessment]).
 */
fun bankCopiesForAssessment(
    bank: List<BankQuestion>,
    selected: Set<String>,
): List<Question> = bankSelectionInOrder(bank, selected).map { it.copyForAssessment() }

// ------------------------------------------------------- importação de alunos

/** Prévia da importação: quem entra e quem é duplicado, antes de confirmar. */
data class StudentImportPreview(
    val newStudents: List<Student>,
    val duplicates: List<Student>,
)

/**
 * Nome comparável: sem acento, minúsculo, espaços colapsados. Réplica da
 * normalização privada de Grading.kt, para a prévia concordar com o
 * restante da correção sobre quem é "o mesmo aluno".
 */
private fun normalizeStudentName(name: String): String {
    val semAcento = Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
    return semAcento.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
}

/** Código comparável: aparado e sem diferenciar maiúsculas. */
private fun normalizeStudentCode(code: String): String =
    code.trim().lowercase(Locale.ROOT)

/**
 * Separa os alunos parseados em novos e duplicados. Duplicado é quem tem
 * o mesmo código não-vazio normalizado OU o mesmo nome normalizado de um
 * aluno já existente na turma ou já aceito nesta mesma importação (nome
 * que normaliza para vazio não casa com ninguém, como código vazio).
 * [StudentImportPreview.newStudents] preserva a ordem de [parsed], e
 * [StudentImportPreview.duplicates] também.
 */
fun previewStudentImport(
    existing: List<Student>,
    parsed: List<Student>,
): StudentImportPreview {
    val knownCodes = existing
        .map { normalizeStudentCode(it.code) }
        .filter { it.isNotEmpty() }
        .toMutableSet()
    val knownNames = existing
        .map { normalizeStudentName(it.name) }
        .filter { it.isNotEmpty() }
        .toMutableSet()
    val newStudents = ArrayList<Student>()
    val duplicates = ArrayList<Student>()
    for (student in parsed) {
        val code = normalizeStudentCode(student.code)
        val name = normalizeStudentName(student.name)
        val duplicate = (code.isNotEmpty() && code in knownCodes) ||
            (name.isNotEmpty() && name in knownNames)
        if (duplicate) {
            duplicates.add(student)
        } else {
            newStudents.add(student)
            if (code.isNotEmpty()) knownCodes.add(code)
            if (name.isNotEmpty()) knownNames.add(name)
        }
    }
    return StudentImportPreview(newStudents, duplicates)
}

// ------------------------------------------------------------------ turmas

/**
 * Média percentual (0–100) das correções da turma: média de
 * `finalScore / maxScore * 100` das correções com
 * [CorrectionResult.classId] igual ao id da turma cuja avaliação ainda
 * existe e tem valor máximo maior que zero. Correção de avaliação
 * removida (ou zerada) é ignorada; sem nenhuma correção válida, null.
 * Nota final editada à mão acima do máximo entra como está (pode passar
 * de 100), sem clamp inventado.
 */
fun classAveragePercent(
    schoolClass: SchoolClass,
    assessments: List<Assessment>,
    results: List<CorrectionResult>,
): Double? {
    val byId = assessments.associateBy { it.id }
    val percents = results
        .filter { it.classId == schoolClass.id }
        .mapNotNull { result ->
            val assessment = byId[result.assessmentId] ?: return@mapNotNull null
            val maxScore = Grading.maxScore(assessment)
            if (maxScore <= 0.0) {
                null
            } else {
                Grading.finalScore(assessment, result) / maxScore * 100.0
            }
        }
    return if (percents.isEmpty()) null else percents.average()
}

/**
 * Histórico do aluno, do mais recente para o mais antigo
 * ([CorrectionResult.updatedAt] decrescente; empate mantém a ordem de
 * entrada). Entra a correção ligada pelo id do aluno, ou a avulsa com o
 * mesmo código não-vazio (normalizado: aparado, sem caixa) cuja turma é
 * esta ([classId]) ou nenhuma ([CorrectionResult.classId] nulo) — código
 * igual em outra turma é outro aluno e não entra.
 */
fun studentResultsFor(
    student: Student,
    classId: String,
    results: List<CorrectionResult>,
): List<CorrectionResult> {
    val code = normalizeStudentCode(student.code)
    return results.filter { result ->
        (student.id.isNotBlank() && result.studentId == student.id) ||
            (
                code.isNotEmpty() &&
                    normalizeStudentCode(result.studentCode) == code &&
                    (result.classId == classId || result.classId == null)
                )
    }.sortedByDescending { it.updatedAt }
}

// --------------------------------------------------------------- navegação

/**
 * Índice da barra de navegação inferior (5 destinos: Avaliações, Banco,
 * Correção, Turmas, Mais) para a seção interna atual. As seções 0–3 são
 * elas mesmas; 4–7 (Modelos, Ajustes, Ajuda, Sobre) moram no "Mais" e
 * devolvem 4. Fora do intervalo, coage para a ponta mais próxima:
 * negativo vira 0 (Avaliações) e acima de 7 vira 4 (Mais).
 */
fun bottomNavIndexForSection(section: Int): Int = when {
    section in 0..3 -> section
    section < 0 -> 0
    else -> 4
}
