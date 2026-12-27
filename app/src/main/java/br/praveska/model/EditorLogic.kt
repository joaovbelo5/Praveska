package br.praveska.model

/**
 * Lógica pura do editor redesenhado (R2): reordenação por arrastar e por
 * botões, desfazer exclusão na posição original, resumo do cartão da
 * questão e formatação de texto (negrito/itálico/sublinhado/lista/citação)
 * com estado ativo detectável. Sem Android/Compose, testável na JVM; a UI
 * só traduz gesto e toque para estas funções.
 */

// ------------------------------------------------------------- reordenar

/** Move o item de [from] para [to] (índices limitados à lista). */
fun <T> moveItem(list: List<T>, from: Int, to: Int): List<T> {
    if (list.isEmpty()) return list
    val f = from.coerceIn(0, list.lastIndex)
    val t = to.coerceIn(0, list.lastIndex)
    if (f == t) return list
    val mutable = list.toMutableList()
    val item = mutable.removeAt(f)
    mutable.add(t, item)
    return mutable
}

/**
 * Um passo do arrastar: dado o índice atual do cartão arrastado, o
 * deslocamento vertical acumulado [offsetPx] em relação à posição dele na
 * lista, as alturas medidas de todos os cartões e o respiro entre eles,
 * decide se o cartão já passou do centro do vizinho e deve trocar de
 * lugar. Devolve o novo índice e o deslocamento já compensado (para o
 * cartão não pular visualmente depois da troca). Repete enquanto houver
 * vizinho ultrapassado, então um arrasto rápido pode pular vários.
 */
fun dragSwap(
    currentIndex: Int,
    offsetPx: Float,
    heightsPx: List<Float>,
    gapPx: Float,
): Pair<Int, Float> {
    if (heightsPx.isEmpty() || currentIndex !in heightsPx.indices) {
        return currentIndex to offsetPx
    }
    var index = currentIndex
    var offset = offsetPx
    while (true) {
        when {
            offset > 0f && index < heightsPx.lastIndex -> {
                val distance = (heightsPx[index] + heightsPx[index + 1]) / 2f + gapPx
                if (offset <= distance) return index to offset
                offset -= distance
                index++
            }
            offset < 0f && index > 0 -> {
                val distance = (heightsPx[index] + heightsPx[index - 1]) / 2f + gapPx
                if (-offset <= distance) return index to offset
                offset += distance
                index--
            }
            else -> return index to offset
        }
    }
}

// ------------------------------------------------------- excluir/desfazer

/** Questão excluída guardada para o desfazer: a questão e onde ela estava. */
data class DeletedQuestion(val question: Question, val index: Int)

/** Remove a questão de [index]; devolve a lista nova e o registro p/ desfazer. */
fun removeQuestion(
    questions: List<Question>,
    index: Int,
): Pair<List<Question>, DeletedQuestion?> {
    if (index !in questions.indices) return questions to null
    val deleted = DeletedQuestion(questions[index], index)
    return questions.filterIndexed { i, _ -> i != index } to deleted
}

/**
 * Desfaz a exclusão recolocando a questão na posição original (limitada ao
 * tamanho atual da lista). Se uma questão com o mesmo id já voltou (toque
 * duplo no desfazer), não duplica.
 */
fun restoreQuestion(questions: List<Question>, deleted: DeletedQuestion): List<Question> {
    if (questions.any { it.id == deleted.question.id }) return questions
    val at = deleted.index.coerceIn(0, questions.size)
    val mutable = questions.toMutableList()
    mutable.add(at, deleted.question)
    return mutable
}

/** Expandir/recolher: tocar no cartão aberto fecha; tocar em outro troca. */
fun toggleExpanded(currentId: String?, tappedId: String): String? =
    if (currentId == tappedId) null else tappedId

// ------------------------------------------------------------ resumo/selos

fun questionTypeLabel(type: QuestionType): String = when (type) {
    QuestionType.MULTIPLE_CHOICE -> "Múltipla escolha"
    QuestionType.TRUE_FALSE -> "Verdadeiro/falso"
    QuestionType.DISCURSIVE -> "Discursiva"
}

/** Valor em pt-BR para o selo do cartão: "1 ponto", "0,5 ponto", "2 pontos". */
fun formatPoints(value: Double): String {
    val number = if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        value.toString().replace('.', ',').trimEnd('0').trimEnd(',')
    }
    return if (value == 1.0) "$number ponto" else "$number pontos"
}

/**
 * Selos do cartão recolhido, na ordem de leitura: tipo, valor e, quando
 * preenchidos, disciplina, dificuldade e seção. Nunca só cor: é texto.
 */
fun questionSeals(question: Question): List<String> = buildList {
    add(questionTypeLabel(question.type))
    add(formatPoints(question.value))
    if (question.subject.isNotBlank()) add(question.subject.trim())
    if (question.difficulty.isNotBlank()) add(question.difficulty.trim())
    if (question.section.isNotBlank()) add("Seção: ${question.section.trim()}")
    if (question.bankId != null) add("Do banco")
}

/** Trecho do enunciado para o cartão recolhido. */
fun questionPreview(question: Question, maxChars: Int = 110): String {
    val text = question.content.plainText().replace(Regex("\\s+"), " ").trim()
    if (text.isBlank()) return "(sem enunciado)"
    return if (text.length <= maxChars) text else text.take(maxChars).trimEnd() + "…"
}

// ------------------------------------------------------------- formatação

/** Resultado de uma formatação: texto novo e seleção nova (início, fim). */
data class FormatResult(val text: String, val selectionStart: Int, val selectionEnd: Int)

/** A seleção já está cercada pelo marcador (ex.: **texto**)? */
fun isWrapped(text: String, start: Int, end: Int, marker: String): Boolean {
    val s = start.coerceIn(0, text.length)
    val e = end.coerceIn(s, text.length)
    return s >= marker.length && e + marker.length <= text.length &&
        text.substring(s - marker.length, s) == marker &&
        text.substring(e, e + marker.length) == marker &&
        // "**" não conta como "*" dos dois lados de um negrito.
        !(marker == "*" &&
            ((s >= 2 && text[s - 2] == '*') || (e + 1 < text.length && text[e + 1] == '*')))
}

/**
 * Liga/desliga um marcador ao redor da seleção (negrito **, itálico *,
 * sublinhado __). Sem seleção, insere o par e deixa o cursor no meio.
 * Já marcado, desmarca mantendo a seleção sobre o texto.
 */
fun toggleWrap(text: String, start: Int, end: Int, marker: String): FormatResult {
    val s = start.coerceIn(0, text.length)
    val e = end.coerceIn(s, text.length)
    if (isWrapped(text, s, e, marker)) {
        val newText = text.removeRange(e, e + marker.length)
            .removeRange(s - marker.length, s)
        return FormatResult(newText, s - marker.length, e - marker.length)
    }
    val newText = text.substring(0, s) + marker + text.substring(s, e) +
        marker + text.substring(e)
    return FormatResult(newText, s + marker.length, e + marker.length)
}

/** A linha da seleção já começa com o prefixo ("- " lista, "> " citação)? */
fun hasLinePrefix(text: String, start: Int, prefix: String): Boolean {
    val s = start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0)) + 1
    return text.startsWith(prefix, lineStart)
}

/** Liga/desliga o prefixo na linha da seleção, ajustando a seleção. */
fun toggleLinePrefix(text: String, start: Int, end: Int, prefix: String): FormatResult {
    val s = start.coerceIn(0, text.length)
    val e = end.coerceIn(s, text.length)
    val lineStart = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0)) + 1
    return if (text.startsWith(prefix, lineStart)) {
        val newText = text.removeRange(lineStart, lineStart + prefix.length)
        FormatResult(
            newText,
            (s - prefix.length).coerceAtLeast(lineStart),
            (e - prefix.length).coerceAtLeast(lineStart),
        )
    } else {
        val newText = text.substring(0, lineStart) + prefix + text.substring(lineStart)
        FormatResult(newText, s + prefix.length, e + prefix.length)
    }
}

/** Estado ativo de cada botão da barra de formatação para a seleção atual. */
data class FormatState(
    val bold: Boolean,
    val italic: Boolean,
    val underline: Boolean,
    val list: Boolean,
    val quote: Boolean,
)

fun formatState(text: String, start: Int, end: Int): FormatState = FormatState(
    bold = isWrapped(text, start, end, "**"),
    italic = isWrapped(text, start, end, "*"),
    underline = isWrapped(text, start, end, "__"),
    list = hasLinePrefix(text, start, "- "),
    quote = hasLinePrefix(text, start, "> "),
)

// --------------------------------------------------------------- autosave

enum class AutosaveState { SAVED, SAVING }

/**
 * Indicador calmo do autosave: "Salvando…" só depois de uma alteração e
 * até a gravação (debounce de 700 ms no app + folga), depois "✓ Salvo".
 * Sem alteração desde a abertura, já nasce salvo — nada pisca à toa.
 */
fun autosaveState(lastChangeAtMs: Long?, nowMs: Long, settleMs: Long = 1_100): AutosaveState {
    if (lastChangeAtMs == null) return AutosaveState.SAVED
    return if (nowMs - lastChangeAtMs < settleMs) {
        AutosaveState.SAVING
    } else {
        AutosaveState.SAVED
    }
}
