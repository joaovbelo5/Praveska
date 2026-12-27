package br.praveska.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import br.praveska.data.ImportedFont
import br.praveska.data.Repository
import br.praveska.html.HtmlGenerator
import br.praveska.model.CoverElement
import br.praveska.model.ExamStyle
import br.praveska.model.ExamTemplate
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Editor de estilo em três camadas (Fase 2, redesign R2):
 * 1. modelos prontos e do usuário (aplicar copia os parâmetros);
 * 2. ajustes comuns (página, colunas, fonte, cores), com prévia ao vivo
 *    da página quando [previewHtml] é fornecido;
 * 3. avançado por elemento, em grupos recolhíveis (capa, questões,
 *    alternativas, pautas…).
 * Usado tanto na aba Aparência da avaliação quanto no editor de modelo.
 * A personalização é total: nenhum parâmetro some no redesign.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StyleEditor(
    style: ExamStyle,
    onChange: (ExamStyle) -> Unit,
    repository: Repository,
    fonts: List<ImportedFont>,
    onFontsChanged: () -> Unit,
    templates: List<ExamTemplate> = emptyList(),
    onApplyTemplate: ((ExamTemplate) -> Unit)? = null,
    onSaveAsTemplate: ((String) -> Unit)? = null,
    appliedTemplateName: String = "",
    previewHtml: (() -> String)? = null,
) {
    var savingTemplate by remember { mutableStateOf(false) }

    // ------------------------------------------------ camada 1: modelos
    if (onApplyTemplate != null && templates.isNotEmpty()) {
        SectionTitle("1 · Modelos")
        Text(
            "Aplicar um modelo copia os parâmetros dele para esta avaliação. " +
                "Editar depois não altera o modelo, e vice-versa." +
                if (appliedTemplateName.isNotBlank()) {
                    " Modelo aplicado por último: $appliedTemplateName."
                } else {
                    ""
                },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            templates.forEachIndexed { index, template ->
                Surface(
                    shape = connectedShape(connectedPosition(index, templates.size)),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    template.name + if (template.builtin) " (pronto)" else "",
                                    style = PraveskaType.titleMediumEmphasized,
                                )
                                if (appliedTemplateName.isNotBlank() &&
                                    template.name == appliedTemplateName
                                ) {
                                    SealChip("✓ Aplicado", SealTone.SUCCESS)
                                }
                            }
                            if (template.description.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    template.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Button(
                            onClick = { onApplyTemplate(template) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Aplicar") }
                    }
                }
            }
        }
        if (onSaveAsTemplate != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { savingTemplate = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Icon(
                    PraveskaIcons.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).padding(end = 2.dp),
                )
                Text("Salvar ajustes atuais como novo modelo")
            }
        }
    }

    // ------------------------------------------------ camada 2: ajustes comuns
    SectionTitle("2 · Ajustes comuns")
    if (previewHtml != null) {
        LivePreview(style = style, previewHtml = previewHtml)
        Spacer(Modifier.height(12.dp))
    }
    Text("Tema impresso", style = PraveskaType.titleSmallEmphasized)
    ChoiceChips(
        options = listOf(
            "classico" to "Clássico",
            "expressiva" to "Expressiva",
            "economica" to "Expressiva econômica",
            "enem-classica" to "ENEM clássica",
            "acolhedora" to "Escolar acolhedora",
        ),
        selected = style.printTheme,
        onSelect = { onChange(style.copy(printTheme = it)) },
    )
    Text(
        "Clássico é o visual anterior, sem mudança nenhuma. Os temas novos " +
            "redesenham a capa, o caderno de questões e o entorno do " +
            "cartão-resposta (a geometria de leitura do cartão não muda); " +
            "todos os outros ajustes abaixo continuam valendo em qualquer tema.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(6.dp))
    Text("Tamanho da página", style = PraveskaType.titleSmallEmphasized)
    ChoiceChips(
        options = listOf("a4" to "A4", "letter" to "Carta", "oficio" to "Ofício"),
        selected = style.pageSize,
        onSelect = { onChange(style.copy(pageSize = it)) },
    )
    Spacer(Modifier.height(6.dp))
    Text("Orientação", style = PraveskaType.titleSmallEmphasized)
    ChoiceChips(
        options = listOf("portrait" to "Retrato", "landscape" to "Paisagem"),
        selected = if (style.landscape) "landscape" else "portrait",
        onSelect = { onChange(style.copy(landscape = it == "landscape")) },
    )
    Spacer(Modifier.height(6.dp))
    Text("Colunas do caderno", style = PraveskaType.titleSmallEmphasized)
    ChoiceChips(
        options = listOf("1" to "1 coluna", "2" to "2 colunas (ENEM)"),
        selected = style.columns.toString(),
        onSelect = { onChange(style.copy(columns = it.toInt())) },
    )
    Spacer(Modifier.height(6.dp))
    FontPicker(style, onChange, repository, fonts, onFontsChanged)
    Spacer(Modifier.height(6.dp))
    DecimalStepper(
        label = "Tamanho base (pt)",
        value = style.baseFontSizePt,
        range = 7.0..24.0,
        step = 0.5,
        format = { formatPtBr(it, maxDecimals = 2) },
        onChange = { onChange(style.copy(baseFontSizePt = it.coerceIn(7.0, 24.0))) },
    )
    DecimalStepper(
        label = "Entrelinha",
        value = style.lineHeight,
        range = 1.0..2.2,
        step = 0.05,
        format = { formatPtBr(it, maxDecimals = 3) },
        onChange = { onChange(style.copy(lineHeight = it.coerceIn(1.0, 2.2))) },
    )
    Spacer(Modifier.height(6.dp))
    Text("Margens (mm)", style = PraveskaType.titleSmallEmphasized)
    Spacer(Modifier.height(4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            NumberField("Superior (mm)", style.marginTopMm, {
                onChange(style.copy(marginTopMm = it.coerceIn(5.0, 40.0)))
            }, modifier = Modifier.fillMaxWidth())
        }
        Box(Modifier.weight(1f)) {
            NumberField("Inferior (mm)", style.marginBottomMm, {
                onChange(style.copy(marginBottomMm = it.coerceIn(5.0, 40.0)))
            }, modifier = Modifier.fillMaxWidth())
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            NumberField("Esquerda (mm)", style.marginLeftMm, {
                onChange(style.copy(marginLeftMm = it.coerceIn(5.0, 40.0)))
            }, modifier = Modifier.fillMaxWidth())
        }
        Box(Modifier.weight(1f)) {
            NumberField("Direita (mm)", style.marginRightMm, {
                onChange(style.copy(marginRightMm = it.coerceIn(5.0, 40.0)))
            }, modifier = Modifier.fillMaxWidth())
        }
    }
    Spacer(Modifier.height(10.dp))
    ColorField("Cor de destaque", style.accentColor) {
        onChange(style.copy(accentColor = it))
    }
    Spacer(Modifier.height(10.dp))
    Surface(
        shape = PraveskaShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            SwitchRow("Mostrar capa", style.showCover) {
                onChange(style.copy(showCover = it))
            }
            SwitchRow("Numerar páginas", style.pageNumberEnabled) {
                onChange(style.copy(pageNumberEnabled = it))
            }
        }
    }
    if (style.pageNumberEnabled) {
        Spacer(Modifier.height(8.dp))
        Text("Posição da numeração", style = PraveskaType.titleSmallEmphasized)
        ChoiceChips(
            options = listOf(
                "bottom-right" to "Inferior direita",
                "bottom-center" to "Inferior centro",
                "bottom-left" to "Inferior esquerda",
                "top-right" to "Superior direita",
                "top-center" to "Superior centro",
                "top-left" to "Superior esquerda",
            ),
            selected = style.pageNumberPosition,
            onSelect = { onChange(style.copy(pageNumberPosition = it)) },
        )
        LabeledField(
            label = "Formato da numeração",
            value = style.pageNumberFormat,
            onChange = { onChange(style.copy(pageNumberFormat = it)) },
            hint = "ex.: Página {pagina} de {total_paginas}",
        )
    }

    // ------------------------------------------------ camada 3: avançado
    SectionTitle("3 · Avançado por elemento")
    Text(
        "Toque num grupo para abrir os ajustes daquele elemento. " +
            "Tudo aqui é opcional: os ajustes comuns acima já dão uma prova completa.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(8.dp))
    AdvancedStyle(style, onChange)
    Spacer(Modifier.height(30.dp))

    if (savingTemplate && onSaveAsTemplate != null) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { savingTemplate = false },
            shape = PraveskaShapes.extraLarge,
            title = { Text("Salvar como modelo") },
            text = {
                Column {
                    Text(
                        "Os ajustes atuais viram um modelo reutilizável, " +
                            "editável na tela de Modelos.",
                    )
                    Spacer(Modifier.height(8.dp))
                    LabeledField("Nome do modelo", name, { name = it })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveAsTemplate(name.ifBlank { "Meu modelo" })
                        savingTemplate = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Salvar") }
            },
            dismissButton = {
                TextButton(
                    onClick = { savingTemplate = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Cancelar") }
            },
        )
    }
}

/**
 * Prévia ao vivo da página (R2): mostra o HTML de [previewHtml] num
 * cartão recolhível no topo dos ajustes comuns, recarregando só ~350 ms
 * depois da última mudança de estilo (debounce), para não gerar a página
 * a cada toque de stepper. Zoom de pinça como na prévia completa.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LivePreview(style: ExamStyle, previewHtml: () -> String) {
    var expanded by remember { mutableStateOf(true) }
    var shownHtml by remember { mutableStateOf<String?>(null) }
    val animated = PraveskaMotion.animationsEnabled()

    LaunchedEffect(style, expanded) {
        if (!expanded) return@LaunchedEffect
        if (shownHtml != null) delay(350)
        val html = previewHtml()
        if (html != shownHtml) shownHtml = html
    }

    Surface(
        shape = PraveskaShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    PraveskaIcons.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp).padding(end = 2.dp),
                )
                Text(
                    "Prévia da página",
                    style = PraveskaType.titleMediumEmphasized,
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(
                        if (expanded) PraveskaIcons.ExpandLess else PraveskaIcons.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(if (expanded) "Recolher" else "Mostrar")
                }
            }
            Text(
                "Ela reage aos ajustes abaixo sem sair desta aba. " +
                    "A prévia completa, com todas as páginas do aluno e do " +
                    "professor, fica na aba Prévia e PDF.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(PraveskaMotion.spatial(animated)) +
                    fadeIn(PraveskaMotion.effects(animated)),
                exit = shrinkVertically(PraveskaMotion.spatial(animated)) +
                    fadeOut(PraveskaMotion.effects(animated)),
            ) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth().height(380.dp)
                            .clip(PraveskaShapes.large)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                PraveskaShapes.large,
                            ),
                    ) {
                        val html = shownHtml
                        if (html != null) {
                            AndroidView(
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
                                    if (webView.tag != html) {
                                        webView.tag = html
                                        webView.loadDataWithBaseURL(
                                            "file:///android_asset/katex/", html,
                                            "text/html", "utf-8", null,
                                        )
                                    }
                                },
                                modifier = Modifier.matchParentSize(),
                            )
                        } else {
                            Box(
                                modifier = Modifier.matchParentSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "Gerando prévia…",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Amplie com o gesto de pinça para ler os detalhes.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontPicker(
    style: ExamStyle,
    onChange: (ExamStyle) -> Unit,
    repository: Repository,
    fonts: List<ImportedFont>,
    onFontsChanged: () -> Unit,
) {
    val context = LocalContext.current
    val fontLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "Fonte importada"
            Thread {
                val imported = repository.importFont(uri, name)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (imported != null) {
                        onFontsChanged()
                        onChange(
                            style.copy(
                                fontFamily = "custom:${imported.id}",
                                customFontName = imported.name,
                            ),
                        )
                        Toast.makeText(
                            context, "Fonte \"${imported.name}\" importada.",
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            "Não consegui ler essa fonte. Escolha um arquivo " +
                                "TTF ou OTF válido.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }.start()
        }
    }
    Text("Fonte", style = PraveskaType.titleSmallEmphasized)
    ChoiceChips(
        options = listOf(
            "serif" to "Serifada (Liberation Serif)",
            "sans" to "Sem serifa (Liberation Sans)",
            "accessible" to "Acessível (Atkinson Hyperlegible)",
        ) + fonts.map { "custom:${it.id}" to it.name },
        selected = style.fontFamily,
        onSelect = { selected ->
            val custom = fonts.firstOrNull { "custom:${it.id}" == selected }
            onChange(
                style.copy(
                    fontFamily = selected,
                    customFontName = custom?.name ?: "",
                ),
            )
        },
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedButton(
            onClick = {
                try {
                    fontLauncher.launch(arrayOf("*/*"))
                } catch (t: Throwable) {
                    Toast.makeText(
                        context, "Não consegui abrir o seletor de arquivos.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            modifier = Modifier.heightIn(min = 52.dp),
        ) {
            Icon(
                PraveskaIcons.Import,
                contentDescription = null,
                modifier = Modifier.size(20.dp).padding(end = 2.dp),
            )
            Text("Importar fonte própria (TTF/OTF)")
        }
        val current = fonts.firstOrNull { "custom:${it.id}" == style.fontFamily }
        if (current != null) {
            TextButton(
                onClick = {
                    Thread {
                        repository.deleteFont(current)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            onFontsChanged()
                            onChange(style.copy(fontFamily = "serif", customFontName = ""))
                        }
                    }.start()
                },
                modifier = Modifier.heightIn(min = 52.dp),
            ) {
                Icon(
                    PraveskaIcons.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).padding(end = 2.dp),
                )
                Text("Excluir fonte")
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Text(
        "Fontes embutidas de licença aberta (SIL OFL): Liberation Serif/Sans " +
            "e Atkinson Hyperlegible, pensada para leitura com baixa visão. " +
            "A fonte importada fica guardada no app e vai embutida ao " +
            "exportar a avaliação ou o modelo.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Forma de um item de grupo conectado (externos 20 dp, internos 6 dp). */
private fun connectedShape(position: ConnectedPosition): RoundedCornerShape =
    when (position) {
        ConnectedPosition.SINGLE -> PraveskaShapes.large
        ConnectedPosition.FIRST -> RoundedCornerShape(
            topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp,
        )
        ConnectedPosition.MIDDLE -> RoundedCornerShape(6.dp)
        ConnectedPosition.LAST -> RoundedCornerShape(
            topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp,
        )
    }

/**
 * Grupo recolhível do avançado (R2): superfície conectada com cabeçalho
 * tocável que expande no lugar, com as molas da fundação (instantâneo se
 * as animações do sistema estiverem desligadas).
 */
@Composable
private fun AdvancedGroup(
    title: String,
    position: ConnectedPosition,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val animated = PraveskaMotion.animationsEnabled()
    Surface(
        shape = connectedShape(position),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .clickable(onClick = onToggle)
                    .semantics(mergeDescendants = true) {
                        contentDescription =
                            "$title. " + if (expanded) "Recolher grupo" else "Expandir grupo"
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = PraveskaType.titleSmallEmphasized,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Icon(
                    if (expanded) PraveskaIcons.ExpandLess else PraveskaIcons.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(PraveskaMotion.spatial(animated)) +
                    fadeIn(PraveskaMotion.effects(animated)),
                exit = shrinkVertically(PraveskaMotion.spatial(animated)) +
                    fadeOut(PraveskaMotion.effects(animated)),
            ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun AdvancedStyle(style: ExamStyle, onChange: (ExamStyle) -> Unit) {
    // Todos os grupos começam recolhidos; abrir um não fecha os outros.
    var expandedGroups by remember { mutableStateOf<Set<String>>(emptySet()) }
    fun toggle(key: String) {
        expandedGroups =
            if (key in expandedGroups) expandedGroups - key else expandedGroups + key
    }
    val groupCount = 8

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // Colunas
        AdvancedGroup(
            title = "Colunas",
            position = connectedPosition(0, groupCount),
            expanded = "colunas" in expandedGroups,
            onToggle = { toggle("colunas") },
        ) {
            NumberField(
                label = "Espaço entre colunas (mm)",
                value = style.columnGapMm,
                onChange = { onChange(style.copy(columnGapMm = it.coerceIn(2.0, 25.0))) },
                modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow("Linha divisória entre colunas", style.showColumnRule) {
                onChange(style.copy(showColumnRule = it))
            }
        }

        // Tipografia por elemento
        AdvancedGroup(
            title = "Tipografia por elemento (0 = tamanho base)",
            position = connectedPosition(1, groupCount),
            expanded = "tipografia" in expandedGroups,
            onToggle = { toggle("tipografia") },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    NumberField("Título da capa (pt)", style.coverTitleSizePt, {
                        onChange(style.copy(coverTitleSizePt = it.coerceIn(10.0, 40.0)))
                    }, modifier = Modifier.fillMaxWidth())
                }
                Box(Modifier.weight(1f)) {
                    NumberField("Instruções (pt)", style.instructionsSizePt, {
                        onChange(style.copy(instructionsSizePt = it.coerceIn(0.0, 24.0)))
                    }, modifier = Modifier.fillMaxWidth())
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    NumberField("Enunciado (pt)", style.questionSizePt, {
                        onChange(style.copy(questionSizePt = it.coerceIn(0.0, 24.0)))
                    }, modifier = Modifier.fillMaxWidth())
                }
                Box(Modifier.weight(1f)) {
                    NumberField("Alternativas (pt)", style.alternativesSizePt, {
                        onChange(style.copy(alternativesSizePt = it.coerceIn(0.0, 24.0)))
                    }, modifier = Modifier.fillMaxWidth())
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    NumberField("Entrelinha do enunciado", style.questionLineHeight, {
                        onChange(style.copy(questionLineHeight = it.coerceIn(0.0, 2.2)))
                    }, modifier = Modifier.fillMaxWidth())
                }
                Box(Modifier.weight(1f)) {
                    NumberField("Entrelinha das alternativas", style.alternativesLineHeight, {
                        onChange(style.copy(alternativesLineHeight = it.coerceIn(0.0, 2.2)))
                    }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        // Capa
        AdvancedGroup(
            title = "Capa: elementos, ordem e visibilidade",
            position = connectedPosition(2, groupCount),
            expanded = "capa" in expandedGroups,
            onToggle = { toggle("capa") },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                style.coverElements.forEachIndexed { index, element ->
                    val label = CoverElement.LABELS[element.kind] ?: element.kind
                    Surface(
                        shape = connectedShape(
                            connectedPosition(index, style.coverElements.size),
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                label,
                                modifier = Modifier.weight(1f).padding(end = 4.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            IconButton(
                                onClick = {
                                    val list = style.coverElements.toMutableList()
                                    val tmp = list[index - 1]
                                    list[index - 1] = list[index]
                                    list[index] = tmp
                                    onChange(style.copy(coverElements = list))
                                },
                                enabled = index > 0,
                            ) {
                                Icon(
                                    PraveskaIcons.ArrowUp,
                                    contentDescription = "Mover $label para cima",
                                )
                            }
                            IconButton(
                                onClick = {
                                    val list = style.coverElements.toMutableList()
                                    val tmp = list[index + 1]
                                    list[index + 1] = list[index]
                                    list[index] = tmp
                                    onChange(style.copy(coverElements = list))
                                },
                                enabled = index < style.coverElements.lastIndex,
                            ) {
                                Icon(
                                    PraveskaIcons.ArrowDown,
                                    contentDescription = "Mover $label para baixo",
                                )
                            }
                            Switch(
                                checked = element.visible,
                                onCheckedChange = { visible ->
                                    onChange(
                                        style.copy(
                                            coverElements = style.coverElements
                                                .mapIndexed { i, e ->
                                                    if (i == index) {
                                                        e.copy(visible = visible)
                                                    } else {
                                                        e
                                                    }
                                                },
                                        ),
                                    )
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = "Mostrar $label na capa"
                                },
                            )
                        }
                    }
                }
            }
            Text("Campos do aluno na capa", style = PraveskaType.titleSmallEmphasized)
            SwitchRow("Nome", style.studentNameField) {
                onChange(style.copy(studentNameField = it))
            }
            SwitchRow("Turma", style.studentClassField) {
                onChange(style.copy(studentClassField = it))
            }
            SwitchRow("Número", style.studentNumberField) {
                onChange(style.copy(studentNumberField = it))
            }
            SwitchRow("Data", style.studentDateField) {
                onChange(style.copy(studentDateField = it))
            }
            SwitchRow("Assinatura", style.studentSignatureField) {
                onChange(style.copy(studentSignatureField = it))
            }
        }

        // Questões
        AdvancedGroup(
            title = "Questões",
            position = connectedPosition(3, groupCount),
            expanded = "questoes" in expandedGroups,
            onToggle = { toggle("questoes") },
        ) {
            Text("Estilo do número", style = PraveskaType.titleSmallEmphasized)
            ChoiceChips(
                options = listOf(
                    "label" to "\"Questão 1\"", "dot" to "\"1.\"",
                    "q" to "\"Q1\"", "plain" to "\"1\"",
                ),
                selected = style.questionNumberStyle,
                onSelect = { onChange(style.copy(questionNumberStyle = it)) },
            )
            if (style.questionNumberStyle == "label") {
                LabeledField(
                    label = "Rótulo da questão",
                    value = style.questionLabel,
                    onChange = { onChange(style.copy(questionLabel = it)) },
                    hint = "ex.: Questão, Item, Pergunta",
                )
            }
            Text("Separador da questão", style = PraveskaType.titleSmallEmphasized)
            ChoiceChips(
                options = listOf(
                    "line" to "Linha", "double" to "Linha dupla",
                    "box" to "Caixa", "none" to "Nenhum",
                ),
                selected = style.questionSeparator,
                onSelect = { onChange(style.copy(questionSeparator = it)) },
            )
            NumberField(
                label = "Espaço entre questões (mm)",
                value = style.questionSpacingMm,
                onChange = {
                    onChange(style.copy(questionSpacingMm = it.coerceIn(0.0, 25.0)))
                },
                modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow("Cada questão começa em página nova", style.pageBreakPerQuestion) {
                onChange(style.copy(pageBreakPerQuestion = it))
            }
            SwitchRow("Mostrar valor da questão", style.showQuestionValue) {
                onChange(style.copy(showQuestionValue = it))
            }
            Text(
                "Cabeçalho de seção (campo \"Seção\" de cada questão, ex.: Linguagens)",
                style = PraveskaType.titleSmallEmphasized,
            )
            ChoiceChips(
                options = listOf(
                    "band" to "Faixa colorida", "underline" to "Sublinhado",
                    "plain" to "Simples",
                ),
                selected = style.sectionHeaderStyle,
                onSelect = { onChange(style.copy(sectionHeaderStyle = it)) },
            )
        }

        // Alternativas
        AdvancedGroup(
            title = "Alternativas",
            position = connectedPosition(4, groupCount),
            expanded = "alternativas" in expandedGroups,
            onToggle = { toggle("alternativas") },
        ) {
            Text("Marcador da letra", style = PraveskaType.titleSmallEmphasized)
            ChoiceChips(
                options = listOf(
                    "paren" to "A)", "circle" to "Círculo",
                    "box" to "Caixa", "none" to "Sem marcador",
                ),
                selected = style.alternativeMarker,
                onSelect = { onChange(style.copy(alternativeMarker = it)) },
            )
            Text("Disposição", style = PraveskaType.titleSmallEmphasized)
            ChoiceChips(
                options = listOf(
                    "vertical" to "Vertical", "grid2" to "Grade 2 por linha",
                    "grid3" to "Grade 3 por linha",
                ),
                selected = style.alternativeLayout,
                onSelect = { onChange(style.copy(alternativeLayout = it)) },
            )
            NumberField(
                label = "Espaço entre alternativas (mm)",
                value = style.alternativeSpacingMm,
                onChange = {
                    onChange(style.copy(alternativeSpacingMm = it.coerceIn(0.0, 12.0)))
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Cabeçalho/rodapé
        AdvancedGroup(
            title = "Cabeçalho e rodapé de cada página",
            position = connectedPosition(5, groupCount),
            expanded = "cabecalho" in expandedGroups,
            onToggle = { toggle("cabecalho") },
        ) {
            LabeledField(
                label = "Cabeçalho",
                value = style.headerText,
                onChange = { onChange(style.copy(headerText = it)) },
                hint = "ex.: {escola} — {disciplina}",
            )
            LabeledField(
                label = "Rodapé",
                value = style.footerText,
                onChange = { onChange(style.copy(footerText = it)) },
                hint = "ex.: {titulo} · Versão {versao}",
            )
            Text(
                "Variáveis: " + HtmlGenerator.VARIABLES_HELP + ".",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Cores, marca d'água, bordas
        AdvancedGroup(
            title = "Cores, marca d'água e bordas",
            position = connectedPosition(6, groupCount),
            expanded = "cores" in expandedGroups,
            onToggle = { toggle("cores") },
        ) {
            ColorField("Cor do texto", style.textColor) {
                onChange(style.copy(textColor = it))
            }
            ColorField("Cor de fundo da página", style.backgroundColor) {
                onChange(style.copy(backgroundColor = it))
            }
            LabeledField(
                label = "Marca d'água (texto, vazio = nenhuma)",
                value = style.watermarkText,
                onChange = { onChange(style.copy(watermarkText = it)) },
                hint = "ex.: {escola} ou RASCUNHO",
            )
            if (style.watermarkText.isNotBlank()) {
                NumberField(
                    label = "Opacidade da marca d'água (0 a 1)",
                    value = style.watermarkOpacity,
                    onChange = {
                        onChange(style.copy(watermarkOpacity = it.coerceIn(0.0, 0.6)))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("Bordas e faixas", style = PraveskaType.titleSmallEmphasized)
            ChoiceChips(
                options = listOf(
                    "none" to "Nenhuma", "simple" to "Borda simples",
                    "double" to "Borda dupla", "topBand" to "Faixa superior",
                ),
                selected = style.borderStyle,
                onSelect = { onChange(style.copy(borderStyle = it)) },
            )
        }

        // Pautas
        AdvancedGroup(
            title = "Pautas (discursiva e redação)",
            position = connectedPosition(7, groupCount),
            expanded = "pautas" in expandedGroups,
            onToggle = { toggle("pautas") },
        ) {
            NumberField(
                label = "Altura da linha pautada (mm)",
                value = style.ruledLineHeightMm,
                onChange = {
                    onChange(style.copy(ruledLineHeightMm = it.coerceIn(4.0, 15.0)))
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Pauta das folhas de redação", style = PraveskaType.titleSmallEmphasized)
            ChoiceChips(
                options = listOf(
                    "lined" to "Pautado", "grid" to "Quadriculado", "blank" to "Em branco",
                ),
                selected = style.essayRuledStyle,
                onSelect = { onChange(style.copy(essayRuledStyle = it)) },
            )
            DecimalStepper(
                label = "Margem do corretor (mm)",
                value = style.correctorMarginMm,
                range = 0.0..30.0,
                step = 1.0,
                format = {
                    if (it == 0.0) "Desligada" else "${formatPtBr(it, maxDecimals = 1)} mm"
                },
                onChange = {
                    onChange(style.copy(correctorMarginMm = it.coerceIn(0.0, 30.0)))
                },
            )
            Text(
                "Faixa lateral ao lado das pautas da discursiva e da redação, " +
                    "reservada para anotações e nota de quem corrige. " +
                    "Zero desliga a margem e a pauta ocupa a largura toda.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/**
 * Linha de interruptor (R2): a linha inteira é tocável (papel de Switch
 * para o leitor de tela), altura mínima de 56 dp, rótulo bodyLarge; o
 * Switch em si não recebe toque, para não duplicar a ação.
 */
@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch) { onChange(it) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * Campo de cor (R2): amostras selecionáveis com nome (círculo na cor,
 * anel e ✓ na escolhida) mais o campo hexadecimal para cor exata, com a
 * mesma validação de antes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorField(label: String, value: String, onChange: (String) -> Unit) {
    val presets = listOf(
        "#4b44a6" to "Violeta",
        "#1a3a5c" to "Azul", "#14532d" to "Verde", "#7c2d12" to "Terracota",
        "#4a044e" to "Roxo", "#111111" to "Preto", "#ffffff" to "Branco",
        "#f7f3e8" to "Creme",
    )
    Text(label, style = PraveskaType.titleSmallEmphasized)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
        presets.forEach { (hex, name) ->
            val argb = hexToArgb(hex)
            if (argb != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(60.dp),
                ) {
                    ColorSwatch(
                        name = name,
                        seedArgb = argb,
                        selected = value.equals(hex, ignoreCase = true),
                        onClick = { onChange(hex) },
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
    LabeledField(
        label = "$label (hexadecimal)",
        value = value,
        onChange = { raw ->
            val cleaned = raw.trim()
            if (cleaned.matches(Regex("#[0-9a-fA-F]{6}"))) onChange(cleaned.lowercase())
            else if (cleaned.length <= 7) onChange(cleaned)
        },
        hint = "ex.: #1a3a5c",
    )
}

/** "#rrggbb" para ARGB opaco; null se o texto não for uma cor válida. */
private fun hexToArgb(hex: String): Int? = runCatching {
    val cleaned = hex.trim().removePrefix("#")
    require(cleaned.length == 6)
    (0xFF000000L or cleaned.toLong(16)).toInt()
}.getOrNull()

/** Número em pt-BR com vírgula, sem zeros à toa (11,5 · 1,15 · 12). */
private fun formatPtBr(value: Double, maxDecimals: Int): String =
    String.format(Locale("pt", "BR"), "%.${maxDecimals}f", value)
        .trimEnd('0')
        .trimEnd(',')

fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String? =
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    } catch (t: Throwable) {
        null
    }
