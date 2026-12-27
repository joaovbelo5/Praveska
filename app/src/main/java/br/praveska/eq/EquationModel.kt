package br.praveska.eq

import br.praveska.model.Json
import br.praveska.model.asList
import br.praveska.model.asMap
import br.praveska.model.str

/**
 * Árvore do editor visual de equações.
 *
 * Cada nó gera o LaTeX correspondente ([toLatex]) e serializa para JSON
 * ([toJsonString]), que é guardado junto da equação para reabrir e continuar
 * montando. Espaços vazios viram \square no LaTeX, para o aluno/professor
 * ver que falta preencher — nunca somem em silêncio.
 */
sealed interface EqNode {
    fun toLatex(): String
    fun toJson(): Map<String, Any?>
    /** Filhos endereçáveis por caminho (índices), para o editor visual. */
    fun children(): List<EqNode>
    fun withChildren(children: List<EqNode>): EqNode
    /** Rótulos dos espaços filhos, mostrados no editor. */
    fun slotLabels(): List<String>

    /** Texto/símbolo livre em LaTeX (ex.: "x+2", "\\alpha", "\\sin"). */
    data class Text(val latex: String = "") : EqNode {
        override fun toLatex() = latex.ifBlank { "\\square" }
        override fun toJson() = mapOf("k" to "text", "v" to latex)
        override fun children() = emptyList<EqNode>()
        override fun withChildren(children: List<EqNode>) = this
        override fun slotLabels() = emptyList<String>()
    }

    /** Sequência horizontal de nós. */
    data class Row(val items: List<EqNode> = listOf(Text())) : EqNode {
        override fun toLatex() =
            if (items.isEmpty()) "\\square" else items.joinToString(" ") { it.toLatex() }
        override fun toJson() = mapOf("k" to "row", "items" to items.map { it.toJson() })
        override fun children() = items
        override fun withChildren(children: List<EqNode>) = Row(children)
        override fun slotLabels() = items.indices.map { "parte ${it + 1}" }
    }

    data class Frac(val numerator: EqNode = Text(), val denominator: EqNode = Text()) : EqNode {
        override fun toLatex() = "\\frac{${numerator.toLatex()}}{${denominator.toLatex()}}"
        override fun toJson() = mapOf(
            "k" to "frac", "num" to numerator.toJson(), "den" to denominator.toJson(),
        )
        override fun children() = listOf(numerator, denominator)
        override fun withChildren(children: List<EqNode>) = Frac(children[0], children[1])
        override fun slotLabels() = listOf("numerador", "denominador")
    }

    data class Sqrt(val inner: EqNode = Text(), val index: EqNode? = null) : EqNode {
        override fun toLatex() =
            if (index == null) "\\sqrt{${inner.toLatex()}}"
            else "\\sqrt[${index.toLatex()}]{${inner.toLatex()}}"
        override fun toJson() = mapOf(
            "k" to "sqrt", "inner" to inner.toJson(), "index" to index?.toJson(),
        )
        override fun children() = if (index == null) listOf(inner) else listOf(inner, index)
        override fun withChildren(children: List<EqNode>) =
            Sqrt(children[0], if (index == null) null else children[1])
        override fun slotLabels() =
            if (index == null) listOf("dentro da raiz") else listOf("dentro da raiz", "índice")
    }

    data class Sup(val base: EqNode = Text(), val exponent: EqNode = Text()) : EqNode {
        override fun toLatex() = "{${base.toLatex()}}^{${exponent.toLatex()}}"
        override fun toJson() = mapOf(
            "k" to "sup", "base" to base.toJson(), "exp" to exponent.toJson(),
        )
        override fun children() = listOf(base, exponent)
        override fun withChildren(children: List<EqNode>) = Sup(children[0], children[1])
        override fun slotLabels() = listOf("base", "expoente")
    }

    data class Sub(val base: EqNode = Text(), val subscript: EqNode = Text()) : EqNode {
        override fun toLatex() = "{${base.toLatex()}}_{${subscript.toLatex()}}"
        override fun toJson() = mapOf(
            "k" to "sub", "base" to base.toJson(), "sub" to subscript.toJson(),
        )
        override fun children() = listOf(base, subscript)
        override fun withChildren(children: List<EqNode>) = Sub(children[0], children[1])
        override fun slotLabels() = listOf("base", "índice")
    }

    /** Operador grande com limites: somatório, integral, produtório, limite. */
    data class BigOp(
        val op: String = "\\sum", // \sum \int \prod \lim
        val lower: EqNode = Text(),
        val upper: EqNode = Text(),
        val body: EqNode = Text(),
    ) : EqNode {
        override fun toLatex(): String {
            val limits = when {
                op == "\\lim" -> "\\limits_{${lower.toLatex()}}"
                else -> "_{${lower.toLatex()}}^{${upper.toLatex()}}"
            }
            return "$op$limits ${body.toLatex()}"
        }
        override fun toJson() = mapOf(
            "k" to "bigop", "op" to op, "lower" to lower.toJson(),
            "upper" to upper.toJson(), "body" to body.toJson(),
        )
        override fun children() =
            if (op == "\\lim") listOf(lower, body) else listOf(lower, upper, body)
        override fun withChildren(children: List<EqNode>) =
            if (op == "\\lim") copy(lower = children[0], body = children[1])
            else copy(lower = children[0], upper = children[1], body = children[2])
        override fun slotLabels() =
            if (op == "\\lim") listOf("tende a", "expressão")
            else listOf("limite inferior", "limite superior", "expressão")
    }

    data class Matrix(val rows: Int = 2, val cols: Int = 2, val cells: List<EqNode>) : EqNode {
        constructor(rows: Int, cols: Int) : this(rows, cols, List(rows * cols) { Text() })

        override fun toLatex(): String {
            val body = (0 until rows).joinToString(" \\\\ ") { r ->
                (0 until cols).joinToString(" & ") { c ->
                    cells.getOrElse(r * cols + c) { Text() }.toLatex()
                }
            }
            return "\\begin{pmatrix} $body \\end{pmatrix}"
        }
        override fun toJson() = mapOf(
            "k" to "matrix", "rows" to rows, "cols" to cols,
            "cells" to cells.map { it.toJson() },
        )
        override fun children() = cells
        override fun withChildren(children: List<EqNode>) = copy(cells = children)
        override fun slotLabels() = cells.indices.map { i ->
            "linha ${i / cols + 1}, coluna ${i % cols + 1}"
        }
    }

    /** Sistema de equações (chave à esquerda). */
    data class SystemEq(val equations: List<EqNode> = listOf(Text(), Text())) : EqNode {
        override fun toLatex(): String {
            val body = equations.joinToString(" \\\\ ") { it.toLatex() }
            return "\\begin{cases} $body \\end{cases}"
        }
        override fun toJson() = mapOf(
            "k" to "system", "eqs" to equations.map { it.toJson() },
        )
        override fun children() = equations
        override fun withChildren(children: List<EqNode>) = SystemEq(children)
        override fun slotLabels() = equations.indices.map { "equação ${it + 1}" }
    }

    data class Paren(
        val inner: EqNode = Text(),
        val left: String = "(",
        val right: String = ")",
    ) : EqNode {
        override fun toLatex() = "\\left$left ${inner.toLatex()} \\right$right"
        override fun toJson() = mapOf(
            "k" to "paren", "inner" to inner.toJson(), "left" to left, "right" to right,
        )
        override fun children() = listOf(inner)
        override fun withChildren(children: List<EqNode>) = copy(inner = children[0])
        override fun slotLabels() = listOf("dentro dos parênteses")
    }

    companion object {
        fun fromJson(raw: Any?): EqNode {
            val m = raw.asMap()
            fun node(key: String): EqNode = fromJson(m[key])
            return when (m.str("k")) {
                "row" -> Row(m["items"].asList().map { fromJson(it) }.ifEmpty { listOf(Text()) })
                "frac" -> Frac(node("num"), node("den"))
                "sqrt" -> Sqrt(node("inner"), if (m["index"] == null) null else node("index"))
                "sup" -> Sup(node("base"), node("exp"))
                "sub" -> Sub(node("base"), node("sub"))
                "bigop" -> BigOp(
                    op = m.str("op", "\\sum"),
                    lower = node("lower"), upper = node("upper"), body = node("body"),
                )
                "matrix" -> {
                    val rows = (m["rows"] as? Number)?.toInt() ?: 2
                    val cols = (m["cols"] as? Number)?.toInt() ?: 2
                    val cells = m["cells"].asList().map { fromJson(it) }
                    Matrix(rows, cols, cells.ifEmpty { List(rows * cols) { Text() } })
                }
                "system" -> SystemEq(
                    m["eqs"].asList().map { fromJson(it) }.ifEmpty { listOf(Text(), Text()) },
                )
                "paren" -> Paren(node("inner"), m.str("left", "("), m.str("right", ")"))
                else -> Text(m.str("v"))
            }
        }

        fun fromJsonString(text: String): EqNode = fromJson(Json.parse(text))
    }

    fun toJsonString(): String = Json.stringify(toJson())
}

/** Nó no caminho (lista de índices de filhos a partir da raiz). */
fun EqNode.nodeAt(path: List<Int>): EqNode {
    var node = this
    for (i in path) {
        val kids = node.children()
        if (i !in kids.indices) return node
        node = kids[i]
    }
    return node
}

/** Devolve a árvore com o nó do caminho substituído. */
fun EqNode.replaceAt(path: List<Int>, replacement: EqNode): EqNode {
    if (path.isEmpty()) return replacement
    val kids = children().toMutableList()
    val i = path.first()
    if (i !in kids.indices) return this
    kids[i] = kids[i].replaceAt(path.drop(1), replacement)
    return withChildren(kids)
}

/** Modelos de estrutura oferecidos no editor visual. */
object EqTemplates {
    val list: List<Pair<String, () -> EqNode>> = listOf(
        "Fração" to { EqNode.Frac() },
        "Raiz quadrada" to { EqNode.Sqrt() },
        "Raiz com índice" to { EqNode.Sqrt(index = EqNode.Text()) },
        "Potência" to { EqNode.Sup() },
        "Índice" to { EqNode.Sub() },
        "Somatório" to { EqNode.BigOp("\\sum") },
        "Integral" to { EqNode.BigOp("\\int") },
        "Produtório" to { EqNode.BigOp("\\prod") },
        "Limite" to { EqNode.BigOp("\\lim") },
        "Matriz 2×2" to { EqNode.Matrix(2, 2) },
        "Matriz 3×3" to { EqNode.Matrix(3, 3) },
        "Sistema" to { EqNode.SystemEq() },
        "Parênteses" to { EqNode.Paren() },
        "Colchetes" to { EqNode.Paren(left = "[", right = "]") },
        "Chaves" to { EqNode.Paren(left = "\\{", right = "\\}") },
        "Módulo" to { EqNode.Paren(left = "|", right = "|") },
    )
}

/** Paleta de símbolos: rótulo visível -> LaTeX inserido. */
object EqPalette {
    val groups: List<Pair<String, List<Pair<String, String>>>> = listOf(
        "Operadores" to listOf(
            "+" to "+", "−" to "-", "×" to "\\times", "÷" to "\\div",
            "·" to "\\cdot", "±" to "\\pm", "∓" to "\\mp", "=" to "=",
            "≠" to "\\neq", "≈" to "\\approx", "<" to "<", ">" to ">",
            "≤" to "\\leq", "≥" to "\\geq", "∞" to "\\infty", "√" to "\\sqrt{}",
        ),
        "Gregas" to listOf(
            "α" to "\\alpha", "β" to "\\beta", "γ" to "\\gamma", "δ" to "\\delta",
            "Δ" to "\\Delta", "θ" to "\\theta", "λ" to "\\lambda", "μ" to "\\mu",
            "π" to "\\pi", "ρ" to "\\rho", "σ" to "\\sigma", "Σ" to "\\Sigma",
            "φ" to "\\phi", "Ω" to "\\Omega", "ω" to "\\omega", "ε" to "\\epsilon",
        ),
        "Conjuntos e lógica" to listOf(
            "∈" to "\\in", "∉" to "\\notin", "⊂" to "\\subset", "⊆" to "\\subseteq",
            "∪" to "\\cup", "∩" to "\\cap", "∅" to "\\emptyset", "∀" to "\\forall",
            "∃" to "\\exists", "⇒" to "\\Rightarrow", "⇔" to "\\Leftrightarrow",
            "→" to "\\to", "ℝ" to "\\mathbb{R}", "ℕ" to "\\mathbb{N}",
            "ℤ" to "\\mathbb{Z}", "ℚ" to "\\mathbb{Q}",
        ),
        "Funções" to listOf(
            "sen" to "\\sin", "cos" to "\\cos", "tg" to "\\tan", "log" to "\\log",
            "ln" to "\\ln", "lim" to "\\lim", "máx" to "\\max", "mín" to "\\min",
            "°" to "^\\circ", "%" to "\\%", "⊥" to "\\perp", "∥" to "\\parallel",
            "∠" to "\\angle", "△" to "\\triangle", "∴" to "\\therefore",
            "∝" to "\\propto",
        ),
        "Química" to listOf(
            "→" to "\\rightarrow", "⇌" to "\\rightleftharpoons", "↑" to "\\uparrow",
            "↓" to "\\downarrow", "H₂O" to "\\mathrm{H_2O}",
            "CO₂" to "\\mathrm{CO_2}", "O₂" to "\\mathrm{O_2}",
            "H⁺" to "\\mathrm{H^+}", "OH⁻" to "\\mathrm{OH^-}",
            "ΔH" to "\\Delta H", "mol" to "\\mathrm{mol}",
        ),
    )
}
