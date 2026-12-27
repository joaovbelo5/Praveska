package br.praveska.model

/**
 * Banco de questões (Fase 2): questões reutilizáveis com tags e filtros.
 * Inserir numa avaliação cria uma CÓPIA independente (ids novos), guardando
 * [Question.bankId] para, se o professor quiser, atualizar o original
 * depois de editar a cópia. Excluir do banco nunca afeta avaliações.
 */
data class BankQuestion(
    val id: String = newId(),
    val question: Question = Question.newMultipleChoice(),
    val tags: List<String> = emptyList(),
    /** Série/ano escolar (a questão em si não carrega esse campo). */
    val grade: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val extra: Map<String, Any?> = emptyMap(),
) {
    fun toJson(): Map<String, Any?> = extra + mapOf(
        "id" to id,
        "question" to question.toJson(),
        "tags" to tags,
        "grade" to grade,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
    )

    fun toJsonString(): String = Json.stringify(toJson())

    companion object {
        private val KNOWN = setOf(
            "id", "question", "tags", "grade", "createdAt", "updatedAt",
        )

        fun fromJson(raw: Any?): BankQuestion {
            val m = raw.asMap()
            return BankQuestion(
                id = m.str("id", newId()),
                question = Question.fromJson(m["question"]),
                tags = m["tags"].asList().mapNotNull { it as? String },
                grade = m.str("grade"),
                createdAt = m.long("createdAt"),
                updatedAt = m.long("updatedAt"),
                extra = m.filterKeys { it !in KNOWN },
            )
        }

        fun fromJsonString(text: String): BankQuestion = fromJson(Json.parse(text))

        /** Envia uma questão de avaliação para o banco (cópia com ids novos). */
        fun fromQuestion(
            question: Question,
            tags: List<String> = emptyList(),
            grade: String = "",
            now: Long = System.currentTimeMillis(),
        ): BankQuestion = BankQuestion(
            question = question.deepCopy(newBankId = null),
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            grade = grade,
            createdAt = now,
            updatedAt = now,
        )
    }

    /** Cópia independente para inserir numa avaliação, ligada a este original. */
    fun copyForAssessment(): Question = question.deepCopy(newBankId = id)
}

/** Cópia profunda da questão com ids novos em tudo. */
fun Question.deepCopy(newBankId: String? = bankId): Question {
    val copy = Question.fromJson(Json.parse(Json.stringify(toJson())))
    return copy.copy(
        id = newId(),
        bankId = newBankId,
        alternatives = copy.alternatives.map { it.copy(id = newId()) },
        tfItems = copy.tfItems.map { it.copy(id = newId()) },
    )
}

/** Filtros do banco; campo vazio/nulo não filtra. */
data class BankFilter(
    val search: String = "",
    val subject: String = "",
    val grade: String = "",
    val skill: String = "",
    val difficulty: String = "",
    val type: QuestionType? = null,
    val tag: String = "",
)

fun List<BankQuestion>.filterBank(filter: BankFilter): List<BankQuestion> =
    filter { bank ->
        val q = bank.question
        if (filter.type != null && q.type != filter.type) return@filter false
        fun matches(field: String, wanted: String) =
            wanted.isBlank() || field.contains(wanted.trim(), ignoreCase = true)
        if (!matches(q.subject, filter.subject)) return@filter false
        if (!matches(bank.grade, filter.grade)) return@filter false
        if (!matches(q.skill, filter.skill)) return@filter false
        if (!matches(q.difficulty, filter.difficulty)) return@filter false
        if (filter.tag.isNotBlank() &&
            bank.tags.none { it.contains(filter.tag.trim(), ignoreCase = true) }
        ) return@filter false
        if (filter.search.isNotBlank()) {
            val haystack = listOf(
                q.content.plainText(),
                q.alternatives.joinToString(" ") { it.content.plainText() },
                q.tfItems.joinToString(" ") { it.content.plainText() },
                q.subject, q.topic, q.skill, q.difficulty, q.source, q.section,
                bank.grade, bank.tags.joinToString(" "),
            ).joinToString(" ").lowercase()
            val terms = filter.search.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (!terms.all { it in haystack }) return@filter false
        }
        true
    }

/** Valores distintos para montar os filtros na interface. */
fun List<BankQuestion>.bankFacets(): Map<String, List<String>> = mapOf(
    "subject" to map { it.question.subject }.distinctSorted(),
    "grade" to map { it.grade }.distinctSorted(),
    "skill" to map { it.question.skill }.distinctSorted(),
    "difficulty" to map { it.question.difficulty }.distinctSorted(),
    "tag" to flatMap { it.tags }.distinctSorted(),
)

private fun List<String>.distinctSorted(): List<String> =
    map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        .sortedWith(String.CASE_INSENSITIVE_ORDER)
