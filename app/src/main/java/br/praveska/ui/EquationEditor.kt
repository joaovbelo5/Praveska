package br.praveska.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.praveska.eq.EqNode
import br.praveska.eq.EqPalette
import br.praveska.eq.EqTemplates
import br.praveska.eq.nodeAt
import br.praveska.eq.replaceAt
import br.praveska.model.Segment

/**
 * Editor de equação nos dois modos, editando a mesma equação:
 * - Visual: montar com estruturas e espaços tocáveis, sem escrever código.
 * - LaTeX: digitar o código com paleta de símbolos e estruturas.
 * A pré-visualização renderizada (KaTeX), grande e ao vivo, fica no topo
 * dos dois modos; alternar de modo nunca perde a equação.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EquationEditorDialog(
    initial: Segment.Equation,
    onDismiss: () -> Unit,
    onConfirm: (Segment.Equation) -> Unit,
) {
    var display by remember { mutableStateOf(initial.display) }
    var tab by remember { mutableIntStateOf(if (initial.visual != null) 0 else 1) }
    var tree by remember {
        mutableStateOf(
            initial.visual?.let { runCatching { EqNode.fromJsonString(it) }.getOrNull() }
                ?: EqNode.Row(listOf(EqNode.Text(initial.latex))),
        )
    }
    var latexText by remember { mutableStateOf(initial.latex) }
    var selectedPath by remember { mutableStateOf<List<Int>>(emptyList()) }
    // Qual modo foi editado por último define o que vale ao confirmar.
    var lastEditedVisual by remember { mutableStateOf(initial.visual != null) }

    val currentLatex = if (tab == 0) tree.toLatex() else latexText
    val previewEmpty = currentLatex.isBlank() || currentLatex.trim() == "\\square"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .imePadding()
                    .navigationBarsPadding(),
            ) {
                // ------------------------------------------------ cabeçalho
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Equação",
                            style = PraveskaType.titleLargeEmphasized,
                        )
                        Text(
                            "Monte no visual ou escreva em LaTeX — " +
                                "é a mesma equação.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Em bloco",
                                style = PraveskaType.labelLargeEmphasized,
                            )
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = display,
                                onCheckedChange = { display = it },
                                modifier = Modifier.semantics {
                                    contentDescription =
                                        "Equação em bloco, centralizada em linha própria"
                                },
                            )
                        }
                        Text(
                            "linha própria, centralizada",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // --------------------------------- alternância Visual / LaTeX
                Surface(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = PraveskaShapes.pill,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ModeButton(
                            label = "Visual",
                            selected = tab == 0,
                            onClick = {
                                if (tab == 1 && !lastEditedVisual) {
                                    tree = EqNode.Row(listOf(EqNode.Text(latexText)))
                                    selectedPath = emptyList()
                                }
                                tab = 0
                            },
                            modifier = Modifier.weight(1f),
                        )
                        ModeButton(
                            label = "LaTeX",
                            selected = tab == 1,
                            onClick = {
                                if (tab == 0) latexText = tree.toLatex()
                                tab = 1
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // --------------------------------------------------- prévia
                Surface(
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    shape = PraveskaShapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SealChip("Prévia", SealTone.PRIMARY)
                            if (display) SealChip("Em bloco", SealTone.NEUTRAL)
                        }
                        Spacer(Modifier.height(8.dp))
                        if (previewEmpty) {
                            Box(
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = 96.dp)
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "Monte ou digite a equação para ver a prévia",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            KatexPreview(
                                latex = currentLatex,
                                display = display,
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = 96.dp, max = 180.dp)
                                    .clip(PraveskaShapes.medium),
                            )
                            Text(
                                currentLatex,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }

                // ------------------------------------------------- conteúdo
                Column(
                    modifier = Modifier.weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    if (tab == 0) {
                        Text(
                            "Toque num espaço para selecionar. Estruturas e " +
                                "símbolos entram no espaço selecionado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        NodeView(
                            node = tree,
                            path = emptyList(),
                            selectedPath = selectedPath,
                            onSelect = { selectedPath = it },
                            onChange = { newTree ->
                                tree = newTree
                                lastEditedVisual = true
                            },
                            root = tree,
                        )
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    // Adiciona uma parte ao fim da sequência principal.
                                    val row = when (val t = tree) {
                                        is EqNode.Row ->
                                            t.copy(items = t.items + EqNode.Text())
                                        else -> EqNode.Row(listOf(t, EqNode.Text()))
                                    }
                                    tree = row
                                    lastEditedVisual = true
                                    selectedPath = listOf(row.items.lastIndex)
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    PraveskaIcons.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("parte")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (selectedPath.isNotEmpty()) {
                                        tree = tree.replaceAt(
                                            selectedPath,
                                            EqNode.Text(),
                                        )
                                        lastEditedVisual = true
                                    }
                                },
                                enabled = selectedPath.isNotEmpty(),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    PraveskaIcons.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Limpar espaço")
                            }
                        }
                        SectionTitle("Estruturas (entram no espaço selecionado)")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EqTemplates.list.forEach { (label, make) ->
                                StructureBlock(label = label) {
                                    val current = tree.nodeAt(selectedPath)
                                    val template = make()
                                    // Se o espaço tem texto, ele vira a primeira
                                    // parte da estrutura quando faz sentido.
                                    val node = if (current is EqNode.Text &&
                                        current.latex.isNotBlank()
                                    ) {
                                        fillFirstSlot(template, current)
                                    } else {
                                        template
                                    }
                                    tree = tree.replaceAt(selectedPath, node)
                                    lastEditedVisual = true
                                }
                            }
                        }
                        SectionTitle("Símbolos")
                        PaletteRows { symbol ->
                            val current = tree.nodeAt(selectedPath)
                            val newNode = when (current) {
                                is EqNode.Text -> EqNode.Text(
                                    (current.latex + " " + symbol).trim(),
                                )
                                is EqNode.Row -> current.copy(
                                    items = current.items + EqNode.Text(symbol),
                                )
                                else -> EqNode.Row(listOf(current, EqNode.Text(symbol)))
                            }
                            tree = tree.replaceAt(selectedPath, newNode)
                            lastEditedVisual = true
                        }
                    } else {
                        OutlinedTextField(
                            value = latexText,
                            onValueChange = {
                                latexText = it
                                lastEditedVisual = false
                            },
                            label = { Text("Código LaTeX") },
                            placeholder = { Text("\\frac{a}{b}") },
                            shape = PraveskaShapes.medium,
                            textStyle = MaterialTheme.typography.bodyLarge
                                .copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = 96.dp),
                        )
                        SectionTitle("Estruturas")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                "Fração" to "\\frac{}{}",
                                "Raiz" to "\\sqrt{}",
                                "Potência" to "^{}",
                                "Índice" to "_{}",
                                "Somatório" to "\\sum_{}^{}",
                                "Integral" to "\\int_{}^{}",
                                "Limite" to "\\lim_{}",
                                "Matriz 2×2" to
                                    "\\begin{pmatrix} & \\\\ & \\end{pmatrix}",
                                "Sistema" to "\\begin{cases} \\\\ \\end{cases}",
                                "Parênteses" to "\\left( \\right)",
                            ).forEach { (label, snippet) ->
                                StructureBlock(label = label) {
                                    latexText = (latexText + " " + snippet).trim()
                                    lastEditedVisual = false
                                }
                            }
                        }
                        SectionTitle("Símbolos")
                        PaletteRows { symbol ->
                            latexText = (latexText + " " + symbol).trim()
                            lastEditedVisual = false
                        }
                    }
                }

                // --------------------------------------------------- rodapé
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    ) { Text("Cancelar") }
                    Button(
                        onClick = {
                            val result = if (lastEditedVisual) {
                                Segment.Equation(
                                    latex = tree.toLatex(),
                                    display = display,
                                    visual = tree.toJsonString(),
                                )
                            } else {
                                Segment.Equation(
                                    latex = latexText.trim(),
                                    display = display,
                                    visual = null,
                                )
                            }
                            onConfirm(result)
                        },
                        modifier = Modifier.weight(1.3f).heightIn(min = 52.dp),
                    ) {
                        Icon(
                            PraveskaIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Inserir equação")
                    }
                }
            }
        }
    }
}

/** Botão do alternador Visual/LaTeX: pílula conectada, papel radio. */
@Composable
private fun ModeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier.heightIn(min = 52.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = if (selected) "$label, selecionado" else label
            }
            .selectable(selected = selected, role = Role.RadioButton) { onClick() },
        shape = PraveskaShapes.pill,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Icon(
                    PraveskaIcons.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                label,
                style = if (selected) {
                    PraveskaType.labelLargeEmphasized
                } else {
                    MaterialTheme.typography.labelLarge
                },
                color = contentColor,
            )
        }
    }
}

/** Símbolo/exemplo curto de cada estrutura, para reconhecer de relance. */
private fun structureSymbol(label: String): String = when {
    label.startsWith("Fração") -> "a/b"
    label.startsWith("Raiz com") -> "ⁿ√"
    label.startsWith("Raiz") -> "√"
    label.startsWith("Potência") -> "x²"
    label.startsWith("Índice") -> "x₁"
    label.startsWith("Somatório") -> "Σ"
    label.startsWith("Integral") -> "∫"
    label.startsWith("Produtório") -> "Π"
    label.startsWith("Limite") -> "lim"
    label.startsWith("Matriz") -> "[ ]"
    label.startsWith("Sistema") -> "{"
    label.startsWith("Parênteses") -> "( )"
    label.startsWith("Colchetes") -> "[ ]"
    label.startsWith("Chaves") -> "{ }"
    label.startsWith("Módulo") -> "| |"
    else -> ""
}

/** Bloco tocável de estrutura: símbolo + nome, alvo confortável. */
@Composable
private fun StructureBlock(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.widthIn(min = 100.dp)
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Inserir estrutura $label"
                role = Role.Button
            }
            .clickable(onClick = onClick),
        shape = PraveskaShapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val symbol = structureSymbol(label)
            if (symbol.isNotEmpty()) {
                Text(
                    symbol,
                    style = PraveskaType.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun fillFirstSlot(template: EqNode, text: EqNode.Text): EqNode {
    val kids = template.children()
    if (kids.isEmpty()) return template
    val newKids = kids.toMutableList()
    newKids[0] = when (val first = kids[0]) {
        is EqNode.Row -> first.copy(items = listOf(text) + first.items.drop(1))
        else -> text
    }
    return template.withChildren(newKids)
}

/** Paleta de símbolos em blocos grandes, agrupados com título. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteRows(onSymbol: (String) -> Unit) {
    EqPalette.groups.forEach { (group, symbols) ->
        Text(
            group,
            style = PraveskaType.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            symbols.forEach { (label, latex) ->
                Surface(
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Inserir símbolo $label"
                            role = Role.Button
                        }
                        .clickable { onSymbol(latex) },
                    shape = PraveskaShapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Box(
                        modifier = Modifier.padding(
                            horizontal = 12.dp,
                            vertical = 10.dp,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

/** Desenha a árvore da equação como blocos aninhados tocáveis. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NodeView(
    node: EqNode,
    path: List<Int>,
    selectedPath: List<Int>,
    onSelect: (List<Int>) -> Unit,
    onChange: (EqNode) -> Unit,
    root: EqNode,
    slotLabel: String? = null,
) {
    val isSelected = path == selectedPath
    val isStructure = node !is EqNode.Text && node !is EqNode.Row
    val description = buildString {
        when {
            node is EqNode.Text -> {
                append("Espaço ")
                append(slotLabel ?: "de texto")
                if (node.latex.isNotBlank()) append(": ${node.latex}")
            }
            node is EqNode.Row -> append("Sequência de partes da equação")
            else -> append("Estrutura ${nodeLabel(node)}")
        }
        if (isSelected) append(", selecionado")
    }
    Surface(
        modifier = Modifier
            .semantics {
                contentDescription = description
                selected = isSelected
            }
            .clickable { onSelect(path) },
        shape = if (isStructure) PraveskaShapes.large else PraveskaShapes.medium,
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            path.size % 2 == 0 -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = if (isSelected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = BorderStroke(
            if (isSelected) 2.dp else 1.dp,
            if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Box(modifier = Modifier.padding(8.dp)) {
            when (node) {
                is EqNode.Text -> {
                    OutlinedTextField(
                        value = node.latex,
                        onValueChange = { newText ->
                            onSelect(path)
                            onChange(root.replaceAt(path, EqNode.Text(newText)))
                        },
                        placeholder = { Text("…") },
                        singleLine = true,
                        shape = PraveskaShapes.medium,
                        modifier = Modifier.widthIn(min = 72.dp, max = 200.dp)
                            .heightIn(min = 52.dp),
                        textStyle = MaterialTheme.typography.bodyMedium
                            .copy(fontFamily = FontFamily.Monospace),
                    )
                }
                is EqNode.Row -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        node.items.forEachIndexed { i, child ->
                            NodeView(
                                child, path + i, selectedPath,
                                onSelect, onChange, root,
                                slotLabel = node.slotLabels().getOrElse(i) { "" },
                            )
                        }
                    }
                }
                else -> {
                    Column {
                        SealChip(
                            text = nodeLabel(node)
                                .replaceFirstChar { it.uppercase() },
                            tone = if (isSelected) {
                                SealTone.PRIMARY
                            } else {
                                SealTone.NEUTRAL
                            },
                        )
                        node.children().forEachIndexed { i, child ->
                            val label = node.slotLabels().getOrElse(i) { "" }
                            Column(modifier = Modifier.padding(top = 8.dp)) {
                                if (label.isNotBlank()) {
                                    Text(
                                        label,
                                        style = PraveskaType.labelMediumEmphasized,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                }
                                NodeView(
                                    child, path + i, selectedPath,
                                    onSelect, onChange, root,
                                    slotLabel = label.ifBlank { null },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun nodeLabel(node: EqNode): String = when (node) {
    is EqNode.Frac -> "fração"
    is EqNode.Sqrt -> if (node.index == null) "raiz" else "raiz com índice"
    is EqNode.Sup -> "potência"
    is EqNode.Sub -> "índice"
    is EqNode.BigOp -> when (node.op) {
        "\\sum" -> "somatório"
        "\\int" -> "integral"
        "\\prod" -> "produtório"
        "\\lim" -> "limite"
        else -> node.op
    }
    is EqNode.Matrix -> "matriz ${node.rows}×${node.cols}"
    is EqNode.SystemEq -> "sistema"
    is EqNode.Paren -> "parênteses ${node.left} ${node.right}"
    else -> ""
}
