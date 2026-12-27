package br.praveska

import br.praveska.scanner.*

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Renderizador sintético para os testes do OMR: desenha a página (1 ou 2
 * cartões) a partir dos mesmos comandos de [CardArt], preenche bolhas como
 * caneta e depois simula a "foto" (rotação, perspectiva, gradiente de
 * iluminação e ruído) por homografia inversa.
 */
object Synthetic {
    const val PAGE_SCALE = 2.0 // página 1190x1684 px

    class Fill(val bubble: Geometry.Bubble, val gray: Int = 45, val radiusFactor: Double = 0.92)

    /** Página renderizada com os cartões preenchidos.
     *  [fillsPerCard] tem 1 ou 2 listas de bolhas preenchidas (coords do cartão). */
    fun renderPage(fillsPerCard: List<List<Fill>>): GrayImage {
        val w = (Geometry.PAGE_W * PAGE_SCALE).toInt()
        val h = (Geometry.PAGE_H * PAGE_SCALE).toInt()
        val px = IntArray(w * h) { 248 }
        val img = GrayImage(w, h, px)
        rasterize(img, CardArt.page(fillsPerCard.size), PAGE_SCALE)
        // Preenchimentos de caneta por cima do desenho.
        val origins = cardOrigins(fillsPerCard.size)
        fillsPerCard.forEachIndexed { cardIndex, fills ->
            val (ox, oy, s) = origins[cardIndex]
            for (fill in fills) {
                fillDisc(
                    img,
                    (ox + fill.bubble.x * s) * PAGE_SCALE,
                    (oy + fill.bubble.y * s) * PAGE_SCALE,
                    fill.bubble.r * s * PAGE_SCALE * fill.radiusFactor,
                    fill.gray
                )
            }
        }
        return img
    }

    /** Origem (x, y em pontos da página) e escala de cada cartão na página. */
    fun cardOrigins(cardsPerSheet: Int): List<Triple<Double, Double, Double>> {
        val scale = Geometry.CARD_PRINT_W / Geometry.CARD_W
        return if (cardsPerSheet == 1) {
            listOf(Triple(Geometry.PAGE_MARGIN, 150.0, scale))
        } else {
            listOf(
                Triple(Geometry.PAGE_MARGIN, Geometry.PAGE_MARGIN, scale),
                Triple(
                    Geometry.PAGE_MARGIN,
                    Geometry.PAGE_H - Geometry.PAGE_MARGIN - Geometry.CARD_PRINT_H,
                    scale
                )
            )
        }
    }

    /** Bolhas preenchidas para uma leitura completa conhecida. */
    fun fillsFor(
        version: Int, code: IntArray, mc: IntArray, vf: IntArray,
        extra: List<Fill> = emptyList()
    ): List<Fill> {
        val fills = mutableListOf<Fill>()
        if (version in 0..3) fills += Fill(Geometry.VERSION_BUBBLES[version])
        for (d in 0..3) if (code[d] in 0..9) fills += Fill(Geometry.CODE_BUBBLES[d][code[d]])
        for (q in 0 until 20) if (mc[q] in 0..4) fills += Fill(Geometry.MC_BUBBLES[q][mc[q]])
        for (i in 0 until 10) if (vf[i] in 0..1) fills += Fill(Geometry.VF_BUBBLES[i][vf[i]])
        fills += extra
        return fills
    }

    /**
     * Simula a foto: mapeia os 4 cantos da página para [dstCorners] na imagem
     * de saída, com fundo de mesa, gradiente de iluminação opcional e ruído.
     */
    fun photograph(
        page: GrayImage,
        outW: Int, outH: Int,
        dstCorners: List<DoubleArray>,
        gradient: Double = 0.0,
        noise: Int = 0,
        seed: Int = 42
    ): GrayImage {
        val srcCorners = listOf(
            doubleArrayOf(0.0, 0.0),
            doubleArrayOf(page.width.toDouble(), 0.0),
            doubleArrayOf(page.width.toDouble(), page.height.toDouble()),
            doubleArrayOf(0.0, page.height.toDouble())
        )
        val pageToPhoto = Omr.homography(srcCorners, dstCorners)
        val photoToPage = invert3x3(pageToPhoto)
        val random = Random(seed)
        val px = IntArray(outW * outH)
        for (y in 0 until outH) {
            for (x in 0 until outW) {
                val p = Omr.applyH(photoToPage, x.toDouble(), y.toDouble())
                var v = if (p[0] in 0.0..page.width.toDouble() && p[1] in 0.0..page.height.toDouble()) {
                    sample(page, p[0], p[1])
                } else {
                    205.0 // mesa ao redor da folha
                }
                // Gradiente: um lado da foto mais escuro que o outro.
                v *= (1.0 - gradient * x / outW)
                if (noise > 0) v += random.nextInt(-noise, noise + 1)
                px[y * outW + x] = v.toInt().coerceIn(0, 255)
            }
        }
        return GrayImage(outW, outH, px)
    }

    private fun sample(img: GrayImage, x: Double, y: Double): Double {
        val x0 = x.toInt().coerceIn(0, img.width - 1)
        val y0 = y.toInt().coerceIn(0, img.height - 1)
        val x1 = min(x0 + 1, img.width - 1)
        val y1 = min(y0 + 1, img.height - 1)
        val fx = (x - x0).coerceIn(0.0, 1.0)
        val fy = (y - y0).coerceIn(0.0, 1.0)
        val top = img.at(x0, y0) * (1 - fx) + img.at(x1, y0) * fx
        val bottom = img.at(x0, y1) * (1 - fx) + img.at(x1, y1) * fx
        return top * (1 - fy) + bottom * fy
    }

    private fun invert3x3(m: DoubleArray): DoubleArray {
        val a = m[0]; val b = m[1]; val c = m[2]
        val d = m[3]; val e = m[4]; val f = m[5]
        val g = m[6]; val h = m[7]; val i = m[8]
        val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        return doubleArrayOf(
            (e * i - f * h) / det, (c * h - b * i) / det, (b * f - c * e) / det,
            (f * g - d * i) / det, (a * i - c * g) / det, (c * d - a * f) / det,
            (d * h - e * g) / det, (b * g - a * h) / det, (a * e - b * d) / det
        )
    }

    // ---------- rasterização simples dos comandos ----------

    private fun rasterize(img: GrayImage, cmds: List<DrawCmd>, scale: Double) {
        for (cmd in cmds) {
            when (cmd) {
                // Cor do tema vira cinza pela luminância: o bloco tonal
                // claríssimo continua claro (não vira mancha preta) e o
                // selo de acento continua escuro. Sem cor, o clássico.
                is DrawCmd.FillRect -> fillRect(
                    img, cmd.x * scale, cmd.y * scale, cmd.w * scale, cmd.h * scale,
                    CardArt.grayOfHex(cmd.colorHex) ?: 25,
                    cmd.cornerRadius * scale,
                )
                is DrawCmd.StrokeRect -> {
                    val gray = CardArt.grayOfHex(cmd.colorHex) ?: 40
                    val t = max(1.0, cmd.lineWidth * scale)
                    fillRect(img, cmd.x * scale, cmd.y * scale, cmd.w * scale, t, gray)
                    fillRect(img, cmd.x * scale, (cmd.y + cmd.h) * scale - t, cmd.w * scale, t, gray)
                    fillRect(img, cmd.x * scale, cmd.y * scale, t, cmd.h * scale, gray)
                    fillRect(img, (cmd.x + cmd.w) * scale - t, cmd.y * scale, t, cmd.h * scale, gray)
                }
                is DrawCmd.StrokeCircle -> {
                    // Preenchimento (bolha branca sobre o bloco tonal, ou
                    // a bolha "certa" do exemplo) antes do anel do traço.
                    // Sobrescreve (como a tinta): bolha branca sobre o
                    // bloco tonal volta a ser branca por dentro.
                    CardArt.grayOfHex(cmd.fillColorHex)?.let { fillGray ->
                        fillDisc(
                            img, cmd.cx * scale, cmd.cy * scale,
                            cmd.r * scale, fillGray,
                        )
                    }
                    ring(
                        img, cmd.cx * scale, cmd.cy * scale, cmd.r * scale,
                        max(1.2, cmd.lineWidth * scale),
                        CardArt.grayOfHex(cmd.colorHex) ?: 40,
                    )
                }
                is DrawCmd.Line -> line(
                    img, cmd.x1 * scale, cmd.y1 * scale, cmd.x2 * scale, cmd.y2 * scale,
                    max(1.0, cmd.lineWidth * scale), cmd.dashed,
                    CardArt.grayOfHex(cmd.colorHex) ?: 60,
                )
                is DrawCmd.Text -> fakeText(img, cmd, scale)
            }
        }
    }

    private fun set(img: GrayImage, x: Int, y: Int, gray: Int) {
        if (x in 0 until img.width && y in 0 until img.height) {
            val idx = y * img.width + x
            if (gray < img.px[idx]) img.px[idx] = gray
        }
    }

    private fun fillRect(
        img: GrayImage, x: Double, y: Double, w: Double, h: Double, gray: Int,
        cornerRadius: Double = 0.0,
    ) {
        val x0 = x.toInt(); val x1 = (x + w).toInt()
        val y0 = y.toInt(); val y1 = (y + h).toInt()
        val r = cornerRadius.coerceIn(0.0, min(w, h) / 2)
        for (yy in y0..y1) for (xx in x0..x1) {
            if (r > 0) {
                // Fora do arco dos cantos arredondados não pinta.
                val cx = when {
                    xx < x + r -> x + r
                    xx > x + w - r -> x + w - r
                    else -> xx.toDouble()
                }
                val cy = when {
                    yy < y + r -> y + r
                    yy > y + h - r -> y + h - r
                    else -> yy.toDouble()
                }
                if (hypot(xx - cx, yy - cy) > r) continue
            }
            set(img, xx, yy, gray)
        }
    }

    private fun fillDisc(img: GrayImage, cx: Double, cy: Double, r: Double, gray: Int) {
        val x0 = (cx - r).toInt(); val x1 = (cx + r).toInt()
        val y0 = (cy - r).toInt(); val y1 = (cy + r).toInt()
        for (yy in y0..y1) for (xx in x0..x1) {
            if (hypot(xx - cx, yy - cy) <= r) {
                // Caneta sobrescreve o papel (não é "mais escuro vence" para
                // permitir preenchimento fraco de propósito no teste).
                if (xx in 0 until img.width && yy in 0 until img.height) {
                    img.px[yy * img.width + xx] = gray
                }
            }
        }
    }

    private fun ring(img: GrayImage, cx: Double, cy: Double, r: Double, thickness: Double, gray: Int) {
        val x0 = (cx - r - thickness).toInt(); val x1 = (cx + r + thickness).toInt()
        val y0 = (cy - r - thickness).toInt(); val y1 = (cy + r + thickness).toInt()
        for (yy in y0..y1) for (xx in x0..x1) {
            val d = hypot(xx - cx, yy - cy)
            if (d in (r - thickness / 2)..(r + thickness / 2)) set(img, xx, yy, gray)
        }
    }

    private fun line(
        img: GrayImage, x1: Double, y1: Double, x2: Double, y2: Double,
        thickness: Double, dashed: Boolean, gray: Int
    ) {
        val len = hypot(x2 - x1, y2 - y1)
        val steps = max(1, (len * 2).toInt())
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            if (dashed && (t * len % 14) > 8) continue
            val cx = x1 + (x2 - x1) * t
            val cy = y1 + (y2 - y1) * t
            val r = thickness / 2
            for (yy in (cy - r).toInt()..(cy + r).toInt()) {
                for (xx in (cx - r).toInt()..(cx + r).toInt()) set(img, xx, yy, gray)
            }
        }
    }

    /** Texto simulado: barrinhas por caractere (só para sujar a imagem como
     *  a impressão real faria; a leitura não depende de texto). */
    private fun fakeText(img: GrayImage, cmd: DrawCmd.Text, scale: Double) {
        val size = cmd.size * scale
        val charW = size * 0.52
        val totalW = charW * cmd.text.length
        var x = when (cmd.align) {
            DrawCmd.Align.LEFT -> cmd.x * scale
            DrawCmd.Align.CENTER -> cmd.x * scale - totalW / 2
            DrawCmd.Align.RIGHT -> cmd.x * scale - totalW
        }
        val yTop = cmd.y * scale - size * 0.72
        // Texto colorido vira o cinza da luminância (branco sobre o selo
        // de acento não pinta nada aqui, como na impressão).
        val gray = CardArt.grayOfHex(cmd.colorHex)
            ?: if (cmd.gray > 0) cmd.gray else 45
        for (ch in cmd.text) {
            if (ch != ' ') {
                fillRect(img, x, yTop, charW * 0.72, size * 0.72, gray)
            }
            x += charW
        }
    }
}
