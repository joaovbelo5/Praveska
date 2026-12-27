package br.praveska.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject

/**
 * Exportação de PDF com APIs públicas.
 *
 * Imprimir usa o diálogo do sistema (PrintManager + adaptador do WebView),
 * como sempre. Salvar/compartilhar NÃO usa o adaptador de impressão:
 * a versão 0.2.0 tentava escrever o PDF chamando `onLayout`/`onWrite` do
 * adaptador com callbacks criados por uma classe no pacote `android.print`,
 * o que fecha o app no aparelho real (em tempo de execução o pacote é
 * nome + classloader, então o acesso aos construtores package-private dos
 * callbacks é negado com IllegalAccessError). Sem logcat do aparelho, essa
 * é a causa provável; de qualquer forma o caminho foi removido na 0.2.1.
 *
 * A 0.2.1 desenhava as folhas paginadas isolando uma por vez via
 * JavaScript no documento inteiro, sempre no MESMO bitmap reutilizado, e
 * desenhava esse bitmap em cada página do PdfDocument. No aparelho real
 * o PDF saiu com a última folha repetida em todas as páginas: o canvas
 * de página do PdfDocument grava a referência do bitmap e só rasteriza
 * na escrita do arquivo (`writeTo`), então reutilizar e sobrescrever o
 * bitmap faz todas as páginas mostrarem o conteúdo final dele. Além
 * disso, isolar via JS e desenhar após um atraso fixo é corrida contra
 * a rasterização do WebView.
 *
 * Desde a 0.2.2 a geração é determinística e sequencial, folha a folha:
 * o documento paginado é carregado uma vez, cada folha `.page` é
 * extraída e vira um documento HTML separado (mesmo CSS/KaTeX já
 * renderizado); cada documento é carregado sozinho no WebView de
 * exportação, espera `onPageFinished`, fontes/imagens prontas e dois
 * ciclos de `requestAnimationFrame`, espera o estado visual
 * (`postVisualStateCallback`, com tempo limite de segurança) e só então
 * é desenhado num bitmap NOVO de ~300 dpi. O bitmap de cada página é
 * guardado como PNG em memória e só é decodificado (bitmap novo por
 * página, retido até o fim da escrita) na montagem final do
 * PdfDocument — nenhum bitmap é reutilizado entre páginas. Nenhuma
 * folha começa antes de a anterior estar capturada. Nenhum erro de
 * exportação fecha o app: tudo é capturado e devolvido como mensagem
 * em pt-BR, com imprimir como caminho alternativo.
 */
object PdfExport {

    private val mainHandler = Handler(Looper.getMainLooper())

    private const val ALTERNATIVE_HINT =
        "Você ainda pode usar o botão Imprimir e salvar como PDF pelo diálogo do sistema."

    // ------------------------------------------------------------------ imprimir

    fun print(
        context: Context,
        html: String,
        jobName: String,
        pageWidthMm: Double = 210.0,
        pageHeightMm: Double = 297.0,
        onError: (String) -> Unit,
    ) {
        try {
            loadWebView(
                context, html,
                onReady = { webView ->
                    try {
                        val adapter = webView.createPrintDocumentAdapter(jobName)
                        val printManager =
                            context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                        val mediaSize = when {
                            pageWidthMm == 210.0 && pageHeightMm == 297.0 ->
                                PrintAttributes.MediaSize.ISO_A4
                            pageWidthMm == 297.0 && pageHeightMm == 210.0 ->
                                PrintAttributes.MediaSize.ISO_A4.asLandscape()
                            pageWidthMm == 215.9 && pageHeightMm == 279.4 ->
                                PrintAttributes.MediaSize.NA_LETTER
                            pageWidthMm == 279.4 && pageHeightMm == 215.9 ->
                                PrintAttributes.MediaSize.NA_LETTER.asLandscape()
                            else -> PrintAttributes.MediaSize(
                                "praveska_custom", "Praveska",
                                (pageWidthMm * 1000.0 / 25.4).toInt(),
                                (pageHeightMm * 1000.0 / 25.4).toInt(),
                            )
                        }
                        val attributes = PrintAttributes.Builder()
                            .setMediaSize(mediaSize)
                            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                            .build()
                        printManager.print(jobName, adapter, attributes)
                    } catch (t: Throwable) {
                        onError("Não consegui abrir a impressão. ${t.message ?: ""}".trim())
                    }
                },
                onError = { message -> onError(message) },
            )
        } catch (t: Throwable) {
            onError("Não consegui abrir a impressão. ${t.message ?: ""}".trim())
        }
    }

    // ------------------------------------------------------------------ salvar / compartilhar

    /**
     * Gera o arquivo PDF em cache a partir do HTML da pré-visualização
     * (paginado em folhas `.page`). Chama [onDone] uma única vez, na
     * thread principal, com o arquivo ou com a mensagem de erro.
     */
    fun generatePdfFile(
        context: Context,
        previewHtml: String,
        fileName: String,
        onDone: (file: File?, errorMessage: String?) -> Unit,
    ) {
        var finished = false
        fun finish(file: File?, error: String?) {
            if (finished) return
            finished = true
            mainHandler.post { onDone(file, error) }
        }
        try {
            val session = ExportSession(
                context = context.applicationContext,
                activity = findActivity(context),
                html = PdfExportLogic.prepareExportHtml(previewHtml),
                fileName = PdfExportLogic.sanitizePdfFileName(fileName),
                finish = ::finish,
            )
            session.start()
        } catch (t: Throwable) {
            finish(null, "Não consegui gerar o PDF. $ALTERNATIVE_HINT")
        }
    }

    fun sharePdf(
        context: Context,
        previewHtml: String,
        jobName: String,
        fileName: String,
        onDone: (ok: Boolean, errorMessage: String?) -> Unit,
    ) {
        generatePdfFile(context, previewHtml, fileName) { file, error ->
            if (file == null) {
                onDone(false, error ?: "Não consegui gerar o PDF. $ALTERNATIVE_HINT")
                return@generatePdfFile
            }
            try {
                val uri = FileProvider.getUriForFile(
                    context, "br.praveska.fileprovider", file,
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, jobName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Compartilhar PDF"))
                onDone(true, null)
            } catch (t: Throwable) {
                onDone(
                    false,
                    "O PDF foi gerado, mas não consegui abrir o compartilhamento. " +
                        ALTERNATIVE_HINT,
                )
            }
        }
    }

    // ------------------------------------------------------------------ WebView fora da tela

    @SuppressLint("SetJavaScriptEnabled")
    private fun newWebView(context: Context): WebView {
        val webView = WebView(context)
        webView.settings.javaScriptEnabled = true
        webView.settings.allowFileAccess = true
        webView.settings.allowFileAccessFromFileURLs = true
        webView.settings.useWideViewPort = true
        webView.settings.loadWithOverviewMode = false
        webView.settings.builtInZoomControls = false
        // Desenho por software: o desenho manual folha a folha precisa
        // rasterizar fora da tela de forma previsível.
        webView.setLayerType(WebView.LAYER_TYPE_SOFTWARE, null)
        return webView
    }

    private fun loadWebView(
        context: Context,
        html: String,
        onReady: (WebView) -> Unit,
        onError: (String) -> Unit,
    ) {
        val webView = newWebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                pollReady(view, 0, onReady, onError)
            }
        }
        webView.loadDataWithBaseURL(
            "file:///android_asset/katex/", html, "text/html", "utf-8", null,
        )
    }

    private fun pollReady(
        webView: WebView,
        attempt: Int,
        onReady: (WebView) -> Unit,
        onError: (String) -> Unit,
    ) {
        try {
            webView.evaluateJavascript("window.__praveskaReady === true") { result ->
                when {
                    result == "true" -> onReady(webView)
                    attempt > 80 -> onError(
                        "A renderização demorou demais. $ALTERNATIVE_HINT",
                    )
                    else -> mainHandler.postDelayed(
                        { pollReady(webView, attempt + 1, onReady, onError) }, 150,
                    )
                }
            }
        } catch (t: Throwable) {
            onError("Não consegui renderizar a prova. $ALTERNATIVE_HINT")
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }

    /**
     * Sessão de geração, estritamente sequencial:
     *
     * 1. carrega o HTML paginado num WebView fora da tela (anexado à
     *    janela da Activity, invisível e deslocado, para rasterizar de
     *    verdade) e extrai o `<head>` e o HTML de cada folha `.page`;
     * 2. para cada fatia (folha alta vira várias), carrega um documento
     *    só com aquela folha, espera página/fontes/imagens/quadros e o
     *    estado visual, desenha num bitmap novo e guarda o PNG;
     * 3. monta o PdfDocument decodificando um bitmap novo por página,
     *    retidos até `writeTo` terminar (o canvas do PdfDocument grava
     *    a referência do bitmap; reutilizar um só repete a última folha
     *    em todas as páginas — bug da 0.2.1).
     */
    private class ExportSession(
        private val context: Context,
        private val activity: Activity?,
        private val html: String,
        private val fileName: String,
        private val finish: (File?, String?) -> Unit,
    ) {
        private var webView: WebView? = null
        private var parent: ViewGroup? = null
        private var document: PdfDocument? = null
        private var outFile: File? = null
        private val geometry = PdfExportLogic.pageGeometryFromHtml(html)
        private var slices: List<PdfExportLogic.PageSlice> = emptyList()
        private var sheetDocuments: List<String> = emptyList()
        private var sliceIndex = 0

        /** PNG de cada página capturada + altura do bitmap em px. */
        private val capturedPages = mutableListOf<Pair<ByteArray, Int>>()

        /** Bitmaps decodificados na montagem, retidos até a escrita. */
        private val decodedBitmaps = mutableListOf<Bitmap>()

        private var active = true
        private var cleanedUp = false

        /** Fase atual: documento inteiro (extração) ou folha isolada. */
        private var loadingSheet = false

        /** Token do carregamento atual, para ignorar callbacks velhos. */
        private var loadToken = 0L
        private var pageFinishedHandled = false

        fun start() {
            val view = newWebView(activity ?: context)
            webView = view
            // Tamanho da folha configurada a ~300 dpi em pixels físicos.
            val width = geometry.bitmapWidthPx
            val height = geometry.bitmapHeightPx
            attachOffscreen(view, width, height)
            view.webViewClient = object : WebViewClient() {
                override fun onPageFinished(finishedView: WebView, url: String?) {
                    if (!active || pageFinishedHandled) return
                    pageFinishedHandled = true
                    if (loadingSheet) {
                        pollSheetReady(0)
                    } else {
                        pollReady(finishedView, 0, { extractSheets() }, { fail(it) })
                    }
                }
            }
            loadDocument(html)
        }

        private fun loadDocument(documentHtml: String) {
            val view = webView ?: return fail(genericError())
            loadToken++
            pageFinishedHandled = false
            view.loadDataWithBaseURL(
                "file:///android_asset/katex/", documentHtml, "text/html", "utf-8", null,
            )
        }

        private fun attachOffscreen(view: WebView, width: Int, height: Int) {
            try {
                val decor = activity?.window?.decorView as? ViewGroup
                if (decor != null) {
                    view.alpha = 0f
                    view.translationX = -(width + 100).toFloat()
                    decor.addView(view, ViewGroup.LayoutParams(width, height))
                    parent = decor
                }
            } catch (t: Throwable) {
                parent = null
            }
            // Medir/posicionar explicitamente também sem pai: o desenho
            // manual precisa de tamanho definido de qualquer forma.
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(
                    width, android.view.View.MeasureSpec.EXACTLY,
                ),
                android.view.View.MeasureSpec.makeMeasureSpec(
                    height, android.view.View.MeasureSpec.EXACTLY,
                ),
            )
            view.layout(0, 0, width, height)
        }

        // ------------------------------------------------ extração das folhas

        private fun extractSheets() {
            if (!active) return
            val view = webView ?: return fail(genericError())
            val js = """
                (function () {
                  var pages = [];
                  document.querySelectorAll('.page').forEach(function (p) {
                    var r = p.getBoundingClientRect();
                    pages.push({
                      rect: [r.left + window.scrollX, r.top + window.scrollY,
                             r.width, r.height],
                      html: p.outerHTML
                    });
                  });
                  if (pages.length === 0) {
                    var doc = document.getElementById('doc');
                    pages.push({
                      rect: [0, 0, document.documentElement.scrollWidth,
                             document.documentElement.scrollHeight],
                      html: '<div class="page tall">' +
                        (doc ? doc.innerHTML : document.body.innerHTML) + '</div>'
                    });
                  }
                  return JSON.stringify({
                    head: document.head.innerHTML,
                    pages: pages
                  });
                })()
            """.trimIndent()
            try {
                view.evaluateJavascript(js) { result ->
                    if (!active) return@evaluateJavascript
                    try {
                        val json = JSONObject(decodeJsString(result))
                        val head = json.getString("head")
                        val pagesJson = json.getJSONArray("pages")
                        val rects = mutableListOf<PdfExportLogic.CssRect>()
                        val sheetHtmls = mutableListOf<String>()
                        for (i in 0 until pagesJson.length()) {
                            val page = pagesJson.getJSONObject(i)
                            val a = page.getJSONArray("rect")
                            rects.add(
                                PdfExportLogic.CssRect(
                                    left = a.getDouble(0),
                                    top = a.getDouble(1),
                                    width = a.getDouble(2),
                                    height = a.getDouble(3),
                                ),
                            )
                            sheetHtmls.add(page.getString("html"))
                        }
                        if (rects.isEmpty() || rects.any { it.width <= 0 || it.height <= 0 }) {
                            return@evaluateJavascript fail(genericError())
                        }
                        slices = PdfExportLogic.slicesForPages(rects, geometry.widthMm, geometry.heightMm)
                        if (slices.isEmpty()) return@evaluateJavascript fail(genericError())
                        sheetDocuments = PdfExportLogic.singleSheetDocuments(
                            head, sheetHtmls, slices, geometry.cssWidthPx,
                        )
                        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                        outFile = File(dir, fileName)
                        sliceIndex = 0
                        captureNextSlice()
                    } catch (t: Throwable) {
                        fail(genericError())
                    }
                }
            } catch (t: Throwable) {
                fail(genericError())
            }
        }

        // ------------------------------------------------ captura folha a folha

        private fun captureNextSlice() {
            if (!active) return
            if (sliceIndex >= slices.size) {
                assembleDocument()
                return
            }
            loadingSheet = true
            try {
                loadDocument(sheetDocuments[sliceIndex])
            } catch (t: Throwable) {
                fail(genericError())
            }
        }

        /**
         * Espera o documento da folha sinalizar pronto: imagens e fontes
         * carregadas e dois ciclos de requestAnimationFrame (o próprio
         * script tem tempos limite internos, para nunca travar).
         */
        private fun pollSheetReady(attempt: Int) {
            if (!active) return
            val view = webView ?: return fail(genericError())
            val token = loadToken
            try {
                view.evaluateJavascript("window.__praveskaSheetReady === true") { result ->
                    if (!active || token != loadToken) return@evaluateJavascript
                    when {
                        result == "true" -> measureSheet()
                        attempt > 100 -> fail(genericError())
                        else -> mainHandler.postDelayed(
                            { pollSheetReady(attempt + 1) }, 100,
                        )
                    }
                }
            } catch (t: Throwable) {
                fail(genericError())
            }
        }

        private fun measureSheet() {
            if (!active) return
            val view = webView ?: return fail(genericError())
            val token = loadToken
            val js = """
                (function () {
                  var p = document.querySelector('.page');
                  if (!p) return JSON.stringify({ innerWidth: window.innerWidth,
                    rect: [0, 0, document.documentElement.scrollWidth,
                           document.documentElement.scrollHeight] });
                  var r = p.getBoundingClientRect();
                  return JSON.stringify({ innerWidth: window.innerWidth,
                    rect: [r.left + window.scrollX, r.top + window.scrollY,
                           r.width, r.height] });
                })()
            """.trimIndent()
            try {
                view.evaluateJavascript(js) { result ->
                    if (!active || token != loadToken) return@evaluateJavascript
                    try {
                        val json = JSONObject(decodeJsString(result))
                        val innerWidth = json.optDouble("innerWidth", geometry.cssWidthPx.toDouble())
                        val a = json.getJSONArray("rect")
                        val rect = PdfExportLogic.CssRect(
                            left = a.getDouble(0),
                            top = a.getDouble(1),
                            width = a.getDouble(2),
                            height = a.getDouble(3),
                        )
                        if (rect.width <= 0 || innerWidth <= 0) {
                            fail(genericError())
                            return@evaluateJavascript
                        }
                        awaitVisualState { captureSlice(rect, innerWidth) }
                    } catch (t: Throwable) {
                        fail(genericError())
                    }
                }
            } catch (t: Throwable) {
                fail(genericError())
            }
        }

        /**
         * Só desenha depois que o WebView confirmar o estado visual da
         * folha atual. Se a confirmação não vier (WebView fora da tela
         * pode não produzir quadros em algum aparelho), o tempo limite
         * libera o desenho — a essa altura o documento contém só esta
         * folha, com fontes/imagens prontas e quadros já pedidos.
         */
        private fun awaitVisualState(onReady: () -> Unit) {
            val view = webView ?: return fail(genericError())
            var proceeded = false
            fun proceed() {
                if (proceeded || !active) return
                proceeded = true
                try {
                    onReady()
                } catch (t: Throwable) {
                    fail(genericError())
                }
            }
            try {
                view.invalidate()
                view.postVisualStateCallback(
                    loadToken,
                    object : WebView.VisualStateCallback() {
                        override fun onComplete(requestId: Long) {
                            mainHandler.post { proceed() }
                        }
                    },
                )
            } catch (t: Throwable) {
                proceed()
                return
            }
            mainHandler.postDelayed({ proceed() }, 900)
        }

        private fun captureSlice(rect: PdfExportLogic.CssRect, innerWidthCss: Double) {
            if (!active) return
            val view = webView ?: return fail(genericError())
            val slice = slices[sliceIndex]
            val (_, bitmapHeight) = PdfExportLogic.bitmapSizeForSlice(
                rect.width, slice.heightCss, geometry,
            )
            // Bitmap NOVO para esta página: nunca reutilizar entre
            // páginas (ver o histórico no topo do arquivo).
            val bitmap = Bitmap.createBitmap(
                geometry.bitmapWidthPx,
                geometry.bitmapHeightPx,
                Bitmap.Config.ARGB_8888,
            )
            try {
                val bitmapCanvas = Canvas(bitmap)
                bitmapCanvas.drawColor(Color.WHITE)
                // Pixels físicos por pixel CSS no WebView atual.
                val physPerCss = view.width / innerWidthCss
                val scale =
                    geometry.bitmapWidthPx / (rect.width * physPerCss)
                bitmapCanvas.save()
                bitmapCanvas.clipRect(
                    0, 0, geometry.bitmapWidthPx, bitmapHeight,
                )
                bitmapCanvas.scale(scale.toFloat(), scale.toFloat())
                bitmapCanvas.translate(
                    (-rect.left * physPerCss).toFloat(),
                    (-rect.top * physPerCss).toFloat(),
                )
                view.draw(bitmapCanvas)
                bitmapCanvas.restore()

                // Guarda como PNG: a montagem final decodifica um bitmap
                // novo por página, sem manter todas as folhas em bitmap
                // durante a captura.
                val bytes = ByteArrayOutputStream().use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IllegalStateException("Falha ao guardar a folha")
                    }
                    out.toByteArray()
                }
                capturedPages.add(bytes to bitmapHeight)
            } finally {
                bitmap.recycle()
            }
            sliceIndex++
            captureNextSlice()
        }

        // ------------------------------------------------ montagem final

        private fun assembleDocument() {
            if (!active) return
            try {
                val file = outFile ?: throw IllegalStateException("Destino ausente")
                if (capturedPages.isEmpty()) throw IllegalStateException("Sem páginas")
                val doc = PdfDocument()
                document = doc
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                capturedPages.forEachIndexed { index, (pngBytes, bitmapHeight) ->
                    // Bitmap novo por página, retido em decodedBitmaps
                    // até writeTo terminar: o canvas do PdfDocument grava
                    // a referência e rasteriza só na escrita.
                    val options = BitmapFactory.Options().apply {
                        // 565 corta a memória da montagem pela metade;
                        // a captura foi em ARGB a ~300 dpi.
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bitmap = BitmapFactory.decodeByteArray(
                        pngBytes, 0, pngBytes.size, options,
                    ) ?: throw IllegalStateException("Falha ao montar a página")
                    decodedBitmaps.add(bitmap)
                    val pageInfo = PdfDocument.PageInfo.Builder(
                        geometry.widthPt,
                        geometry.heightPt,
                        index + 1,
                    ).create()
                    val page = doc.startPage(pageInfo)
                    try {
                        page.canvas.drawColor(Color.WHITE)
                        page.canvas.drawBitmap(
                            bitmap,
                            Rect(
                                0, 0,
                                geometry.bitmapWidthPx, bitmapHeight,
                            ),
                            RectF(
                                0f, 0f,
                                geometry.widthPt.toFloat(),
                                PdfExportLogic.destHeightPt(bitmapHeight, geometry),
                            ),
                            paint,
                        )
                    } finally {
                        doc.finishPage(page)
                    }
                }
                FileOutputStream(file).use { out -> doc.writeTo(out) }
                if (file.length() <= 0L) throw IllegalStateException("PDF vazio")
                active = false
                cleanup()
                finish(file, null)
            } catch (t: Throwable) {
                fail(genericError())
            }
        }

        private fun genericError(): String =
            "Não consegui gerar o PDF. $ALTERNATIVE_HINT"

        private fun fail(message: String) {
            if (!active && cleanedUp) return
            active = false
            try {
                outFile?.takeIf { it.exists() && it.length() == 0L }?.delete()
            } catch (t: Throwable) {
                // limpeza apenas
            }
            cleanup()
            finish(null, message)
        }

        private fun cleanup() {
            if (cleanedUp) return
            cleanedUp = true
            try {
                document?.close()
            } catch (t: Throwable) {
                // já fechado
            }
            document = null
            decodedBitmaps.forEach { bitmap ->
                try {
                    bitmap.recycle()
                } catch (t: Throwable) {
                    // já reciclado
                }
            }
            decodedBitmaps.clear()
            capturedPages.clear()
            val view = webView
            webView = null
            if (view != null) {
                try {
                    parent?.removeView(view)
                } catch (t: Throwable) {
                    // já removido
                }
                try {
                    view.stopLoading()
                    view.destroy()
                } catch (t: Throwable) {
                    // já destruído
                }
            }
            parent = null
        }

        /** evaluateJavascript devolve a string JSON entre aspas e escapada. */
        private fun decodeJsString(result: String?): String {
            if (result.isNullOrBlank() || result == "null") {
                throw IllegalStateException("Sem resposta do WebView")
            }
            return JSONObject("{\"v\":$result}").getString("v")
        }
    }
}
