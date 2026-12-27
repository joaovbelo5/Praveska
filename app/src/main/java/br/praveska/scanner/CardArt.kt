package br.praveska.scanner

/**
 * Desenho do cartão como lista de comandos independentes de plataforma.
 * O app executa os comandos num Canvas do Android (PDF via PdfDocument);
 * a ferramenta de exemplos executa os mesmos comandos em AWT na JVM para
 * gerar os PDFs de exemplo. Assim a geometria impressa é idêntica.
 */
sealed class DrawCmd {
    /**
     * Campos de cor/raio/preenchimento são opcionais e só aparecem no
     * entorno dos temas impressos novos (R4): com os padrões (`null`/0)
     * o comando é exatamente o clássico preto, sem canto arredondado.
     * Nenhum subtipo novo foi criado, então os `when` exaustivos que
     * executam os comandos continuam válidos.
     */
    data class FillRect(
        val x: Double, val y: Double, val w: Double, val h: Double,
        /** Cor de preenchimento "#rrggbb"; `null` = preto clássico. */
        val colorHex: String? = null,
        /** Raio dos cantos arredondados; 0 = canto vivo clássico. */
        val cornerRadius: Double = 0.0,
    ) : DrawCmd()

    data class StrokeRect(
        val x: Double, val y: Double, val w: Double, val h: Double,
        val lineWidth: Double,
        /** Cor do traço "#rrggbb"; `null` = preto clássico. */
        val colorHex: String? = null,
        /** Raio dos cantos arredondados; 0 = canto vivo clássico. */
        val cornerRadius: Double = 0.0,
    ) : DrawCmd()

    data class StrokeCircle(
        val cx: Double, val cy: Double, val r: Double, val lineWidth: Double,
        /** Cor do traço "#rrggbb"; `null` = preto clássico. */
        val colorHex: String? = null,
        /** Preenchimento do disco "#rrggbb"; `null` = sem preenchimento. */
        val fillColorHex: String? = null,
    ) : DrawCmd()

    data class Line(
        val x1: Double, val y1: Double, val x2: Double, val y2: Double,
        val lineWidth: Double, val dashed: Boolean = false,
        /** Cor do traço "#rrggbb"; `null` = preto clássico. */
        val colorHex: String? = null,
    ) : DrawCmd()

    data class Text(
        val text: String, val x: Double, val y: Double, val size: Double,
        val bold: Boolean = false, val align: Align = Align.LEFT,
        /** Cinza do texto, 0=preto .. 255=branco (rótulo dentro da bolha). */
        val gray: Int = 0,
        /** Cor do texto "#rrggbb"; quando presente, manda sobre [gray]. */
        val colorHex: String? = null,
    ) : DrawCmd()

    enum class Align { LEFT, CENTER, RIGHT }
}

object CardArt {

    private val HEX_COLOR = Regex("#[0-9a-fA-F]{6}|#[0-9a-fA-F]{3}")

    /** Cor "#rrggbb"/"#rgb" válida para desenhar, ou `null` (usa o padrão). */
    fun validHex(hex: String?): String? =
        hex?.trim()?.takeIf { HEX_COLOR.matches(it) }?.lowercase()

    /**
     * Cinza aproximado (luminância) de uma cor "#rrggbb"/"#rgb", para os
     * executores em preto e branco (rasterizador sintético dos testes):
     * preenchimento claro continua claro, acento escuro continua escuro.
     * `null` para cor ausente/inválida.
     */
    fun grayOfHex(hex: String?): Int? {
        val valid = validHex(hex) ?: return null
        val digits = valid.removePrefix("#")
        val (r, g, b) = if (digits.length == 3) {
            Triple(
                digits[0].toString().repeat(2).toInt(16),
                digits[1].toString().repeat(2).toInt(16),
                digits[2].toString().repeat(2).toInt(16),
            )
        } else {
            Triple(
                digits.substring(0, 2).toInt(16),
                digits.substring(2, 4).toInt(16),
                digits.substring(4, 6).toInt(16),
            )
        }
        return (0.299 * r + 0.587 * g + 0.114 * b).toInt().coerceIn(0, 255)
    }

    /** Comandos de um cartão, em coordenadas do cartão (1000x707). */
    fun card(): List<DrawCmd> {
        val c = mutableListOf<DrawCmd>()
        val g = Geometry

        // Marcadores dos cantos (quadrados pretos; o superior esquerdo é maior).
        for (m in g.MARKERS) {
            c += DrawCmd.FillRect(m.cx - m.size / 2, m.cy - m.size / 2, m.size, m.size)
        }

        // Título e subtítulo.
        c += DrawCmd.Text("PRAVESKA — CARTÃO-RESPOSTA (protótipo)", 500.0, 52.0, 31.0, bold = true, align = DrawCmd.Align.CENTER)
        c += DrawCmd.Text(
            "Preencha cada bolha por completo, com caneta azul ou preta. Não rasure.",
            500.0, 82.0, 17.0, align = DrawCmd.Align.CENTER
        )

        // Nome / Turma / Data.
        field(c, "Nome:", 110.0, 118.0, 545.0)
        field(c, "Turma:", 575.0, 118.0, 720.0)
        field(c, "Data:", 750.0, 118.0, 890.0)

        // Versão da prova.
        c += DrawCmd.Text("Versão:", 110.0, Geometry.VERSION_Y + 6, 19.0, bold = true)
        g.VERSION_BUBBLES.forEachIndexed { i, b ->
            c += DrawCmd.StrokeCircle(b.x, b.y, b.r, 2.2)
            bubbleLabel(c, g.VERSION_LABELS[i], b, 14.0)
        }

        // Caixa de nota.
        c += DrawCmd.StrokeRect(688.0, 132.0, 202.0, 44.0, 1.6)
        c += DrawCmd.Text("Nota: ______ / 30", 789.0, 161.0, 19.0, align = DrawCmd.Align.CENTER)

        // Cabeçalhos das seções.
        c += DrawCmd.Text("Código do aluno", 161.0, 202.0, 18.0, bold = true, align = DrawCmd.Align.CENTER)
        c += DrawCmd.Text("Questões 1 a 10", 434.0, 202.0, 18.0, bold = true, align = DrawCmd.Align.CENTER)
        c += DrawCmd.Text("Questões 11 a 20", 724.0, 202.0, 18.0, bold = true, align = DrawCmd.Align.CENTER)
        c += DrawCmd.Text("V ou F", 932.0, 202.0, 18.0, bold = true, align = DrawCmd.Align.CENTER)

        // Caixinhas para escrever os dígitos do código.
        for (x in g.CODE_COL_X) {
            c += DrawCmd.StrokeRect(x - 15, 210.0, 30.0, 22.0, 1.4)
        }

        // Linhas da grade: código, questões e V/F, com a letra/dígito
        // DENTRO de cada bolha (0.4.1; centros e raios inalterados).
        for (row in 0..9) {
            val y = g.rowY(row)
            for (digit in 0..3) {
                val b = g.CODE_BUBBLES[digit][row]
                c += DrawCmd.StrokeCircle(b.x, b.y, b.r, 2.0)
                bubbleLabel(c, row.toString(), b, 13.0)
            }
            // Questões 1-10 e 11-20 nesta linha.
            for (half in 0..1) {
                val q = half * 10 + row
                val numX = if (half == 0) g.MC_NUM_X1 else g.MC_NUM_X2
                c += DrawCmd.Text("${q + 1}.", numX, y + 6, 17.0, align = DrawCmd.Align.RIGHT)
                g.MC_BUBBLES[q].forEachIndexed { i, b ->
                    c += DrawCmd.StrokeCircle(b.x, b.y, b.r, 2.2)
                    bubbleLabel(c, g.MC_LABELS[i], b, 14.0)
                }
            }
            // Item V/F nesta linha.
            c += DrawCmd.Text("${row + 1}.", g.VF_NUM_X, y + 6, 17.0, align = DrawCmd.Align.RIGHT)
            g.VF_BUBBLES[row].forEachIndexed { i, b ->
                c += DrawCmd.StrokeCircle(b.x, b.y, b.r, 2.2)
                bubbleLabel(c, g.VF_LABELS[i], b, 14.0)
            }
        }

        // Rodapé.
        c += DrawCmd.Text(
            "Confira se preencheu a versão e o código. Depois fotografe a folha inteira, com boa luz e sem sombra.",
            500.0, 672.0, 15.5, align = DrawCmd.Align.CENTER
        )
        return c
    }

    /**
     * Rótulo centralizado dentro da bolha, em cinza escuro. A amostragem
     * do OMR mede um anel interno que exclui o miolo onde fica a letra
     * (ver Omr), então a letra impressa não vira "marcação".
     */
    fun bubbleLabel(c: MutableList<DrawCmd>, text: String, b: Geometry.Bubble, size: Double) {
        c += DrawCmd.Text(
            text, b.x, b.y + size * 0.36, size,
            bold = true, align = DrawCmd.Align.CENTER, gray = 68
        )
    }

    private fun field(c: MutableList<DrawCmd>, label: String, x: Double, y: Double, lineEndX: Double) {
        c += DrawCmd.Text(label, x, y, 18.0, bold = true)
        val labelW = label.length * 11.0
        c += DrawCmd.Line(x + labelW + 6, y + 4, lineEndX, y + 4, 1.2)
    }

    /**
     * Comandos de uma página A4 (595x842 pt) com 1 ou 2 cartões.
     * O cartão tem o mesmo tamanho físico nos dois modos.
     */
    fun page(cardsPerSheet: Int): List<DrawCmd> {
        require(cardsPerSheet == 1 || cardsPerSheet == 2)
        val out = mutableListOf<DrawCmd>()
        val scale = Geometry.CARD_PRINT_W / Geometry.CARD_W
        val x0 = Geometry.PAGE_MARGIN
        if (cardsPerSheet == 1) {
            out += DrawCmd.Text("Praveska — protótipo do cartão-resposta", Geometry.PAGE_W / 2, 64.0, 17.0, bold = true, align = DrawCmd.Align.CENTER)
            out += DrawCmd.Text("Imprima em tamanho real (100%), sem \"ajustar à página\".", Geometry.PAGE_W / 2, 88.0, 12.0, align = DrawCmd.Align.CENTER)
            out += DrawCmd.Text("Preencha com caneta e fotografe a folha inteira pelo app.", Geometry.PAGE_W / 2, 106.0, 12.0, align = DrawCmd.Align.CENTER)
            val y0 = 150.0
            out += transform(card(), x0, y0, scale)
            out += DrawCmd.Text(
                "Teste de leitura por câmera — gabarito fixo conhecido pelo app.",
                Geometry.PAGE_W / 2, y0 + Geometry.CARD_PRINT_H + 36, 11.0, align = DrawCmd.Align.CENTER
            )
        } else {
            val yTop = Geometry.PAGE_MARGIN
            val yBottom = Geometry.PAGE_H - Geometry.PAGE_MARGIN - Geometry.CARD_PRINT_H
            out += transform(card(), x0, yTop, scale)
            val cutY = (yTop + Geometry.CARD_PRINT_H + yBottom) / 2
            out += DrawCmd.Line(12.0, cutY, Geometry.PAGE_W - 12.0, cutY, 0.8, dashed = true)
            out += transform(card(), x0, yBottom, scale)
        }
        return out
    }

    private fun transform(cmds: List<DrawCmd>, dx: Double, dy: Double, s: Double): List<DrawCmd> =
        cmds.map { cmd ->
            when (cmd) {
                is DrawCmd.FillRect -> DrawCmd.FillRect(
                    dx + cmd.x * s, dy + cmd.y * s, cmd.w * s, cmd.h * s,
                    cmd.colorHex, cmd.cornerRadius * s,
                )
                is DrawCmd.StrokeRect -> DrawCmd.StrokeRect(
                    dx + cmd.x * s, dy + cmd.y * s, cmd.w * s, cmd.h * s,
                    cmd.lineWidth * s, cmd.colorHex, cmd.cornerRadius * s,
                )
                is DrawCmd.StrokeCircle -> DrawCmd.StrokeCircle(
                    dx + cmd.cx * s, dy + cmd.cy * s, cmd.r * s,
                    cmd.lineWidth * s, cmd.colorHex, cmd.fillColorHex,
                )
                is DrawCmd.Line -> DrawCmd.Line(
                    dx + cmd.x1 * s, dy + cmd.y1 * s,
                    dx + cmd.x2 * s, dy + cmd.y2 * s,
                    cmd.lineWidth * s, cmd.dashed, cmd.colorHex,
                )
                is DrawCmd.Text -> DrawCmd.Text(
                    cmd.text, dx + cmd.x * s, dy + cmd.y * s, cmd.size * s,
                    cmd.bold, cmd.align, cmd.gray, cmd.colorHex,
                )
            }
        }
}
