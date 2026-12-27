package br.praveska.scanner

import br.praveska.model.AnswerSheetConfig
import br.praveska.model.Assessment
import br.praveska.model.QuestionType
import br.praveska.model.ShuffledExam
import br.praveska.model.Student
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

/**
 * Motor do cartão-resposta gerado por avaliação (Fase 3).
 *
 * Mesmo espaço de coordenadas e mesmos marcadores de canto do cartão de
 * teste validado ([Geometry], 1000x707), mas a grade é dinâmica: uma
 * linha por questão de múltipla escolha (2 a 8 alternativas) e uma linha
 * por item de verdadeiro/falso, preenchidas coluna a coluna. Desde a
 * 0.4.1 a letra/dígito fica DENTRO da bolha (os rótulos acima de cada
 * bolha encostavam na linha de baixo e poluíam a grade); o número da
 * questão continua à esquerda. Centros e raios não mudaram e a
 * amostragem do OMR exclui o miolo da letra (ver Omr), então cartões
 * impressos na 0.4.0, sem letra dentro, continuam legíveis.
 *
 * Capacidade prática (linhas objetivas por cartão, bolha r=12, grade de
 * 12 linhas por coluna; ver [CardLayoutEngine.capacity]):
 * - matrícula de 4 dígitos + 5 alternativas: 36 linhas (3 colunas);
 * - matrícula de 4 dígitos + 4 alternativas: 36; + 8 alternativas: 24;
 * - matrícula de 4 dígitos + só V/F (2 opções): 72;
 * - pré-impresso (sem painel de matrícula) + 5 alternativas: 48;
 * - pré-impresso + 8 alternativas: 24; + só V/F: 84.
 * Acima da capacidade a prova é dividida em partes — cada parte é um
 * cartão completo, com marcadores próprios e QR indicando a parte — em
 * vez de encolher a bolha abaixo do legível.
 *
 * O QR carrega só identificação (avaliação, versão, parte, aluno), nunca
 * o gabarito: quem corrige busca a avaliação pelo id e monta o gabarito
 * da versão. As bolhas de versão (A B C D Original) e o painel de
 * matrícula existem para conferência/identificação manual quando o QR
 * não lê.
 */

/** Uma linha objetiva do cartão (questão MC ou item V/F). */
data class CardRowSpec(
    /** Número impresso na prova (posição da questão na versão). */
    val questionNumber: Int,
    val questionId: String,
    /** Id do item V/F; `null` = múltipla escolha. */
    val itemId: String?,
    /** Rótulo impresso à esquerda, ex. "12." ou "13.2" (questão.item). */
    val label: String,
    /** MC: A..H conforme o nº de alternativas; V/F: rótulos configurados. */
    val optionLabels: List<String>,
    /** Índices corretos na ordem impressa. */
    val correctIndices: List<Int>,
    /** Ids das alternativas na ordem impressa; vazio para V/F. */
    val altIds: List<String> = emptyList(),
    /** Ids das alternativas corretas; vazio para V/F. */
    val correctAltIds: List<String> = emptyList(),
)

/** Conteúdo decodificado do QR do cartão (sem gabarito). */
data class CardPayload(
    val assessmentId: String,
    val version: String,
    val part: Int,
    val totalParts: Int,
    val studentId: String?,
    val studentCode: String?,
)

/**
 * Um cartão pronto para imprimir e para ler: linhas, bolhas amostradas
 * pela leitura ([Omr.readLayout]) e o desenho em comandos — a geometria
 * desenhada é exatamente a das bolhas.
 */
class CardLayout(
    val rows: List<CardRowSpec>,
    val part: Int,
    val totalParts: Int,
    val payload: String,
    /** Bolhas por linha, paralelo a [rows] e a `optionLabels` de cada uma. */
    val bubbles: List<List<Geometry.Bubble>>,
    /** Bolhas da matrícula por dígito (10 cada); vazio se pré-impresso. */
    val codeBubbles: List<List<Geometry.Bubble>>,
    /** Bolhas de versão A, B, C, D, Original (5), para conferência manual. */
    val versionBubbles: List<Geometry.Bubble>,
    /** Retângulo do QR sem a quiet zone: x, y, tamanho. */
    val qrRect: DoubleArray,
    val drawCommands: List<DrawCmd>,
) {
    /**
     * SVG completo do cartão (viewBox 0 0 1000 707), a partir dos mesmos
     * [drawCommands] — é o que entra no HTML/PDF. Texto escapado, fonte
     * sans-serif genérica, fundo branco (quiet zone do QR inclusa).
     */
    fun toSvg(): String {
        val sb = StringBuilder()
        sb.append(
            "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 1000 707\" " +
                "width=\"1000\" height=\"707\" font-family=\"sans-serif\">",
        )
        sb.append("<rect x=\"0\" y=\"0\" width=\"1000\" height=\"707\" fill=\"#fff\"/>")
        for (cmd in drawCommands) {
            // Cor/raio/preenchimento só existem no entorno dos temas
            // novos; sem eles o SVG é exatamente o clássico.
            when (cmd) {
                is DrawCmd.FillRect -> {
                    sb.append(
                        "<rect x=\"${n(cmd.x)}\" y=\"${n(cmd.y)}\" width=\"${n(cmd.w)}\" " +
                            "height=\"${n(cmd.h)}\"",
                    )
                    if (cmd.cornerRadius > 0) {
                        sb.append(" rx=\"${n(cmd.cornerRadius)}\"")
                    }
                    sb.append(" fill=\"")
                        .append(CardArt.validHex(cmd.colorHex) ?: "#000")
                        .append("\"/>")
                }
                is DrawCmd.StrokeRect -> {
                    sb.append(
                        "<rect x=\"${n(cmd.x)}\" y=\"${n(cmd.y)}\" width=\"${n(cmd.w)}\" " +
                            "height=\"${n(cmd.h)}\"",
                    )
                    if (cmd.cornerRadius > 0) {
                        sb.append(" rx=\"${n(cmd.cornerRadius)}\"")
                    }
                    sb.append(" fill=\"none\" stroke=\"")
                        .append(CardArt.validHex(cmd.colorHex) ?: "#000")
                        .append("\" stroke-width=\"${n(cmd.lineWidth)}\"/>")
                }
                is DrawCmd.StrokeCircle -> sb.append(
                    "<circle cx=\"${n(cmd.cx)}\" cy=\"${n(cmd.cy)}\" r=\"${n(cmd.r)}\" " +
                        "fill=\"${CardArt.validHex(cmd.fillColorHex) ?: "none"}\" " +
                        "stroke=\"${CardArt.validHex(cmd.colorHex) ?: "#000"}\" " +
                        "stroke-width=\"${n(cmd.lineWidth)}\"/>",
                )
                is DrawCmd.Line -> {
                    sb.append(
                        "<line x1=\"${n(cmd.x1)}\" y1=\"${n(cmd.y1)}\" x2=\"${n(cmd.x2)}\" " +
                            "y2=\"${n(cmd.y2)}\" " +
                            "stroke=\"${CardArt.validHex(cmd.colorHex) ?: "#000"}\" " +
                            "stroke-width=\"${n(cmd.lineWidth)}\"",
                    )
                    if (cmd.dashed) sb.append(" stroke-dasharray=\"6 4\"")
                    sb.append("/>")
                }
                is DrawCmd.Text -> {
                    val anchor = when (cmd.align) {
                        DrawCmd.Align.LEFT -> "start"
                        DrawCmd.Align.CENTER -> "middle"
                        DrawCmd.Align.RIGHT -> "end"
                    }
                    sb.append(
                        "<text x=\"${n(cmd.x)}\" y=\"${n(cmd.y)}\" " +
                            "font-size=\"${n(cmd.size)}\" text-anchor=\"$anchor\"",
                    )
                    if (cmd.bold) sb.append(" font-weight=\"bold\"")
                    val color = CardArt.validHex(cmd.colorHex)
                    if (color != null) {
                        sb.append(" fill=\"").append(color).append("\">")
                    } else {
                        val g = cmd.gray.coerceIn(0, 255)
                        sb.append(" fill=\"#")
                            .append(String.format(Locale.US, "%02x%02x%02x", g, g, g))
                            .append("\">")
                    }
                    sb.append(escapeXml(cmd.text)).append("</text>")
                }
            }
        }
        sb.append("</svg>")
        return sb.toString()
    }

    private fun n(v: Double): String {
        val s = String.format(Locale.US, "%.2f", v)
        return s.trimEnd('0').trimEnd('.').ifEmpty { "0" }
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}

object CardLayoutEngine {

    // ---- geometria da grade dinâmica (espaço 1000x707 de Geometry) ----
    private const val BUBBLE_R = 12.0
    private const val ROWS_PER_COLUMN = 12
    private const val GRID_FIRST_Y = 232.0
    private const val ROW_PITCH = 35.0
    private const val OPTION_PITCH = 34.0
    /** Do início da coluna ao centro da 1ª bolha (área do número). */
    private const val FIRST_BUBBLE_OFFSET = 52.0
    private const val COLUMN_GAP = 14.0
    private const val GRID_RIGHT = 924.0
    private const val GRID_LEFT_PREPRINTED = 80.0

    // Painel de matrícula (à esquerda, quando idMode=bubbles).
    private const val CODE_FIRST_X = 120.0
    private const val CODE_PITCH = 34.0

    // Cabeçalho.
    private const val HEADER_CENTER_X = 436.0 // título, à esquerda do QR
    private const val VERSION_Y = 158.0
    private const val VERSION_FIRST_X = 196.0
    private const val VERSION_PITCH = 50.0
    private val VERSION_LABELS = listOf("A", "B", "C", "D", "Original")
    private const val QR_X = 796.0
    private const val QR_Y = 66.0
    private const val QR_SIZE = 118.0

    /** Linhas objetivas da versão, na ordem impressa (discursivas fora). */
    fun rowsFor(exam: ShuffledExam): List<CardRowSpec> {
        val rows = mutableListOf<CardRowSpec>()
        exam.questions.forEachIndexed { index, sq ->
            val number = index + 1
            val q = sq.question
            when (q.type) {
                QuestionType.MULTIPLE_CHOICE -> rows += CardRowSpec(
                    questionNumber = number,
                    questionId = q.id,
                    itemId = null,
                    label = "$number.",
                    optionLabels = sq.alternatives.indices.map { ('A' + it).toString() },
                    correctIndices = sq.alternatives.mapIndexedNotNull { i, alt ->
                        if (alt.correct) i else null
                    },
                    altIds = sq.alternatives.map { it.id },
                    correctAltIds = sq.alternatives.filter { it.correct }.map { it.id },
                )
                QuestionType.TRUE_FALSE -> sq.tfItems.forEachIndexed { itemIndex, item ->
                    rows += CardRowSpec(
                        questionNumber = number,
                        questionId = q.id,
                        itemId = item.id,
                        label = "$number.${itemIndex + 1}",
                        optionLabels = listOf(q.tfTrueLabel, q.tfFalseLabel),
                        correctIndices = listOf(if (item.answer) 0 else 1),
                        altIds = emptyList(),
                        correctAltIds = emptyList(),
                    )
                }
                QuestionType.DISCURSIVE -> Unit // sem bolha: correção manual
            }
        }
        return rows
    }

    /**
     * Quantas linhas objetivas cabem num cartão com esta configuração,
     * supondo todas com [maxOptions] opções. É a capacidade de referência
     * (a divisão real em [layouts] usa a largura de cada coluna, então
     * linhas V/F estreitas podem caber além deste número).
     */
    fun capacity(config: AnswerSheetConfig, maxOptions: Int): Int {
        val digits = if (config.idMode == "bubbles") config.digits.coerceIn(3, 8) else 0
        return columnsThatFit(gridLeft(digits), columnWidth(max(1, maxOptions))) *
            ROWS_PER_COLUMN
    }

    /**
     * Um layout por parte (1 se couber tudo). [student] != null =
     * pré-impresso com nome/código e sem painel de matrícula (mais espaço
     * para questões); sem aluno e idMode=bubbles, painel de matrícula à
     * esquerda; sem aluno e idMode=preprinted, cartão genérico sem painel.
     */
    fun layouts(
        assessment: Assessment,
        exam: ShuffledExam,
        student: Student? = null,
    ): List<CardLayout> {
        val config = assessment.answerSheet
        val digits = if (student == null && config.idMode == "bubbles") {
            config.digits.coerceIn(3, 8)
        } else {
            0
        }
        val left = gridLeft(digits)
        val rows = rowsFor(exam)
        val parts = splitInParts(rows, left)
        return parts.mapIndexed { index, partRows ->
            buildLayout(
                assessment = assessment,
                version = exam.version,
                rows = partRows,
                part = index + 1,
                totalParts = parts.size,
                student = student,
                digits = digits,
                gridLeft = left,
            )
        }
    }

    /**
     * Payload do QR, formato `PRAVESKA1|id|versao|parte|partes|alunoId|codigo`
     * (campos do aluno vazios no cartão genérico; `%` e `|` escapados como
     * %25/%7C). Sem gabarito de propósito.
     */
    fun payload(
        assessmentId: String,
        version: String,
        part: Int,
        totalParts: Int,
        student: Student?,
    ): String = listOf(
        "PRAVESKA1",
        escapeField(assessmentId),
        escapeField(
            if (version.equals("original", ignoreCase = true)) {
                "Original"
            } else {
                version.uppercase(Locale.ROOT)
            },
        ),
        part.toString(),
        totalParts.toString(),
        escapeField(student?.id ?: ""),
        escapeField(student?.code ?: ""),
    ).joinToString("|")

    /** Lê um payload nosso; `null` para qualquer texto estranho. */
    fun parsePayload(text: String): CardPayload? {
        val fields = text.trim().split("|")
        if (fields.size != 7 || fields[0] != "PRAVESKA1") return null
        val assessmentId = unescapeField(fields[1])
        val version = unescapeField(fields[2])
        val part = fields[3].toIntOrNull() ?: return null
        val totalParts = fields[4].toIntOrNull() ?: return null
        if (assessmentId.isEmpty() || version.isEmpty()) return null
        if (part < 1 || totalParts < 1 || part > totalParts) return null
        if (!version.matches(Regex("[A-Z]|Original"))) return null
        return CardPayload(
            assessmentId = assessmentId,
            version = version,
            part = part,
            totalParts = totalParts,
            studentId = unescapeField(fields[5]).ifEmpty { null },
            studentCode = unescapeField(fields[6]).ifEmpty { null },
        )
    }

    private fun escapeField(s: String): String =
        s.replace("%", "%25").replace("|", "%7C")

    private fun unescapeField(s: String): String =
        s.replace("%7C", "|").replace("%7c", "|").replace("%25", "%")

    // ---- divisão em colunas e partes ----

    private fun gridLeft(digits: Int): Double =
        if (digits == 0) {
            GRID_LEFT_PREPRINTED
        } else {
            // Depois da última coluna de dígitos, com respiro.
            CODE_FIRST_X + (digits - 1) * CODE_PITCH + BUBBLE_R + 8.0
        }

    /** Largura de uma coluna cujas linhas têm até [maxOptions] opções. */
    private fun columnWidth(maxOptions: Int): Double =
        FIRST_BUBBLE_OFFSET + (maxOptions - 1) * OPTION_PITCH + BUBBLE_R + COLUMN_GAP

    private fun columnsThatFit(left: Double, colWidth: Double): Int {
        val available = GRID_RIGHT - left
        var n = 0
        while ((n + 1) * colWidth - COLUMN_GAP <= available) n++
        return max(1, n)
    }

    /** Colunas (listas de linhas) de um conjunto que cabe num cartão. */
    private fun columnsOf(rows: List<CardRowSpec>, left: Double): List<List<CardRowSpec>>? {
        if (rows.isEmpty()) return listOf(emptyList())
        // Agrupamento guloso: colunas cheias de cima para baixo.
        val greedy = rows.chunked(ROWS_PER_COLUMN)
        if (!fits(greedy, left)) return null
        // Equilibra as colunas (12+7 vira 10+9) se continuar cabendo: a
        // largura de cada coluna depende do maior nº de opções nela.
        val perColumn = ceil(rows.size.toDouble() / greedy.size).toInt()
        val balanced = rows.chunked(perColumn)
        return if (fits(balanced, left)) balanced else greedy
    }

    private fun fits(columns: List<List<CardRowSpec>>, left: Double): Boolean {
        val width = columns.sumOf { column ->
            columnWidth(max(1, column.maxOfOrNull { it.optionLabels.size } ?: 1))
        } - COLUMN_GAP
        return left + width <= GRID_RIGHT
    }

    /**
     * Divide as linhas em partes que cabem num cartão cada. Primeiro o
     * empacotamento guloso (menor nº de partes); depois tenta repartir as
     * linhas igualmente entre as partes, para nenhuma parte ficar quase
     * vazia — se a repartição não couber (larguras mistas), fica o guloso.
     */
    private fun splitInParts(
        rows: List<CardRowSpec>,
        left: Double,
    ): List<List<CardRowSpec>> {
        if (rows.isEmpty()) return listOf(emptyList())
        val greedy = mutableListOf<List<CardRowSpec>>()
        var current = mutableListOf<CardRowSpec>()
        for (row in rows) {
            val candidate = current + row
            if (current.isNotEmpty() && columnsOf(candidate, left) == null) {
                greedy += current
                current = mutableListOf(row)
            } else {
                current = candidate.toMutableList()
            }
        }
        if (current.isNotEmpty()) greedy += current
        if (greedy.size == 1) return greedy
        val perPart = ceil(rows.size.toDouble() / greedy.size).toInt()
        val balanced = rows.chunked(perPart)
        return if (balanced.all { columnsOf(it, left) != null }) balanced else greedy
    }

    // ---- montagem de um cartão ----

    private fun buildLayout(
        assessment: Assessment,
        version: String,
        rows: List<CardRowSpec>,
        part: Int,
        totalParts: Int,
        student: Student?,
        digits: Int,
        gridLeft: Double,
    ): CardLayout {
        val columns = columnsOf(rows, gridLeft)
            ?: rows.chunked(ROWS_PER_COLUMN) // não deveria acontecer
        val payloadText = payload(assessment.id, version, part, totalParts, student)

        // Bolhas das linhas, coluna a coluna (as colunas particionam
        // [rows] na ordem, então um índice corrido basta).
        val bubbles = MutableList<List<Geometry.Bubble>>(rows.size) { emptyList() }
        val columnXs = mutableListOf<Double>()
        var x = gridLeft
        var rowCursor = 0
        for (column in columns) {
            columnXs += x
            column.forEachIndexed { rowIndex, row ->
                val y = GRID_FIRST_Y + rowIndex * ROW_PITCH
                bubbles[rowCursor++] = row.optionLabels.indices.map { option ->
                    Geometry.Bubble(
                        x + FIRST_BUBBLE_OFFSET + option * OPTION_PITCH, y, BUBBLE_R,
                    )
                }
            }
            val maxOptions = max(1, column.maxOfOrNull { it.optionLabels.size } ?: 1)
            x += columnWidth(maxOptions)
        }

        val codeBubbles: List<List<Geometry.Bubble>> = if (digits == 0) {
            emptyList()
        } else {
            (0 until digits).map { digit ->
                (0..9).map { value ->
                    Geometry.Bubble(
                        CODE_FIRST_X + digit * CODE_PITCH,
                        GRID_FIRST_Y + value * ROW_PITCH,
                        BUBBLE_R,
                    )
                }
            }
        }
        val versionBubbles = VERSION_LABELS.indices.map { i ->
            Geometry.Bubble(VERSION_FIRST_X + i * VERSION_PITCH, VERSION_Y, 13.0)
        }

        val commands = draw(
            assessment, version, columns, columnXs, bubbles,
            codeBubbles, versionBubbles, part, totalParts, student, payloadText,
        )
        return CardLayout(
            rows = rows,
            part = part,
            totalParts = totalParts,
            payload = payloadText,
            bubbles = bubbles,
            codeBubbles = codeBubbles,
            versionBubbles = versionBubbles,
            qrRect = doubleArrayOf(QR_X, QR_Y, QR_SIZE),
            drawCommands = commands,
        )
    }

    private fun draw(
        assessment: Assessment,
        version: String,
        columns: List<List<CardRowSpec>>,
        columnXs: List<Double>,
        bubbles: List<List<Geometry.Bubble>>,
        codeBubbles: List<List<Geometry.Bubble>>,
        versionBubbles: List<Geometry.Bubble>,
        part: Int,
        totalParts: Int,
        student: Student?,
        payloadText: String,
    ): List<DrawCmd> {
        val c = mutableListOf<DrawCmd>()
        // Tema impresso novo (R4): só o entorno muda. Com "classico"
        // (theme == null) nenhum comando extra entra e todos os valores
        // abaixo são os clássicos — geometria de leitura intocável nos
        // dois casos (centros/raios de bolha, marcadores, QR e letras).
        val theme = cardTheme(assessment)
        val versionText = "VERSÃO " + version.uppercase(Locale.ROOT)
        val versionTextSize = if (versionText.length > 10) 25.0 else 32.0

        if (theme != null) {
            // Blocos tonais claríssimos atrás do painel de matrícula e de
            // cada coluna de questões (respiro visual). As bolhas ganham
            // preenchimento branco por cima, então o interior amostrado
            // continua branco como no clássico; as bordas dos blocos
            // ficam fora das bolhas e dos números (folgas no relatório).
            if (codeBubbles.isNotEmpty()) {
                val left = codeBubbles.first()[0].x - 20
                val right = codeBubbles.last()[0].x + 14
                c += DrawCmd.FillRect(
                    left, 182.0, right - left, 565.0 - 182.0,
                    theme.tonal, theme.blockRadius,
                )
            }
            columns.forEachIndexed { columnIndex, column ->
                if (column.isEmpty()) return@forEachIndexed
                val colX = columnXs[columnIndex]
                val maxOptions = max(1, column.maxOf { it.optionLabels.size })
                val left = colX - 4
                val right = colX + FIRST_BUBBLE_OFFSET +
                    (maxOptions - 1) * OPTION_PITCH + 16
                val bottom = GRID_FIRST_Y + (column.size - 1) * ROW_PITCH + 18
                c += DrawCmd.FillRect(
                    left, 214.0, right - left, bottom - 214.0,
                    theme.tonal, theme.blockRadius,
                )
            }
            // Caixa de identificação arredondada (nome/turma ou
            // pré-impresso): termina em x=772, antes da quiet zone do QR
            // (QR começa em 796) e acima do rótulo "Original" (y≈131).
            c += DrawCmd.FillRect(84.0, 100.0, 688.0, 28.0, theme.tonal, theme.radius)
            c += DrawCmd.StrokeRect(
                84.0, 100.0, 688.0, 28.0, 1.2, theme.soft, theme.radius,
            )
            // Selo de versão ao redor do texto VERSÃO X (centro 612,
            // linha de base 169): à direita das bolhas de versão
            // (terminam em 409) e longe do QR (começa em 796).
            val sealWidth = max(150.0, versionText.length * versionTextSize * 0.60 + 44)
            c += DrawCmd.FillRect(
                612.0 - sealWidth / 2, 132.0, sealWidth, 48.0,
                theme.sealFill, theme.sealRadius,
            )
            if (theme.economica) {
                c += DrawCmd.StrokeRect(
                    612.0 - sealWidth / 2, 132.0, sealWidth, 48.0, 1.8,
                    theme.accent, theme.sealRadius,
                )
            }
            // Parte em selo tonal claro, abaixo do selo de versão e acima
            // dos blocos da grade (topo em 214).
            if (totalParts > 1) {
                c += DrawCmd.FillRect(527.0, 186.0, 170.0, 24.0, theme.tonal, 12.0)
                c += DrawCmd.StrokeRect(527.0, 186.0, 170.0, 24.0, 1.0, theme.soft, 12.0)
            }
        }

        // Marcadores dos cantos (mesmos do cartão de teste).
        for (m in Geometry.MARKERS) {
            c += DrawCmd.FillRect(m.cx - m.size / 2, m.cy - m.size / 2, m.size, m.size)
        }

        // Cabeçalho: título, escola/disciplina e instrução curta. Nos
        // temas novos entra o eyebrow CARTÃO-RESPOSTA com réguas de
        // acento e o bloco desce alguns pontos para caber sem encostar
        // nos marcadores superiores nem na quiet zone do QR.
        if (theme != null) {
            c += DrawCmd.FillRect(316.0, 19.0, 52.0, 3.0, theme.accent, 1.5)
            c += DrawCmd.FillRect(504.0, 19.0, 52.0, 3.0, theme.accent, 1.5)
            c += DrawCmd.Text(
                "CARTÃO-RESPOSTA", HEADER_CENTER_X, 27.0, 11.5,
                bold = true, align = DrawCmd.Align.CENTER, colorHex = theme.accent,
            )
        }
        c += DrawCmd.Text(
            truncate(assessment.title.ifBlank { "Cartão-resposta" }, 50),
            HEADER_CENTER_X, if (theme != null) 54.0 else 40.0,
            if (theme != null) 24.0 else 25.0,
            bold = true, align = DrawCmd.Align.CENTER,
            colorHex = theme?.accent,
        )
        val subtitle = listOf(assessment.school, assessment.subject)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifEmpty { "Cartão-resposta" }
        c += DrawCmd.Text(
            truncate(subtitle, 78), HEADER_CENTER_X,
            if (theme != null) 76.0 else 64.0, 15.5,
            align = DrawCmd.Align.CENTER,
            colorHex = if (theme != null) "#444444" else null,
        )
        c += DrawCmd.Text(
            "Preencha cada bolha por completo, com caneta azul ou preta. Não rasure.",
            HEADER_CENTER_X, if (theme != null) 94.0 else 86.0, 14.0,
            align = DrawCmd.Align.CENTER,
            colorHex = if (theme != null) "#333333" else null,
        )

        // Nome (linha ou pré-impresso) e turma. Nos temas novos desce
        // para dentro da caixa de identificação (y 100–128).
        val nameY = if (theme != null) 118.0 else 112.0
        if (student != null) {
            c += DrawCmd.Text(
                "Nome: " + truncate(student.name, 36), 92.0, nameY, 17.0, bold = true,
            )
            if (student.code.isNotBlank()) {
                c += DrawCmd.Text(
                    "Código: " + truncate(student.code, 16), 580.0, nameY, 17.0,
                    bold = true,
                )
            }
        } else {
            field(c, "Nome:", 92.0, nameY, 560.0, theme?.line)
            if (assessment.className.isNotBlank()) {
                c += DrawCmd.Text(
                    "Turma: " + truncate(assessment.className, 14), 585.0, nameY, 16.0,
                    bold = true,
                )
            } else {
                field(c, "Turma:", 585.0, nameY, 760.0, theme?.line)
            }
        }

        // QR com quiet zone branca ao redor (nada é desenhado na margem).
        val matrix = Qr.matrix(payloadText)
        val module = QR_SIZE / matrix.size
        for (row in matrix.indices) {
            var col = 0
            while (col < matrix[row].size) {
                if (!matrix[row][col]) {
                    col++
                    continue
                }
                var end = col
                while (end + 1 < matrix[row].size && matrix[row][end + 1]) end++
                // +0,02 de sobreposição para não abrir fio branco entre módulos.
                c += DrawCmd.FillRect(
                    QR_X + col * module, QR_Y + row * module,
                    (end - col + 1) * module + 0.02, module + 0.02,
                )
                col = end + 1
            }
        }

        // Versão bem visível + bolhas de conferência manual, com a letra
        // dentro da bolha. "Original" não cabe legível num círculo de
        // r=13: a bolha leva "O" dentro e a palavra inteira acima dela
        // (único rótulo fora de bolha do cartão).
        c += DrawCmd.Text("Versão:", 92.0, VERSION_Y + 6, 18.0, bold = true)
        versionBubbles.forEachIndexed { i, b ->
            c += DrawCmd.StrokeCircle(
                b.x, b.y, b.r, 2.2,
                fillColorHex = if (theme != null) "#ffffff" else null,
            )
            if (VERSION_LABELS[i] == "Original") {
                c += DrawCmd.Text(
                    "Original", b.x, b.y - (if (theme != null) 18 else 20), 13.0,
                    bold = true, align = DrawCmd.Align.CENTER,
                )
                CardArt.bubbleLabel(c, "O", b, 14.0)
            } else {
                CardArt.bubbleLabel(c, VERSION_LABELS[i], b, 14.0)
            }
        }
        c += DrawCmd.Text(
            versionText, 612.0, VERSION_Y + 11, versionTextSize,
            bold = true, align = DrawCmd.Align.CENTER,
            gray = if (theme != null && theme.sealText == "#ffffff") 255 else 0,
            colorHex = theme?.sealText,
        )
        if (totalParts > 1) {
            c += DrawCmd.Text(
                "Parte $part de $totalParts", 612.0,
                if (theme != null) 202.0 else 198.0, 16.0,
                bold = true, align = DrawCmd.Align.CENTER,
                colorHex = theme?.accent,
            )
        }

        // Painel de matrícula: título, caixinhas dos dígitos e bolhas 0-9.
        if (codeBubbles.isNotEmpty()) {
            val panelCenter = (codeBubbles.first()[0].x + codeBubbles.last()[0].x) / 2
            c += DrawCmd.Text(
                "Código do aluno", panelCenter, 196.0, 16.0,
                bold = true, align = DrawCmd.Align.CENTER,
            )
            for (digit in codeBubbles) {
                if (theme != null) {
                    // Caixinha branca sobre o bloco tonal, para escrever.
                    c += DrawCmd.FillRect(
                        digit[0].x - 13, 200.0, 26.0, 18.0, "#ffffff", 4.0,
                    )
                }
                c += DrawCmd.StrokeRect(digit[0].x - 13, 200.0, 26.0, 18.0, 1.4)
            }
            for (value in 0..9) {
                for (digit in codeBubbles) {
                    val b = digit[value]
                    c += DrawCmd.StrokeCircle(
                        b.x, b.y, b.r, 2.0,
                        fillColorHex = if (theme != null) "#ffffff" else null,
                    )
                    CardArt.bubbleLabel(c, value.toString(), b, 13.0)
                }
            }
        }

        // Grade de questões: número à esquerda, letra dentro de cada bolha.
        var rowCursor = 0
        columns.forEachIndexed { columnIndex, column ->
            val colX = columnXs[columnIndex]
            for (row in column) {
                val rowBubbles = bubbles[rowCursor++]
                if (rowBubbles.isEmpty()) continue
                val y = rowBubbles[0].y
                c += DrawCmd.Text(
                    row.label, colX + FIRST_BUBBLE_OFFSET - 18, y + 5, 15.0,
                    align = DrawCmd.Align.RIGHT,
                )
                rowBubbles.forEachIndexed { option, b ->
                    c += DrawCmd.StrokeCircle(
                        b.x, b.y, b.r, 2.2,
                        fillColorHex = if (theme != null) "#ffffff" else null,
                    )
                    val label = truncate(row.optionLabels[option], 4)
                    // Rótulo de 1 caractere (MC A-H, V/F C/E) em tamanho
                    // cheio; rótulo V/F personalizado mais longo encolhe
                    // para caber no círculo sem alcançar o anel amostrado.
                    val size = when (label.length) {
                        1 -> 13.0
                        2 -> 10.0
                        3 -> 8.0
                        else -> 7.0
                    }
                    CardArt.bubbleLabel(c, label, b, size)
                }
            }
        }

        // Exemplo visual certo/errado no rodapé esquerdo (temas novos):
        // longe do marcador inferior esquerdo (termina em x=69), abaixo
        // dos blocos da grade (terminam no máximo em y=635) e à esquerda
        // do texto do rodapé, que nos temas novos centra em 560.
        if (theme != null) {
            c += DrawCmd.Text(
                "Exemplo:", 92.0, 646.0, 11.0, bold = true, colorHex = theme.accent,
            )
            c += DrawCmd.StrokeCircle(104.0, 666.0, 10.0, 2.0, fillColorHex = "#111111")
            c += DrawCmd.Text("certo", 120.0, 671.0, 13.0)
            c += DrawCmd.StrokeCircle(178.0, 666.0, 10.0, 2.0, fillColorHex = "#ffffff")
            c += DrawCmd.Line(172.5, 660.5, 183.5, 671.5, 2.0, colorHex = "#111111")
            c += DrawCmd.Line(183.5, 660.5, 172.5, 671.5, 2.0, colorHex = "#111111")
            c += DrawCmd.Text("errado", 194.0, 671.0, 13.0)
        }

        // Rodapé entre os marcadores inferiores.
        val footer = if (totalParts > 1) {
            "Parte $part de $totalParts — confira a versão e o código antes de entregar."
        } else {
            "Confira a versão e o código antes de entregar."
        }
        c += DrawCmd.Text(
            footer, if (theme != null) 560.0 else 500.0, 672.0, 14.5,
            align = DrawCmd.Align.CENTER,
        )
        c += DrawCmd.Text(
            "Praveska", 912.0, 672.0, 12.0, align = DrawCmd.Align.RIGHT,
        )
        return c
    }

    private fun field(
        c: MutableList<DrawCmd>,
        label: String,
        x: Double,
        y: Double,
        lineEndX: Double,
        lineColorHex: String? = null,
    ) {
        c += DrawCmd.Text(label, x, y, 16.0, bold = true)
        val labelW = label.length * 9.5
        c += DrawCmd.Line(x + labelW + 6, y + 4, lineEndX, y + 4, 1.2, colorHex = lineColorHex)
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1).trimEnd() + "…"

    // ---- entorno dos temas impressos novos (R4) ----

    /**
     * Paleta do entorno do cartão, derivada do acento do estilo (o
     * usuário continua mandando na cor). Econômica é preto e branco
     * puro: acento preto, tonal cinza claríssimo, selo em contorno.
     * Os tonais são claríssimos de propósito (luminância acima de ~240)
     * para não confundir a detecção dos marcadores nem a amostragem
     * das bolhas — e o interior de cada bolha é pintado de branco.
     */
    private data class CardTheme(
        val accent: String,
        val tonal: String,
        val soft: String,
        val line: String,
        val sealFill: String,
        val sealText: String,
        val radius: Double,
        val blockRadius: Double,
        val sealRadius: Double,
        val economica: Boolean,
    )

    /** `null` = clássico (ou tema desconhecido): desenho de sempre. */
    private fun cardTheme(assessment: Assessment): CardTheme? {
        val theme = assessment.style.printTheme
        if (theme !in setOf("expressiva", "economica", "enem-classica", "acolhedora")) {
            return null
        }
        if (theme == "economica") {
            return CardTheme(
                accent = "#111111", tonal = "#f4f4f4", soft = "#a8a8a8",
                line = "#777777", sealFill = "#ffffff", sealText = "#111111",
                radius = 6.0, blockRadius = 5.0, sealRadius = 10.0,
                economica = true,
            )
        }
        val accent = CardArt.validHex(assessment.style.accentColor) ?: "#4b44a6"
        val tonalWhite = when (theme) {
            "acolhedora" -> 0.925
            "enem-classica" -> 0.95
            else -> 0.94
        }
        val onAccent = if ((CardArt.grayOfHex(accent) ?: 0) > 160) "#111111" else "#ffffff"
        return CardTheme(
            accent = accent,
            tonal = mixWithWhite(accent, tonalWhite),
            soft = mixWithWhite(accent, 0.55),
            line = mixWithWhite(accent, 0.35),
            sealFill = accent,
            sealText = onAccent,
            radius = when (theme) {
                "acolhedora" -> 16.0
                "enem-classica" -> 6.0
                else -> 14.0
            },
            blockRadius = when (theme) {
                "acolhedora" -> 14.0
                "enem-classica" -> 5.0
                else -> 12.0
            },
            sealRadius = when (theme) {
                "acolhedora" -> 20.0
                "enem-classica" -> 6.0
                else -> 18.0
            },
            economica = false,
        )
    }

    /** Mistura uma cor "#rrggbb" com branco ([whiteFraction] de branco). */
    private fun mixWithWhite(hex: String, whiteFraction: Double): String {
        val digits = hex.removePrefix("#").let {
            if (it.length == 3) it.map { ch -> "$ch$ch" }.joinToString("") else it
        }
        fun channel(start: Int): Int {
            val value = digits.substring(start, start + 2).toInt(16)
            return (value + (255 - value) * whiteFraction).toInt().coerceIn(0, 255)
        }
        return String.format(
            Locale.US, "#%02x%02x%02x", channel(0), channel(2), channel(4),
        )
    }
}
