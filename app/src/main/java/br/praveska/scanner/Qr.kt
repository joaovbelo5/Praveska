package br.praveska.scanner

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * QR do cartão-resposta (ZXing puro, sem Android): geração da matriz de
 * módulos para o desenho e leitura a partir da foto em tons de cinza.
 *
 * O payload é curto (identificação da avaliação/versão/parte/aluno, sem
 * gabarito — ver [CardLayoutEngine.payload]), então o nível de correção
 * de erros L basta e mantém os módulos grandes no tamanho impresso do
 * cartão: com os dois UUIDs (avaliação e aluno) são ~37 módulos por lado.
 */
object Qr {

    /**
     * Matriz de módulos do QR de [payload], sem quiet zone (quem desenha
     * reserva a margem branca ao redor). `true` = módulo preto.
     * Indexação: `matrix[y][x]`.
     */
    fun matrix(payload: String): Array<BooleanArray> {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN to 0,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val bits = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
        return Array(bits.height) { y ->
            BooleanArray(bits.width) { x -> bits.get(x, y) }
        }
    }

    /**
     * Todos os QR legíveis na imagem: texto e centro aproximado (x, y) em
     * pixels da imagem, ou `null` se o leitor não devolver pontos.
     * Nunca lança exceção: qualquer falha vira lista vazia (a correção
     * então cai para a identificação manual por versão/código).
     */
    fun decode(image: GrayImage): List<Pair<String, DoubleArray?>> {
        return try {
            val found = mutableListOf<Pair<String, DoubleArray?>>()
            val hints = mapOf(
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.CHARACTER_SET to "UTF-8",
            )
            val source = GrayLuminanceSource(image)
            // 1) Leitor múltiplo (folha com 2 cartões = 2 QRs) sobre o
            //    binarizador híbrido, o melhor para foto com sombra.
            try {
                val bitmap = BinaryBitmap(HybridBinarizer(source))
                for (result in QRCodeMultiReader().decodeMultiple(bitmap, hints)) {
                    add(found, result.text, centerOf(result.resultPoints))
                }
            } catch (e: Exception) {
                // segue para as tentativas seguintes
            }
            // 2) Leitor simples com histograma global (iluminação uniforme
            //    ou tela de celular) e, por último, invertido.
            if (found.isEmpty()) {
                val attempts = listOf(
                    BinaryBitmap(GlobalHistogramBinarizer(source)),
                    BinaryBitmap(HybridBinarizer(source.invert())),
                )
                for (bitmap in attempts) {
                    try {
                        val result = QRCodeReader().decode(bitmap, hints)
                        add(found, result.text, centerOf(result.resultPoints))
                        break
                    } catch (e: Exception) {
                        // tenta a próxima
                    }
                }
            }
            // 3) Imagem limpa (renderização/print screen): modo puro.
            if (found.isEmpty()) {
                try {
                    val pureHints = hints + (DecodeHintType.PURE_BARCODE to true)
                    val result = QRCodeReader().decode(
                        BinaryBitmap(HybridBinarizer(source)), pureHints,
                    )
                    add(found, result.text, centerOf(result.resultPoints))
                } catch (e: Exception) {
                    // sem QR legível: lista vazia
                }
            }
            found
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun add(
        found: MutableList<Pair<String, DoubleArray?>>,
        text: String?,
        center: DoubleArray?,
    ) {
        if (text.isNullOrEmpty()) return
        val duplicate = found.any { (t, c) ->
            t == text && (c == null || center == null ||
                kotlin.math.hypot(c[0] - center[0], c[1] - center[1]) < 24.0)
        }
        if (!duplicate) found += text to center
    }

    /** Centro aproximado: média dos pontos de referência do leitor. */
    private fun centerOf(points: Array<com.google.zxing.ResultPoint>?): DoubleArray? {
        if (points.isNullOrEmpty()) return null
        return doubleArrayOf(
            points.map { it.x.toDouble() }.average(),
            points.map { it.y.toDouble() }.average(),
        )
    }

    /** [GrayImage] como fonte de luminância do ZXing (0=preto, 255=branco). */
    private class GrayLuminanceSource(private val image: GrayImage) :
        LuminanceSource(image.width, image.height) {

        override fun getRow(y: Int, row: ByteArray?): ByteArray {
            val out = if (row != null && row.size >= width) row else ByteArray(width)
            val base = y * width
            for (x in 0 until width) out[x] = image.px[base + x].toByte()
            return out
        }

        override fun getMatrix(): ByteArray {
            val out = ByteArray(width * height)
            for (i in out.indices) out[i] = image.px[i].toByte()
            return out
        }
    }
}
