package br.praveska.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.praveska.data.Repository
import br.praveska.model.Assessment
import br.praveska.model.BankFilter
import br.praveska.model.BankQuestion
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.bankFacets
import br.praveska.model.bankSelectionInOrder
import br.praveska.model.filterBank
import br.praveska.model.plainText
import br.praveska.model.toggleBankSelection
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Banco de questões (redesign R1): busca em pílula e filtros em chips
 * roláveis por tipo, disciplina, série, habilidade, dificuldade e tag
 * (lógica de [filterBank]/[bankFacets], sem mudança). Criar direto no
 * banco, editar e excluir com desfazer (excluir nunca afeta avaliações).
 *
 * Modos de inserção:
 * - [onPick] (dentro do editor): cada cartão ganha o botão explícito
 *   "Inserir"; tocar no cartão continua editando, nunca insere.
 * - Seleção múltipla ("Selecionar várias"), quando [onPickMany] (dentro do
 *   editor) ou [onInsertIntoAssessment] (aba Banco, com [assessments] para
 *   escolher o destino) existe. Inserir sempre cria cópias independentes
 *   (quem chama usa `copyForAssessment`).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BankScreen(
    bank: List<BankQuestion>,
    repository: Repository,
    onSave: (BankQuestion) -> Unit,
    onDelete: (BankQuestion) -> Unit,
    onPick: ((BankQuestion) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    assessments: List<Assessment> = emptyList(),
    onInsertIntoAssessment: ((Assessment, List<BankQuestion>) -> Unit)? = null,
    onPickMany: ((List<BankQuestion>) -> Unit)? = null,
) {
    // Busca, filtros, modo de seleção e posição da lista sobrevivem à
    // troca de aba (e à morte do processo) via rememberSaveable.
    var search by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    var grade by rememberSaveable { mutableStateOf("") }
    var skill by rememberSaveable { mutableStateOf("") }
    var difficulty by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf("") }
    var typeName by rememberSaveable { mutableStateOf("") }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable(
        saver = listSaver(
            save = { it.value },
            restore = { mutableStateOf(it) },
        ),
    ) { mutableStateOf<List<String>>(emptyList()) }
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    var editing by remember { mutableStateOf<BankQuestion?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showDestinationSheet by remember { mutableStateOf(false) }

    val animationsEnabled = PraveskaMotion.animationsEnabled()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val fabExpanded by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.collapsedFraction < 0.5f }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val facets = remember(bank) { bank.bankFacets() }
    val filtered = remember(bank, search, subject, grade, skill, difficulty, tag, typeName) {
        bank.filterBank(
            BankFilter(
                search = search,
                subject = subject,
                grade = grade,
                skill = skill,
                difficulty = difficulty,
                type = typeName.takeIf { it.isNotEmpty() }
                    ?.let { runCatching { QuestionType.valueOf(it) }.getOrNull() },
                tag = tag,
            ),
        )
    }
    val filtersActive = search.isNotBlank() || subject.isNotEmpty() ||
        grade.isNotEmpty() || skill.isNotEmpty() || difficulty.isNotEmpty() ||
        tag.isNotEmpty() || typeName.isNotEmpty()

    val canSelectMany = onPickMany != null || onInsertIntoAssessment != null
    // Ids que saíram do banco não contam nem são inseridos.
    val selectedQuestions = remember(bank, selectedIds) {
        bankSelectionInOrder(bank, selectedIds.toSet())
    }

    fun clearFilters() {
        search = ""
        subject = ""
        grade = ""
        skill = ""
        difficulty = ""
        tag = ""
        typeName = ""
    }

    fun exitSelection() {
        selecting = false
        selectedIds = emptyList()
    }

    fun createQuestion(type: QuestionType) {
        val fresh = BankQuestion(
            question = when (type) {
                QuestionType.MULTIPLE_CHOICE -> Question.newMultipleChoice()
                QuestionType.TRUE_FALSE -> Question.newTrueFalse()
                QuestionType.DISCURSIVE -> Question.newDiscursive()
            },
        )
        onSave(fresh)
        editing = fresh
    }

    fun deleteWithUndo(item: BankQuestion) {
        selectedIds = selectedIds - item.id
        onDelete(item)
        scope.launch {
            // Uma exclusão nova substitui o snackbar anterior.
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Questão excluída do banco. Avaliações com cópias " +
                    "dela não foram afetadas.",
                actionLabel = "Desfazer",
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                // Mesmo id, mesmo conteúdo: volta ao lugar de antes.
                onSave(item)
            }
        }
    }

    fun insertSelected() {
        val chosen = selectedQuestions
        if (chosen.isEmpty()) return
        if (onPickMany != null) {
            onPickMany(chosen)
            exitSelection()
        } else if (onInsertIntoAssessment != null) {
            showDestinationSheet = true
        }
    }

    // Voltar do sistema: fecha o editor ou sai da seleção antes de sair
    // da tela.
    BackHandler(enabled = editing != null) { editing = null }
    BackHandler(enabled = editing == null && selecting) { exitSelection() }

    val current = editing
    if (current != null) {
        BankQuestionEditor(
            bank = current,
            repository = repository,
            onChange = { updated ->
                editing = updated
                onSave(updated.copy(updatedAt = System.currentTimeMillis()))
            },
            onBack = { editing = null },
        )
        return
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        when {
                            selecting && selectedQuestions.size == 1 ->
                                "1 selecionada"
                            selecting -> "${selectedQuestions.size} selecionadas"
                            onPick != null -> "Inserir do banco de questões"
                            else -> "Banco de questões"
                        },
                    )
                },
                navigationIcon = {
                    when {
                        selecting -> IconButton(onClick = { exitSelection() }) {
                            Icon(
                                imageVector = PraveskaIcons.Close,
                                contentDescription = "Sair da seleção",
                            )
                        }
                        onBack != null -> IconButton(onClick = onBack) {
                            Icon(
                                imageVector = PraveskaIcons.ArrowBack,
                                contentDescription = "Voltar",
                            )
                        }
                    }
                },
                actions = { HelpButton("banco") },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            // Na seleção, a ação principal é a barra de inserir; o FAB
            // sai de cena para não competir com ela.
            AnimatedVisibility(
                visible = !selecting,
                enter = fadeIn(PraveskaMotion.effects(animationsEnabled)) +
                    scaleIn(PraveskaMotion.spatialFast(animationsEnabled)),
                exit = fadeOut(PraveskaMotion.effects(animationsEnabled)) +
                    scaleOut(PraveskaMotion.spatialFast(animationsEnabled)),
            ) {
                ShrinkingFab(
                    label = "Nova questão",
                    expanded = fabExpanded,
                    onClick = { showCreateSheet = true },
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = selecting,
                enter = slideInVertically(
                    PraveskaMotion.spatial(animationsEnabled),
                ) { it } + fadeIn(PraveskaMotion.effects(animationsEnabled)),
                exit = slideOutVertically(
                    PraveskaMotion.spatial(animationsEnabled),
                ) { it } + fadeOut(PraveskaMotion.effects(animationsEnabled)),
            ) {
                SelectionBar(
                    selectedCount = selectedQuestions.size,
                    visibleCount = filtered.size,
                    needsDestination = onPickMany == null,
                    onSelectVisible = {
                        selectedIds =
                            (selectedIds + filtered.map { it.id }).distinct()
                    },
                    onClear = { selectedIds = emptyList() },
                    onExit = { exitSelection() },
                    onInsert = { insertSelected() },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // Respiro de 2dp entre os cartões conectados; os itens de
            // cabeçalho trazem o próprio espaçamento.
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                // Espaço para o FAB não cobrir o último cartão.
                bottom = padding.calculateBottomPadding() +
                    if (selecting) 16.dp else 96.dp,
            ),
        ) {
            item(key = "subtitle") {
                Column {
                    Text(
                        if (onPick != null) {
                            "Toque em Inserir para copiar a questão para a " +
                                "avaliação. Tocar no cartão edita o original " +
                                "do banco, sem mudar a avaliação."
                        } else {
                            "Questões reutilizáveis com tags. Inserir numa " +
                                "avaliação cria uma cópia independente; " +
                                "excluir daqui não afeta nenhuma avaliação."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
            item(key = "search") {
                Column {
                    SearchPill(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = "Buscar enunciado, alternativas e tags",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
            item(key = "filters") {
                Column {
                    FilterChipRow(
                        label = "Tipo",
                        options = listOf(
                            "" to "Todos",
                            "MULTIPLE_CHOICE" to "Múltipla escolha",
                            "TRUE_FALSE" to "Verdadeiro/falso",
                            "DISCURSIVE" to "Discursiva",
                        ),
                        selected = typeName,
                        onSelect = { typeName = it },
                    )
                    FacetChipRow("Disciplina", facets["subject"].orEmpty(), subject) {
                        subject = it
                    }
                    FacetChipRow("Série", facets["grade"].orEmpty(), grade) {
                        grade = it
                    }
                    FacetChipRow("Habilidade", facets["skill"].orEmpty(), skill) {
                        skill = it
                    }
                    FacetChipRow(
                        "Dificuldade",
                        facets["difficulty"].orEmpty(),
                        difficulty,
                    ) { difficulty = it }
                    FacetChipRow("Tag", facets["tag"].orEmpty(), tag) { tag = it }
                    Spacer(Modifier.height(4.dp))
                }
            }
            item(key = "count") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        when {
                            bank.isEmpty() -> "Nenhuma questão no banco"
                            filtered.size == bank.size && bank.size == 1 ->
                                "1 questão"
                            filtered.size == bank.size ->
                                "${bank.size} questões"
                            else -> "${filtered.size} de ${bank.size} questões"
                        },
                        style = PraveskaType.labelLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .padding(vertical = 12.dp),
                    )
                    AnimatedVisibility(
                        visible = filtersActive,
                        enter = fadeIn(PraveskaMotion.effects(animationsEnabled)),
                        exit = fadeOut(PraveskaMotion.effects(animationsEnabled)),
                    ) {
                        AssistChip(
                            onClick = { clearFilters() },
                            label = { Text("Limpar filtros") },
                            leadingIcon = {
                                Icon(
                                    imageVector = PraveskaIcons.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                    if (canSelectMany && !selecting && bank.isNotEmpty()) {
                        TextButton(
                            onClick = { selecting = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = PraveskaIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Selecionar várias")
                        }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    if (bank.isEmpty()) {
                        EmptyState(
                            title = "Banco vazio",
                            message = "Guarde aqui questões para reaproveitar " +
                                "em várias provas, com tags e busca. Você " +
                                "também pode enviar uma questão de dentro " +
                                "de uma avaliação.",
                            actionLabel = "Criar primeira questão",
                            onAction = { showCreateSheet = true },
                        )
                    } else {
                        EmptyState(
                            title = "Nada com esses filtros",
                            message = "Nenhuma questão do banco combina com " +
                                "a busca e os filtros atuais. Limpe a busca " +
                                "ou troque os filtros.",
                            actionLabel = "Limpar busca e filtros",
                            onAction = { clearFilters() },
                        )
                    }
                }
            } else {
                itemsIndexed(
                    filtered,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "bankQuestion" },
                ) { index, item ->
                    val position = connectedPosition(index, filtered.size)
                    val isSelected = item.id in selectedIds
                    ConnectedGroup(
                        modifier = Modifier.animateItem(
                            fadeInSpec = PraveskaMotion.effects(animationsEnabled),
                            placementSpec = PraveskaMotion.spatial(animationsEnabled),
                            fadeOutSpec = PraveskaMotion.effects(animationsEnabled),
                        ),
                    ) {
                        Item(
                            position = position,
                            modifier = Modifier
                                .then(
                                    if (selecting && isSelected) {
                                        Modifier.border(
                                            width = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = connectedShape(position),
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .semantics {
                                    val summary = item.question.content
                                        .plainText()
                                        .ifBlank { "(sem enunciado)" }
                                        .take(80)
                                    if (selecting) {
                                        role = Role.Checkbox
                                        toggleableState = if (isSelected) {
                                            ToggleableState.On
                                        } else {
                                            ToggleableState.Off
                                        }
                                        contentDescription = "Questão: $summary"
                                    } else {
                                        role = Role.Button
                                        contentDescription =
                                            "Editar questão: $summary"
                                    }
                                },
                            onClick = {
                                if (selecting) {
                                    selectedIds = toggleBankSelection(
                                        selectedIds.toSet(),
                                        item.id,
                                    ).toList()
                                } else {
                                    editing = item
                                }
                            },
                        ) {
                            BankCardContent(
                                bank = item,
                                selecting = selecting,
                                selected = isSelected,
                                animationsEnabled = animationsEnabled,
                                onToggleSelected = {
                                    selectedIds = toggleBankSelection(
                                        selectedIds.toSet(),
                                        item.id,
                                    ).toList()
                                },
                                onEdit = { editing = item },
                                onDelete = { deleteWithUndo(item) },
                                onPick = onPick?.let { pick -> { pick(item) } },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        ActionSheet(
            title = "Nova questão",
            actions = listOf(
                "Múltipla escolha" to {
                    showCreateSheet = false
                    createQuestion(QuestionType.MULTIPLE_CHOICE)
                },
                "Verdadeiro/falso" to {
                    showCreateSheet = false
                    createQuestion(QuestionType.TRUE_FALSE)
                },
                "Discursiva" to {
                    showCreateSheet = false
                    createQuestion(QuestionType.DISCURSIVE)
                },
            ),
            onDismiss = { showCreateSheet = false },
        )
    }

    if (showDestinationSheet && onInsertIntoAssessment != null) {
        DestinationSheet(
            count = selectedQuestions.size,
            assessments = assessments,
            onDismiss = { showDestinationSheet = false },
            onChoose = { destination ->
                val chosen = selectedQuestions
                showDestinationSheet = false
                onInsertIntoAssessment(destination, chosen)
                exitSelection()
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = if (chosen.size == 1) {
                            "1 questão inserida em " +
                                "“${destination.title.ifBlank { "Sem título" }}”."
                        } else {
                            "${chosen.size} questões inseridas em " +
                                "“${destination.title.ifBlank { "Sem título" }}”."
                        },
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                }
            },
        )
    }
}

/** Mesma forma que o [ConnectedGroup] usa, para a borda da seleção. */
private fun connectedShape(position: ConnectedPosition) = when (position) {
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
private fun FilterChipRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = PraveskaType.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 2.dp),
        )
        options.forEach { (value, optionLabel) ->
            val isSelected = selected == value
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(value) },
                label = { Text(optionLabel) },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = PraveskaIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
private fun FacetChipRow(
    label: String,
    values: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    // A linha some quando não há valores, mas continua se um filtro
    // ativo perdeu o valor (ex.: última questão da disciplina excluída),
    // para dar para desfazer o filtro nela mesma.
    if (values.isEmpty() && selected.isEmpty()) return
    val shown = if (selected.isNotEmpty() && selected !in values) {
        values + selected
    } else {
        values
    }
    FilterChipRow(
        label = label,
        options = listOf("" to "Todas") + shown.map { it to it },
        selected = selected,
        onSelect = onSelect,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BankCardContent(
    bank: BankQuestion,
    selecting: Boolean,
    selected: Boolean,
    animationsEnabled: Boolean,
    onToggleSelected: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPick: (() -> Unit)?,
) {
    val q = bank.question
    Row(verticalAlignment = Alignment.Top) {
        if (selecting) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggleSelected() },
                modifier = Modifier.semantics {
                    contentDescription = "Selecionar esta questão"
                },
            )
        }
        Column(
            modifier = Modifier.weight(1f)
                .animateContentSize(
                    animationSpec = PraveskaMotion.spatialFast(animationsEnabled),
                ),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (selecting && selected) {
                    SealChip("✓ Selecionada", tone = SealTone.PRIMARY)
                }
                SealChip(typeLabel(q.type), tone = SealTone.PRIMARY)
                if (q.subject.isNotBlank()) SealChip(q.subject.trim())
                if (bank.grade.isNotBlank()) SealChip(bank.grade.trim())
                if (q.skill.isNotBlank()) SealChip(q.skill.trim())
                if (q.difficulty.isNotBlank()) SealChip(q.difficulty.trim())
                bank.tags.forEach { tag -> SealChip("#$tag") }
                SealChip(formatValue(q.value))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                q.content.plainText().ifBlank { "(sem enunciado)" },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (!selecting) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        8.dp,
                        Alignment.End,
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = PraveskaIcons.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Excluir")
                    }
                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = PraveskaIcons.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Editar")
                    }
                    if (onPick != null) {
                        Button(
                            onClick = onPick,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = PraveskaIcons.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Inserir")
                        }
                    }
                }
            }
        }
    }
}

/** Barra inferior do modo de seleção: contador, atalhos e inserir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionBar(
    selectedCount: Int,
    visibleCount: Int,
    needsDestination: Boolean,
    onSelectVisible: () -> Unit,
    onClear: () -> Unit,
    onExit: () -> Unit,
    onInsert: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (selectedCount) {
                        0 -> "Nenhuma selecionada"
                        1 -> "1 selecionada"
                        else -> "$selectedCount selecionadas"
                    },
                    style = PraveskaType.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onExit,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Sair") }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = onSelectVisible,
                    enabled = visibleCount > 0,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Selecionar visíveis") }
                TextButton(
                    onClick = onClear,
                    enabled = selectedCount > 0,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Limpar") }
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onInsert,
                enabled = selectedCount > 0,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Icon(
                    imageVector = PraveskaIcons.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        selectedCount == 1 && needsDestination ->
                            "Inserir 1 questão…"
                        selectedCount == 1 -> "Inserir 1 questão"
                        needsDestination ->
                            "Inserir $selectedCount questões…"
                        else -> "Inserir $selectedCount questões"
                    },
                )
            }
        }
    }
}

/** Folha para escolher a avaliação de destino da inserção múltipla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DestinationSheet(
    count: Int,
    assessments: List<Assessment>,
    onDismiss: () -> Unit,
    onChoose: (Assessment) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                if (count == 1) {
                    "Inserir 1 questão em…"
                } else {
                    "Inserir $count questões em…"
                },
                style = PraveskaType.titleLargeEmphasized,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Entram como cópias independentes, no fim da avaliação. " +
                    "Editar o original no banco depois não muda as cópias.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            if (assessments.isEmpty()) {
                Text(
                    "Você ainda não tem nenhuma avaliação. Crie uma na " +
                        "aba Avaliações e volte aqui para inserir as " +
                        "questões selecionadas.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text("Entendi") }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(assessments, key = { it.id }) { assessment ->
                        val subtitle = listOf(
                            assessment.subject,
                            assessment.className,
                            if (assessment.questions.size == 1) {
                                "1 questão"
                            } else {
                                "${assessment.questions.size} questões"
                            },
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                        Surface(
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { onChoose(assessment) }
                                .semantics {
                                    role = Role.Button
                                    contentDescription =
                                        "Inserir em " +
                                            assessment.title
                                                .ifBlank { "Sem título" } +
                                            if (subtitle.isNotBlank()) {
                                                ", $subtitle"
                                            } else {
                                                ""
                                            }
                                },
                            shape = PraveskaShapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = 16.dp,
                                    vertical = 12.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        assessment.title.ifBlank { "Sem título" },
                                        style = PraveskaType.titleMediumEmphasized,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (subtitle.isNotBlank()) {
                                        Text(
                                            subtitle,
                                            style = MaterialTheme.typography
                                                .bodySmall,
                                            color = MaterialTheme.colorScheme
                                                .onSurfaceVariant,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = PraveskaIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme
                                        .onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun typeLabel(type: QuestionType): String = when (type) {
    QuestionType.MULTIPLE_CHOICE -> "Múltipla escolha"
    QuestionType.TRUE_FALSE -> "Verdadeiro/falso"
    QuestionType.DISCURSIVE -> "Discursiva"
}

private fun formatValue(value: Double): String {
    val number = String.format(Locale("pt", "BR"), "%.2f", value)
        .trimEnd('0')
        .trimEnd(',')
    return "$number ${if (value == 1.0) "ponto" else "pontos"}"
}

@Composable
private fun BankQuestionEditor(
    bank: BankQuestion,
    repository: Repository,
    onChange: (BankQuestion) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Banco de questões") }
            Text(
                "Editar questão do banco",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            "Salvar é automático. Avaliações com cópias desta questão não " +
                "mudam quando você edita o original.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledField(
                    label = "Série/ano",
                    value = bank.grade,
                    onChange = { onChange(bank.copy(grade = it)) },
                    hint = "ex.: 9º ano",
                )
            }
            Box(Modifier.weight(1f)) {
                LabeledField(
                    label = "Tags (separadas por vírgula)",
                    value = bank.tags.joinToString(", "),
                    onChange = { raw ->
                        onChange(
                            bank.copy(
                                tags = raw.split(",").map { it.trim() }
                                    .filter { it.isNotEmpty() },
                            ),
                        )
                    },
                    hint = "ex.: equações, revisão",
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(modifier = Modifier.fillMaxSize()) {
            androidx.compose.foundation.lazy.LazyColumn {
                item {
                    QuestionCard(
                        number = 1,
                        question = bank.question,
                        expanded = true,
                        onToggle = {},
                        onChange = { onChange(bank.copy(question = it)) },
                        onMoveUp = null,
                        onMoveDown = null,
                        onDuplicate = {},
                        onDelete = onBack,
                        repository = repository,
                    )
                    Spacer(Modifier.height(30.dp))
                }
            }
        }
    }
}

/** Diálogo de tags/série ao enviar uma questão da avaliação para o banco. */
@Composable
fun SendToBankDialog(
    question: Question,
    onDismiss: () -> Unit,
    onConfirm: (tags: List<String>, grade: String) -> Unit,
) {
    var tagsText by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enviar ao banco de questões") },
        text = {
            Column {
                Text(
                    question.content.plainText().ifBlank { "(sem enunciado)" }.take(120),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LabeledField(
                    label = "Tags (separadas por vírgula)",
                    value = tagsText,
                    onChange = { tagsText = it },
                    hint = "ex.: equações, revisão",
                )
                LabeledField(
                    label = "Série/ano",
                    value = grade,
                    onChange = { grade = it },
                    hint = "ex.: 9º ano",
                )
                Text(
                    "Entra como cópia no banco; a avaliação não muda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(
                    tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                    grade.trim(),
                )
            }) { Text("Enviar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
