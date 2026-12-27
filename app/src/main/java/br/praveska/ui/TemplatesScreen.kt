package br.praveska.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import br.praveska.data.ImportedFont
import br.praveska.data.Repository
import br.praveska.html.HtmlGenerator
import br.praveska.model.Assessment
import br.praveska.model.ExamTemplate
import br.praveska.model.Transfer
import br.praveska.model.VersionGenerator
import br.praveska.model.sampleAssessment

/**
 * Tela de Modelos: prontos e do usuário. Criar, duplicar (inclusive um
 * pronto), renomear, excluir, editar todos os parâmetros com prévia na
 * avaliação de exemplo, aplicar a uma avaliação e exportar/importar por
 * arquivo (.praveska-modelo, com a fonte importada embutida se usada).
 */
@Composable
fun TemplatesScreen(
    templates: List<ExamTemplate>,
    assessments: List<Assessment>,
    repository: Repository,
    fonts: List<ImportedFont>,
    onFontsChanged: () -> Unit,
    onSave: (ExamTemplate) -> Unit,
    onDelete: (ExamTemplate) -> Unit,
    onApplyToAssessment: (ExamTemplate, Assessment) -> Unit,
    onImported: (ExamTemplate) -> Unit,
) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<ExamTemplate?>(null) }
    var deleting by remember { mutableStateOf<ExamTemplate?>(null) }
    var applying by remember { mutableStateOf<ExamTemplate?>(null) }
    var renaming by remember { mutableStateOf<ExamTemplate?>(null) }
    var pendingSaveBytes by remember { mutableStateOf<ByteArray?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val bytes = pendingSaveBytes
        pendingSaveBytes = null
        if (uri != null && bytes != null) {
            Thread {
                val ok = try {
                    context.contentResolver.openOutputStream(uri, "wt")?.use {
                        it.write(bytes)
                    } != null
                } catch (t: Throwable) {
                    false
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(
                        context,
                        if (ok) "Modelo exportado." else "Não consegui salvar o modelo.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }.start()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            Thread {
                val result = try {
                    val bytes = context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes() }
                        ?: throw Transfer.TransferException(
                            "Não consegui ler esse arquivo.",
                        )
                    repository.importTemplateBytes(bytes)
                } catch (e: Transfer.TransferException) {
                    e
                } catch (t: Throwable) {
                    Transfer.TransferException(
                        "Não consegui importar esse arquivo. " +
                            "Confira se é um modelo .${Transfer.EXT_TEMPLATE} do Praveska.",
                    )
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    when (result) {
                        is ExamTemplate -> {
                            onImported(result)
                            Toast.makeText(
                                context,
                                "Modelo \"${result.name}\" importado.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        is Transfer.TransferException -> Toast.makeText(
                            context, result.message, Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }.start()
        }
    }

    val current = editing
    if (current != null) {
        TemplateEditor(
            template = current,
            repository = repository,
            fonts = fonts,
            onFontsChanged = onFontsChanged,
            onChange = { updated ->
                val stamped = updated.copy(updatedAt = System.currentTimeMillis())
                editing = stamped
                onSave(stamped)
            },
            onBack = { editing = null },
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Modelos",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            HelpButton("modelos")
        }
        Text(
            "Um modelo guarda todo o visual da prova: página, capa, fontes, " +
                "cores, cabeçalho e rodapé. Aplicar copia os parâmetros para a " +
                "avaliação; os modelos prontos são só ponto de partida — " +
                "duplique e ajuste do seu jeito. Compartilhe por arquivo, " +
                "sem conta e sem servidor.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = {
                val fresh = ExamTemplate(name = "Novo modelo")
                onSave(fresh)
                editing = fresh
            }) { Text("+ Novo modelo") }
            OutlinedButton(onClick = {
                try {
                    importLauncher.launch(arrayOf("*/*"))
                } catch (t: Throwable) {
                    Toast.makeText(
                        context, "Não consegui abrir o seletor de arquivos.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }) { Text("Importar modelo") }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(templates, key = { it.id }) { template ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            template.name + if (template.builtin) " (pronto)" else "",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (template.description.isNotBlank()) {
                            Text(
                                template.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (!template.builtin) {
                                TextButton(onClick = { renaming = template }) {
                                    Text("Renomear")
                                }
                                TextButton(onClick = { deleting = template }) {
                                    Text("Excluir")
                                }
                                OutlinedButton(onClick = { editing = template }) {
                                    Text("Editar")
                                }
                            }
                            TextButton(onClick = {
                                val copy = template.duplicated()
                                onSave(copy)
                                Toast.makeText(
                                    context,
                                    "Modelo duplicado: \"${copy.name}\".",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }) { Text("Duplicar") }
                            TextButton(onClick = {
                                Thread {
                                    val bytes = repository.exportTemplateBytes(template)
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        shareBytesFile(
                                            context, bytes,
                                            exportFileName(
                                                template.name, Transfer.EXT_TEMPLATE,
                                            ),
                                            chooserTitle = "Compartilhar modelo",
                                        )
                                    }
                                }.start()
                            }) { Text("Compartilhar") }
                            TextButton(onClick = {
                                Thread {
                                    val bytes = repository.exportTemplateBytes(template)
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        pendingSaveBytes = bytes
                                        try {
                                            saveLauncher.launch(
                                                exportFileName(
                                                    template.name, Transfer.EXT_TEMPLATE,
                                                ),
                                            )
                                        } catch (t: Throwable) {
                                            pendingSaveBytes = null
                                            Toast.makeText(
                                                context,
                                                "Não consegui abrir o seletor de destino.",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                }.start()
                            }) { Text("Exportar") }
                            Button(onClick = { applying = template }) {
                                Text("Aplicar…")
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { template ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Excluir modelo?") },
            text = {
                Text(
                    "\"${template.name}\" será excluído. Avaliações que já " +
                        "usam os parâmetros dele não mudam.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    onDelete(template)
                    deleting = null
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Cancelar") }
            },
        )
    }

    renaming?.let { template ->
        var name by remember(template.id) { mutableStateOf(template.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Renomear modelo") },
            text = { LabeledField("Nome do modelo", name, { name = it }) },
            confirmButton = {
                Button(onClick = {
                    onSave(
                        template.copy(
                            name = name.ifBlank { template.name },
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                    renaming = null
                }) { Text("Salvar") }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text("Cancelar") }
            },
        )
    }

    applying?.let { template ->
        AlertDialog(
            onDismissRequest = { applying = null },
            title = { Text("Aplicar \"${template.name}\" a…") },
            text = {
                Column {
                    if (assessments.isEmpty()) {
                        Text("Nenhuma avaliação ainda. Crie uma na tela de Avaliações.")
                    }
                    assessments.forEach { assessment ->
                        TextButton(
                            onClick = {
                                onApplyToAssessment(template, assessment)
                                applying = null
                                Toast.makeText(
                                    context,
                                    "Modelo aplicado a \"${assessment.title}\".",
                                    Toast.LENGTH_LONG,
                                ).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                assessment.title,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { applying = null }) { Text("Cancelar") }
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TemplateEditor(
    template: ExamTemplate,
    repository: Repository,
    fonts: List<ImportedFont>,
    onFontsChanged: () -> Unit,
    onChange: (ExamTemplate) -> Unit,
    onBack: () -> Unit,
) {
    var showPreview by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("← Modelos") }
            Text(
                template.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { showPreview = !showPreview }) {
                Text(if (showPreview) "Editar" else "Pré-visualizar")
            }
        }
        if (showPreview) {
            val previewHtml = remember(template.style) {
                val sample = sampleAssessment().copy(style = template.style)
                HtmlGenerator(
                    imageResolver = { id -> repository.imageUrl(id) },
                    fontUrlResolver = { key, file ->
                        if (key.startsWith("custom:")) {
                            repository.fontUrl(key.removePrefix("custom:"))
                        } else {
                            "../fonts/$file"
                        }
                    },
                ).render(
                    sample,
                    VersionGenerator.generate(sample, "A"),
                    teacher = false,
                    preview = true,
                )
            }
            Box(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.allowFileAccess = true
                            settings.allowFileAccessFromFileURLs = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                        }
                    },
                    update = { webView ->
                        if (webView.tag != previewHtml) {
                            webView.tag = previewHtml
                            webView.loadDataWithBaseURL(
                                "file:///android_asset/katex/", previewHtml,
                                "text/html", "utf-8", null,
                            )
                        }
                    },
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                LabeledField(
                    label = "Nome do modelo",
                    value = template.name,
                    onChange = { onChange(template.copy(name = it)) },
                )
                LabeledField(
                    label = "Descrição",
                    value = template.description,
                    onChange = { onChange(template.copy(description = it)) },
                    singleLine = false,
                )
                StyleEditor(
                    style = template.style,
                    onChange = { onChange(template.copy(style = it)) },
                    repository = repository,
                    fonts = fonts,
                    onFontsChanged = onFontsChanged,
                )
            }
        }
    }
}
