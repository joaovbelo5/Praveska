package br.praveska.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import br.praveska.html.HtmlGenerator

/** HTML mínimo para pré-visualizar uma equação com o KaTeX embutido. */
fun katexPreviewHtml(latex: String, display: Boolean): String = """
    <!DOCTYPE html><html><head><meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="stylesheet" href="katex.min.css">
    <style>body{margin:6px;font-size:18px;text-align:center;background:#fff}
    .katex-display{margin:4px 0}</style></head><body>
    <div id="eq"></div>
    <script src="katex.min.js"></script>
    <script>
      try {
        katex.render(${jsString(latex)}, document.getElementById('eq'),
          {displayMode: $display, throwOnError: false});
      } catch (e) {
        document.getElementById('eq').textContent = ${jsString(latex)};
      }
    </script></body></html>
""".trimIndent()

fun jsString(s: String): String =
    "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\n", "\\n").replace("\r", "") + "\""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KatexPreview(latex: String, display: Boolean, modifier: Modifier = Modifier) {
    val html = remember(latex, display) { katexPreviewHtml(latex, display) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                settings.allowFileAccessFromFileURLs = true
                setBackgroundColor(android.graphics.Color.WHITE)
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL(
                "file:///android_asset/katex/", html, "text/html", "utf-8", null,
            )
        },
    )
}

/** Escapa texto para exibição simples (reexporta o do gerador de HTML). */
fun escHtml(s: String): String = HtmlGenerator.esc(s)
