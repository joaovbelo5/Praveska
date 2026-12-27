package br.praveska.model

import java.util.UUID

/**
 * Modelo de dados do Praveska (Fase 1).
 *
 * Decisões de formato:
 * - Conteúdo rico = lista de segmentos (texto com marcação leve, equação,
 *   imagem). Serializável, versionado e renderiza igual na pré-visualização
 *   e no PDF. Marcação leve dentro do texto: **negrito**, *itálico*,
 *   __sublinhado__, linhas começando com "- " viram lista e "> " citação.
 * - Toda avaliação carrega [Assessment.schemaVersion]; a leitura é tolerante
 *   a campos ausentes/desconhecidos, para backup/exportação futuros e para
 *   os campos da Fase 2 (personalizados, filtros, modelos) entrarem sem
 *   migração destrutiva. Campos desconhecidos de uma avaliação lida são
 *   preservados em [Assessment.extra] e regravados.
 * - O estilo mora num objeto extensível ([ExamStyle] + [ExamStyle.extra]),
 *   embrião do motor de modelos da Fase 2: nada de layout hardcoded solto.
 */

fun newId(): String = UUID.randomUUID().toString()

// ---------------------------------------------------------------- conteúdo

sealed interface Segment {
    fun toJson(): Map<String, Any?>

    data class Text(val text: String) : Segment {
        override fun toJson() = mapOf("kind" to "text", "text" to text)
    }

    /**
     * Equação. [latex] é a forma canônica renderizada pelo KaTeX.
     * [visual] guarda a árvore do editor visual (JSON) quando a equação foi
     * criada/editada nele, para reabrir e continuar montando; equação de
     * LaTeX livre reabre no modo LaTeX ([visual] nulo).
     */
    data class Equation(
        val latex: String,
        val display: Boolean = false,
        val visual: String? = null,
    ) : Segment {
        override fun toJson() = mapOf(
            "kind" to "equation", "latex" to latex,
            "display" to display, "visual" to visual,
        )
    }

    data class Image(
        val imageId: String,
        val size: String = "medium", // small | medium | large | full
        val align: String = "center", // left | center | right
        val caption: String = "",
        val source: String = "",
    ) : Segment {
        override fun toJson() = mapOf(
            "kind" to "image", "imageId" to imageId, "size" to size,
            "align" to align, "caption" to caption, "source" to source,
        )
    }

    companion object {
        fun fromJson(raw: Any?): Segment {
            val m = raw.asMap()
            return when (m.str("kind")) {
                "equation" -> Equation(
                    latex = m.str("latex"),
                    display = m.bool("display"),
                    visual = m.strOrNull("visual"),
                )
                "image" -> Image(
                    imageId = m.str("imageId"),
                    size = m.str("size", "medium"),
                    align = m.str("align", "center"),
                    caption = m.str("caption"),
                    source = m.str("source"),
                )
                else -> Text(m.str("text"))
            }
        }
    }
}

typealias Content = List<Segment>

fun contentOf(text: String): Content = if (text.isEmpty()) emptyList() else listOf(Segment.Text(text))

fun Content.toJson(): List<Any?> = map { it.toJson() }

fun contentFromJson(raw: Any?): Content = raw.asList().map { Segment.fromJson(it) }

/** Texto puro aproximado, para busca e resumos. */
fun Content.plainText(): String = joinToString(" ") { seg ->
    when (seg) {
        is Segment.Text -> seg.text.replace(Regex("[*_>]"), "")
        is Segment.Equation -> seg.latex
        is Segment.Image -> seg.caption
    }
}.trim()

// O estilo (ExamStyle, CoverElement, ExamTemplate, modelos prontos)
// mora em Style.kt — motor de modelos da Fase 2.

// ---------------------------------------------------------------- questões

enum class QuestionType { MULTIPLE_CHOICE, TRUE_FALSE, DISCURSIVE }

data class Alternative(
    val id: String = newId(),
    val content: Content = emptyList(),
    val correct: Boolean = false,
) {
    fun toJson() = mapOf("id" to id, "content" to content.toJson(), "correct" to correct)

    companion object {
        fun fromJson(raw: Any?): Alternative {
            val m = raw.asMap()
            return Alternative(
                id = m.str("id", newId()),
                content = contentFromJson(m["content"]),
                correct = m.bool("correct"),
            )
        }
    }
}

data class TfItem(
    val id: String = newId(),
    val content: Content = emptyList(),
    /** true = certo/verdadeiro, false = errado/falso. */
    val answer: Boolean = true,
) {
    fun toJson() = mapOf("id" to id, "content" to content.toJson(), "answer" to answer)

    companion object {
        fun fromJson(raw: Any?): TfItem {
            val m = raw.asMap()
            return TfItem(
                id = m.str("id", newId()),
                content = contentFromJson(m["content"]),
                answer = m.bool("answer", true),
            )
        }
    }
}

data class Question(
    val id: String = newId(),
    val type: QuestionType = QuestionType.MULTIPLE_CHOICE,
    val content: Content = emptyList(),
    val value: Double = 1.0,
    val subject: String = "",
    val topic: String = "",
    val skill: String = "",
    val difficulty: String = "",
    val source: String = "",
    /** Cabeçalho de seção que agrupa questões (ex.: "Linguagens"). */
    val section: String = "",
    /** Id da questão original no banco, quando veio de lá (Fase 2). */
    val bankId: String? = null,
    /** Resolução/comentário, só aparece na versão do professor. */
    val resolution: Content = emptyList(),
    // múltipla escolha
    val alternatives: List<Alternative> = emptyList(),
    // verdadeiro/falso
    val tfItems: List<TfItem> = emptyList(),
    val tfTrueLabel: String = "C",
    val tfFalseLabel: String = "E",
    // discursiva
    val discursiveLines: Int = 8,
    val discursiveStyle: String = "lined", // lined | grid | blank
    val gradingCriteria: Content = emptyList(),
) {
    fun toJson(): Map<String, Any?> = mapOf(
        "id" to id,
        "type" to type.name,
        "content" to content.toJson(),
        "value" to value,
        "subject" to subject,
        "topic" to topic,
        "skill" to skill,
        "difficulty" to difficulty,
        "source" to source,
        "section" to section,
        "bankId" to bankId,
        "resolution" to resolution.toJson(),
        "alternatives" to alternatives.map { it.toJson() },
        "tfItems" to tfItems.map { it.toJson() },
        "tfTrueLabel" to tfTrueLabel,
        "tfFalseLabel" to tfFalseLabel,
        "discursiveLines" to discursiveLines,
        "discursiveStyle" to discursiveStyle,
        "gradingCriteria" to gradingCriteria.toJson(),
    )

    companion object {
        fun fromJson(raw: Any?): Question {
            val m = raw.asMap()
            return Question(
                id = m.str("id", newId()),
                type = runCatching { QuestionType.valueOf(m.str("type")) }
                    .getOrDefault(QuestionType.MULTIPLE_CHOICE),
                content = contentFromJson(m["content"]),
                value = m.num("value", 1.0),
                subject = m.str("subject"),
                topic = m.str("topic"),
                skill = m.str("skill"),
                difficulty = m.str("difficulty"),
                source = m.str("source"),
                section = m.str("section"),
                bankId = m.strOrNull("bankId"),
                resolution = contentFromJson(m["resolution"]),
                alternatives = m["alternatives"].asList().map { Alternative.fromJson(it) },
                tfItems = m["tfItems"].asList().map { TfItem.fromJson(it) },
                tfTrueLabel = m.str("tfTrueLabel", "C"),
                tfFalseLabel = m.str("tfFalseLabel", "E"),
                discursiveLines = m.int("discursiveLines", 8),
                discursiveStyle = m.str("discursiveStyle", "lined"),
                gradingCriteria = contentFromJson(m["gradingCriteria"]),
            )
        }

        fun newMultipleChoice(): Question = Question(
            type = QuestionType.MULTIPLE_CHOICE,
            alternatives = List(5) { Alternative() },
        )

        fun newTrueFalse(): Question = Question(
            type = QuestionType.TRUE_FALSE,
            tfItems = List(4) { TfItem() },
        )

        fun newDiscursive(): Question = Question(type = QuestionType.DISCURSIVE)
    }
}

// ---------------------------------------------------------------- redação

data class MotivatingText(
    val id: String = newId(),
    val content: Content = emptyList(),
    val source: String = "",
) {
    fun toJson() = mapOf("id" to id, "content" to content.toJson(), "source" to source)

    companion object {
        fun fromJson(raw: Any?): MotivatingText {
            val m = raw.asMap()
            return MotivatingText(
                id = m.str("id", newId()),
                content = contentFromJson(m["content"]),
                source = m.str("source"),
            )
        }
    }
}

data class EssayModule(
    val enabled: Boolean = false,
    val theme: Content = emptyList(),
    val motivatingTexts: List<MotivatingText> = emptyList(),
    val instructions: Content = emptyList(),
    val draftLines: Int = 30,
    val finalLines: Int = 30,
    val value: Double = 10.0,
) {
    fun toJson(): Map<String, Any?> = mapOf(
        "enabled" to enabled,
        "theme" to theme.toJson(),
        "motivatingTexts" to motivatingTexts.map { it.toJson() },
        "instructions" to instructions.toJson(),
        "draftLines" to draftLines,
        "finalLines" to finalLines,
        "value" to value,
    )

    companion object {
        fun fromJson(raw: Any?): EssayModule {
            val m = raw.asMap()
            return EssayModule(
                enabled = m.bool("enabled"),
                theme = contentFromJson(m["theme"]),
                motivatingTexts = m["motivatingTexts"].asList().map { MotivatingText.fromJson(it) },
                instructions = contentFromJson(m["instructions"]),
                draftLines = m.int("draftLines", 30),
                finalLines = m.int("finalLines", 30),
                value = m.num("value", 10.0),
            )
        }
    }
}


/**
 * Configuração da folha de gabarito (cartão-resposta) da avaliação — Fase 3.
 * Modos escolhidos pelo João no plano: página separada destacável ou última
 * página do caderno; 1 ou 2 cartões por folha A4; identificação por bolhas
 * de matrícula (dígitos configuráveis) ou pré-impresso com nome e código a
 * partir da turma escolhida ([classId]).
 */
data class AnswerSheetConfig(
    val enabled: Boolean = true,
    /** separate | lastPage */
    val placement: String = "separate",
    val perSheet: Int = 1,
    /** bubbles | preprinted */
    val idMode: String = "bubbles",
    val digits: Int = 4,
    val classId: String? = null,
) {
    fun toJson() = mapOf(
        "enabled" to enabled, "placement" to placement, "perSheet" to perSheet,
        "idMode" to idMode, "digits" to digits, "classId" to classId,
    )
    companion object {
        fun fromJson(raw: Any?): AnswerSheetConfig {
            val m = raw.asMap()
            return AnswerSheetConfig(
                enabled = m.bool("enabled", true),
                placement = m.str("placement", "separate"),
                perSheet = m.int("perSheet", 1).coerceIn(1, 2),
                idMode = m.str("idMode", "bubbles"),
                digits = m.int("digits", 4).coerceIn(3, 8),
                classId = m.strOrNull("classId"),
            )
        }
    }
}

/** Aluno de uma turma (Fase 3). [code] é a matrícula/código do cartão. */
data class Student(
    val id: String = newId(),
    val name: String = "",
    val code: String = "",
) {
    fun toJson() = mapOf("id" to id, "name" to name, "code" to code)
    companion object {
        fun fromJson(raw: Any?): Student {
            val m = raw.asMap()
            return Student(m.str("id", newId()), m.str("name"), m.str("code"))
        }
    }
}

/** Turma com seus alunos (Fase 3); JSON versionado como as demais entidades. */
data class SchoolClass(
    val id: String = newId(),
    val name: String = "Nova turma",
    val students: List<Student> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val extra: Map<String, Any?> = emptyMap(),
) {
    fun toJson(): Map<String, Any?> = extra + mapOf(
        "id" to id, "name" to name,
        "students" to students.map { it.toJson() },
        "createdAt" to createdAt, "updatedAt" to updatedAt,
    )
    fun toJsonString(): String = Json.stringify(toJson())
    companion object {
        private val KNOWN = setOf("id", "name", "students", "createdAt", "updatedAt")
        fun fromJson(raw: Any?): SchoolClass {
            val m = raw.asMap()
            return SchoolClass(
                id = m.str("id", newId()),
                name = m.str("name", "Turma"),
                students = m["students"].asList().map { Student.fromJson(it) },
                createdAt = m.long("createdAt"),
                updatedAt = m.long("updatedAt"),
                extra = m.filterKeys { it !in KNOWN },
            )
        }
        fun fromJsonString(text: String): SchoolClass = fromJson(Json.parse(text))
    }
}

// ---------------------------------------------------------------- avaliação

data class Assessment(
    val id: String = newId(),
    val schemaVersion: Int = CURRENT_SCHEMA,
    val title: String = "Nova avaliação",
    val school: String = "",
    val teacher: String = "",
    val subject: String = "",
    val className: String = "",
    val grade: String = "",
    val term: String = "",
    val date: String = "",
    val duration: String = "",
    val instructions: Content = emptyList(),
    val logoImageId: String? = null,
    /** Campos personalizados (Fase 2): o modelo já admite. */
    val customFields: Map<String, String> = emptyMap(),
    val status: String = "rascunho",
    // Avaliação nova nasce no modelo Expressiva (R4). Avaliação antiga
    // lida do JSON mantém o estilo gravado (fromJson passa style e
    // appliedTemplateName explicitamente); ExamStyle() puro é clássico.
    val style: ExamStyle = expressiveStyle(),
    /** Nome do modelo aplicado por último (informativo; o estilo é cópia). */
    val appliedTemplateName: String = "Expressiva",
    val questions: List<Question> = emptyList(),
    val essay: EssayModule = EssayModule(),
    val answerSheet: AnswerSheetConfig = AnswerSheetConfig(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Campos desconhecidos preservados na leitura (formato evolui sem perda). */
    val extra: Map<String, Any?> = emptyMap(),
) {
    val totalValue: Double
        get() = questions.sumOf { it.value } + if (essay.enabled) essay.value else 0.0

    fun toJson(): Map<String, Any?> = extra + mapOf(
        "id" to id,
        "schemaVersion" to schemaVersion,
        "title" to title,
        "school" to school,
        "teacher" to teacher,
        "subject" to subject,
        "className" to className,
        "grade" to grade,
        "term" to term,
        "date" to date,
        "duration" to duration,
        "instructions" to instructions.toJson(),
        "logoImageId" to logoImageId,
        "customFields" to customFields,
        "status" to status,
        "style" to style.toJson(),
        "appliedTemplateName" to appliedTemplateName,
        "questions" to questions.map { it.toJson() },
        "essay" to essay.toJson(),
        "answerSheet" to answerSheet.toJson(),
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
    )

    fun toJsonString(): String = Json.stringify(toJson())

    /** Cópia profunda com ids novos (duplicar avaliação). */
    fun duplicated(now: Long = System.currentTimeMillis()): Assessment {
        val copy = fromJsonString(toJsonString())
        return copy.copy(
            id = newId(),
            title = "$title (cópia)",
            questions = copy.questions.map { q ->
                q.copy(
                    id = newId(),
                    alternatives = q.alternatives.map { it.copy(id = newId()) },
                    tfItems = q.tfItems.map { it.copy(id = newId()) },
                )
            },
            essay = copy.essay.copy(
                motivatingTexts = copy.essay.motivatingTexts.map { it.copy(id = newId()) },
            ),
            createdAt = now,
            updatedAt = now,
        )
    }

    companion object {
        const val CURRENT_SCHEMA = 3

        private val KNOWN = setOf(
            "id", "schemaVersion", "title", "school", "teacher", "subject",
            "className", "grade", "term", "date", "duration", "instructions",
            "logoImageId", "customFields", "status", "style", "questions",
            "essay", "createdAt", "updatedAt", "appliedTemplateName", "answerSheet",
        )

        fun fromJson(raw: Any?): Assessment {
            val m = raw.asMap()
            return Assessment(
                id = m.str("id", newId()),
                schemaVersion = m.int("schemaVersion", CURRENT_SCHEMA),
                title = m.str("title", "Sem título"),
                school = m.str("school"),
                teacher = m.str("teacher"),
                subject = m.str("subject"),
                className = m.str("className"),
                grade = m.str("grade"),
                term = m.str("term"),
                date = m.str("date"),
                duration = m.str("duration"),
                instructions = contentFromJson(m["instructions"]),
                logoImageId = m.strOrNull("logoImageId"),
                customFields = m["customFields"].asMap()
                    .mapValues { it.value?.toString() ?: "" },
                status = m.str("status", "rascunho"),
                style = ExamStyle.fromJson(m["style"]),
                appliedTemplateName = m.str("appliedTemplateName"),
                questions = m["questions"].asList().map { Question.fromJson(it) },
                essay = EssayModule.fromJson(m["essay"]),
                answerSheet = AnswerSheetConfig.fromJson(m["answerSheet"]),
                createdAt = m.long("createdAt"),
                updatedAt = m.long("updatedAt"),
                extra = m.filterKeys { it !in KNOWN },
            )
        }

        fun fromJsonString(text: String): Assessment = fromJson(Json.parse(text))
    }
}
