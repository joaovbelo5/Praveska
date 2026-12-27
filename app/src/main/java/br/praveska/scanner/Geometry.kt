package br.praveska.scanner

/**
 * Geometria única do cartão-resposta do cartão-resposta (validado no protótipo da Fase 0).
 *
 * Todo o desenho (PDF no aparelho e PDFs de exemplo) e toda a leitura OMR
 * usam ESTAS constantes, num espaço de coordenadas do cartão de
 * [CARD_W] x [CARD_H] unidades. O cartão tem proporção de meia folha A4
 * (210 x 148,5 mm), então ele é impresso com o mesmo tamanho físico nos
 * dois modos: 1 cartão por folha ou 2 cartões empilhados na A4 retrato.
 * Impresso com 193 mm de largura, cada bolha tem ~5,4 mm de diâmetro.
 *
 * Os 4 marcadores são quadrados pretos nos cantos. O marcador superior
 * esquerdo é MAIOR que os outros três: é assim que a leitura descobre a
 * orientação do cartão mesmo se a foto estiver girada.
 *
 * Desde a 0.4.1 as letras/dígitos ficam DENTRO das bolhas (pedido do
 * João: os rótulos acima de cada bolha poluíam a grade). Centros e
 * raios não mudaram; a amostragem do OMR mede um anel interno que
 * exclui o miolo da letra, então cartões antigos sem letra dentro
 * continuam legíveis pelo mesmo critério.
 */
object Geometry {
    const val CARD_W = 1000.0
    const val CARD_H = 707.0

    /** Página A4 em pontos (1/72"), como o PdfDocument espera. */
    const val PAGE_W = 595.0
    const val PAGE_H = 842.0
    const val PAGE_MARGIN = 24.0

    /** Largura impressa do cartão na página, em pontos. */
    val CARD_PRINT_W = PAGE_W - 2 * PAGE_MARGIN // 547 pt ≈ 193 mm
    val CARD_PRINT_H = CARD_PRINT_W * CARD_H / CARD_W // ≈ 387 pt

    data class Marker(val cx: Double, val cy: Double, val size: Double)

    /** Marcadores na ordem: superior esquerdo (maior), superior direito,
     *  inferior direito, inferior esquerdo. */
    val MARKERS = listOf(
        Marker(48.0, 48.0, 56.0),
        Marker(952.0, 48.0, 42.0),
        Marker(952.0, 659.0, 42.0),
        Marker(48.0, 659.0, 42.0)
    )

    /** Razão largura/altura entre os centros dos marcadores. */
    val MARKER_ASPECT = (952.0 - 48.0) / (659.0 - 48.0) // ≈ 1,479

    data class Bubble(val x: Double, val y: Double, val r: Double)

    // Grade principal: 10 linhas compartilhadas por código, questões e V/F.
    const val GRID_TOP = 248.0
    const val ROW_PITCH = 38.0
    const val BUBBLE_R = 14.0
    const val CODE_BUBBLE_R = 13.0

    fun rowY(row: Int): Double = GRID_TOP + row * ROW_PITCH

    // Versão da prova: bolhas A B C D no cabeçalho.
    const val VERSION_Y = 162.0
    val VERSION_BUBBLES: List<Bubble> =
        (0..3).map { Bubble(238.0 + it * 52.0, VERSION_Y, BUBBLE_R) }
    val VERSION_LABELS = listOf("A", "B", "C", "D")

    // Código do aluno: 4 colunas (dígitos), linhas 0-9.
    val CODE_COL_X = listOf(98.0, 140.0, 182.0, 224.0)
    /** CODE_BUBBLES[dígito][valor 0..9] */
    val CODE_BUBBLES: List<List<Bubble>> = CODE_COL_X.map { x ->
        (0..9).map { v -> Bubble(x, rowY(v), CODE_BUBBLE_R) }
    }

    // Múltipla escolha: questões 1-10 e 11-20, alternativas A-E.
    val MC_COL_X = listOf(
        listOf(338.0, 386.0, 434.0, 482.0, 530.0),
        listOf(628.0, 676.0, 724.0, 772.0, 820.0)
    )
    const val MC_NUM_X1 = 306.0
    const val MC_NUM_X2 = 596.0
    /** MC_BUBBLES[questão 0..19][alternativa 0..4] */
    val MC_BUBBLES: List<List<Bubble>> = (0 until 20).map { q ->
        val col = MC_COL_X[q / 10]
        col.map { x -> Bubble(x, rowY(q % 10), BUBBLE_R) }
    }
    val MC_LABELS = listOf("A", "B", "C", "D", "E")

    // Verdadeiro ou falso: 10 itens, bolhas C e E.
    const val VF_NUM_X = 878.0
    val VF_COL_X = listOf(908.0, 956.0)
    /** VF_BUBBLES[item 0..9][0=C, 1=E] */
    val VF_BUBBLES: List<List<Bubble>> = (0 until 10).map { i ->
        VF_COL_X.map { x -> Bubble(x, rowY(i), BUBBLE_R) }
    }
    val VF_LABELS = listOf("C", "E")

    /** Gabarito fixo do teste: múltipla escolha (0=A .. 4=E). */
    val GABARITO_MC = intArrayOf(
        1, 0, 3, 2, 4,  // Q1-5:   B A D C E
        2, 4, 0, 1, 3,  // Q6-10:  C E A B D
        4, 2, 1, 3, 0,  // Q11-15: E C B D A
        0, 3, 4, 2, 1   // Q16-20: A D E C B
    )

    /** Gabarito fixo do teste: V/F (0=C, 1=E). */
    val GABARITO_VF = intArrayOf(0, 1, 0, 0, 1, 1, 0, 1, 0, 0)
}
