package br.praveska.scanner

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Núcleo de leitura OMR, reaproveitado do protótipo validado da Fase 0. Opera só sobre arrays de pixels em
 * tons de cinza (0=preto, 255=branco), sem depender de android.graphics,
 * para poder ser testado na JVM com imagens sintéticas.
 *
 * Método:
 * 1. Limiar adaptativo local separa tinta de papel (tolera gradiente de luz).
 * 2. Componentes conexos escuros com forma de quadrado cheio são candidatos
 *    a marcador (bolhas preenchidas são redondas e menores; texto é pequeno).
 * 3. Conjuntos de 4 candidatos formando o retângulo do cartão (proporção
 *    conhecida entre os centros dos marcadores) são aceitos; o marcador
 *    maior define o canto superior esquerdo (orientação). A validação é
 *    rígida (proporção, ângulos, convexidade, tamanhos relativos dos
 *    marcadores e tamanho do marcador em relação ao cartão): na 0.3.0 os
 *    limiares frouxos deixaram bolhas/ícones da tela de outro celular
 *    formarem um falso segundo cartão girado sobre o cartão de verdade.
 *    Um segundo cartão (folha com 2) só é aceito se for disjunto do
 *    primeiro, de tamanho parecido e alinhado com ele — dois cartões
 *    impressos na mesma folha são assim; um conjunto espúrio sobre o
 *    mesmo cartão, não.
 * 4. Homografia cartão->foto a partir dos 4 centros; cada bolha é amostrada
 *    num anel interno (0,62r–0,84r) e comparada com o anel de papel ao
 *    redor e com a escuridão dos marcadores (limiares relativos, toleram
 *    iluminação). O anel exclui o miolo onde, desde a 0.4.1, fica a letra
 *    impressa dentro da bolha, e também exclui a borda do círculo; por
 *    isso a letra sozinha não vira marcação e cartões antigos sem letra
 *    dentro (0.4.0/protótipo) leem pelo mesmo critério.
 */

class GrayImage(val width: Int, val height: Int, val px: IntArray) {
    init { require(px.size == width * height) }
    fun at(x: Int, y: Int): Int = px[y * width + x]
}

enum class GroupStatus { OK, BLANK, DOUBLE, DOUBTFUL }

data class GroupResult(
    /** Alternativa escolhida (índice) ou -1 se em branco/dupla. */
    val answer: Int,
    val status: GroupStatus,
    /** Pontuação de preenchimento de cada bolha, 0..1. */
    val scores: DoubleArray
) {
    override fun equals(other: Any?): Boolean =
        other is GroupResult && answer == other.answer && status == other.status &&
            scores.contentEquals(other.scores)
    override fun hashCode(): Int = 31 * answer + status.hashCode()
}

data class CardReading(
    /** Centros dos 4 marcadores na foto, ordem SE, SD, ID, IE (sup. esq. primeiro). */
    val markerCenters: List<DoubleArray>,
    /** Homografia cartão -> foto (matriz 3x3 em 9 elementos). */
    val homography: DoubleArray,
    val version: GroupResult,
    /** Um resultado por dígito do código (4). */
    val code: List<GroupResult>,
    /** 20 questões de múltipla escolha. */
    val mc: List<GroupResult>,
    /** 10 itens V/F. */
    val vf: List<GroupResult>
) {
    fun codeString(): String = code.joinToString("") {
        if (it.answer in 0..9) it.answer.toString() else "?"
    }
    fun versionString(): String =
        if (version.answer in 0..3) Geometry.VERSION_LABELS[version.answer] else "?"
}

/**
 * Leitura de um cartão gerado por avaliação ([CardLayout]): mesma
 * detecção de marcadores e mesma amostragem do cartão de teste, com os
 * grupos na geometria dinâmica do layout.
 */
data class GenericCardReading(
    /** Centros dos 4 marcadores na foto, ordem SE, SD, ID, IE (sup. esq. primeiro). */
    val markerCenters: List<DoubleArray>,
    /** Homografia cartão -> foto (matriz 3x3 em 9 elementos). */
    val homography: DoubleArray,
    /** Versão marcada: 0=A, 1=B, 2=C, 3=D, 4=Original. */
    val version: GroupResult,
    /** Um resultado por dígito da matrícula (vazio se pré-impresso). */
    val code: List<GroupResult>,
    /** Um resultado por linha objetiva, paralelo a `layout.rows`. */
    val rows: List<GroupResult>
)

object Omr {
    // Limiares relativos de preenchimento (fração entre papel e tinta).
    const val MARKED_MIN = 0.42
    const val DOUBTFUL_MIN = 0.22

    /** Lê 1 ou 2 cartões da imagem. Lista vazia = marcadores não encontrados. */
    fun read(image: GrayImage): List<CardReading> =
        findQuads(image).map { sampleCard(image, it.markers) }

    /**
     * Lê 1 ou 2 cartões gerados por avaliação da imagem, amostrando as
     * bolhas de [layout]. Lista vazia = marcadores não encontrados. A
     * detecção/validação é exatamente a do cartão de teste ([findQuads]).
     */
    fun readLayout(image: GrayImage, layout: CardLayout): List<GenericCardReading> =
        findQuads(image).map { quad ->
            val sampler = Sampler(image, quad.markers)
            GenericCardReading(
                markerCenters = sampler.markerCenters,
                homography = sampler.homography,
                version = sampler.group(layout.versionBubbles),
                code = layout.codeBubbles.map { sampler.group(it) },
                rows = layout.bubbles.map { sampler.group(it) }
            )
        }

    /**
     * Só detecção (scanner ao vivo): centros dos 4 marcadores de cada
     * cartão encontrado (1 ou 2), sem amostrar bolhas. Lista vazia =
     * nenhum cartão enquadrado. Usa exatamente a mesma validação da
     * leitura, para a captura automática não disparar em falso positivo.
     */
    fun detect(image: GrayImage): List<List<DoubleArray>> =
        findQuads(image).map { quad ->
            quad.markers.map { doubleArrayOf(it.cx, it.cy) }
        }

    /** Conjuntos de marcadores aceitos (0, 1 ou 2), de cima para baixo. */
    private fun findQuads(image: GrayImage): List<Quad> {
        val candidates = markerCandidates(image)
        if (candidates.size < 4) return emptyList()
        val first = bestQuad(candidates, image, reference = null)
            ?: return emptyList()
        val used = first.markers.map { it.id }.toSet()
        val remaining = candidates.filter { it.id !in used }
        val second = if (remaining.size >= 4) {
            bestQuad(remaining, image, reference = first)
        } else {
            null
        }
        return listOfNotNull(first, second)
            .sortedBy { q -> q.markers.map { it.cy }.average() }
    }

    // ---------- detecção de marcadores ----------

    private class Candidate(
        val id: Int, val cx: Double, val cy: Double, val area: Int,
        val bw: Double, val bh: Double,
    )

    /** Conjunto de 4 marcadores validado, ordem SE, SD, ID, IE. */
    private class Quad(
        val markers: List<Candidate>,
        val score: Double,
        val width: Double,
        val height: Double,
    )

    /**
     * Limiar adaptativo: pixel é tinta se for bem mais escuro que a média
     * da vizinhança. Tolera gradiente de iluminação (um lado da foto mais
     * escuro), onde um limiar global fundiria o papel sombreado com a tinta.
     */
    private fun adaptiveDark(image: GrayImage): BooleanArray {
        val w = image.width
        val h = image.height
        // Imagem integral para média local rápida.
        val integral = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                rowSum += image.px[y * w + x]
                integral[(y + 1) * (w + 1) + x + 1] =
                    integral[y * (w + 1) + x + 1] + rowSum
            }
        }
        val radius = (min(w, h) / 24).coerceIn(25, 90)
        val dark = BooleanArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - radius)
            val y1 = min(h, y + radius + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - radius)
                val x1 = min(w, x + radius + 1)
                val sum = integral[y1 * (w + 1) + x1] - integral[y0 * (w + 1) + x1] -
                    integral[y1 * (w + 1) + x0] + integral[y0 * (w + 1) + x0]
                val mean = sum.toDouble() / ((x1 - x0) * (y1 - y0))
                dark[y * w + x] = image.px[y * w + x] < mean - 28
            }
        }
        return dark
    }

    private fun markerCandidates(image: GrayImage): List<Candidate> {
        val w = image.width
        val h = image.height
        val dark = adaptiveDark(image)
        val visited = BooleanArray(w * h)
        val imgArea = w.toDouble() * h
        val result = mutableListOf<Candidate>()
        val stack = IntArray(w * h)
        var nextId = 0

        for (start in dark.indices) {
            if (!dark[start] || visited[start]) continue
            // BFS do componente conexo.
            var sp = 0
            stack[sp++] = start
            visited[start] = true
            var area = 0
            var sumX = 0.0
            var sumY = 0.0
            var minX = w; var maxX = 0; var minY = h; var maxY = 0
            while (sp > 0) {
                val p = stack[--sp]
                val x = p % w
                val y = p / w
                area++; sumX += x; sumY += y
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (x > 0 && dark[p - 1] && !visited[p - 1]) { visited[p - 1] = true; stack[sp++] = p - 1 }
                if (x < w - 1 && dark[p + 1] && !visited[p + 1]) { visited[p + 1] = true; stack[sp++] = p + 1 }
                if (y > 0 && dark[p - w] && !visited[p - w]) { visited[p - w] = true; stack[sp++] = p - w }
                if (y < h - 1 && dark[p + w] && !visited[p + w]) { visited[p + w] = true; stack[sp++] = p + w }
            }
            val bw = (maxX - minX + 1).toDouble()
            val bh = (maxY - minY + 1).toDouble()
            val fill = area / (bw * bh)
            val aspect = bw / bh
            val areaFrac = area / imgArea
            // Marcador: quadrado cheio, tamanho plausível. O fill cai para
            // ~0,80 quando o quadrado aparece girado na foto (a caixa
            // envolvente cresce), então o limiar é 0,72; bolhas preenchidas
            // que passarem daqui são rejeitadas na escolha do conjunto de 4
            // (tamanho e proporção do retângulo do cartão).
            if (fill >= 0.72 && aspect in 0.62..1.6 && bw >= 10 && bh >= 10 &&
                areaFrac in 0.00012..0.012
            ) {
                result += Candidate(nextId++, sumX / area, sumY / area, area, bw, bh)
            }
        }
        // Maiores primeiro; limita combinações.
        return result.sortedByDescending { it.area }.take(26)
    }

    /**
     * Melhor conjunto de 4 candidatos formando o retângulo do cartão.
     * Com [reference] (busca do segundo cartão), o conjunto ainda precisa
     * ser compatível com o primeiro: disjunto, tamanho parecido e
     * alinhado. O limiar de qualidade do segundo é mais exigente: na
     * dúvida, um cartão só.
     */
    private fun bestQuad(
        cands: List<Candidate>, image: GrayImage, reference: Quad?,
    ): Quad? {
        var best: Quad? = null
        val maxScore = if (reference == null) 1.05 else 0.80
        val n = cands.size
        for (a in 0 until n) for (b in a + 1 until n) {
            for (c in b + 1 until n) for (d in c + 1 until n) {
                val ordered = orderQuad(
                    listOf(cands[a], cands[b], cands[c], cands[d]),
                ) ?: continue
                val quad = quadScore(ordered, image) ?: continue
                if (quad.score > maxScore) continue
                if (reference != null && !compatibleSecond(reference, quad)) {
                    continue
                }
                if (best == null || quad.score < best!!.score) best = quad
            }
        }
        return best
    }

    /**
     * Dois cartões de verdade na mesma folha: disjuntos (sobreposição
     * pequena), mesmo tamanho físico (larguras parecidas na foto) e mesma
     * orientação (bordas superiores paralelas). Um conjunto espúrio
     * girado sobre o primeiro cartão falha nos três.
     */
    private fun compatibleSecond(first: Quad, second: Quad): Boolean {
        val widthRatio = second.width / first.width
        if (widthRatio !in 0.58..1.72) return false
        fun topAngle(q: Quad): Double {
            val a = q.markers[0]
            val b = q.markers[1]
            return atan2(b.cy - a.cy, b.cx - a.cx)
        }
        var diff = abs(topAngle(second) - topAngle(first)) % (2 * Math.PI)
        if (diff > Math.PI) diff = 2 * Math.PI - diff
        if (diff > 0.55) return false // ~31°
        val overlap = polygonIntersectionArea(
            first.markers.map { doubleArrayOf(it.cx, it.cy) },
            second.markers.map { doubleArrayOf(it.cx, it.cy) },
        )
        val smaller = min(
            polygonArea(first.markers.map { doubleArrayOf(it.cx, it.cy) }),
            polygonArea(second.markers.map { doubleArrayOf(it.cx, it.cy) }),
        )
        return smaller <= 0 || overlap / smaller <= 0.15
    }

    private fun polygonArea(poly: List<DoubleArray>): Double {
        var sum = 0.0
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            sum += a[0] * b[1] - b[0] * a[1]
        }
        return abs(sum) / 2
    }

    /** Área da interseção de dois polígonos convexos (Sutherland–Hodgman). */
    private fun polygonIntersectionArea(
        subject: List<DoubleArray>, clip: List<DoubleArray>,
    ): Double {
        if (subject.isEmpty() || clip.isEmpty()) return 0.0
        // Sinal da orientação do polígono de recorte.
        var signed = 0.0
        for (i in clip.indices) {
            val a = clip[i]
            val b = clip[(i + 1) % clip.size]
            signed += a[0] * b[1] - b[0] * a[1]
        }
        val sign = if (signed >= 0) 1.0 else -1.0
        fun inside(p: DoubleArray, a: DoubleArray, b: DoubleArray): Boolean =
            sign * ((b[0] - a[0]) * (p[1] - a[1]) -
                (b[1] - a[1]) * (p[0] - a[0])) >= -1e-9
        fun crossing(
            p: DoubleArray, q: DoubleArray, a: DoubleArray, b: DoubleArray,
        ): DoubleArray {
            val d1x = q[0] - p[0]
            val d1y = q[1] - p[1]
            val d2x = b[0] - a[0]
            val d2y = b[1] - a[1]
            val denom = d1x * d2y - d1y * d2x
            if (abs(denom) < 1e-12) return q
            val t = ((a[0] - p[0]) * d2y - (a[1] - p[1]) * d2x) / denom
            return doubleArrayOf(p[0] + t * d1x, p[1] + t * d1y)
        }
        var output: MutableList<DoubleArray> = subject.toMutableList()
        for (i in clip.indices) {
            val a = clip[i]
            val b = clip[(i + 1) % clip.size]
            val input = output
            output = mutableListOf()
            if (input.isEmpty()) break
            var prev = input.last()
            var prevIn = inside(prev, a, b)
            for (cur in input) {
                val curIn = inside(cur, a, b)
                if (curIn) {
                    if (!prevIn) output += crossing(prev, cur, a, b)
                    output += cur
                } else if (prevIn) {
                    output += crossing(prev, cur, a, b)
                }
                prev = cur
                prevIn = curIn
            }
        }
        return if (output.size < 3) 0.0 else polygonArea(output)
    }

    private fun orderQuad(four: List<Candidate>): List<Candidate>? {
        // O marcador maior é o superior esquerdo (área ~1,78x a dos
        // outros: 56²/42²). Exige a razão de verdade, com folga para a
        // perspectiva mudar as áreas aparentes — 1,22x deixava passar
        // conjunto espúrio com um elemento um pouco maior que os demais.
        val sorted = four.sortedByDescending { it.area }
        val big = sorted[0]
        val others = sorted.drop(1)
        val medianOther = others.map { it.area }.sorted()[1].toDouble()
        val ratio = big.area / medianOther
        if (ratio !in 1.35..2.80) return null
        // Ordena os outros três pelo ângulo ao redor do centroide, a partir
        // do marcador maior, em sentido horário na tela (y para baixo):
        // SE -> SD -> ID -> IE.
        val cx = four.map { it.cx }.average()
        val cy = four.map { it.cy }.average()
        fun angle(p: Candidate) = atan2(p.cy - cy, p.cx - cx)
        val startAngle = angle(big)
        val rest = others.sortedBy {
            var rel = angle(it) - startAngle
            while (rel <= 0) rel += 2 * Math.PI
            rel
        }
        // Em sentido horário a partir do SE vêm SD, ID, IE — mas se o cartão
        // estiver espelhado na foto isso não acontece com câmera normal.
        return listOf(big) + rest
    }

    private fun quadScore(quad: List<Candidate>, image: GrayImage): Quad? {
        fun dist(p: Candidate, q: Candidate) = hypot(p.cx - q.cx, p.cy - q.cy)
        val top = dist(quad[0], quad[1])
        val right = dist(quad[1], quad[2])
        val bottom = dist(quad[2], quad[3])
        val left = dist(quad[3], quad[0])
        val wAvg = (top + bottom) / 2
        val hAvg = (left + right) / 2
        if (wAvg < 80 || hAvg < 55) return null
        // Cartão precisa ocupar uma fração razoável da foto.
        if (wAvg * hAvg < 0.035 * image.width * image.height) return null
        val aspect = wAvg / hAvg
        val aspectErr = abs(aspect / Geometry.MARKER_ASPECT - 1)
        if (aspectErr > 0.26) return null
        val sideErr = abs(top / bottom - 1) + abs(left / right - 1)
        if (sideErr > 0.60) return null
        // Convexidade e ângulos dos cantos razoavelmente retos
        // (perspectiva tolerada, diagonal espúria não).
        var crossSign = 0.0
        for (i in 0..3) {
            val prev = quad[(i + 3) % 4]
            val cur = quad[i]
            val next = quad[(i + 1) % 4]
            val v1x = prev.cx - cur.cx; val v1y = prev.cy - cur.cy
            val v2x = next.cx - cur.cx; val v2y = next.cy - cur.cy
            val cos = (v1x * v2x + v1y * v2y) / (hypot(v1x, v1y) * hypot(v2x, v2y) + 1e-9)
            if (abs(cos) > 0.52) return null // ângulo fora de ~59°..121°
            val cross = (cur.cx - prev.cx) * (next.cy - cur.cy) -
                (cur.cy - prev.cy) * (next.cx - cur.cx)
            if (cross == 0.0) return null
            if (crossSign == 0.0) crossSign = cross
            else if ((cross > 0) != (crossSign > 0)) return null // côncavo
        }
        // Consistência de tamanho dos 3 marcadores menores.
        val small = quad.drop(1).map { it.area.toDouble() }
        val sizeErr = (small.max() - small.min()) / small.average()
        if (sizeErr > 0.80) return null
        // Tamanho de cada marcador em relação ao cartão: o lado do
        // marcador menor é 42/904 da largura entre centros e o do maior
        // 56/904. Bolha preenchida (diâmetro 28) fica abaixo do mínimo;
        // ícone/bloco grande da moldura fica acima do máximo. A folga
        // cobre a escala local mudar com a perspectiva.
        val span = Geometry.MARKERS[1].cx - Geometry.MARKERS[0].cx // 904
        for (i in 0..3) {
            val expected = Geometry.MARKERS[i].size / span * wAvg
            val side = sqrt(quad[i].area.toDouble())
            if (side !in expected * 0.62..expected * 1.65) return null
            // A caixa envolvente também precisa caber no marcador: barra
            // ou bloco alongado da moldura não é marcador quadrado.
            if (max(quad[i].bw, quad[i].bh) > expected * 2.1) return null
        }
        val score = aspectErr * 2 + sideErr + sizeErr * 0.5
        return Quad(quad, score, wAvg, hAvg)
    }

    // ---------- homografia e amostragem ----------

    /** Homografia que leva pontos do cartão para pontos da foto. */
    fun homography(src: List<DoubleArray>, dst: List<DoubleArray>): DoubleArray {
        // Resolve o sistema 8x8 (h33 = 1) por eliminação de Gauss.
        val a = Array(8) { DoubleArray(9) }
        for (i in 0..3) {
            val (x, y) = src[i]
            val (u, v) = dst[i]
            a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
            a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
        }
        for (col in 0..7) {
            var pivot = col
            for (r in col + 1..7) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp
            val div = a[col][col]
            for (r in 0..7) {
                if (r == col) continue
                val factor = a[r][col] / div
                for (k in col..8) a[r][k] -= factor * a[col][k]
            }
        }
        val h = DoubleArray(9)
        for (i in 0..7) h[i] = a[i][8] / a[i][i]
        h[8] = 1.0
        return h
    }

    fun applyH(h: DoubleArray, x: Double, y: Double): DoubleArray {
        val w = h[6] * x + h[7] * y + h[8]
        return doubleArrayOf(
            (h[0] * x + h[1] * y + h[2]) / w,
            (h[3] * x + h[4] * y + h[5]) / w
        )
    }

    /**
     * Núcleo de amostragem compartilhado pelo cartão de teste e pelo
     * cartão gerado por avaliação: homografia a partir dos marcadores e
     * pontuação de preenchimento de cada bolha. A pontuação principal
     * vem de um anel interno (0,62r–0,84r) contra o anel de papel ao
     * redor e a escuridão dos marcadores: o anel fica fora do miolo da
     * letra impressa dentro da bolha (0.4.1) e dentro da borda do
     * círculo, então bolha vazia com letra pontua como papel e bolha
     * preenchida com caneta pontua escura no anel inteiro. Um excesso
     * de escuridão no disco central além do que a letra sozinha produz
     * também conta (rabisco concentrado no centro), com folga para a
     * tinta da letra. Cartões sem letra dentro (0.4.0/protótipo) têm o
     * mesmo comportamento: anel de papel na vazia, anel escuro na cheia.
     */
    private class Sampler(
        private val image: GrayImage,
        quad: List<Candidate>
    ) {
        val markerCenters: List<DoubleArray> =
            quad.map { doubleArrayOf(it.cx, it.cy) }
        val homography: DoubleArray = homography(
            Geometry.MARKERS.map { doubleArrayOf(it.cx, it.cy) },
            markerCenters
        )

        // Escuridão de referência da tinta: centro dos marcadores.
        private val ink = quad.map {
            meanDisc(image, it.cx, it.cy, max(3.0, sqrt(it.area.toDouble()) * 0.22))
        }.average()

        private fun score(b: Geometry.Bubble): Double {
            val center = applyH(homography, b.x, b.y)
            val edge = applyH(homography, b.x + b.r, b.y)
            val rImg = max(2.0, hypot(edge[0] - center[0], edge[1] - center[1]))
            val bg = meanRing(image, center[0], center[1], rImg * 1.35, rImg * 1.65)
            val denom = max(28.0, bg - ink)
            // Anel interno: fora do miolo da letra (que alcança ~0,53r nos
            // cantos do glifo) e dentro da borda do círculo (~0,91r).
            val ring = meanRing(image, center[0], center[1], rImg * 0.62, rImg * 0.84)
            val ringScore = ((bg - ring) / denom).coerceIn(0.0, 1.0)
            // Disco central: a letra sozinha escurece parte dele (nos
            // testes sintéticos, que desenham a letra como barra sólida,
            // até ~0,35); só o excesso acima dessa folga conta, para um
            // preenchimento concentrado no centro não passar em branco.
            val inner = meanDisc(image, center[0], center[1], rImg * 0.55)
            val centerScore = ((bg - inner) / denom).coerceIn(0.0, 1.0)
            val centerExcess = ((centerScore - 0.40) / 0.60).coerceIn(0.0, 1.0)
            return max(ringScore, centerExcess)
        }

        fun group(bubbles: List<Geometry.Bubble>): GroupResult {
            val scores = DoubleArray(bubbles.size) { score(bubbles[it]) }
            return classify(scores)
        }
    }

    private fun sampleCard(image: GrayImage, quad: List<Candidate>): CardReading {
        val sampler = Sampler(image, quad)
        return CardReading(
            markerCenters = sampler.markerCenters,
            homography = sampler.homography,
            version = sampler.group(Geometry.VERSION_BUBBLES),
            code = Geometry.CODE_BUBBLES.map { sampler.group(it) },
            mc = Geometry.MC_BUBBLES.map { sampler.group(it) },
            vf = Geometry.VF_BUBBLES.map { sampler.group(it) }
        )
    }

    fun classify(scores: DoubleArray): GroupResult {
        val marked = scores.indices.filter { scores[it] >= MARKED_MIN }
        val doubtful = scores.indices.filter { scores[it] >= DOUBTFUL_MIN && scores[it] < MARKED_MIN }
        return when {
            marked.size == 1 && doubtful.isEmpty() ->
                GroupResult(marked[0], GroupStatus.OK, scores)
            marked.size == 1 ->
                GroupResult(marked[0], GroupStatus.DOUBTFUL, scores)
            marked.size >= 2 ->
                GroupResult(-1, GroupStatus.DOUBLE, scores)
            doubtful.size == 1 ->
                GroupResult(-1, GroupStatus.DOUBTFUL, scores)
            doubtful.size >= 2 ->
                GroupResult(-1, GroupStatus.DOUBLE, scores)
            else -> GroupResult(-1, GroupStatus.BLANK, scores)
        }
    }

    private fun meanDisc(image: GrayImage, cx: Double, cy: Double, r: Double): Double {
        var sum = 0.0
        var count = 0
        val step = max(1.0, r / 5)
        var dy = -r
        while (dy <= r) {
            var dx = -r
            while (dx <= r) {
                if (dx * dx + dy * dy <= r * r) {
                    sum += sampleBilinear(image, cx + dx, cy + dy)
                    count++
                }
                dx += step
            }
            dy += step
        }
        return if (count == 0) 255.0 else sum / count
    }

    private fun meanRing(image: GrayImage, cx: Double, cy: Double, rIn: Double, rOut: Double): Double {
        var sum = 0.0
        var count = 0
        val steps = 36
        for (i in 0 until steps) {
            val ang = 2 * Math.PI * i / steps
            for (r in doubleArrayOf(
                rIn, rIn + (rOut - rIn) / 3, rIn + 2 * (rOut - rIn) / 3, rOut,
            )) {
                sum += sampleBilinear(image, cx + r * kotlin.math.cos(ang), cy + r * kotlin.math.sin(ang))
                count++
            }
        }
        return sum / count
    }

    private fun sampleBilinear(image: GrayImage, x: Double, y: Double): Double {
        val x0 = x.toInt().coerceIn(0, image.width - 1)
        val y0 = y.toInt().coerceIn(0, image.height - 1)
        val x1 = min(x0 + 1, image.width - 1)
        val y1 = min(y0 + 1, image.height - 1)
        val fx = (x - x0).coerceIn(0.0, 1.0)
        val fy = (y - y0).coerceIn(0.0, 1.0)
        val top = image.at(x0, y0) * (1 - fx) + image.at(x1, y0) * fx
        val bottom = image.at(x0, y1) * (1 - fx) + image.at(x1, y1) * fx
        return top * (1 - fy) + bottom * fy
    }
}
