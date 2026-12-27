package br.praveska.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import br.praveska.data.Repository
import kotlinx.coroutines.launch
import br.praveska.model.Alternative
import br.praveska.model.DeletedQuestion
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.TfItem
import br.praveska.model.dragSwap
import br.praveska.model.moveItem
import br.praveska.model.newId
import br.praveska.model.questionPreview
import br.praveska.model.questionSeals
import br.praveska.model.removeQuestion
import br.praveska.model.toggleExpanded

/**
 * Aba Questões do editor (R2): lista preguiçosa própria (não rola mais por
 * fora), cartões conectados com selos e resumo, reordenação arrastando pela
 * alça (segurar e arrastar, troca ao vivo ao passar do centro do vizinho)
 * e alternativa acessível sempre visível — botões subir/descer no
 * cabeçalho. Excluir não pede confirmação: devolve o registro por
 * [onQuestionDeleted] para o EditorScreen mostrar o desfazer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionsTab(
    questions: List<Question>,
    onChange: (List<Question>) -> Unit,
    repository: Repository,
    onSendToBank: ((Question) -> Unit)? = null,
    onInsertFromBank: (() -> Unit)? = null,
    onUpdateBankOriginal: ((Question) -> Unit)? = null,
    onQuestionDeleted: ((DeletedQuestion) -> Unit)? = null,
) {
    var expandedId by remember { mutableStateOf<String?>(null) }
    val animated = PraveskaMotion.animationsEnabled()

    // Estado do arrastar: vive aqui, fora dos cartões, para sobreviver às
    // recomposições e às trocas de posição durante o gesto.
    val draggedIdState = remember { mutableStateOf<String?>(null) }
    // Último cartão arrastado: continua acima dos vizinhos enquanto o
    // deslocamento volta a zero depois de soltar.
    val lastDraggedIdState = remember { mutableStateOf<String?>(null) }
    val dragOffsetState = remember { mutableFloatStateOf(0f) }
    val heightsPx = remember { mutableStateMapOf<String, Float>() }
    val currentQuestions = rememberUpdatedState(questions)
    val currentOnChange = rememberUpdatedState(onChange)
    val gapPx = with(LocalDensity.current) { 2.dp.toPx() }

    // Durante o arrasto o cartão acompanha o dedo sem atraso (snapTo a cada
    // movimento); ao soltar, o deslocamento restante volta a zero com a
    // mola espacial. Lido só dentro do graphicsLayer do cartão.
    val dragTranslation = remember { Animatable(0f) }
    val dragScope = rememberCoroutineScope()

    fun addQuestion(question: Question) {
        onChange(questions + question)
        expandedId = question.id
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (questions.isEmpty()) {
            item(key = "vazio") {
                EmptyState(
                    title = "Nenhuma questão ainda",
                    message = "Adicione a primeira abaixo — múltipla escolha, " +
                        "verdadeiro/falso ou discursiva. A redação fica na aba Redação.",
                    actionLabel = "Criar múltipla escolha",
                    onAction = { addQuestion(Question.newMultipleChoice()) },
                )
            }
        }

        itemsIndexed(questions, key = { _, question -> question.id }) { index, question ->
            val isDragging = draggedIdState.value == question.id
            QuestionCard(
                number = index + 1,
                question = question,
                expanded = expandedId == question.id,
                onToggle = { expandedId = toggleExpanded(expandedId, question.id) },
                onChange = { updated ->
                    onChange(questions.map { if (it.id == question.id) updated else it })
                },
                onMoveUp = { onChange(moveItem(questions, index, index - 1)) },
                onMoveDown = { onChange(moveItem(questions, index, index + 1)) },
                onDuplicate = {
                    val copy = question.copy(
                        id = newId(),
                        bankId = null,
                        alternatives = question.alternatives.map { it.copy(id = newId()) },
                        tfItems = question.tfItems.map { it.copy(id = newId()) },
                    )
                    val list = questions.toMutableList()
                    list.add(index + 1, copy)
                    onChange(list)
                    expandedId = copy.id
                },
                onDelete = {
                    val (newList, deleted) = removeQuestion(questions, index)
                    onChange(newList)
                    if (expandedId == question.id) expandedId = null
                    if (deleted != null) onQuestionDeleted?.invoke(deleted)
                },
                repository = repository,
                onSendToBank = onSendToBank?.let { callback -> { callback(question) } },
                onUpdateBankOriginal = if (question.bankId != null) {
                    onUpdateBankOriginal?.let { callback -> { callback(question) } }
                } else {
                    null
                },
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = null,
                        fadeOutSpec = null,
                        placementSpec = PraveskaMotion.spatial<IntOffset>(animated),
                    )
                    .onSizeChanged { heightsPx[question.id] = it.height.toFloat() }
                    .zIndex(
                        if (isDragging || lastDraggedIdState.value == question.id) 1f else 0f,
                    )
                    .graphicsLayer {
                        // Leitura dentro do bloco: só a camada redesenha a
                        // cada movimento do dedo, sem recompor a lista.
                        if (isDragging || lastDraggedIdState.value == question.id) {
                            translationY = dragTranslation.value
                        }
                        if (isDragging) {
                            scaleX = 1.02f
                            scaleY = 1.02f
                            shadowElevation = 12.dp.toPx()
                        }
                    },
                position = connectedPosition(index, questions.size),
                canMoveUp = index > 0,
                canMoveDown = index < questions.lastIndex,
                showReorderControls = true,
                isDragging = isDragging,
                dragHandleModifier = Modifier.pointerInput(question.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            draggedIdState.value = question.id
                            lastDraggedIdState.value = question.id
                            dragOffsetState.floatValue = 0f
                            dragScope.launch { dragTranslation.snapTo(0f) }
                        },
                        onDragEnd = {
                            draggedIdState.value = null
                            dragOffsetState.floatValue = 0f
                            dragScope.launch {
                                dragTranslation.animateTo(
                                    0f,
                                    PraveskaMotion.spatial(animated),
                                )
                            }
                        },
                        onDragCancel = {
                            draggedIdState.value = null
                            dragOffsetState.floatValue = 0f
                            dragScope.launch {
                                dragTranslation.animateTo(
                                    0f,
                                    PraveskaMotion.spatial(animated),
                                )
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val list = currentQuestions.value
                            val currentIndex = list.indexOfFirst { it.id == question.id }
                            if (currentIndex >= 0) {
                                val fallback = heightsPx[question.id] ?: 0f
                                val heights = list.map { heightsPx[it.id] ?: fallback }
                                val (newIndex, compensated) = dragSwap(
                                    currentIndex = currentIndex,
                                    offsetPx = dragOffsetState.floatValue + dragAmount.y,
                                    heightsPx = heights,
                                    gapPx = gapPx,
                                )
                                dragOffsetState.floatValue = compensated
                                dragScope.launch { dragTranslation.snapTo(compensated) }
                                if (newIndex != currentIndex) {
                                    currentOnChange.value(
                                        moveItem(list, currentIndex, newIndex),
                                    )
                                }
                            }
                        },
                    )
                },
            )
        }

        item(key = "adicionar") {
            Column {
                Spacer(Modifier.height(14.dp))
                SectionTitle("Adicionar questão")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AddQuestionButton("Múltipla escolha") {
                        addQuestion(Question.newMultipleChoice())
                    }
                    AddQuestionButton("Verdadeiro/falso") {
                        addQuestion(Question.newTrueFalse())
                    }
                    AddQuestionButton("Discursiva") {
                        addQuestion(Question.newDiscursive())
                    }
                }
                if (onInsertFromBank != null) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onInsertFromBank,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Icon(
                            PraveskaIcons.Book,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Inserir do banco de questões")
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "A questão entra como cópia independente: editar aqui não " +
                            "altera o banco, a menos que você peça para atualizar o original.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddQuestionButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 52.dp),
    ) {
        Icon(PraveskaIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

/** Forma de um item do grupo conectado: cantos externos 20dp, internos 6dp. */
private fun connectedShape(position: ConnectedPosition): Shape = when (position) {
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
 * Cartão de uma questão: recolhido mostra número em selo cookie, selos
 * (tipo, valor, disciplina…) e trecho do enunciado; expandido edita no
 * lugar. Os parâmetros de reordenação têm padrão desligado porque o cartão
 * também é usado sozinho no editor do banco de questões, onde não há lista
 * para reordenar — lá só aparecem as ações do corpo expandido, como antes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionCard(
    number: Int,
    question: Question,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChange: (Question) -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    repository: Repository,
    onSendToBank: (() -> Unit)? = null,
    onUpdateBankOriginal: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    position: ConnectedPosition = ConnectedPosition.SINGLE,
    canMoveUp: Boolean = onMoveUp != null,
    canMoveDown: Boolean = onMoveDown != null,
    showReorderControls: Boolean = false,
    isDragging: Boolean = false,
    dragHandleModifier: Modifier? = null,
) {
    val animated = PraveskaMotion.animationsEnabled()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = connectedShape(position),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = if (isDragging) 10.dp else 0.dp,
        tonalElevation = if (isDragging) 4.dp else 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showReorderControls && dragHandleModifier != null) {
                    Box(
                        modifier = Modifier.size(48.dp)
                            .then(dragHandleModifier)
                            .semantics {
                                contentDescription =
                                    "Arrastar para reordenar a questão $number. " +
                                        "Segure e arraste, ou use os botões subir e descer."
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            PraveskaIcons.DragHandle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f)
                        .clickable { onToggle() }
                        .semantics {
                            contentDescription = if (expanded) {
                                "Recolher questão $number"
                            } else {
                                "Expandir questão $number"
                            }
                        }
                        .padding(vertical = 4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = PraveskaShapes.cookie,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    number.toString(),
                                    style = PraveskaType.titleMediumEmphasized,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            questionSeals(question).forEachIndexed { sealIndex, seal ->
                                SealChip(
                                    text = seal,
                                    tone = when {
                                        sealIndex == 0 -> SealTone.PRIMARY
                                        seal == "Do banco" -> SealTone.WARNING
                                        else -> SealTone.NEUTRAL
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        questionPreview(question),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                if (showReorderControls) {
                    IconButton(
                        onClick = { onMoveUp?.invoke() },
                        enabled = canMoveUp,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            PraveskaIcons.ArrowUp,
                            contentDescription = "Mover questão $number para cima",
                        )
                    }
                    IconButton(
                        onClick = { onMoveDown?.invoke() },
                        enabled = canMoveDown,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            PraveskaIcons.ArrowDown,
                            contentDescription = "Mover questão $number para baixo",
                        )
                    }
                }
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        if (expanded) PraveskaIcons.ExpandLess else PraveskaIcons.ExpandMore,
                        contentDescription = if (expanded) {
                            "Recolher questão $number"
                        } else {
                            "Expandir questão $number"
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (animated) {
                    expandVertically(PraveskaMotion.spatial<IntSize>()) +
                        fadeIn(PraveskaMotion.effects<Float>())
                } else {
                    expandVertically(tween(durationMillis = 0)) +
                        fadeIn(tween(durationMillis = 0))
                },
                exit = if (animated) {
                    shrinkVertically(PraveskaMotion.spatial<IntSize>()) +
                        fadeOut(PraveskaMotion.effects<Float>())
                } else {
                    shrinkVertically(tween(durationMillis = 0)) +
                        fadeOut(tween(durationMillis = 0))
                },
            ) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CardAction(
                            label = "Subir",
                            icon = PraveskaIcons.ArrowUp,
                            enabled = canMoveUp,
                            onClick = { onMoveUp?.invoke() },
                        )
                        CardAction(
                            label = "Descer",
                            icon = PraveskaIcons.ArrowDown,
                            enabled = canMoveDown,
                            onClick = { onMoveDown?.invoke() },
                        )
                        CardAction(
                            label = "Duplicar",
                            icon = PraveskaIcons.Copy,
                            onClick = onDuplicate,
                        )
                        CardAction(
                            label = "Excluir",
                            icon = PraveskaIcons.Delete,
                            danger = true,
                            onClick = onDelete,
                        )
                        if (onSendToBank != null) {
                            CardAction(
                                label = "Enviar ao banco",
                                icon = PraveskaIcons.Book,
                                onClick = onSendToBank,
                            )
                        }
                        if (onUpdateBankOriginal != null) {
                            CardAction(
                                label = "Atualizar original no banco",
                                icon = PraveskaIcons.Check,
                                onClick = onUpdateBankOriginal,
                            )
                        }
                    }
                    if (question.bankId != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Esta questão veio do banco. Editar aqui muda só a " +
                                "cópia desta avaliação.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    ContentEditor(
                        label = "Enunciado",
                        value = question.content,
                        onChange = { onChange(question.copy(content = it)) },
                        repository = repository,
                    )

                    when (question.type) {
                        QuestionType.MULTIPLE_CHOICE ->
                            MultipleChoiceEditor(question, onChange, repository)
                        QuestionType.TRUE_FALSE ->
                            TrueFalseEditor(question, onChange, repository)
                        QuestionType.DISCURSIVE ->
                            DiscursiveEditor(question, onChange, repository)
                    }

                    SectionTitle("Valor e classificação")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(
                            label = "Valor (pontos)",
                            value = question.value,
                            onChange = { onChange(question.copy(value = it)) },
                            modifier = Modifier.width(150.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledField(
                                label = "Disciplina",
                                value = question.subject,
                                onChange = { onChange(question.copy(subject = it)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledField(
                                label = "Conteúdo",
                                value = question.topic,
                                onChange = { onChange(question.copy(topic = it)) },
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledField(
                                label = "Habilidade (ex.: BNCC)",
                                value = question.skill,
                                onChange = { onChange(question.copy(skill = it)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LabeledField(
                        label = "Seção (cabeçalho que agrupa questões, ex.: Linguagens)",
                        value = question.section,
                        onChange = { onChange(question.copy(section = it)) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledField(
                                label = "Dificuldade",
                                value = question.difficulty,
                                onChange = { onChange(question.copy(difficulty = it)) },
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledField(
                                label = "Fonte",
                                value = question.source,
                                onChange = { onChange(question.copy(source = it)) },
                            )
                        }
                    }

                    ContentEditor(
                        label = "Resolução/comentário (só na versão do professor)",
                        value = question.resolution,
                        onChange = { onChange(question.copy(resolution = it)) },
                        repository = repository,
                        compact = true,
                    )
                }
            }
        }
    }
}

/** Ação do cartão expandido: delineada, ícone + texto, alvo de 48dp. */
@Composable
private fun CardAction(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp),
        border = if (danger) {
            BorderStroke(1.dp, semantic.danger)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        },
        colors = if (danger) {
            ButtonDefaults.outlinedButtonColors(
                contentColor = semantic.danger,
            )
        } else {
            ButtonDefaults.outlinedButtonColors()
        },
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
private fun MultipleChoiceEditor(
    question: Question,
    onChange: (Question) -> Unit,
    repository: Repository,
) {
    val semantic = LocalSemanticColors.current
    SectionTitle("Alternativas (marque a correta — pode ser mais de uma)")
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        question.alternatives.forEachIndexed { index, alternative ->
            val letter = 'A' + index
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = connectedShape(connectedPosition(index, question.alternatives.size)),
                color = if (alternative.correct) {
                    semantic.successContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (alternative.correct) {
                    semantic.onSuccessContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = PraveskaShapes.cookie,
                            color = if (alternative.correct) {
                                semantic.success
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (alternative.correct) {
                                semantic.onSuccess
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    letter.toString(),
                                    style = PraveskaType.titleSmallEmphasized,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (alternative.correct) {
                            SealChip(text = "✓ Correta", tone = SealTone.SUCCESS)
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.heightIn(min = 48.dp)
                                .clickable {
                                    onChange(
                                        question.copy(
                                            alternatives = question.alternatives
                                                .mapIndexed { i, a ->
                                                    if (i == index) {
                                                        a.copy(correct = !a.correct)
                                                    } else {
                                                        a
                                                    }
                                                },
                                        ),
                                    )
                                }
                                .padding(horizontal = 4.dp),
                        ) {
                            Checkbox(
                                checked = alternative.correct,
                                onCheckedChange = { checked ->
                                    onChange(
                                        question.copy(
                                            alternatives = question.alternatives
                                                .mapIndexed { i, a ->
                                                    if (i == index) {
                                                        a.copy(correct = checked)
                                                    } else {
                                                        a
                                                    }
                                                },
                                        ),
                                    )
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = semantic.success,
                                    checkmarkColor = semantic.onSuccess,
                                ),
                                modifier = Modifier.size(48.dp),
                            )
                            Text("Correta", style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(
                            onClick = {
                                onChange(
                                    question.copy(
                                        alternatives = question.alternatives
                                            .filterIndexed { i, _ -> i != index },
                                    ),
                                )
                            },
                            enabled = question.alternatives.size > 2,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                PraveskaIcons.Delete,
                                contentDescription = "Remover alternativa $letter",
                            )
                        }
                    }
                    ContentEditor(
                        label = "Alternativa $letter",
                        value = alternative.content,
                        onChange = { newContent ->
                            onChange(
                                question.copy(
                                    alternatives = question.alternatives.mapIndexed { i, a ->
                                        if (i == index) a.copy(content = newContent) else a
                                    },
                                ),
                            )
                        },
                        repository = repository,
                        compact = true,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = {
            onChange(question.copy(alternatives = question.alternatives + Alternative()))
        },
        enabled = question.alternatives.size < 8,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        Icon(PraveskaIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text("Alternativa (${question.alternatives.size}/8)")
    }
}

@Composable
private fun TrueFalseEditor(
    question: Question,
    onChange: (Question) -> Unit,
    repository: Repository,
) {
    SectionTitle("Itens e gabarito")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.weight(1f)) {
            LabeledField(
                label = "Rótulo do certo",
                value = question.tfTrueLabel,
                onChange = { onChange(question.copy(tfTrueLabel = it.take(3))) },
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            LabeledField(
                label = "Rótulo do errado",
                value = question.tfFalseLabel,
                onChange = { onChange(question.copy(tfFalseLabel = it.take(3))) },
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        question.tfItems.forEachIndexed { index, item ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = connectedShape(connectedPosition(index, question.tfItems.size)),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = PraveskaShapes.cookie,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    (index + 1).toString(),
                                    style = PraveskaType.titleSmallEmphasized,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Item ${index + 1} — gabarito:",
                            style = PraveskaType.bodyMediumEmphasized,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                onChange(
                                    question.copy(
                                        tfItems = question.tfItems
                                            .filterIndexed { i, _ -> i != index },
                                    ),
                                )
                            },
                            enabled = question.tfItems.size > 1,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                PraveskaIcons.Delete,
                                contentDescription = "Remover item ${index + 1}",
                            )
                        }
                    }
                    ChoiceChips(
                        options = listOf(
                            "true" to question.tfTrueLabel.ifBlank { "C" },
                            "false" to question.tfFalseLabel.ifBlank { "E" },
                        ),
                        selected = item.answer.toString(),
                        onSelect = { selected ->
                            onChange(
                                question.copy(
                                    tfItems = question.tfItems.mapIndexed { i, t ->
                                        if (i == index) t.copy(answer = selected == "true") else t
                                    },
                                ),
                            )
                        },
                    )
                    ContentEditor(
                        label = "Afirmação",
                        value = item.content,
                        onChange = { newContent ->
                            onChange(
                                question.copy(
                                    tfItems = question.tfItems.mapIndexed { i, t ->
                                        if (i == index) t.copy(content = newContent) else t
                                    },
                                ),
                            )
                        },
                        repository = repository,
                        compact = true,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = { onChange(question.copy(tfItems = question.tfItems + TfItem())) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        Icon(PraveskaIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text("Item")
    }
}

@Composable
private fun DiscursiveEditor(
    question: Question,
    onChange: (Question) -> Unit,
    repository: Repository,
) {
    SectionTitle("Espaço de resposta")
    IntStepper(
        label = "Linhas pautadas",
        value = question.discursiveLines,
        range = 1..40,
        onChange = { onChange(question.copy(discursiveLines = it)) },
    )
    Spacer(Modifier.height(4.dp))
    Text("Estilo da pauta", style = MaterialTheme.typography.bodyLarge)
    ChoiceChips(
        options = listOf(
            "lined" to "Pautado", "grid" to "Quadriculado", "blank" to "Em branco",
        ),
        selected = question.discursiveStyle,
        onSelect = { onChange(question.copy(discursiveStyle = it)) },
    )
    ContentEditor(
        label = "Critério de correção / resposta esperada (professor)",
        value = question.gradingCriteria,
        onChange = { onChange(question.copy(gradingCriteria = it)) },
        repository = repository,
        compact = true,
    )
}
