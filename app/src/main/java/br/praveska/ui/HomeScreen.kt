package br.praveska.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.praveska.data.Repository
import br.praveska.model.Assessment
import br.praveska.model.AssessmentFilter
import br.praveska.model.AssessmentStatus
import br.praveska.model.CorrectionResult
import br.praveska.model.Grading
import br.praveska.model.Transfer
import br.praveska.model.assessmentClasses
import br.praveska.model.assessmentStatus
import br.praveska.model.assessmentStatusesPresent
import br.praveska.model.assessmentSubjects
import br.praveska.model.filterAssessments
import br.praveska.model.heroAssessment
import br.praveska.model.parseAssessmentDate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Avaliações (R1): herói com a próxima a aplicar (ou a mais recente),
 * lista em cartões conectados com selo de status, busca em pílula,
 * filtros em chips, aviso de backup como cartão tonal e exclusão com
 * desfazer. Exportar/importar .praveska continua como nas fases
 * anteriores.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    assessments: List<Assessment>,
    onOpen: (Assessment) -> Unit,
    onNew: () -> Unit,
    onDuplicate: (Assessment) -> Unit,
    onDelete: (Assessment) -> Unit,
    repository: Repository? = null,
    onImported: (Assessment) -> Unit = {},
    results: List<CorrectionResult> = emptyList(),
    onOpenPreview: (Assessment) -> Unit = onOpen,
    onCorrect: (Assessment) -> Unit = {},
    onRestore: (Assessment) -> Unit = {},
    backupDue: Boolean = false,
    lastBackupAt: Long = 0L,
    onBackupNow: () -> Unit = {},
    onSnoozeBackup: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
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
                        if (ok) "Avaliação exportada." else "Não consegui salvar a avaliação.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }.start()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val repo = repository
        if (uri != null && repo != null) {
            Thread {
                val result: Any = try {
                    val bytes = context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes() }
                        ?: throw Transfer.TransferException("Não consegui ler esse arquivo.")
                    repo.importAssessmentBytes(bytes)
                } catch (e: Transfer.TransferException) {
                    e
                } catch (t: Throwable) {
                    Transfer.TransferException(
                        "Não consegui importar esse arquivo. Confira se é uma " +
                            "avaliação .${Transfer.EXT_ASSESSMENT} do Praveska.",
                    )
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    when (result) {
                        is Assessment -> {
                            onImported(result)
                            Toast.makeText(
                                context,
                                "Avaliação \"${result.title}\" importada como cópia nova.",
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
    fun exportAssessment(assessment: Assessment, share: Boolean) {
        val repo = repository ?: return
        Thread {
            val bytes = repo.exportAssessmentBytes(assessment)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                val fileName = exportFileName(assessment.title, Transfer.EXT_ASSESSMENT)
                if (share) {
                    shareBytesFile(
                        context, bytes, fileName,
                        chooserTitle = "Compartilhar avaliação",
                    )
                } else {
                    pendingSaveBytes = bytes
                    try {
                        saveLauncher.launch(fileName)
                    } catch (t: Throwable) {
                        pendingSaveBytes = null
                        Toast.makeText(
                            context, "Não consegui abrir o seletor de destino.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }.start()
    }
    fun deleteWithUndo(assessment: Assessment) {
        onDelete(assessment)
        scope.launch {
            val result = snackbar.showSnackbar(
                message = "\"${assessment.title}\" excluída.",
                actionLabel = "Desfazer",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) onRestore(assessment)
        }
    }
    fun duplicateWithNotice(assessment: Assessment) {
        onDuplicate(assessment)
        scope.launch {
            snackbar.showSnackbar("Cópia de \"${assessment.title}\" criada.")
        }
    }

    var search by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    var className by rememberSaveable { mutableStateOf("") }
    var statusName by rememberSaveable { mutableStateOf("") }
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val fabExpanded by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset < 80
        }
    }

    val now = remember(assessments, results) { System.currentTimeMillis() }
    val subjects = remember(assessments) { assessmentSubjects(assessments) }
    val classes = remember(assessments) { assessmentClasses(assessments) }
    val statuses = remember(assessments, results) {
        assessmentStatusesPresent(assessments, results, now)
    }
    val filtering = search.isNotBlank() || subject.isNotBlank() ||
        className.isNotBlank() || statusName.isNotBlank()
    val filtered = remember(assessments, results, search, subject, className, statusName) {
        filterAssessments(
            assessments,
            results,
            AssessmentFilter(
                search = search,
                subject = subject,
                className = className,
                status = statusName.takeIf { it.isNotBlank() }
                    ?.let { runCatching { AssessmentStatus.valueOf(it) }.getOrNull() },
            ),
            now,
        )
    }
    val hero = remember(assessments, results) { heroAssessment(assessments, results, now) }
    val listed = if (!filtering && hero != null) {
        filtered.filter { it.id != hero.id }
    } else {
        filtered
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            "Avaliações",
                            style = PraveskaType.headlineMediumEmphasized,
                        )
                        Text(
                            "Praveska · tudo salvo neste aparelho",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (repository != null) {
                        IconButton(onClick = {
                            try {
                                importLauncher.launch(arrayOf("*/*"))
                            } catch (t: Throwable) {
                                Toast.makeText(
                                    context,
                                    "Não consegui abrir o seletor de arquivos.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }) {
                            Icon(
                                PraveskaIcons.Import,
                                contentDescription = "Importar avaliação (.praveska)",
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ShrinkingFab(
                label = "Nova avaliação",
                expanded = fabExpanded,
                onClick = onNew,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            SearchPill(
                value = search,
                onValueChange = { search = it },
                placeholder = "Buscar avaliação, disciplina, turma…",
            )
            if (subjects.isNotEmpty()) {
                FilterRow(
                    label = "Disciplina",
                    options = listOf("" to "Todas") + subjects.map { it to it },
                    selected = subject,
                    onSelect = { subject = it },
                )
            }
            if (classes.isNotEmpty()) {
                FilterRow(
                    label = "Turma",
                    options = listOf("" to "Todas") + classes.map { it to it },
                    selected = className,
                    onSelect = { className = it },
                )
            }
            if (statuses.size > 1) {
                FilterRow(
                    label = "Situação",
                    options = listOf("" to "Todas") +
                        statuses.map { it.name to it.label },
                    selected = statusName,
                    onSelect = { statusName = it },
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (backupDue) {
                    item(key = "backup") {
                        BackupReminderBanner(
                            lastBackupAt = lastBackupAt,
                            onBackupNow = onBackupNow,
                            onSnooze = onSnoozeBackup,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
                if (assessments.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            title = "Nenhuma avaliação ainda",
                            message = "Crie sua primeira avaliação ou importe um " +
                                "arquivo .praveska de outro professor pelo botão " +
                                "de importar no topo.",
                            actionLabel = "Criar avaliação",
                            onAction = onNew,
                        )
                    }
                } else if (filtering && filtered.isEmpty()) {
                    item(key = "no-results") {
                        EmptyState(
                            title = "Nada encontrado",
                            message = "Nenhuma avaliação combina com a busca e os " +
                                "filtros atuais.",
                            actionLabel = "Limpar busca e filtros",
                            onAction = {
                                search = ""; subject = ""; className = ""; statusName = ""
                            },
                        )
                    }
                } else {
                    if (!filtering && hero != null) {
                        item(key = "hero") {
                            HeroAssessmentCard(
                                assessment = hero,
                                upcoming = parseAssessmentDate(hero.date)
                                    ?.let { it >= now - 86_400_000L } == true &&
                                    assessmentStatus(hero, results, now) !=
                                    AssessmentStatus.CORRIGIDA,
                                status = assessmentStatus(hero, results, now),
                                onOpen = { onOpen(hero) },
                                onPreview = { onOpenPreview(hero) },
                                onCorrect = { onCorrect(hero) },
                            )
                            Spacer(Modifier.height(14.dp))
                            if (listed.isNotEmpty()) {
                                Text(
                                    "Outras avaliações",
                                    style = PraveskaType.titleMediumEmphasized,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }
                    }
                    itemsIndexed(listed, key = { _, a -> a.id }) { index, assessment ->
                        AssessmentRow(
                            assessment = assessment,
                            status = assessmentStatus(assessment, results, now),
                            position = connectedPosition(index, listed.size),
                            onOpen = { onOpen(assessment) },
                            onPreview = { onOpenPreview(assessment) },
                            onCorrect = { onCorrect(assessment) },
                            onDuplicate = { duplicateWithNotice(assessment) },
                            onDelete = { deleteWithUndo(assessment) },
                            onExport = if (repository != null) {
                                { exportAssessment(assessment, share = false) }
                            } else {
                                null
                            },
                            onShare = if (repository != null) {
                                { exportAssessment(assessment, share = true) }
                            } else {
                                null
                            },
                        )
                    }
                    if (repository != null) {
                        item(key = "import-note") {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Exportar gera um arquivo com a avaliação completa " +
                                    "(questões, imagens e modelo aplicado) para " +
                                    "compartilhar com outro professor. Importar " +
                                    "sempre entra como cópia nova.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 6.dp),
    ) {
        Text(
            "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChoiceChips(options = options, selected = selected, onSelect = onSelect)
    }
}

private fun statusSeal(status: AssessmentStatus): Pair<String, SealTone> = when (status) {
    AssessmentStatus.RASCUNHO -> "✎ Rascunho" to SealTone.NEUTRAL
    AssessmentStatus.PRONTA -> "✓ Pronta" to SealTone.PRIMARY
    AssessmentStatus.APLICADA -> "◷ Aplicada" to SealTone.WARNING
    AssessmentStatus.CORRIGIDA -> "✓✓ Corrigida" to SealTone.SUCCESS
}

private fun assessmentMeta(assessment: Assessment): String {
    val updated = if (assessment.updatedAt > 0) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))
            .format(Date(assessment.updatedAt))
    } else {
        ""
    }
    return buildList {
        add(
            "${assessment.questions.size} questões" +
                if (assessment.essay.enabled) " + redação" else "",
        )
        add("valor ${Grading.fmt(assessment.totalValue)}")
        if (assessment.date.isNotBlank()) add(assessment.date)
        if (updated.isNotBlank()) add("editada em $updated")
    }.joinToString(" · ")
}

private fun assessmentSubtitle(assessment: Assessment): String =
    listOf(assessment.subject, assessment.className, assessment.grade, assessment.term)
        .filter { it.isNotBlank() }.joinToString(" · ")

/** Capa miniatura gerada do modelo: página com faixa de acento e selo. */
@Composable
private fun CoverThumbnail(assessment: Assessment, modifier: Modifier = Modifier) {
    val accent = remember(assessment.style.accentColor) {
        runCatching {
            Color(android.graphics.Color.parseColor(assessment.style.accentColor))
        }.getOrNull()
    } ?: MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .width(76.dp)
            .aspectRatio(0.72f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .semantics {
                contentDescription = "Capa de ${assessment.title}" +
                    if (assessment.appliedTemplateName.isNotBlank()) {
                        ", modelo ${assessment.appliedTemplateName}"
                    } else {
                        ""
                    }
            },
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth().height(7.dp)
                    .clip(RoundedCornerShape(4.dp)).background(accent),
            )
            Spacer(Modifier.height(7.dp))
            Text(
                assessment.title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (assessment.subject.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    assessment.subject,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.weight(1f))
            repeat(3) {
                Box(
                    modifier = Modifier.fillMaxWidth(0.85f).height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                Spacer(Modifier.height(4.dp))
            }
        }
        Box(
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                .size(22.dp)
                .background(accent, PraveskaShapes.cookie),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "A",
                style = PraveskaType.labelSmallEmphasized,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun HeroAssessmentCard(
    assessment: Assessment,
    upcoming: Boolean,
    status: AssessmentStatus,
    onOpen: () -> Unit,
    onPreview: () -> Unit,
    onCorrect: () -> Unit,
) {
    val (sealText, sealTone) = statusSeal(status)
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        shape = PraveskaShapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                if (upcoming) "Próxima a aplicar" else "Mais recente",
                style = PraveskaType.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(10.dp))
            Row {
                CoverThumbnail(assessment)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        assessment.title,
                        style = PraveskaType.titleLargeEmphasized,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = assessmentSubtitle(assessment)
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    SealChip(sealText, sealTone)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        assessmentMeta(assessment),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = onOpen,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Abrir") }
                OutlinedButton(
                    onClick = onPreview,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Gerar PDF") }
                OutlinedButton(
                    onClick = onCorrect,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Corrigir") }
            }
        }
    }
}

@Composable
private fun AssessmentRow(
    assessment: Assessment,
    status: AssessmentStatus,
    position: ConnectedPosition,
    onOpen: () -> Unit,
    onPreview: () -> Unit,
    onCorrect: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onExport: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
) {
    var showActions by remember { mutableStateOf(false) }
    val shape = when (position) {
        ConnectedPosition.SINGLE -> PraveskaShapes.large
        ConnectedPosition.FIRST -> RoundedCornerShape(
            topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp,
        )
        ConnectedPosition.MIDDLE -> RoundedCornerShape(6.dp)
        ConnectedPosition.LAST -> RoundedCornerShape(
            topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp,
        )
    }
    val (sealText, sealTone) = statusSeal(status)
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        assessment.title,
                        style = PraveskaType.titleMediumEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = assessmentSubtitle(assessment)
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                SealChip(sealText, sealTone)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                assessmentMeta(assessment),
                style = PraveskaType.tabularBody,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(
                    onClick = onCorrect,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Corrigir") }
                OutlinedButton(
                    onClick = onOpen,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Abrir") }
                IconButton(onClick = { showActions = true }) {
                    Icon(
                        PraveskaIcons.MoreVert,
                        contentDescription = "Mais ações de ${assessment.title}",
                    )
                }
            }
        }
    }
    if (showActions) {
        ActionSheet(
            title = assessment.title,
            actions = buildList {
                add("Pré-visualizar e gerar PDF" to { showActions = false; onPreview() })
                add("Duplicar" to { showActions = false; onDuplicate() })
                if (onShare != null) {
                    add("Compartilhar (.praveska)" to { showActions = false; onShare() })
                }
                if (onExport != null) {
                    add("Exportar arquivo (.praveska)" to { showActions = false; onExport() })
                }
                add("Excluir" to { showActions = false; onDelete() })
            },
            onDismiss = { showActions = false },
        )
    }
}
