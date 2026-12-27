package br.praveska.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Compartilha bytes como arquivo pelo seletor do sistema (FileProvider). */
fun shareBytesFile(
    context: Context,
    bytes: ByteArray,
    fileName: String,
    mimeType: String = "application/octet-stream",
    chooserTitle: String = "Compartilhar arquivo",
): Boolean {
    return try {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "br.praveska.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
        true
    } catch (t: Throwable) {
        false
    }
}

/** Nome de arquivo seguro para exportação, com a extensão pedida. */
fun exportFileName(base: String, extension: String): String {
    val cleaned = base.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
        .replace(Regex("\\s+"), " ").trim().ifBlank { "Praveska" }.take(90).trim()
    return "$cleaned.$extension"
}
