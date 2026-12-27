package br.praveska

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.praveska.data.ImportedFont
import br.praveska.data.Repository
import br.praveska.model.Assessment
import br.praveska.model.BankQuestion
import br.praveska.model.ExamTemplate
import br.praveska.model.applyTemplate
import br.praveska.model.builtinTemplates
import br.praveska.ui.BankScreen
import br.praveska.ui.EditorScreen
import br.praveska.ui.HomeScreen
import br.praveska.model.bottomNavIndexForSection
import br.praveska.ui.APP_VERSION
import br.praveska.ui.HelpSection
import br.praveska.ui.PraveskaIcons
import br.praveska.ui.PraveskaMotion
import br.praveska.ui.PraveskaShapes
import br.praveska.ui.PraveskaTheme
import br.praveska.ui.PraveskaType
import br.praveska.model.CorrectionResult
import br.praveska.model.SchoolClass
import br.praveska.ui.ClassesScreen
import br.praveska.ui.CorrectionScreen
import br.praveska.ui.TemplatesScreen
import br.praveska.model.AppSettings
import br.praveska.model.BackupReminder
import br.praveska.ui.OnboardingDialog
import br.praveska.ui.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = Repository(applicationContext)
        // Antes da semeadura: distingue quem já usava o app (não vê o
        // primeiro uso guiado) de quem instala do zero (vê).
        val initialSettings = repository.loadSettings()
        setContent {
            var settings by remember { mutableStateOf(initialSettings) }
            PraveskaTheme(
                theme = settings.theme,
                colorSource = settings.colorSource,
                customSeed = settings.customSeed,
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PraveskaApp(repository, settings) { updated ->
                        settings = updated
                        Thread { repository.saveSettings(updated) }.start()
                    }
                }
            }
        }
    }
}

@Composable
private fun PraveskaApp(
    repository: Repository,
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
) {
    var assessments by remember { mutableStateOf<List<Assessment>?>(null) }
    var userTemplates by remember { mutableStateOf<List<ExamTemplate>>(emptyList()) }
    var bank by remember { mutableStateOf<List<BankQuestion>>(emptyList()) }
    var fonts by remember { mutableStateOf<List<ImportedFont>>(emptyList()) }
    var classes by remember { mutableStateOf<List<SchoolClass>>(emptyList()) }
    var results by remember { mutableStateOf<List<CorrectionResult>>(emptyList()) }
    var current by remember { mutableStateOf<Assessment?>(null) }
    // Navegação R1: barra inferior com Avaliações · Banco · Correção
    // (destaque) · Turmas · Mais. Seções: 0 Avaliações, 1 Banco,
    // 2 Correção, 3 Turmas, 4 Modelos, 5 Ajustes, 6 Ajuda, 7 Sobre —
    // as quatro últimas moram na folha do "Mais", a no máximo dois toques.
    var section by rememberSaveable { mutableIntStateOf(0) }
    var lastMainSection by rememberSaveable { mutableIntStateOf(0) }
    var editorInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var correctionAssessmentId by rememberSaveable { mutableStateOf<String?>(null) }
    var showOnboarding by remember { mutableStateOf(!settings.onboardingSeen) }

    fun reloadFonts() {
        Thread { fonts = repository.listFonts() }.start()
    }

    suspend fun reloadAll() {
        withContext(Dispatchers.IO) {
            assessments = repository.list()
            userTemplates = repository.listTemplates()
            bank = repository.listBank()
            fonts = repository.listFonts()
            classes = repository.listClasses()
            results = repository.listResults()
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { repository.seedIfNeeded() }
        reloadAll()
    }

    // Autosave: grava 700 ms depois da última alteração.
    LaunchedEffect(current) {
        val editing = current ?: return@LaunchedEffect
        delay(700)
        withContext(Dispatchers.IO) { repository.save(editing) }
    }

    val list = assessments
    if (list == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Carregando…")
        }
        return
    }

    val templates = remember(userTemplates) { builtinTemplates() + userTemplates }

    if (showOnboarding && current == null) {
        fun dismissOnboarding() {
            showOnboarding = false
            if (!settings.onboardingSeen) {
                onSettingsChange(settings.copy(onboardingSeen = true))
            }
        }
        OnboardingDialog(
            onDismiss = { dismissOnboarding() },
            onOpenExample = {
                dismissOnboarding()
                current = list.firstOrNull { it.id == "avaliacao-exemplo" } ?: list.firstOrNull()
            },
            onCreateFirst = {
                dismissOnboarding()
                val fresh = Assessment()
                assessments = listOf(fresh) + list
                current = fresh
            },
        )
    }

    fun saveTemplate(template: ExamTemplate) {
        userTemplates = (listOf(template) + userTemplates.filter { it.id != template.id })
            .sortedByDescending { it.updatedAt }
        Thread { repository.saveTemplate(template) }.start()
    }

    fun saveBankQuestion(item: BankQuestion) {
        bank = (listOf(item) + bank.filter { it.id != item.id })
            .sortedByDescending { it.updatedAt }
        Thread { repository.saveBankQuestion(item) }.start()
    }

    val editing = current
    Box(modifier = Modifier.fillMaxSize()) {
    // Voltar das telas do "Mais" retorna ao último destino principal.
    BackHandler(enabled = section >= 4 && editing == null) {
        section = lastMainSection
    }

    val stateHolder = rememberSaveableStateHolder()
    var showMore by remember { mutableStateOf(false) }
    val animated = PraveskaMotion.animationsEnabled()

    fun goTo(target: Int) {
        if (target in 0..3) lastMainSection = target
        section = target
    }

    Scaffold(
        bottomBar = {
            PraveskaBottomBar(
                section = section,
                onSelect = { target ->
                    if (target == 4) showMore = true else goTo(target)
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding()),
        ) {
            AnimatedContent(
                targetState = section,
                transitionSpec = {
                    if (animated) {
                        val direction = if (targetState >= initialState) 1 else -1
                        (slideInHorizontally(PraveskaMotion.spatial()) {
                            direction * it / 6
                        } + fadeIn(PraveskaMotion.effects())) togetherWith
                            (slideOutHorizontally(PraveskaMotion.spatial()) {
                                -direction * it / 6
                            } + fadeOut(PraveskaMotion.effects()))
                    } else {
                        fadeIn(androidx.compose.animation.core.tween(0)) togetherWith
                            fadeOut(androidx.compose.animation.core.tween(0))
                    }
                },
                label = "troca de destino",
            ) { currentSection ->
                // Estado de cada destino (busca, filtros, rolagem) é
                // preservado ao trocar de aba.
                stateHolder.SaveableStateProvider(currentSection) {
                    when (currentSection) {
                        0 -> HomeScreen(
                            assessments = list,
                            results = results,
                            onOpen = {
                                editorInitialTab = 0
                                current = it
                            },
                            onOpenPreview = {
                                editorInitialTab = 5
                                current = it
                            },
                            onCorrect = {
                                correctionAssessmentId = it.id
                                goTo(2)
                            },
                            onNew = {
                                val fresh = Assessment()
                                assessments = listOf(fresh) + list
                                editorInitialTab = 0
                                current = fresh
                            },
                            onDuplicate = { original ->
                                val copy = original.duplicated()
                                assessments = listOf(copy) + list
                                Thread { repository.save(copy) }.start()
                            },
                            onDelete = { target ->
                                assessments = list.filter { it.id != target.id }
                                Thread { repository.delete(target.id) }.start()
                            },
                            onRestore = { restored ->
                                assessments = (listOf(restored) +
                                    (assessments ?: emptyList())
                                        .filter { it.id != restored.id })
                                    .sortedByDescending { it.updatedAt }
                                Thread { repository.save(restored) }.start()
                            },
                            repository = repository,
                            onImported = { imported ->
                                assessments = listOf(imported) +
                                    (assessments ?: emptyList())
                                        .filter { it.id != imported.id }
                            },
                            backupDue = BackupReminder.isDue(settings),
                            lastBackupAt = settings.lastBackupAt,
                            onBackupNow = { goTo(5) },
                            onSnoozeBackup = {
                                onSettingsChange(BackupReminder.snooze(settings))
                            },
                        )
                        1 -> BankScreen(
                            bank = bank,
                            repository = repository,
                            onSave = { saveBankQuestion(it) },
                            onDelete = { item ->
                                bank = bank.filter { it.id != item.id }
                                Thread { repository.deleteBankQuestion(item.id) }.start()
                            },
                            assessments = list,
                            onInsertIntoAssessment = { target, items ->
                                val updated = target.copy(
                                    questions = target.questions +
                                        items.map { it.copyForAssessment() },
                                    updatedAt = System.currentTimeMillis(),
                                )
                                assessments = (assessments ?: emptyList()).map {
                                    if (it.id == updated.id) updated else it
                                }.sortedByDescending { it.updatedAt }
                                Thread { repository.save(updated) }.start()
                            },
                        )
                        2 -> CorrectionScreen(
                            assessments = list,
                            classes = classes,
                            results = results,
                            repository = repository,
                            onSaveResult = { result ->
                                results = (listOf(result) +
                                    results.filter { it.id != result.id })
                                    .sortedByDescending { it.updatedAt }
                                Thread { repository.saveResult(result) }.start()
                            },
                            onDeleteResult = { result ->
                                results = results.filter { it.id != result.id }
                                Thread { repository.deleteResult(result.id) }.start()
                            },
                            initialAssessmentId = correctionAssessmentId,
                        )
                        3 -> ClassesScreen(
                            assessments = list,
                            classes = classes,
                            results = results,
                            onSaveClass = { schoolClass ->
                                classes = (listOf(schoolClass) +
                                    classes.filter { it.id != schoolClass.id })
                                    .sortedBy { it.name.lowercase() }
                                Thread { repository.saveClass(schoolClass) }.start()
                            },
                            onDeleteClass = { schoolClass ->
                                classes = classes.filter { it.id != schoolClass.id }
                                Thread { repository.deleteClass(schoolClass.id) }.start()
                            },
                            onResultsChanged = { updated ->
                                results = updated
                                Thread {
                                    updated.forEach { repository.saveResult(it) }
                                }.start()
                            },
                        )
                        4 -> TemplatesScreen(
                            templates = templates,
                            assessments = list,
                            repository = repository,
                            fonts = fonts,
                            onFontsChanged = { reloadFonts() },
                            onSave = { saveTemplate(it) },
                            onDelete = { template ->
                                userTemplates =
                                    userTemplates.filter { it.id != template.id }
                                Thread { repository.deleteTemplate(template.id) }.start()
                            },
                            onApplyToAssessment = { template, assessment ->
                                val applied = assessment.applyTemplate(template)
                                    .copy(updatedAt = System.currentTimeMillis())
                                assessments = (assessments ?: emptyList()).map {
                                    if (it.id == applied.id) applied else it
                                }.sortedByDescending { it.updatedAt }
                                Thread { repository.save(applied) }.start()
                            },
                            onImported = { imported -> saveTemplate(imported) },
                        )
                        5 -> SettingsScreen(
                            repository = repository,
                            settings = settings,
                            onSettingsChange = onSettingsChange,
                            onRestored = { restored ->
                                onSettingsChange(restored)
                                Thread {
                                    // Recarrega tudo do banco restaurado.
                                    assessments = repository.list()
                                    userTemplates = repository.listTemplates()
                                    bank = repository.listBank()
                                    fonts = repository.listFonts()
                                    classes = repository.listClasses()
                                    results = repository.listResults()
                                }.start()
                                goTo(0)
                            },
                            onShowOnboarding = { showOnboarding = true },
                        )
                        6 -> HelpScreen()
                        else -> AboutScreen()
                    }
                }
            }
        }
    }

    if (editing != null) {
        BackHandler {
            Thread { repository.save(editing) }.start()
            current = null
        }
        Surface(modifier = Modifier.fillMaxSize()) {
        EditorScreen(
            assessment = editing,
            onChange = { updated ->
                val stamped = updated.copy(updatedAt = System.currentTimeMillis())
                current = stamped
                assessments = (assessments ?: emptyList()).map {
                    if (it.id == stamped.id) stamped else it
                }.sortedByDescending { it.updatedAt }
            },
            onBack = {
                Thread { repository.save(editing) }.start()
                current = null
            },
            repository = repository,
            templates = templates,
            fonts = fonts,
            onFontsChanged = { reloadFonts() },
            onSaveTemplate = { saveTemplate(it) },
            bank = bank,
            classes = classes,
            onSaveBankQuestion = { saveBankQuestion(it) },
            onDeleteBankQuestion = { item ->
                bank = bank.filter { it.id != item.id }
                Thread { repository.deleteBankQuestion(item.id) }.start()
            },
            initialTab = editorInitialTab,
        )
        }
    }

    if (showMore && editing == null) {
        MoreSheet(
            section = section,
            onDismiss = { showMore = false },
            onSelect = { target ->
                showMore = false
                goTo(target)
            },
        )
    }
    }
}

/**
 * Barra inferior expressiva (R1): cinco destinos, Correção em destaque
 * no centro (ação de campo, com uma mão) e "Mais" abrindo a folha com
 * Modelos, Ajustes, Ajuda e Sobre.
 */
@Composable
private fun PraveskaBottomBar(section: Int, onSelect: (Int) -> Unit) {
    val selected = bottomNavIndexForSection(section)
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        NavigationBarItem(
            selected = selected == 0,
            onClick = { onSelect(0) },
            icon = {
                Icon(PraveskaIcons.Description, contentDescription = null)
            },
            label = { Text("Avaliações") },
        )
        NavigationBarItem(
            selected = selected == 1,
            onClick = { onSelect(1) },
            icon = { Icon(PraveskaIcons.Book, contentDescription = null) },
            label = { Text("Banco") },
        )
        NavigationBarItem(
            selected = selected == 2,
            onClick = { onSelect(2) },
            icon = {
                // Destaque visual da Correção: forma-assinatura cheia.
                Box(
                    modifier = Modifier.size(44.dp).background(
                        if (selected == 2) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        PraveskaShapes.cookie,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        PraveskaIcons.Camera,
                        contentDescription = null,
                        tint = if (selected == 2) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
            label = {
                Text(
                    "Correção",
                    style = if (selected == 2) {
                        PraveskaType.labelMediumEmphasized
                    } else {
                        MaterialTheme.typography.labelMedium
                    },
                )
            },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ),
        )
        NavigationBarItem(
            selected = selected == 3,
            onClick = { onSelect(3) },
            icon = { Icon(PraveskaIcons.Groups, contentDescription = null) },
            label = { Text("Turmas") },
        )
        NavigationBarItem(
            selected = selected == 4,
            onClick = { onSelect(4) },
            icon = { Icon(PraveskaIcons.Layout, contentDescription = null) },
            label = { Text("Mais") },
        )
    }
}

/** Folha do "Mais": Modelos, Ajustes, Ajuda e Sobre, sem esconder nada. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreSheet(
    section: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val entries = listOf(
        MoreEntry(
            4, PraveskaIcons.Layout, "Modelos",
            "Modelos de prova e personalização da impressão",
        ),
        MoreEntry(
            5, PraveskaIcons.Settings, "Ajustes",
            "Tema, cor do app, backup e restauração",
        ),
        MoreEntry(
            6, PraveskaIcons.Help, "Ajuda",
            "Tópicos pesquisáveis sobre cada parte do app",
        ),
        MoreEntry(
            7, PraveskaIcons.Info, "Sobre",
            "Versão do Praveska e onde ficam os seus dados",
        ),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text("Mais", style = PraveskaType.titleLargeEmphasized)
            Spacer(Modifier.height(12.dp))
            entries.forEachIndexed { index, entry ->
                val shape = when {
                    entries.size == 1 -> PraveskaShapes.large
                    index == 0 -> RoundedCornerShape(
                        topStart = 20.dp, topEnd = 20.dp,
                        bottomStart = 6.dp, bottomEnd = 6.dp,
                    )
                    index == entries.lastIndex -> RoundedCornerShape(
                        topStart = 6.dp, topEnd = 6.dp,
                        bottomStart = 20.dp, bottomEnd = 20.dp,
                    )
                    else -> RoundedCornerShape(6.dp)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clickable { onSelect(entry.section) },
                    shape = shape,
                    color = if (section == entry.section) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    contentColor = if (section == entry.section) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Icon(entry.icon, contentDescription = null)
                        Spacer(Modifier.size(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.title,
                                style = PraveskaType.titleMediumEmphasized,
                            )
                            Text(
                                entry.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (section == entry.section) {
                            Icon(
                                PraveskaIcons.Check,
                                contentDescription = "Tela atual",
                            )
                        } else {
                            Icon(
                                PraveskaIcons.ChevronRight,
                                contentDescription = null,
                            )
                        }
                    }
                }
                if (index != entries.lastIndex) Spacer(Modifier.height(2.dp))
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private data class MoreEntry(
    val section: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HelpScreen() {
    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = {
                    Text("Ajuda", style = PraveskaType.headlineMediumEmphasized)
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            HelpSection()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutScreen() {
    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = {
                    Text("Sobre", style = PraveskaType.headlineMediumEmphasized)
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier.size(88.dp).background(
                    MaterialTheme.colorScheme.primaryContainer,
                    PraveskaShapes.cookie,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    PraveskaIcons.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(42.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text("Praveska", style = PraveskaType.headlineSmallEmphasized)
            Text(
                "Versão $APP_VERSION",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Surface(
                shape = PraveskaShapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Avaliações escolares em PDF estilo ENEM, com correção " +
                            "pela câmera: múltipla escolha, verdadeiro ou falso, " +
                            "discursiva e redação, versões embaralhadas, modelos " +
                            "totalmente personalizáveis, banco de questões, " +
                            "turmas, notas e relatórios.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Tudo fica salvo neste aparelho, sem conta e sem " +
                            "internet. Para trocar de celular, faça backup por " +
                            "arquivo em Mais › Ajustes. A câmera é a única " +
                            "permissão sensível, pedida só ao abrir o scanner.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
