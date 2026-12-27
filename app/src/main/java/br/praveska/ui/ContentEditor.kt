package br.praveska.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import br.praveska.data.Repository
import br.praveska.model.Content
import br.praveska.model.FormatState
import br.praveska.model.Segment
import br.praveska.model.formatState
import br.praveska.model.toggleLinePrefix
import br.praveska.model.toggleWrap

/**
 * Hospedeiro da barra de formatação flutuante (R2).
 *
 * O EditorScreen cria um host, provê via [LocalFormatBarHost] e desenha
 * `host.bar?.invoke()` sobreposto na parte inferior do editor (sobre o
 * teclado, com imePadding). O campo de texto focado registra a própria
 * barra aqui; ao perder o foco ou sair de composição, ele esconde a barra
 * — mas só se ainda for o dono, para não apagar a barra do campo que
 * acabou de ganhar foco. Sem host (ex.: banco de questões), a barra
 * aparece inline logo abaixo do campo focado.
 */
class FormatBarHost {
    var owner: Any? by mutableStateOf(null)
    var bar: (@Composable () -> Unit)? by mutableStateOf(null)

    fun show(owner: Any, bar: @Composable () -> Unit) {
        this.owner = owner
        this.bar = bar
    }

    fun hide(owner: Any) {
        if (this.owner === owner) {
            this.owner = null
            this.bar = null
        }
    }
}

val LocalFormatBarHost = compositionLocalOf<FormatBarHost?> { null }

/**
 * Editor de conteúdo rico: segmentos de texto (com barra de formatação
 * flutuante sobre o teclado), equação (dois modos) e imagem (galeria,
 * tamanho, alinhamento, legenda). Segmentos em cartões conectados.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContentEditor(
    label: String,
    value: Content,
    onChange: (Content) -> Unit,
    repository: Repository,
    compact: Boolean = false,
) {
    var editingEquation by remember { mutableStateOf<Int?>(null) }
    var pendingImageAt by remember { mutableStateOf<Int?>(null) }

    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val at = pendingImageAt
        pendingImageAt = null
        if (uri != null && at != null) {
            val imageId = repository.importImage(uri)
            if (imageId != null) {
                val newList = value.toMutableList()
                newList.add(at.coerceIn(0, newList.size), Segment.Image(imageId))
                onChange(newList)
            }
        }
    }

    fun addEquation() {
        onChange(value + Segment.Equation(""))
        editingEquation = value.size
    }

    fun addImage() {
        pendingImageAt = value.size
        imageLauncher.launch("image/*")
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = PraveskaType.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
        )
        if (value.isEmpty()) {
            Text(
                "Vazio. Adicione texto, equação ou imagem abaixo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            value.forEachIndexed { index, segment ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = connectedShape(connectedPosition(index, value.size)),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SealChip(
                                text = when (segment) {
                                    is Segment.Text -> "Texto"
                                    is Segment.Equation -> "Equação"
                                    is Segment.Image -> "Imagem"
                                },
                                tone = if (segment is Segment.Equation) {
                                    SealTone.PRIMARY
                                } else {
                                    SealTone.NEUTRAL
                                },
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val l = value.toMutableList()
                                            val tmp = l[index - 1]
                                            l[index - 1] = l[index]
                                            l[index] = tmp
                                            onChange(l)
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        PraveskaIcons.ArrowUp,
                                        contentDescription = "Mover segmento para cima",
                                        tint = if (index > 0) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < value.lastIndex) {
                                            val l = value.toMutableList()
                                            val tmp = l[index + 1]
                                            l[index + 1] = l[index]
                                            l[index] = tmp
                                            onChange(l)
                                        }
                                    },
                                    enabled = index < value.lastIndex,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        PraveskaIcons.ArrowDown,
                                        contentDescription = "Mover segmento para baixo",
                                        tint = if (index < value.lastIndex) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onChange(
                                            value.filterIndexed { i, _ -> i != index },
                                        )
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        PraveskaIcons.Delete,
                                        contentDescription = "Excluir segmento",
                                        tint = LocalSemanticColors.current.danger,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        when (segment) {
                            is Segment.Text -> TextSegmentEditor(
                                text = segment.text,
                                compact = compact,
                                onChange = { newText ->
                                    onChange(value.mapIndexed { i, s ->
                                        if (i == index) Segment.Text(newText) else s
                                    })
                                },
                                onAddEquation = { addEquation() },
                                onAddImage = { addImage() },
                            )
                            is Segment.Equation -> Column {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = PraveskaShapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    if (segment.latex.isBlank()) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth()
                                                .heightIn(min = 64.dp)
                                                .padding(12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                "Equação vazia. Toque em " +
                                                    "“Editar equação” para montar.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme
                                                    .onSurfaceVariant,
                                            )
                                        }
                                    } else {
                                        KatexPreview(
                                            latex = segment.latex,
                                            display = segment.display,
                                            modifier = Modifier.fillMaxWidth()
                                                .heightIn(min = 64.dp, max = 140.dp)
                                                .clip(PraveskaShapes.medium),
                                        )
                                    }
                                }
                                if (segment.latex.isNotBlank()) {
                                    Text(
                                        segment.latex,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { editingEquation = index },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(
                                        PraveskaIcons.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Editar equação")
                                }
                            }
                            is Segment.Image -> ImageSegmentEditor(
                                segment = segment,
                                repository = repository,
                                onChange = { newSeg ->
                                    onChange(value.mapIndexed { i, s ->
                                        if (i == index) newSeg else s
                                    })
                                },
                            )
                        }
                    }
                }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            OutlinedButton(
                onClick = { onChange(value + Segment.Text("")) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    PraveskaIcons.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Texto")
            }
            OutlinedButton(
                onClick = { addEquation() },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    PraveskaIcons.Equation,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Equação")
            }
            OutlinedButton(
                onClick = { addImage() },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    PraveskaIcons.Image,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Imagem")
            }
        }
        if (!compact) {
            Text(
                "Toque num texto e formate na barra sobre o teclado: negrito, " +
                    "itálico, sublinhado, lista e citação (toque de novo para " +
                    "desfazer). Também dá para escrever **negrito**, *itálico*, " +
                    "__sublinhado__, linha começando com \"- \" para lista e " +
                    "\"> \" para citação.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    editingEquation?.let { index ->
        val segment = value.getOrNull(index) as? Segment.Equation
        if (segment != null) {
            EquationEditorDialog(
                initial = segment,
                onDismiss = { editingEquation = null },
                onConfirm = { newEq ->
                    onChange(value.mapIndexed { i, s -> if (i == index) newEq else s })
                    editingEquation = null
                },
            )
        } else {
            editingEquation = null
        }
    }
}

/** Cantos conectados dos segmentos: externos 20dp, internos 6dp. */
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

@Composable
private fun TextSegmentEditor(
    text: String,
    compact: Boolean,
    onChange: (String) -> Unit,
    onAddEquation: () -> Unit,
    onAddImage: () -> Unit,
) {
    var tfv by remember { mutableStateOf(TextFieldValue(text)) }
    LaunchedEffect(text) {
        if (tfv.text != text) {
            tfv = TextFieldValue(text, TextRange(text.length))
        }
    }

    var focused by remember { mutableStateOf(false) }
    val owner = remember { Any() }
    val host = LocalFormatBarHost.current

    fun applyWrap(marker: String) {
        val result = toggleWrap(
            tfv.text, tfv.selection.min, tfv.selection.max, marker,
        )
        tfv = TextFieldValue(
            result.text,
            TextRange(result.selectionStart, result.selectionEnd),
        )
        onChange(result.text)
    }

    fun applyPrefix(prefix: String) {
        val result = toggleLinePrefix(
            tfv.text, tfv.selection.min, tfv.selection.max, prefix,
        )
        tfv = TextFieldValue(
            result.text,
            TextRange(result.selectionStart, result.selectionEnd),
        )
        onChange(result.text)
    }

    val state = formatState(tfv.text, tfv.selection.min, tfv.selection.max)

    // Com host, a barra mora sobreposta sobre o teclado no EditorScreen.
    // Re-registrar a cada recomposição mantém estado ativo e callbacks
    // frescos (seleção/texto atuais) sem o campo ler host.bar.
    if (host != null) {
        SideEffect {
            if (focused) {
                host.show(owner) {
                    FormatBar(
                        state = state,
                        onWrap = { applyWrap(it) },
                        onPrefix = { applyPrefix(it) },
                        onAddEquation = onAddEquation,
                        onAddImage = onAddImage,
                    )
                }
            }
        }
        DisposableEffect(host, owner) {
            onDispose { host.hide(owner) }
        }
    }

    Column {
        OutlinedTextField(
            value = tfv,
            onValueChange = {
                tfv = it
                onChange(it.text)
            },
            placeholder = { Text("Escreva aqui…") },
            shape = PraveskaShapes.medium,
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = if (compact) 52.dp else 76.dp)
                .onFocusChanged { focusState ->
                    focused = focusState.isFocused
                    if (!focusState.isFocused) host?.hide(owner)
                },
        )
        // Sem host (ex.: banco de questões): barra inline abaixo do campo.
        if (host == null) {
            val animated = PraveskaMotion.animationsEnabled()
            AnimatedVisibility(
                visible = focused,
                enter = if (animated) {
                    expandVertically(PraveskaMotion.spatial()) +
                        fadeIn(PraveskaMotion.effects())
                } else {
                    expandVertically(tween(0)) + fadeIn(tween(0))
                },
                exit = if (animated) {
                    shrinkVertically(PraveskaMotion.spatial()) +
                        fadeOut(PraveskaMotion.effects())
                } else {
                    shrinkVertically(tween(0)) + fadeOut(tween(0))
                },
            ) {
                Column {
                    Spacer(Modifier.height(6.dp))
                    FormatBar(
                        state = state,
                        onWrap = { applyWrap(it) },
                        onPrefix = { applyPrefix(it) },
                        onAddEquation = onAddEquation,
                        onAddImage = onAddImage,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Barra de formatação em pílula. Botões com clickable normal, sem pedir
 * foco, para o toque não roubar o foco (nem fechar o teclado) do campo.
 */
@Composable
private fun FormatBar(
    state: FormatState,
    onWrap: (String) -> Unit,
    onPrefix: (String) -> Unit,
    onAddEquation: () -> Unit,
    onAddImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = PraveskaShapes.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        tonalElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FormatBarButton(
                description = "Negrito",
                active = state.bold,
                onClick = { onWrap("**") },
            ) { color ->
                Text(
                    "B",
                    style = MaterialTheme.typography.titleMedium
                        .copy(fontWeight = FontWeight.Bold),
                    color = color,
                )
            }
            FormatBarButton(
                description = "Itálico",
                active = state.italic,
                onClick = { onWrap("*") },
            ) { color ->
                Text(
                    "I",
                    style = MaterialTheme.typography.titleMedium
                        .copy(fontStyle = FontStyle.Italic),
                    color = color,
                )
            }
            FormatBarButton(
                description = "Sublinhado",
                active = state.underline,
                onClick = { onWrap("__") },
            ) { color ->
                Text(
                    "U",
                    style = MaterialTheme.typography.titleMedium
                        .copy(textDecoration = TextDecoration.Underline),
                    color = color,
                )
            }
            FormatBarButton(
                description = "Lista",
                active = state.list,
                onClick = { onPrefix("- ") },
            ) { color ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        PraveskaIcons.FormatList,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Lista",
                        style = PraveskaType.labelLargeEmphasized,
                        color = color,
                    )
                }
            }
            FormatBarButton(
                description = "Citação",
                active = state.quote,
                onClick = { onPrefix("> ") },
            ) { color ->
                Icon(
                    PraveskaIcons.FormatQuote,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp),
                )
            }
            FormatBarButton(
                description = "Adicionar equação",
                active = false,
                onClick = onAddEquation,
            ) { color ->
                Icon(
                    PraveskaIcons.Equation,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp),
                )
            }
            FormatBarButton(
                description = "Adicionar imagem",
                active = false,
                onClick = onAddImage,
            ) { color ->
                Icon(
                    PraveskaIcons.Image,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun FormatBarButton(
    description: String,
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = PraveskaShapes.pill,
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        contentColor = contentColor,
        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
                selected = active
            }
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            content(contentColor)
        }
    }
}

@Composable
private fun ImageSegmentEditor(
    segment: Segment.Image,
    repository: Repository,
    onChange: (Segment.Image) -> Unit,
) {
    val bitmap = remember(segment.imageId) {
        val file = repository.imageFile(segment.imageId)
        if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }
    Column {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = segment.caption.ifBlank { "Imagem da questão" },
                modifier = Modifier.fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(PraveskaShapes.medium),
            )
        } else {
            val semantic = LocalSemanticColors.current
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
                shape = PraveskaShapes.medium,
                color = semantic.dangerContainer,
                contentColor = semantic.onDangerContainer,
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        PraveskaIcons.Image,
                        contentDescription = null,
                        tint = semantic.onDangerContainer,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Imagem não encontrada",
                        style = PraveskaType.bodyMediumEmphasized,
                        color = semantic.onDangerContainer,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Tamanho",
            style = PraveskaType.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
        ChoiceChips(
            options = listOf(
                "small" to "Pequena", "medium" to "Média",
                "large" to "Grande", "full" to "Largura total",
            ),
            selected = segment.size,
            onSelect = { onChange(segment.copy(size = it)) },
        )
        Text(
            "Alinhamento",
            style = PraveskaType.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 6.dp),
        )
        ChoiceChips(
            options = listOf(
                "left" to "Esquerda", "center" to "Centro", "right" to "Direita",
            ),
            selected = segment.align,
            onSelect = { onChange(segment.copy(align = it)) },
        )
        LabeledField(
            label = "Legenda",
            value = segment.caption,
            onChange = { onChange(segment.copy(caption = it)) },
        )
        LabeledField(
            label = "Fonte",
            value = segment.source,
            onChange = { onChange(segment.copy(source = it)) },
        )
    }
}
