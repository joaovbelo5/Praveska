package br.praveska.ui

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Lógica pura (sem Android) da exportação de PDF, testável na JVM:
 * fatiamento das folhas paginadas, tamanho do bitmap de cada fatia,
 * nome de arquivo seguro e preparo do HTML de exportação.
 */
object PdfExportLogic {

    /** A4 em pontos PDF (1/72"). */
    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842

    /** Largura alvo do bitmap de cada folha: 210 mm a ~300 dpi. */
    const val TARGET_BITMAP_WIDTH_PX = 2480

    /** Altura alvo de uma folha A4 inteira a ~300 dpi. */
    const val TARGET_BITMAP_HEIGHT_PX = 3508

    /** Retângulo de uma folha `.page` em pixels CSS, medido no WebView. */
    data class CssRect(
        val left: Double,
        val top: Double,
        val width: Double,
        val height: Double,
    )

    /**
     * Uma fatia de folha que vira uma página do PDF. Folhas normais têm
     * uma fatia só; folha "tall" (bloco mais alto que o A4) é fatiada em
     * pedaços com a proporção do A4.
     */
    data class PageSlice(
        val pageIndex: Int,
        /** Deslocamento vertical da fatia dentro da folha, em px CSS. */
        val topCss: Double,
        /** Altura da fatia em px CSS (a última pode ser menor). */
        val heightCss: Double,
    )

    /** Altura em px CSS de uma fatia com proporção A4 para [widthCss]. */
    fun a4SliceHeightCss(widthCss: Double): Double = widthCss * 297.0 / 210.0

    /** Altura de fatia para uma página de [pageWidthMm] x [pageHeightMm]. */
    fun sliceHeightCss(
        widthCss: Double,
        pageWidthMm: Double = 210.0,
        pageHeightMm: Double = 297.0,
    ): Double = widthCss * pageHeightMm / pageWidthMm

    fun slicesForPage(
        pageIndex: Int,
        rect: CssRect,
        pageWidthMm: Double = 210.0,
        pageHeightMm: Double = 297.0,
    ): List<PageSlice> {
        require(rect.width > 0) { "folha sem largura" }
        require(rect.height > 0) { "folha sem altura" }
        val sliceHeight = sliceHeightCss(rect.width, pageWidthMm, pageHeightMm)
        // Tolerância de 1px CSS para folha exatamente A4 não gerar fatia extra.
        val count = ceil((rect.height - 1.0) / sliceHeight).toInt().coerceAtLeast(1)
        return (0 until count).map { i ->
            val top = i * sliceHeight
            PageSlice(
                pageIndex = pageIndex,
                topCss = top,
                heightCss = minOf(sliceHeight, rect.height - top),
            )
        }
    }

    fun slicesForPages(
        rects: List<CssRect>,
        pageWidthMm: Double = 210.0,
        pageHeightMm: Double = 297.0,
    ): List<PageSlice> = rects.flatMapIndexed { index, rect ->
        slicesForPage(index, rect, pageWidthMm, pageHeightMm)
    }

    // ------------------------------------------------ geometria da página (Fase 2)

    /** Geometria física da folha configurada no modelo. */
    data class PageGeometry(val widthMm: Double = 210.0, val heightMm: Double = 297.0) {
        /** Largura do bitmap a ~300 dpi. */
        val bitmapWidthPx: Int get() = (widthMm * 300.0 / 25.4).roundToInt()
        val bitmapHeightPx: Int get() = (heightMm * 300.0 / 25.4).roundToInt()
        /** Tamanho da página do PDF em pontos (1/72"). */
        val widthPt: Int get() = (widthMm * 72.0 / 25.4).roundToInt()
        val heightPt: Int get() = (heightMm * 72.0 / 25.4).roundToInt()
        /** Largura da folha em px CSS (96 dpi). */
        val cssWidthPx: Int get() = (widthMm * 96.0 / 25.4).roundToInt()
    }

    /**
     * Lê a geometria dos atributos data-page-*-mm que o gerador de HTML
     * coloca no body; sem eles, assume A4 (comportamento da Fase 1).
     */
    fun pageGeometryFromHtml(html: String): PageGeometry {
        fun attr(name: String, fallback: Double): Double =
            Regex(name + "=\"([0-9.]+)\"").find(html)
                ?.groupValues?.get(1)?.toDoubleOrNull() ?: fallback
        return PageGeometry(
            widthMm = attr("data-page-width-mm", 210.0),
            heightMm = attr("data-page-height-mm", 297.0),
        )
    }

    fun bitmapSizeForSlice(
        rectWidthCss: Double,
        sliceHeightCss: Double,
        geometry: PageGeometry,
    ): Pair<Int, Int> {
        require(rectWidthCss > 0) { "folha sem largura" }
        val fullSlice = sliceHeightCss(rectWidthCss, geometry.widthMm, geometry.heightMm)
        val height = (geometry.bitmapHeightPx * sliceHeightCss / fullSlice)
            .roundToInt()
            .coerceIn(1, geometry.bitmapHeightPx)
        return geometry.bitmapWidthPx to height
    }

    fun destHeightPt(bitmapHeightPx: Int, geometry: PageGeometry): Float =
        geometry.heightPt * bitmapHeightPx.toFloat() / geometry.bitmapHeightPx

    /**
     * Tamanho do bitmap de uma fatia: largura alvo fixa (~300 dpi) e
     * altura proporcional, nunca acima da folha A4 inteira.
     */
    fun bitmapSizeForSlice(rectWidthCss: Double, sliceHeightCss: Double): Pair<Int, Int> {
        require(rectWidthCss > 0) { "folha sem largura" }
        // Proporção em relação à fatia A4 inteira, para ela dar exatamente
        // TARGET_BITMAP_HEIGHT_PX (a conta direta em px CSS arredonda 1px).
        val height = (TARGET_BITMAP_HEIGHT_PX * sliceHeightCss /
            a4SliceHeightCss(rectWidthCss))
            .roundToInt()
            .coerceIn(1, TARGET_BITMAP_HEIGHT_PX)
        return TARGET_BITMAP_WIDTH_PX to height
    }

    /** Altura de destino no PDF (pontos) para um bitmap de [bitmapHeightPx]. */
    fun destHeightPt(bitmapHeightPx: Int): Float =
        A4_HEIGHT_PT * bitmapHeightPx.toFloat() / TARGET_BITMAP_HEIGHT_PX

    /**
     * Nome de arquivo seguro para o PDF: sem separadores de caminho nem
     * caracteres de controle, com extensão .pdf garantida.
     */
    fun sanitizePdfFileName(name: String): String {
        val cleaned = name
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .trim()
        val base = cleaned.removeSuffix(".pdf").removeSuffix(".PDF").trim()
        val safe = base.ifBlank { "Praveska" }.take(110).trim()
        return "$safe.pdf"
    }

    /**
     * Prepara o HTML da pré-visualização (já paginado em folhas `.page`)
     * para desenho fora da tela: viewport fixa na largura do A4 em px CSS
     * (210 mm ≈ 794 px), sem fundo cinza, sombra nem espaçamento entre
     * folhas, para cada folha encostar na origem.
     */
    fun prepareExportHtml(html: String): String {
        val geometry = pageGeometryFromHtml(html)
        val withViewport = html.replace(
            "width=device-width, initial-scale=1",
            "width=${geometry.cssWidthPx}, initial-scale=1",
        )
        val overrides = "<style>" +
            "body.preview{background:#fff !important;}" +
            "body.preview #doc{padding:0 !important;}" +
            ".page{margin:0 !important;box-shadow:none !important;}" +
            "</style>"
        return if (withViewport.contains("</head>")) {
            withViewport.replaceFirst("</head>", "$overrides</head>")
        } else {
            overrides + withViewport
        }
    }

    /**
     * Documento HTML com UMA folha só, para captura determinística na
     * exportação: reaproveita o `<head>` do documento paginado (CSS da
     * prova + KaTeX) e o HTML da folha já paginada e com as equações já
     * renderizadas, deslocada para cima quando é uma fatia de folha alta
     * ([sliceTopCss] > 0). O script no fim sinaliza
     * `window.__praveskaSheetReady` quando imagens e fontes estiverem
     * prontas e dois ciclos de requestAnimationFrame tiverem passado —
     * com tempos limite internos para nunca travar num WebView fora da
     * tela que não produza quadros.
     */
    fun singleSheetHtml(
        headInnerHtml: String,
        sheetOuterHtml: String,
        sliceTopCss: Double,
        cssWidthPx: Int = 794,
    ): String {
        val top = String.format(Locale.US, "%.2f", sliceTopCss)
        return "<!DOCTYPE html><html lang=\"pt-BR\"><head>" +
            headInnerHtml +
            "<meta name=\"viewport\" content=\"width=$cssWidthPx, initial-scale=1\">" +
            "<style>" +
            "body.preview{background:#fff !important;}" +
            "body.preview #doc{padding:0 !important;}" +
            ".page{margin:0 !important;box-shadow:none !important;" +
            "transform:translateY(-${top}px);}" +
            "</style></head>" +
            "<body class=\"preview\"><div id=\"doc\">" +
            sheetOuterHtml +
            "</div>" +
            "<script>(function(){" +
            "window.__praveskaSheetReady=false;" +
            "var done=false;" +
            "function finish(){if(done)return;done=true;" +
            "requestAnimationFrame(function(){" +
            "requestAnimationFrame(function(){" +
            "window.__praveskaSheetReady=true;});});" +
            "setTimeout(function(){" +
            "window.__praveskaSheetReady=true;},700);}" +
            "function imagesReady(){var imgs=document.images;" +
            "for(var i=0;i<imgs.length;i++){" +
            "if(!imgs[i].complete)return false;}return true;}" +
            "function wait(){" +
            "if(imagesReady()){" +
            "if(document.fonts&&document.fonts.ready){" +
            "document.fonts.ready.then(finish,finish);" +
            "}else{finish();}" +
            "}else{setTimeout(wait,100);}}" +
            "wait();" +
            "setTimeout(finish,5000);" +
            "})();</script>" +
            "</body></html>"
    }

    /**
     * Um documento por fatia, na ordem das fatias: cada documento contém
     * somente a folha da sua fatia (folha alta gera um documento por
     * fatia, deslocado), para a captura sequencial nunca desenhar a
     * folha errada.
     */
    fun singleSheetDocuments(
        headInnerHtml: String,
        sheetOuterHtmls: List<String>,
        slices: List<PageSlice>,
        cssWidthPx: Int = 794,
    ): List<String> = slices.map { slice ->
        require(slice.pageIndex in sheetOuterHtmls.indices) {
            "fatia sem folha correspondente"
        }
        singleSheetHtml(
            headInnerHtml, sheetOuterHtmls[slice.pageIndex], slice.topCss, cssWidthPx,
        )
    }
}
