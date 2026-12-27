package br.praveska.ui

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import br.praveska.data.ImportedFont
import br.praveska.data.Repository
import br.praveska.html.HtmlGenerator
import br.praveska.model.Assessment
import br.praveska.model.AutosaveState
import br.praveska.model.BankQuestion
import br.praveska.model.ExamTemplate
import br.praveska.model.MotivatingText
import br.praveska.model.Question
import br.praveska.model.SchoolClass
import br.praveska.model.VersionGenerator
import br.praveska.model.applyTemplate
import br.praveska.model.autosaveState
import br.praveska.model.restoreQuestion
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Editor da avaliação redesenhado (R2): abas em botões conectados
 * roláveis com a prévia sempre a um toque, autosave visível e calmo,
 * questões em cartões arrastáveis (QuestionEditor), barra de formatação
 * flutuante sobre o teclado (ContentEditor + FormatBarHost), Aparência
 * com prévia ao vivo (StyleEditor) e Prévia/PDF com apresentação nova —
 * sem mudar dados, formatos nem o comportamento aprovado de gerar,
 * imprimir, salvar e compartilhar (PDF folha a folha inclusive).
 */
private val TABS = listOf("Dados", "Questões", "Redação", "Cartão-resposta", "Aparência", "Prévia e PDF")

@Composable
fun EditorScreen(
    assessment: Assessment,
    onChange: (Assessment) -> Unit,
    onBack: () -> Unit,
    repository: Repository,
    templates: List<ExamTemplate> = emptyList(),
    fonts: List<ImportedFont> = emptyList(),
    onFontsChanged: () -> Unit = {},
    onSaveTemplate: (ExamTemplate) -> Unit = {},
    bank: List<BankQuestion> = emptyList(),
    classes: List<SchoolClass> = emptyList(),
    onSaveBankQuestion: (BankQuestion) -> Unit = {},
    onDeleteBankQuestion: (BankQuestion) -> Unit = {},
    initialTab: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, TABS.lastIndex)) }
    var pickingFromBank by remember { mutableStateOf(false) }
    var sendingToBank by remember { mutableStateOf<Question?>(null) }
    val formatBarHost = remember { FormatBarHost() }
    val snackbarHostState = remember { SnackbarHostState() }
    val currentAssessment by rememberUpdatedState(assessment)

    // Autosave visível e calmo: "Salvando…" depois de alterar, "✓ Salvo"
    // quando a gravação com debounce termina. Sem piscar a cada tecla.
    var lastChangeAt by remember { mutableLongStateOf(0L) }
    var hasChanged by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastChangeAt) {
        if (hasChanged) {
            delay(1_150)
            nowMs = System.currentTimeMillis()
        }
    }
    val autosave = autosaveState(
        if (hasChanged) lastChangeAt else null,
        nowMs,
    )
    fun change(updated: Assessment) {
        hasChanged = true
        lastChangeAt = System.currentTimeMillis()
        nowMs = lastChangeAt
        onChange(updated)
    }

    CompositionLocalProvider(LocalFormatBarHost provides formatBarHost) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ------------------------------------------------ cabeçalho
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            PraveskaIcons.ArrowBack,
                            contentDescription = "Voltar para Avaliações",
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            assessment.title.ifBlank { "Avaliação sem título" },
                            style = PraveskaType.titleMediumEmphasized,
                            maxLines = 1,
                        )
                        AutosaveIndicator(autosave)
                    }
                    if (tab != TABS.lastIndex && !pickingFromBank) {
                        OutlinedButton(
                            onClick = { tab = TABS.lastIndex },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                PraveskaIcons.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Prévia")
                        }
                    }
                    HelpButton(
                        when (tab) {
                            3 -> "cartao"
                            4 -> "modelos"
                            5 -> "versoes"
                            else -> "questoes"
                        },
                        label = "?",
                    )
                }
                EditorTabs(tab = tab, onSelect = { tab = it })

                // --------------------------------------------------- conteúdo
                when {
                    pickingFromBank -> BankScreen(
                        bank = bank,
                        repository = repository,
                        onSave = onSaveBankQuestion,
                        onDelete = onDeleteBankQuestion,
                        onPick = { item ->
                            change(
                                assessment.copy(
                                    questions = assessment.questions +
                                        item.copyForAssessment(),
                                ),
                            )
                            pickingFromBank = false
                            Toast.makeText(
                                context, "Questão inserida do banco.",
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onPickMany = { items ->
                            change(
                                assessment.copy(
                                    questions = assessment.questions +
                                        items.map { it.copyForAssessment() },
                                ),
                            )
                            pickingFromBank = false
                            Toast.makeText(
                                context,
                                "${items.size} questão(ões) inserida(s) do banco.",
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onBack = { pickingFromBank = false },
                    )
                    tab == 5 -> PreviewTab(
                        assessment, repository, classes, Modifier.fillMaxSize(),
                    )
                    tab == 1 -> QuestionsTab(
                        questions = assessment.questions,
                        onChange = { change(assessment.copy(questions = it)) },
                        repository = repository,
                        onSendToBank = { sendingToBank = it },
                        onInsertFromBank = { pickingFromBank = true },
                        onUpdateBankOriginal = { question ->
                            val original = bank.firstOrNull { it.id == question.bankId }
                            if (original != null) {
                                onSaveBankQuestion(
                                    original.copy(
                                        question = question.copy(
                                            id = original.question.id,
                                            bankId = null,
                                        ),
                                        updatedAt = System.currentTimeMillis(),
                                    ),
                                )
                                Toast.makeText(
                                    context,
                                    "Original atualizado no banco.",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onQuestionDeleted = { deleted ->
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Questão ${deleted.index + 1} excluída.",
                                    actionLabel = "Desfazer",
                                    duration = SnackbarDuration.Long,
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    val latest = currentAssessment
                                    change(
                                        latest.copy(
                                            questions = restoreQuestion(
                                                latest.questions, deleted,
                                            ),
                                        ),
                                    )
                                }
                            }
                        },
                    )
                    else -> Column(
                        modifier = Modifier.fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        when (tab) {
                            0 -> DataTab(assessment, ::change, repository)
                            2 -> EssayTab(assessment, ::change, repository)
                            3 -> AnswerSheetTab(assessment, ::change, classes)
                            4 -> AppearanceTab(
                                assessment, ::change, repository, templates,
                                fonts, onFontsChanged, onSaveTemplate,
                            )
                        }
                        // Respiro para a barra de formatação flutuante não
                        // cobrir o fim do conteúdo.
                        Spacer(Modifier.height(84.dp))
                    }
                }
            }

            // Barra de formatação flutuante sobre o teclado: com
            // adjustResize a janela encolhe e a base fica logo acima do
            // teclado, sem esconder o texto sendo editado.
            formatBarHost.bar?.let { bar ->
                Box(
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    bar()
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 76.dp),
            )
        }
    }

    sendingToBank?.let { question ->
        SendToBankDialog(
            question = question,
            onDismiss = { sendingToBank = null },
            onConfirm = { tags, grade ->
                onSaveBankQuestion(BankQuestion.fromQuestion(question, tags, grade))
                sendingToBank = null
                Toast.makeText(
                    context, "Questão enviada ao banco.", Toast.LENGTH_SHORT,
                ).show()
            },
        )
    }
}

/** Indicador calmo do autosave, com transição suave entre os estados. */
@Composable
private fun AutosaveIndicator(state: AutosaveState) {
    val animated = PraveskaMotion.animationsEnabled()
    AnimatedContent(
        targetState = state,
        transitionSpec = {
            fadeIn(PraveskaMotion.effects(animated)) togetherWith
                fadeOut(PraveskaMotion.effects(animated))
        },
        label = "autosave",
    ) { current ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (current == AutosaveState.SAVED) {
                Icon(
                    PraveskaIcons.Check,
                    contentDescription = null,
                    tint = LocalSemanticColors.current.success,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                if (current == AutosaveState.SAVED) "Salvo" else "Salvando…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics {
                    contentDescription = if (current == AutosaveState.SAVED) {
                        "Avaliação salva automaticamente"
                    } else {
                        "Salvando a avaliação"
                    }
                },
            )
        }
    }
}

/**
 * Abas do editor em botões conectados roláveis: trilha em pílula, aba
 * atual em primary com texto enfatizado (cor + texto), alvo de 48dp e
 * papel de aba para leitor de tela. A aba atual é trazida para a vista.
 */
@Composable
private fun EditorTabs(tab: Int, onSelect: (Int) -> Unit) {
    val requesters = remember { TABS.map { BringIntoViewRequester() } }
    LaunchedEffect(tab) {
        runCatching { requesters[tab].bringIntoView() }
    }
    Surface(
        shape = PraveskaShapes.pill,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TABS.forEachIndexed { index, label ->
                val selected = tab == index
                Surface(
                    shape = PraveskaShapes.pill,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                        .bringIntoViewRequester(requesters[index])
                        .selectable(selected = selected, role = Role.Tab) {
                            onSelect(index)
                        },
                ) {
                    Box(
                        modifier = Modifier.padding(
                            horizontal = 16.dp, vertical = 10.dp,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            style = if (selected) {
                                PraveskaType.labelLargeEmphasized
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Cartão de grupo do editor: superfície conectada com título opcional. */
@Composable
private fun EditorGroup(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = PraveskaShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = PraveskaType.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

// --------------------------------------------------------------------- dados

@Composable
private fun DataTab(
    assessment: Assessment,
    onChange: (Assessment) -> Unit,
    repository: Repository,
) {
    val logoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            repository.importImage(uri)?.let { id ->
                onChange(assessment.copy(logoImageId = id))
            }
        }
    }
    EditorGroup("Identificação da prova") {
        LabeledField("Título da avaliação", assessment.title, {
            onChange(assessment.copy(title = it))
        })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledField("Escola", assessment.school, {
                    onChange(assessment.copy(school = it))
                })
            }
            Box(Modifier.weight(1f)) {
                LabeledField("Professor(a)", assessment.teacher, {
                    onChange(assessment.copy(teacher = it))
                })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledField("Disciplina", assessment.subject, {
                    onChange(assessment.copy(subject = it))
                })
            }
            Box(Modifier.weight(1f)) {
                LabeledField("Turma", assessment.className, {
                    onChange(assessment.copy(className = it))
                })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledField("Série", assessment.grade, {
                    onChange(assessment.copy(grade = it))
                })
            }
            Box(Modifier.weight(1f)) {
                LabeledField("Período/bimestre", assessment.term, {
                    onChange(assessment.copy(term = it))
                })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledField(
                    "Data", assessment.date,
                    { onChange(assessment.copy(date = it)) },
                    hint = "ex.: 15/03/2027",
                )
            }
            Box(Modifier.weight(1f)) {
                LabeledField("Duração", assessment.duration, {
                    onChange(assessment.copy(duration = it))
                }, hint = "ex.: 50 minutos")
            }
        }
    }

    EditorGroup("Logo da escola (capa)") {
        val logoBitmap = remember(assessment.logoImageId) {
            assessment.logoImageId?.let { id ->
                val file = repository.imageFile(id)
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            }
        }
        if (logoBitmap != null) {
            Image(
                bitmap = logoBitmap.asImageBitmap(),
                contentDescription = "Logo da escola",
                modifier = Modifier.heightIn(max = 90.dp)
                    .clip(PraveskaShapes.medium),
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { logoLauncher.launch("image/*") },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    PraveskaIcons.Image,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (assessment.logoImageId == null) "Escolher logo" else "Trocar logo")
            }
            if (assessment.logoImageId != null) {
                TextButton(
                    onClick = { onChange(assessment.copy(logoImageId = null)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Remover") }
            }
        }
    }

    EditorGroup("Campos personalizados") {
        Text(
            "Campos seus (ex.: Coordenador, Turno). Aparecem na capa pelo " +
                "elemento \"Campos personalizados\" do modelo e podem ser usados " +
                "no cabeçalho/rodapé como {campo:Coordenador}.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        assessment.customFields.entries.forEachIndexed { index, (name, value) ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    LabeledField(
                        label = "Nome do campo",
                        value = name,
                        onChange = { newName ->
                            val entries = assessment.customFields.entries.toList()
                            val rebuilt = LinkedHashMap<String, String>()
                            entries.forEachIndexed { i, (k, v) ->
                                rebuilt[if (i == index) newName else k] = v
                            }
                            onChange(assessment.copy(customFields = rebuilt))
                        },
                    )
                }
                Box(Modifier.weight(1f)) {
                    LabeledField(
                        label = "Valor",
                        value = value,
                        onChange = { newValue ->
                            onChange(
                                assessment.copy(
                                    customFields = assessment.customFields +
                                        (name to newValue),
                                ),
                            )
                        },
                    )
                }
                IconButton(
                    onClick = {
                        onChange(
                            assessment.copy(
                                customFields = assessment.customFields - name,
                            ),
                        )
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        PraveskaIcons.Delete,
                        contentDescription = "Remover campo $name",
                    )
                }
            }
        }
        OutlinedButton(
            onClick = {
                var candidate = "Novo campo"
                var suffix = 2
                while (candidate in assessment.customFields) {
                    candidate = "Novo campo $suffix"
                    suffix++
                }
                onChange(
                    assessment.copy(
                        customFields = assessment.customFields + (candidate to ""),
                    ),
                )
            },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(
                PraveskaIcons.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Campo personalizado")
        }
    }

    EditorGroup {
        ContentEditor(
            label = "Instruções gerais (capa)",
            value = assessment.instructions,
            onChange = { onChange(assessment.copy(instructions = it)) },
            repository = repository,
        )
    }
}

// ------------------------------------------------------------------- redação

@Composable
private fun EssayTab(
    assessment: Assessment,
    onChange: (Assessment) -> Unit,
    repository: Repository,
) {
    val essay = assessment.essay
    fun update(newEssay: br.praveska.model.EssayModule) =
        onChange(assessment.copy(essay = newEssay))

    EditorGroup {
        SwitchRow("Incluir proposta de redação", essay.enabled) {
            update(essay.copy(enabled = it))
        }
        if (!essay.enabled) {
            Text(
                "Ative para adicionar tema, textos motivadores, folha de " +
                    "rascunho e folha definitiva ao final da prova.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    if (!essay.enabled) return

    EditorGroup("Tema") {
        ContentEditor(
            label = "Tema da redação",
            value = essay.theme,
            onChange = { update(essay.copy(theme = it)) },
            repository = repository,
            compact = true,
        )
    }
    EditorGroup("Textos motivadores") {
        essay.motivatingTexts.forEachIndexed { index, mt ->
            Surface(
                shape = connectedShape(index, essay.motivatingTexts.size),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SealChip("Texto ${index + 1}", SealTone.PRIMARY)
                        TextButton(
                            onClick = {
                                update(
                                    essay.copy(
                                        motivatingTexts = essay.motivatingTexts
                                            .filterIndexed { i, _ -> i != index },
                                    ),
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Remover") }
                    }
                    ContentEditor(
                        label = "Texto motivador ${index + 1}",
                        value = mt.content,
                        onChange = { newContent ->
                            update(
                                essay.copy(
                                    motivatingTexts = essay.motivatingTexts
                                        .mapIndexed { i, m ->
                                            if (i == index) {
                                                m.copy(content = newContent)
                                            } else {
                                                m
                                            }
                                        },
                                ),
                            )
                        },
                        repository = repository,
                    )
                    LabeledField(
                        label = "Fonte do texto ${index + 1}",
                        value = mt.source,
                        onChange = { newSource ->
                            update(
                                essay.copy(
                                    motivatingTexts = essay.motivatingTexts
                                        .mapIndexed { i, m ->
                                            if (i == index) {
                                                m.copy(source = newSource)
                                            } else {
                                                m
                                            }
                                        },
                                ),
                            )
                        },
                    )
                }
            }
        }
        OutlinedButton(
            onClick = {
                update(
                    essay.copy(
                        motivatingTexts = essay.motivatingTexts + MotivatingText(),
                    ),
                )
            },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(
                PraveskaIcons.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Texto motivador")
        }
    }
    EditorGroup("Instruções e folhas") {
        ContentEditor(
            label = "Instruções da redação",
            value = essay.instructions,
            onChange = { update(essay.copy(instructions = it)) },
            repository = repository,
        )
        IntStepper(
            label = "Linhas da folha de rascunho",
            value = essay.draftLines,
            range = 5..45,
            onChange = { update(essay.copy(draftLines = it)) },
        )
        IntStepper(
            label = "Linhas da folha definitiva",
            value = essay.finalLines,
            range = 5..45,
            onChange = { update(essay.copy(finalLines = it)) },
        )
        NumberField(
            label = "Valor da redação (pontos)",
            value = essay.value,
            onChange = { update(essay.copy(value = it)) },
            modifier = Modifier.width(200.dp),
        )
    }
}

/** Forma de item em grupo conectado (externos grandes, internos pequenos). */
private fun connectedShape(index: Int, count: Int) = when (connectedPosition(index, count)) {
    ConnectedPosition.SINGLE -> PraveskaShapes.large
    ConnectedPosition.FIRST -> androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp,
    )
    ConnectedPosition.MIDDLE -> androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
    ConnectedPosition.LAST -> androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp,
    )
}

// ---------------------------------------------------------------- aparência

@Composable
private fun AppearanceTab(
    assessment: Assessment,
    onChange: (Assessment) -> Unit,
    repository: Repository,
    templates: List<ExamTemplate>,
    fonts: List<ImportedFont>,
    onFontsChanged: () -> Unit,
    onSaveTemplate: (ExamTemplate) -> Unit,
) {
    val context = LocalContext.current
    Text(
        "Personalização total em três camadas: modelos prontos, ajustes " +
            "comuns e avançado por elemento. A prévia ao vivo reage aos " +
            "ajustes sem sair desta aba; tudo reflete também no PDF, do " +
            "aluno e do professor.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    val generator = remember(repository) {
        HtmlGenerator(
            imageResolver = { imageId -> repository.imageUrl(imageId) },
            fontUrlResolver = { key, file ->
                if (key.startsWith("custom:")) {
                    repository.fontUrl(key.removePrefix("custom:"))
                } else {
                    "../fonts/$file"
                }
            },
        )
    }
    StyleEditor(
        style = assessment.style,
        onChange = { onChange(assessment.copy(style = it)) },
        repository = repository,
        fonts = fonts,
        onFontsChanged = onFontsChanged,
        templates = templates,
        onApplyTemplate = { template ->
            onChange(assessment.applyTemplate(template))
            Toast.makeText(
                context, "Modelo \"${template.name}\" aplicado.", Toast.LENGTH_SHORT,
            ).show()
        },
        onSaveAsTemplate = { name ->
            onSaveTemplate(ExamTemplate(name = name, style = assessment.style))
            Toast.makeText(
                context, "Modelo \"$name\" salvo.", Toast.LENGTH_SHORT,
            ).show()
        },
        appliedTemplateName = assessment.appliedTemplateName,
        previewHtml = {
            generator.render(
                assessment,
                VersionGenerator.generate(assessment, "A"),
                teacher = false,
                preview = true,
            )
        },
    )
}

// -------------------------------------------------------------- prévia e PDF

/**
 * Prévia e PDF com apresentação nova (R2) e o mesmo comportamento
 * aprovado: versão A–D/Original, aluno ou professor, prova completa ou
 * só cartões; imprimir pelo diálogo do sistema (vetorial), salvar e
 * compartilhar desenhando as folhas da pré-visualização folha a folha.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewTab(
    assessment: Assessment,
    repository: Repository,
    classes: List<SchoolClass> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var version by remember { mutableStateOf("A") }
    var teacher by remember { mutableStateOf(false) }
    var cardsOnly by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val exam = remember(assessment, version) {
        VersionGenerator.generate(assessment, version)
    }
    val generator = remember(repository) {
        HtmlGenerator(
            imageResolver = { imageId -> repository.imageUrl(imageId) },
            fontUrlResolver = { key, file ->
                if (key.startsWith("custom:")) {
                    repository.fontUrl(key.removePrefix("custom:"))
                } else {
                    "../fonts/$file"
                }
            },
        )
    }
    val cardStudents = remember(assessment, classes) {
        classes.firstOrNull { it.id == assessment.answerSheet.classId }?.students
    }
    val previewHtml = remember(assessment, exam, teacher, cardsOnly, cardStudents) {
        generator.render(
            assessment, exam,
            teacher = teacher && !cardsOnly,
            preview = true,
            answerSheetStudents = cardStudents,
            cardsOnly = cardsOnly,
        )
    }
    fun printHtml() = generator.render(
        assessment, exam,
        teacher = teacher && !cardsOnly,
        preview = false,
        answerSheetStudents = cardStudents,
        cardsOnly = cardsOnly,
    )
    fun jobName() = assessment.title.ifBlank { "Praveska" } +
        " — Versão $version" +
        (if (teacher && !cardsOnly) " (professor)" else "") +
        (if (cardsOnly) " — cartões" else "")
    fun fileName() = jobName().replace(Regex("[^A-Za-z0-9À-ÿ _-]"), "").trim() + ".pdf"

    // Arquivo já gerado aguardando o destino escolhido no seletor do
    // sistema: gerar primeiro evita deixar arquivo vazio se algo falhar.
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        val source = pendingSaveFile
        pendingSaveFile = null
        if (uri != null && source != null) {
            busy = true
            Thread {
                val ok = try {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        source.inputStream().use { input -> input.copyTo(out) }
                    } != null
                } catch (t: Throwable) {
                    false
                }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    busy = false
                    Toast.makeText(
                        context,
                        if (ok) {
                            "PDF salvo."
                        } else {
                            "Não consegui salvar o PDF nesse destino. " +
                                "Você ainda pode usar o botão Imprimir e salvar " +
                                "como PDF pelo diálogo do sistema."
                        },
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }.start()
        }
    }

    Column(modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text("Versão da prova", style = PraveskaType.titleSmallEmphasized)
        ChoiceChips(
            options = listOf(VersionGenerator.ORIGINAL to "Original") +
                VersionGenerator.VERSIONS.map { it to "Versão $it" },
            selected = version,
            onSelect = { version = it },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column {
                Text("Quem recebe", style = PraveskaType.titleSmallEmphasized)
                ChoiceChips(
                    options = listOf("aluno" to "Aluno", "professor" to "Professor"),
                    selected = if (teacher) "professor" else "aluno",
                    onSelect = { teacher = it == "professor" },
                )
            }
            Column {
                Text("Saída", style = PraveskaType.titleSmallEmphasized)
                ChoiceChips(
                    options = listOf(
                        "prova" to "Prova completa",
                        "cartoes" to "Só cartões",
                    ),
                    selected = if (cardsOnly) "cartoes" else "prova",
                    onSelect = { cardsOnly = it == "cartoes" },
                )
            }
        }
        Text(
            when {
                cardsOnly && !assessment.answerSheet.enabled ->
                    "A folha de gabarito está desligada na aba Cartão-resposta, " +
                        "então não há cartões para gerar."
                cardsOnly ->
                    "Só as folhas de gabarito desta versão, para imprimir e " +
                        "recortar. A geometria de leitura é a mesma da prova."
                teacher ->
                    "Versão do professor: gabarito e resoluções junto da prova. " +
                        "Não entregue esta aos alunos."
                else ->
                    "As versões A–D embaralham questões objetivas e " +
                        "alternativas de forma reproduzível, cada uma com seu " +
                        "gabarito. Discursivas e redação ficam no final."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (cardsOnly && !assessment.answerSheet.enabled) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(8.dp))
        // Páginas em cartão: a pré-visualização paginada de sempre, com
        // zoom de pinça, dentro de uma superfície arredondada.
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .clip(PraveskaShapes.large)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    PraveskaShapes.large,
                )
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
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
            SealChip(
                "Versão $version" +
                    (if (teacher && !cardsOnly) " · professor" else "") +
                    (if (cardsOnly) " · só cartões" else ""),
                SealTone.PRIMARY,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
        }
        Text(
            "Pinça para dar zoom nas páginas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (busy) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                "Gerando PDF…",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        val actionsEnabled = !busy && (!cardsOnly || assessment.answerSheet.enabled)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    PdfExport.print(
                        context, printHtml(), jobName(),
                        pageWidthMm = assessment.style.pageWidthMm,
                        pageHeightMm = assessment.style.pageHeightMm,
                    ) { error ->
                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    }
                },
                enabled = actionsEnabled,
                modifier = Modifier.heightIn(min = 52.dp),
            ) {
                Icon(
                    PraveskaIcons.Print,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(if (cardsOnly) "Imprimir cartões" else "Imprimir")
            }
            if (!cardsOnly) {
                OutlinedButton(
                    onClick = {
                        busy = true
                        // Salvar/compartilhar desenha as folhas da
                        // pré-visualização (previewHtml), não o HTML de
                        // impressão — comportamento aprovado, folha a folha.
                        PdfExport.generatePdfFile(
                            context, previewHtml, fileName(),
                        ) { file, error ->
                            busy = false
                            if (file != null) {
                                pendingSaveFile = file
                                try {
                                    saveLauncher.launch(fileName())
                                } catch (t: Throwable) {
                                    pendingSaveFile = null
                                    Toast.makeText(
                                        context,
                                        "Não consegui abrir o seletor de " +
                                            "destino. Você ainda pode usar o " +
                                            "botão Imprimir e salvar como PDF " +
                                            "pelo diálogo do sistema.",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            } else {
                                Toast.makeText(
                                    context,
                                    error ?: "Não consegui gerar o PDF.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    },
                    enabled = actionsEnabled,
                    modifier = Modifier.heightIn(min = 52.dp),
                ) {
                    Icon(
                        PraveskaIcons.Export,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Salvar PDF")
                }
            }
            OutlinedButton(
                onClick = {
                    busy = true
                    PdfExport.sharePdf(
                        context, previewHtml, jobName(), fileName(),
                    ) { ok, error ->
                        busy = false
                        if (!ok) {
                            Toast.makeText(
                                context,
                                error ?: "Não consegui gerar o PDF.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                },
                enabled = actionsEnabled,
                modifier = Modifier.heightIn(min = 52.dp),
            ) {
                Icon(
                    PraveskaIcons.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(if (cardsOnly) "Compartilhar cartões" else "Compartilhar")
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

// ------------------------------------------------------------ cartão-resposta

/**
 * Configuração do cartão-resposta com controles redesenhados (R2).
 * A geometria de leitura (centros, raios, marcadores, QR, letras nas
 * bolhas) é intocável e não muda aqui — só os controles e os avisos.
 */
@Composable
private fun AnswerSheetTab(
    assessment: Assessment,
    onChange: (Assessment) -> Unit,
    classes: List<SchoolClass>,
) {
    val config = assessment.answerSheet
    fun update(newConfig: br.praveska.model.AnswerSheetConfig) =
        onChange(assessment.copy(answerSheet = newConfig))
    val exam = remember(assessment) {
        VersionGenerator.generate(assessment, "A")
    }
    val rows = remember(exam) { br.praveska.scanner.CardLayoutEngine.rowsFor(exam) }
    val maxOptions = rows.maxOfOrNull { it.optionLabels.size } ?: 0
    val capacity = br.praveska.scanner.CardLayoutEngine.capacity(config, maxOptions)
    val parts = if (rows.isEmpty() || capacity <= 0) 1
        else (rows.size + capacity - 1) / capacity
    val semantic = LocalSemanticColors.current

    EditorGroup("Folha de gabarito") {
        Text(
            "Gerada automaticamente das questões objetivas e da versão da " +
                "prova, com QR code identificando a avaliação e a versão " +
                "(sem o gabarito). Entra na pré-visualização e em todas as " +
                "saídas de PDF; a correção é na aba Correção, escaneando o " +
                "cartão preenchido.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        SwitchRow("Gerar folha de gabarito", config.enabled) {
            update(config.copy(enabled = it))
        }
        if (rows.isEmpty()) {
            WarningCard(
                "Esta avaliação ainda não tem questões objetivas, então não " +
                    "há o que marcar no cartão.",
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                SealChip("${rows.size} linhas objetivas", SealTone.PRIMARY)
                SealChip("cabem $capacity por cartão")
                if (parts > 1) {
                    SealChip("$parts cartões por aluno", SealTone.WARNING)
                }
            }
            Text(
                "Linhas objetivas são as questões de múltipla escolha mais " +
                    "os itens de verdadeiro/falso." +
                    if (parts > 1) {
                        " Acima da capacidade, o cartão se divide em partes " +
                            "equilibradas (parte 1 de $parts, parte 2 de " +
                            "$parts…), cada uma com marcadores e QR próprios; " +
                            "as partes escaneadas se juntam no mesmo resultado."
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }

    EditorGroup("Onde o cartão entra") {
        ChoiceChips(
            options = listOf(
                "separate" to "Página separada destacável",
                "lastPage" to "Última página do caderno",
            ),
            selected = config.placement,
            onSelect = { update(config.copy(placement = it)) },
        )
        Text("Cartões por folha A4", style = PraveskaType.titleSmallEmphasized)
        ChoiceChips(
            options = listOf("1" to "1 por folha", "2" to "2 por folha (recortar)"),
            selected = config.perSheet.toString(),
            onSelect = { update(config.copy(perSheet = it.toInt())) },
        )
    }

    EditorGroup("Identificação do aluno") {
        ChoiceChips(
            options = listOf(
                "bubbles" to "Bolhas de matrícula",
                "preprinted" to "Pré-impresso (nome e código)",
            ),
            selected = config.idMode,
            onSelect = { update(config.copy(idMode = it)) },
        )
        if (config.idMode == "bubbles") {
            IntStepper(
                label = "Dígitos da matrícula",
                value = config.digits,
                range = 3..8,
                onChange = { update(config.copy(digits = it)) },
            )
        } else {
            WarningCard(
                "Os cartões saem com nome e código de cada aluno da turma " +
                    "escolhida (na página separada e na saída “só cartões”). " +
                    "Na última página do caderno o cartão é genérico, com " +
                    "bolhas de matrícula, porque cada caderno vai para um " +
                    "aluno ainda desconhecido na impressão.",
            )
            if (classes.isEmpty()) {
                Text(
                    "Nenhuma turma cadastrada ainda. Cadastre na aba Turmas " +
                        "para gerar cartões pré-impressos.",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                Text(
                    "Turma dos cartões pré-impressos",
                    style = PraveskaType.titleSmallEmphasized,
                    modifier = Modifier.padding(top = 8.dp),
                )
                ChoiceChips(
                    options = classes.map {
                        it.id to "${it.name} (${it.students.size})"
                    },
                    selected = config.classId ?: "",
                    onSelect = { update(config.copy(classId = it)) },
                )
            }
        }
    }

    Surface(
        shape = PraveskaShapes.large,
        color = semantic.warningContainer,
        contentColor = semantic.onWarningContainer,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                PraveskaIcons.Print,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Imprima em tamanho real (100%), sem “ajustar à página”, e " +
                    "preencha as bolhas por completo com caneta azul ou " +
                    "preta. Os quadrados pretos dos cantos são os marcadores " +
                    "que a câmera usa para localizar o cartão — não os cubra.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Aviso em cartão tonal com ícone e texto (nunca só cor). */
@Composable
private fun WarningCard(text: String) {
    val semantic = LocalSemanticColors.current
    Surface(
        shape = PraveskaShapes.medium,
        color = semantic.warningContainer,
        contentColor = semantic.onWarningContainer,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                PraveskaIcons.Info,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
