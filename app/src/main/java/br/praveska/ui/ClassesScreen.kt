package br.praveska.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.praveska.model.Assessment
import br.praveska.model.CorrectionResult
import br.praveska.model.Grading
import br.praveska.model.Reports
import br.praveska.model.SchoolClass
import br.praveska.model.Student
import br.praveska.model.StudentImportPreview
import br.praveska.model.classAveragePercent
import br.praveska.model.previewStudentImport
import br.praveska.model.studentResultsFor
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Turmas e alunos (Fase 3, visual R1 do redesign Expressive): cadastro
 * opcional que convive com o modo avulso. Lista com barra superior grande
 * que colapsa, busca em pílula e cartões conectados com selo-forma;
 * detalhe com resumo, alunos em grupo conectado, histórico em linha do
 * tempo e médias por avaliação com barra proporcional. Importação
 * (colar lista ou arquivo CSV/texto) sempre passa por prévia: quem entra
 * e quem já está na turma, antes de confirmar. Cartões pré-impressos são
 * gerados da lista na aba Cartão-resposta da avaliação.
 *
 * Estado que sobrevive à troca de aba (rememberSaveable): turma aberta,
 * busca, rolagem das listas, aluno com histórico aberto e o texto colado.
 */
@Composable
fun ClassesScreen(
    assessments: List<Assessment>,
    classes: List<SchoolClass>,
    results: List<CorrectionResult>,
    onSaveClass: (SchoolClass) -> Unit,
    onDeleteClass: (SchoolClass) -> Unit,
    onResultsChanged: (List<CorrectionResult>) -> Unit,
) {
    var selectedId by rememberSaveable(key = "classes-selected-id") {
        mutableStateOf<String?>(null)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val selected = classes.firstOrNull { it.id == selectedId }

    if (selected == null) {
        ClassList(
            assessments = assessments,
            classes = classes,
            results = results,
            snackbarHostState = snackbarHostState,
            onOpen = { selectedId = it.id },
            onCreate = {
                val fresh = SchoolClass(name = "Nova turma")
                onSaveClass(fresh)
                selectedId = fresh.id
            },
        )
        return
    }

    ClassDetail(
        schoolClass = selected,
        assessments = assessments,
        results = results,
        snackbarHostState = snackbarHostState,
        onBack = { selectedId = null },
        onSave = { updated ->
            onSaveClass(updated.copy(updatedAt = System.currentTimeMillis()))
        },
        onDelete = {
            // Excluir não toca nas correções (continuam guardadas como
            // avulsas), então desfazer é seguro: salvar a mesma turma, com
            // o mesmo id, religa alunos e correções como estavam.
            val deleted = selected
            onDeleteClass(deleted)
            selectedId = null
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val outcome = snackbarHostState.showSnackbar(
                    message = "Turma excluída. As correções continuam " +
                        "guardadas como avulsas.",
                    actionLabel = "Desfazer",
                    duration = SnackbarDuration.Long,
                )
                if (outcome == SnackbarResult.ActionPerformed) {
                    onSaveClass(deleted)
                }
            }
        },
        onResultsChanged = onResultsChanged,
    )
}

// ------------------------------------------------------------------ lista

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassList(
    assessments: List<Assessment>,
    classes: List<SchoolClass>,
    results: List<CorrectionResult>,
    snackbarHostState: SnackbarHostState,
    onOpen: (SchoolClass) -> Unit,
    onCreate: () -> Unit,
) {
    var query by rememberSaveable(key = "classes-search") { mutableStateOf("") }
    val listState = rememberSaveable(
        saver = LazyListState.Saver,
        key = "classes-list-scroll",
    ) { LazyListState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        rememberTopAppBarState(),
    )
    // FAB estendido no topo, encolhido depois que a lista rola.
    val fabExpanded by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset < 48
        }
    }
    val filtered = remember(classes, query) {
        val needle = normalizeSearch(query)
        if (needle.isEmpty()) {
            classes
        } else {
            classes.filter { normalizeSearch(it.name).contains(needle) }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Turmas") },
                actions = { HelpButton("turmas") },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor =
                        MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ShrinkingFab(
                label = "Nova turma",
                expanded = fabExpanded,
                onClick = onCreate,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                // Respiro para o FAB não cobrir o último cartão.
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "subtitle") {
                Text(
                    "Cadastro opcional: com turma, os cartões podem sair " +
                        "pré-impressos com nome e código e o histórico de " +
                        "notas fica organizado. Sem cadastro, a correção " +
                        "avulsa funciona do mesmo jeito e pode ser " +
                        "aproveitada depois.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item(key = "search") {
                SearchPill(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Buscar turma pelo nome",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            when {
                classes.isEmpty() -> item(key = "empty") {
                    EmptyState(
                        title = "Nenhuma turma ainda",
                        message = "Com turma cadastrada, os cartões saem " +
                            "pré-impressos com nome e código e o histórico " +
                            "de notas fica organizado. Sem cadastro, a " +
                            "correção avulsa funciona igual.",
                        actionLabel = "Criar primeira turma",
                        onAction = onCreate,
                    )
                }
                filtered.isEmpty() -> item(key = "no-result") {
                    EmptyState(
                        title = "Nenhuma turma encontrada",
                        message = "Nenhuma turma tem \"${query.trim()}\" " +
                            "no nome. Confira a busca ou crie uma turma nova.",
                        actionLabel = "Limpar busca",
                        onAction = { query = "" },
                    )
                }
                else -> item(key = "classes") {
                    ConnectedGroup(modifier = Modifier.fillMaxWidth()) {
                        filtered.forEachIndexed { index, schoolClass ->
                            Item(
                                position = connectedPosition(
                                    index,
                                    filtered.size,
                                ),
                                modifier = Modifier.semantics(
                                    mergeDescendants = true,
                                ) {
                                    role = Role.Button
                                    contentDescription =
                                        classRowDescription(
                                            schoolClass,
                                            assessments,
                                            results,
                                        )
                                },
                                onClick = { onOpen(schoolClass) },
                            ) {
                                ClassRow(
                                    schoolClass = schoolClass,
                                    corrections = results.count {
                                        it.classId == schoolClass.id
                                    },
                                    averagePercent = classAveragePercent(
                                        schoolClass,
                                        assessments,
                                        results,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassRow(
    schoolClass: SchoolClass,
    corrections: Int,
    averagePercent: Double?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        // Selo-forma da turma: cookie com as iniciais, sempre o mesmo
        // para turmas (identidade, não enfeite aleatório).
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(PraveskaShapes.cookie)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initialsOf(schoolClass.name),
                style = PraveskaType.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                schoolClass.name.ifBlank { "Turma sem nome" },
                style = PraveskaType.titleMediumEmphasized,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${plural(schoolClass.students.size, "aluno", "alunos")} · " +
                    plural(corrections, "correção", "correções"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = PraveskaType.tabularBody,
            )
            if (averagePercent != null) {
                Spacer(Modifier.height(6.dp))
                SealChip(
                    text = "média ${averagePercent.roundToInt()}%",
                    tone = SealTone.PRIMARY,
                )
            }
        }
        Icon(
            imageVector = PraveskaIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun classRowDescription(
    schoolClass: SchoolClass,
    assessments: List<Assessment>,
    results: List<CorrectionResult>,
): String {
    val corrections = results.count { it.classId == schoolClass.id }
    val average = classAveragePercent(schoolClass, assessments, results)
    val base = "Turma ${schoolClass.name.ifBlank { "sem nome" }}, " +
        "${plural(schoolClass.students.size, "aluno", "alunos")}, " +
        plural(corrections, "correção", "correções")
    return if (average != null) {
        "$base, média ${average.roundToInt()} por cento. Toque para abrir."
    } else {
        "$base. Toque para abrir."
    }
}

// ---------------------------------------------------------------- detalhe

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ClassDetail(
    schoolClass: SchoolClass,
    assessments: List<Assessment>,
    results: List<CorrectionResult>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSave: (SchoolClass) -> Unit,
    onDelete: () -> Unit,
    onResultsChanged: (List<CorrectionResult>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var pasting by rememberSaveable(key = "classes-pasting-${schoolClass.id}") {
        mutableStateOf(false)
    }
    var pasteText by rememberSaveable(key = "classes-paste-${schoolClass.id}") {
        mutableStateOf("")
    }
    var historyStudentId by rememberSaveable(
        key = "classes-history-${schoolClass.id}",
    ) { mutableStateOf<String?>(null) }
    val listState = rememberSaveable(
        saver = LazyListState.Saver,
        key = "classes-detail-scroll-${schoolClass.id}",
    ) { LazyListState() }
    // Prévia aguardando confirmação; não é saveable de propósito: se a
    // tela sair de cena, nada foi importado e o fluxo recomeça limpo.
    var preview by remember { mutableStateOf<StudentImportPreview?>(null) }

    fun addStudent() {
        onSave(
            schoolClass.copy(
                students = schoolClass.students + Student(name = "Novo aluno"),
            ),
        )
    }

    fun startImport(text: String): Boolean {
        val parsed = Reports.parseStudents(text)
        if (parsed.isEmpty()) {
            Toast.makeText(
                context,
                "Não encontrei alunos nesse texto. Cole um nome por linha " +
                    "ou um CSV com nome e código.",
                Toast.LENGTH_LONG,
            ).show()
            return false
        }
        preview = previewStudentImport(schoolClass.students, parsed)
        return true
    }

    fun confirmImport(confirmed: StudentImportPreview) {
        val updated = schoolClass.copy(
            students = schoolClass.students + confirmed.newStudents,
        )
        onSave(updated)
        // Aproveita correções avulsas já feitas para esses alunos.
        val adopted = Grading.adoptLoose(results, updated)
        if (adopted != results) onResultsChanged(adopted)
        preview = null
        val imported = plural(
            confirmed.newStudents.size,
            "aluno importado",
            "alunos importados",
        )
        val ignored = if (confirmed.duplicates.isEmpty()) {
            ""
        } else {
            " ${plural(confirmed.duplicates.size, "duplicado ignorado", "duplicados ignorados")}."
        }
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = "$imported.$ignored",
                duration = SnackbarDuration.Short,
            )
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            Thread {
                val text = try {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                } catch (t: Throwable) {
                    null
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (text != null) {
                        startImport(text)
                    } else {
                        Toast.makeText(
                            context, "Não consegui ler esse arquivo.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }.start()
        }
    }

    val classCorrections = results.count { it.classId == schoolClass.id }
    val averagePercent = classAveragePercent(schoolClass, assessments, results)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        schoolClass.name.ifBlank { "Turma sem nome" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = PraveskaIcons.ArrowBack,
                            contentDescription = "Voltar para a lista de turmas",
                        )
                    }
                },
                actions = { HelpButton("turmas") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor =
                        MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            // Cabeçalho fixo: nome editável e as três formas de colocar
            // aluno na turma, sempre alcançáveis sem rolar. O campo fica
            // abaixo da barra (dentro dela, o rótulo seria cortado).
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                LabeledField("Nome da turma", schoolClass.name, { name ->
                    onSave(schoolClass.copy(name = name))
                })
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { addStudent() },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = PraveskaIcons.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Adicionar aluno")
                    }
                    OutlinedButton(
                        onClick = { pasting = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = PraveskaIcons.Copy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Colar lista")
                    }
                    OutlinedButton(
                        onClick = { fileLauncher.launch("*/*") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = PraveskaIcons.Import,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Importar arquivo")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "O código é a matrícula que sai no cartão pré-impresso " +
                        "e que o aluno preenche nas bolhas no modo genérico. " +
                        "Importar aceita CSV ou texto, um aluno por linha, " +
                        "e mostra uma prévia antes de confirmar.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = padding.calculateBottomPadding() + 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "summary") {
                    ClassSummary(
                        students = schoolClass.students.size,
                        corrections = classCorrections,
                        averagePercent = averagePercent,
                    )
                }

                item(key = "students-title") {
                    SectionTitle(
                        "Alunos (${schoolClass.students.size})",
                    )
                }
                if (schoolClass.students.isEmpty()) {
                    item(key = "students-empty") {
                        Column {
                            EmptyState(
                                title = "Nenhum aluno ainda",
                                message = "Adicione um a um, cole a lista " +
                                    "da turma ou importe um arquivo CSV " +
                                    "ou de texto. Você confere quem entra " +
                                    "antes de confirmar a importação.",
                                actionLabel = "Adicionar aluno",
                                onAction = { addStudent() },
                            )
                            FlowRow(
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { pasting = true },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(
                                        imageVector = PraveskaIcons.Copy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Colar lista")
                                }
                                OutlinedButton(
                                    onClick = { fileLauncher.launch("*/*") },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(
                                        imageVector = PraveskaIcons.Import,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Importar arquivo")
                                }
                            }
                        }
                    }
                } else {
                    item(key = "students") {
                        ConnectedGroup(modifier = Modifier.fillMaxWidth()) {
                            schoolClass.students.forEachIndexed { index, student ->
                                Item(
                                    position = connectedPosition(
                                        index,
                                        schoolClass.students.size,
                                    ),
                                ) {
                                    StudentRow(
                                        student = student,
                                        studentResults = studentResultsFor(
                                            student,
                                            schoolClass.id,
                                            results,
                                        ),
                                        assessments = assessments,
                                        historyOpen =
                                            historyStudentId == student.id,
                                        onToggleHistory = {
                                            historyStudentId =
                                                if (historyStudentId == student.id) {
                                                    null
                                                } else {
                                                    student.id
                                                }
                                        },
                                        onRename = { name ->
                                            onSave(
                                                schoolClass.copy(
                                                    students = schoolClass.students
                                                        .map {
                                                            if (it.id == student.id) {
                                                                it.copy(name = name)
                                                            } else {
                                                                it
                                                            }
                                                        },
                                                ),
                                            )
                                        },
                                        onRecode = { code ->
                                            onSave(
                                                schoolClass.copy(
                                                    students = schoolClass.students
                                                        .map {
                                                            if (it.id == student.id) {
                                                                it.copy(code = code)
                                                            } else {
                                                                it
                                                            }
                                                        },
                                                ),
                                            )
                                        },
                                        onRemove = {
                                            if (historyStudentId == student.id) {
                                                historyStudentId = null
                                            }
                                            onSave(
                                                schoolClass.copy(
                                                    students = schoolClass.students
                                                        .filter {
                                                            it.id != student.id
                                                        },
                                                ),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "add-student-end") {
                        OutlinedButton(
                            onClick = { addStudent() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = PraveskaIcons.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Adicionar aluno")
                        }
                    }
                }

                item(key = "averages") {
                    ClassAverages(
                        schoolClass = schoolClass,
                        assessments = assessments,
                        results = results,
                    )
                }

                item(key = "delete") {
                    Column {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(
                                imageVector = PraveskaIcons.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Excluir turma")
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "As correções já feitas continuam guardadas " +
                                "como avulsas.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }

    if (pasting) {
        AlertDialog(
            onDismissRequest = { pasting = false },
            title = { Text("Colar lista de alunos") },
            text = {
                Column {
                    Text(
                        "Um aluno por linha: só o nome, ou código e nome " +
                            "separados por ; , ou tabulação. Cabeçalho " +
                            "(nome;código) é reconhecido. Na próxima tela " +
                            "você confere quem entra e quem já está na " +
                            "turma antes de confirmar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = { pasteText = it },
                        label = { Text("Lista de alunos") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        // Sem aluno reconhecido, o diálogo fica aberto
                        // para corrigir o texto; a mensagem é a de hoje.
                        if (startImport(pasteText)) {
                            pasting = false
                            pasteText = ""
                        }
                    },
                    enabled = pasteText.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Ver prévia") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pasting = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Cancelar") }
            },
        )
    }

    preview?.let { current ->
        ImportPreviewSheet(
            preview = current,
            onConfirm = { confirmImport(current) },
            onDismiss = { preview = null },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Excluir turma?") },
            text = {
                Text(
                    "A turma e seus alunos saem do cadastro. As correções " +
                        "já feitas continuam guardadas como avulsas. " +
                        "Depois de excluir, dá para desfazer pelo aviso " +
                        "na lista de turmas.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDelete = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun ClassSummary(
    students: Int,
    corrections: Int,
    averagePercent: Double?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PraveskaShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.Top,
        ) {
            SummaryStat(
                value = students.toString(),
                label = if (students == 1) "aluno" else "alunos",
            )
            SummaryStat(
                value = corrections.toString(),
                label = if (corrections == 1) "correção" else "correções",
            )
            Spacer(Modifier.weight(1f))
            if (averagePercent != null) {
                HeroNumber(
                    value = "${averagePercent.roundToInt()}%",
                    label = "média da turma",
                )
            } else {
                SummaryStat(value = "—", label = "média da turma")
            }
        }
    }
}

@Composable
private fun SummaryStat(value: String, label: String) {
    Column {
        Text(
            value,
            style = PraveskaType.titleLargeEmphasized
                .copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ----------------------------------------------------------------- alunos

@Composable
private fun StudentRow(
    student: Student,
    studentResults: List<CorrectionResult>,
    assessments: List<Assessment>,
    historyOpen: Boolean,
    onToggleHistory: () -> Unit,
    onRename: (String) -> Unit,
    onRecode: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val animationsEnabled = PraveskaMotion.animationsEnabled()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1.6f)) {
                LabeledField("Nome", student.name, onRename)
            }
            Box(Modifier.weight(1f)) {
                LabeledField("Código", student.code, onRecode)
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${plural(studentResults.size, "nota", "notas")} no histórico",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = PraveskaType.tabularBody,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onToggleHistory,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(if (historyOpen) "Ocultar histórico" else "Histórico")
            }
            TextButton(
                onClick = onRemove,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Icon(
                    imageVector = PraveskaIcons.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Remover")
            }
        }
        AnimatedVisibility(
            visible = historyOpen,
            enter = expandVertically(
                animationSpec = PraveskaMotion.spatial(animationsEnabled),
            ) + fadeIn(
                animationSpec = PraveskaMotion.effects(animationsEnabled),
            ),
            exit = shrinkVertically(
                animationSpec = PraveskaMotion.spatial(animationsEnabled),
            ) + fadeOut(
                animationSpec = PraveskaMotion.effects(animationsEnabled),
            ),
        ) {
            StudentHistory(
                studentResults = studentResults,
                assessments = assessments,
            )
        }
    }
}

/** Histórico do aluno em linha do tempo simples, mais recente primeiro. */
@Composable
private fun StudentHistory(
    studentResults: List<CorrectionResult>,
    assessments: List<Assessment>,
) {
    val dateFormat = remember {
        SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp),
    ) {
        if (studentResults.isEmpty()) {
            Text(
                "Nenhuma correção ainda para este aluno.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            return@Column
        }
        studentResults.forEachIndexed { index, result ->
            val assessment = assessments.firstOrNull {
                it.id == result.assessmentId
            }
            val title = assessment?.title ?: "Avaliação removida"
            val date = if (result.updatedAt > 0) {
                dateFormat.format(Date(result.updatedAt))
            } else {
                "data não registrada"
            }
            val grade = if (assessment != null) {
                "nota ${Grading.fmt(Grading.finalScore(assessment, result))}" +
                    " de ${Grading.fmt(Grading.maxScore(assessment))}"
            } else {
                "nota —"
            }
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(20.dp),
                ) {
                    Spacer(Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    if (index < studentResults.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .weight(1f)
                                .background(
                                    MaterialTheme.colorScheme.outlineVariant,
                                ),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.padding(bottom = 14.dp)) {
                    Text(
                        title,
                        style = PraveskaType.titleSmallEmphasized,
                    )
                    Text(
                        "$date · versão ${result.version} · $grade",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = PraveskaType.tabularBody,
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------- médias

@Composable
private fun ClassAverages(
    schoolClass: SchoolClass,
    assessments: List<Assessment>,
    results: List<CorrectionResult>,
) {
    Column {
        SectionTitle("Médias da turma por avaliação")
        val byAssessment = results
            .filter { it.classId == schoolClass.id }
            .groupBy { it.assessmentId }
        if (byAssessment.isEmpty()) {
            EmptyState(
                title = "Nenhuma correção desta turma ainda",
                message = "Corrija na aba Correção escolhendo esta turma " +
                    "e as médias por avaliação aparecem aqui.",
            )
            return@Column
        }
        // Mais recente primeiro; avaliações removidas não têm média
        // calculável e ficam fora, como antes.
        val rows = byAssessment.entries
            .mapNotNull { (assessmentId, list) ->
                val assessment = assessments.firstOrNull {
                    it.id == assessmentId
                } ?: return@mapNotNull null
                Triple(assessment, list, list.maxOf { it.updatedAt })
            }
            .sortedByDescending { it.third }
        if (rows.isEmpty()) {
            Text(
                "As correções desta turma são de avaliações removidas, " +
                    "sem média para mostrar.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            return@Column
        }
        ConnectedGroup(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, (assessment, list, _) ->
                val mean = list.map {
                    Grading.finalScore(assessment, it)
                }.average()
                val max = Grading.maxScore(assessment)
                val fraction = if (max > 0.0) {
                    (mean / max).coerceIn(0.0, 1.0).toFloat()
                } else {
                    0f
                }
                Item(
                    position = connectedPosition(index, rows.size),
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription =
                            "${assessment.title}: média ${Grading.fmt(mean)} " +
                                "de ${Grading.fmt(max)}, " +
                                "${plural(list.size, "aluno", "alunos")}, " +
                                "${(fraction * 100).roundToInt()} por cento " +
                                "do valor máximo."
                    },
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                assessment.title,
                                style = PraveskaType.titleSmallEmphasized,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "média ${Grading.fmt(mean)} de " +
                                    Grading.fmt(max),
                                style = PraveskaType.tabularBody,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        // Barra simples proporcional à média sobre o
                        // máximo; sem gráfico decorativo.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(PraveskaShapes.pill)
                                .background(
                                    MaterialTheme.colorScheme
                                        .surfaceContainerHighest,
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(PraveskaShapes.pill)
                                    .background(
                                        MaterialTheme.colorScheme.primary,
                                    ),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${plural(list.size, "aluno", "alunos")} · " +
                                "${(fraction * 100).roundToInt()}% do máximo",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = PraveskaType.tabularBody,
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------- prévia de importação

/**
 * Prévia da importação: quem entra (selo "novo") e quem já está na turma
 * (selo de aviso com texto), com contagens no título. Confirmar importa
 * só os novos; cancelar (ou arrastar a folha para baixo) não muda nada.
 * Se todos forem duplicados, não há o que confirmar: só "Fechar".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportPreviewSheet(
    preview: StudentImportPreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val newCount = preview.newStudents.size
    val duplicateCount = preview.duplicates.size
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Text(
                "Prévia da importação",
                style = PraveskaType.titleLargeEmphasized,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${plural(newCount, "entra", "entram")} · " +
                    plural(duplicateCount, "duplicado", "duplicados"),
                style = PraveskaType.tabularBody,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (newCount == 0) {
                    "Todos os alunos dessa lista já estão na turma. " +
                        "Nada para importar."
                } else {
                    "Confira antes de confirmar: só os alunos novos " +
                        "entram; os duplicados ficam como estão."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (preview.newStudents.isNotEmpty()) {
                    PreviewSection(
                        title = "Entram na turma ($newCount)",
                        students = preview.newStudents,
                        sealText = "novo",
                        sealTone = SealTone.SUCCESS,
                    )
                }
                if (preview.duplicates.isNotEmpty()) {
                    PreviewSection(
                        title = "Já estão na turma ($duplicateCount)",
                        students = preview.duplicates,
                        sealText = "já está na turma",
                        sealTone = SealTone.WARNING,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (newCount == 0) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Fechar") }
                } else {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Cancelar") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = PraveskaIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Importar " +
                                plural(newCount, "aluno", "alunos"),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PreviewSection(
    title: String,
    students: List<Student>,
    sealText: String,
    sealTone: SealTone,
) {
    Column {
        Text(title, style = PraveskaType.titleSmallEmphasized)
        Spacer(Modifier.height(8.dp))
        ConnectedGroup(modifier = Modifier.fillMaxWidth()) {
            students.forEachIndexed { index, student ->
                Item(position = connectedPosition(index, students.size)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = PraveskaIcons.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                student.name.ifBlank { "Sem nome" },
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                if (student.code.isBlank()) {
                                    "sem código"
                                } else {
                                    "código ${student.code}"
                                },
                                color =
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                style = PraveskaType.tabularBody,
                            )
                        }
                        SealChip(text = sealText, tone = sealTone)
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------- helpers

/** "1 aluno", "12 alunos", "1 entra", "3 duplicados". */
private fun plural(count: Int, singular: String, plural: String): String =
    "$count ${if (count == 1) singular else plural}"

/** Iniciais para o selo-forma: primeiras letras das duas primeiras palavras. */
private fun initialsOf(name: String): String {
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }
        .joinToString("") { it.uppercaseChar().toString() }
    return initials.ifEmpty { "?" }
}

/** Busca sem caixa nem acento: "matematica" acha "Matemática". */
private fun normalizeSearch(text: String): String =
    Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
