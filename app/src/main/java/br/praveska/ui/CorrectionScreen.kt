package br.praveska.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import br.praveska.data.Repository
import br.praveska.html.HtmlGenerator
import br.praveska.model.Assessment
import br.praveska.model.CorrectionAssessmentRef
import br.praveska.model.CorrectionHeroKind
import br.praveska.model.CorrectionResult
import br.praveska.model.CorrectionResultRef
import br.praveska.model.Grading
import br.praveska.model.Reports
import br.praveska.model.RowAnswer
import br.praveska.model.SchoolClass
import br.praveska.model.VersionGenerator
import br.praveska.model.accuracyFraction
import br.praveska.model.barFraction
import br.praveska.model.batchSummary
import br.praveska.model.cardQueueLabel
import br.praveska.model.correctionHero
import br.praveska.model.distributionFractions
import br.praveska.model.doubtSummary
import br.praveska.model.missingParts
import br.praveska.model.plainText
import br.praveska.model.readingStatusLabel
import br.praveska.model.sortedStudentResults
import br.praveska.model.topDistractors
import br.praveska.scanner.CardLayout
import br.praveska.scanner.CardLayoutEngine
import br.praveska.scanner.GenericCardReading
import br.praveska.scanner.Geometry
import br.praveska.scanner.GrayImage
import br.praveska.scanner.Omr
import br.praveska.scanner.Qr
import java.io.File
import kotlinx.coroutines.launch

/**
 * Correção (Fase 3, redesenho R3): scanner lendo o cartão gerado por
 * avaliação (QR identifica avaliação/versão/parte/aluno; sem QR,
 * escolha manual), revisão obrigatória com foto e correção tocável,
 * lote com contador, som/vibração e aviso de cartão repetido, notas
 * manuais, resultados, relatório e exportações. O cartão de teste
 * continua aqui como modo de teste claramente rotulado.
 *
 * A R3 muda só apresentação e fluxo ao redor: leitura (Omr/Qr/layouts),
 * regras de nota, duplicidade/mescla de partes e formatos de exportação
 * são exatamente os aprovados. A lógica de apresentação testável mora
 * em `model/CorrectionLogic.kt`.
 */
private enum class CorrectionMode { HOME, SCAN, REVIEW, RESULT, REPORT, TEST }

private class Draft(
    val photo: Bitmap,
    val gray: GrayImage,
    val cardIndex: Int,
    var assessmentId: String,
    var version: String,
    var part: Int,
    var totalParts: Int,
    var studentId: String?,
    var classId: String?,
    var name: String,
    var code: String,
    var layout: CardLayout,
    var reading: GenericCardReading,
    var answers: List<RowAnswer>,
)

@Composable
fun CorrectionScreen(
    assessments: List<Assessment>,
    classes: List<SchoolClass>,
    results: List<CorrectionResult>,
    repository: Repository,
    onSaveResult: (CorrectionResult) -> Unit,
    onDeleteResult: (CorrectionResult) -> Unit,
    initialAssessmentId: String? = null,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(CorrectionMode.HOME) }
    var selectedAssessmentId by remember {
        mutableStateOf(initialAssessmentId ?: assessments.firstOrNull()?.id ?: "")
    }
    var selectedClassId by remember { mutableStateOf<String?>(null) }
    var manualVersion by remember { mutableStateOf("A") }
    var drafts by remember { mutableStateOf<List<Draft>>(emptyList()) }
    // Total de cartões da foto atual, para anunciar "Cartão 1 de 2 na foto"
    // mesmo depois que o primeiro da fila é salvo/descartado.
    var queueTotal by remember { mutableStateOf(0) }
    var batchCount by remember { mutableStateOf(0) }
    // Resumo do lote encerrado, mostrado na home ao voltar do scanner.
    var finishedBatchCount by remember { mutableStateOf<Int?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var openResultId by remember { mutableStateOf<String?>(null) }

    val assessment = assessments.firstOrNull { it.id == selectedAssessmentId }
        ?: assessments.firstOrNull()

    fun processPhoto(bitmap: Bitmap) {
        val gray = bitmapToGray(bitmap)
        val detected = Omr.detect(gray)
        if (detected.isEmpty()) {
            scanError = "Não encontrei os marcadores do cartão. Enquadre o " +
                "cartão inteiro, com boa luz e sem sombra sobre os " +
                "quadrados pretos dos cantos, e tente de novo."
            return
        }
        val payloads = Qr.decode(gray)
            .sortedBy { it.second?.get(1) ?: 0.0 }
        val newDrafts = ArrayList<Draft>()
        detected.forEachIndexed { index, _ ->
            val payload = payloads.getOrNull(index)
                ?.let { CardLayoutEngine.parsePayload(it.first) }
            val target = payload?.let { p ->
                assessments.firstOrNull { it.id == p.assessmentId }
            } ?: assessment
            if (target == null) return@forEachIndexed
            val version = payload?.version ?: manualVersion
            val part = payload?.part ?: 1
            val totalParts = payload?.totalParts ?: 1
            val exam = VersionGenerator.generate(target, version)
            val student = payload?.studentId?.let { id ->
                classes.flatMap { it.students }.firstOrNull { it.id == id }
            }
            val layouts = CardLayoutEngine.layouts(target, exam, student)
            val layout = layouts.getOrNull(part - 1) ?: layouts.firstOrNull()
                ?: return@forEachIndexed
            val readings = Omr.readLayout(gray, layout)
            val reading = readings.getOrNull(index) ?: return@forEachIndexed
            val codeFromBubbles = reading.code.map { group ->
                if (group.answer >= 0) group.answer.toString() else "?"
            }.joinToString("")
            val code = payload?.studentCode?.takeIf { it.isNotBlank() }
                ?: codeFromBubbles.takeIf { it.isNotBlank() && "?" !in it }
                ?: ""
            val matchedClass = classes.firstOrNull { cls ->
                cls.students.any {
                    it.id == payload?.studentId ||
                        (code.isNotBlank() && it.code == code)
                }
            }
            val matchedStudent = matchedClass?.students?.firstOrNull {
                it.id == payload?.studentId ||
                    (code.isNotBlank() && it.code == code)
            } ?: student
            newDrafts.add(
                Draft(
                    photo = bitmap,
                    gray = gray,
                    cardIndex = index,
                    assessmentId = target.id,
                    version = version,
                    part = part,
                    totalParts = totalParts,
                    studentId = matchedStudent?.id,
                    classId = matchedClass?.id ?: selectedClassId,
                    name = matchedStudent?.name ?: "",
                    code = matchedStudent?.code?.takeIf { it.isNotBlank() } ?: code,
                    layout = layout,
                    reading = reading,
                    answers = answersFromReading(layout, reading),
                ),
            )
        }
        if (newDrafts.isEmpty()) {
            scanError = "Encontrei um cartão, mas ele não corresponde a " +
                "nenhuma avaliação com questões objetivas. Confira a " +
                "avaliação escolhida e tente de novo."
            return
        }
        scanError = null
        drafts = newDrafts
        queueTotal = newDrafts.size
        mode = CorrectionMode.REVIEW
    }

    when (mode) {
        CorrectionMode.TEST -> Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.padding(8.dp)) {
                BackButton("Correção") { mode = CorrectionMode.HOME }
            }
            ScannerScreen()
        }
        CorrectionMode.SCAN -> ScanPane(
            batchCount = batchCount,
            error = scanError,
            onBack = {
                // Voltar do scanner com cartões corrigidos encerra o lote:
                // a home mostra o resumo dispensável.
                if (batchCount > 0) finishedBatchCount = batchCount
                mode = CorrectionMode.HOME
            },
            onPhoto = { processPhoto(it) },
        )
        CorrectionMode.REVIEW -> {
            val draft = drafts.firstOrNull()
            if (draft == null) {
                mode = CorrectionMode.HOME
            } else {
                ReviewPane(
                    draft = draft,
                    assessments = assessments,
                    classes = classes,
                    results = results,
                    queueSize = drafts.size,
                    queuePosition = (queueTotal - drafts.size + 1)
                        .coerceAtLeast(1),
                    queueTotal = queueTotal,
                    onRescan = {
                        drafts = drafts.drop(1)
                        if (drafts.isEmpty()) mode = CorrectionMode.SCAN
                    },
                    onSave = { result, replaceId ->
                        if (replaceId != null) {
                            results.firstOrNull { it.id == replaceId }
                                ?.let(onDeleteResult)
                        }
                        onSaveResult(result)
                        batchCount++
                        confirmFeedback(context)
                        drafts = drafts.drop(1)
                        if (drafts.isEmpty()) mode = CorrectionMode.SCAN
                    },
                )
            }
        }
        CorrectionMode.RESULT -> {
            val result = results.firstOrNull { it.id == openResultId }
            val owner = result?.let { r ->
                assessments.firstOrNull { it.id == r.assessmentId }
            }
            if (result == null || owner == null) {
                mode = CorrectionMode.HOME
            } else {
                ResultDetail(
                    assessment = owner,
                    result = result,
                    onBack = { mode = CorrectionMode.HOME },
                    onSave = onSaveResult,
                    onDelete = {
                        onDeleteResult(result)
                        mode = CorrectionMode.HOME
                    },
                )
            }
        }
        CorrectionMode.REPORT -> {
            if (assessment == null) {
                mode = CorrectionMode.HOME
            } else {
                ReportPane(
                    assessment = assessment,
                    results = results.filter { it.assessmentId == assessment.id },
                    repository = repository,
                    onBack = { mode = CorrectionMode.HOME },
                )
            }
        }
        CorrectionMode.HOME -> CorrectionHome(
            assessments = assessments,
            classes = classes,
            results = results,
            assessment = assessment,
            selectedClassId = selectedClassId,
            manualVersion = manualVersion,
            finishedBatchCount = finishedBatchCount,
            onDismissBatchSummary = {
                finishedBatchCount = null
                batchCount = 0
            },
            onSelectAssessment = { selectedAssessmentId = it },
            onSelectClass = { selectedClassId = it },
            onSelectVersion = { manualVersion = it },
            onScan = {
                batchCount = 0
                finishedBatchCount = null
                scanError = null
                mode = CorrectionMode.SCAN
            },
            onOpenResult = {
                openResultId = it
                mode = CorrectionMode.RESULT
            },
            onReport = { mode = CorrectionMode.REPORT },
            onTestCard = { mode = CorrectionMode.TEST },
        )
    }
}

private fun answersFromReading(
    layout: CardLayout,
    reading: GenericCardReading,
): List<RowAnswer> = layout.rows.mapIndexed { i, row ->
    val group = reading.rows.getOrNull(i)
    val marked = if (group != null && group.answer >= 0) {
        listOf(group.answer)
    } else if (group?.status == br.praveska.scanner.GroupStatus.DOUBLE) {
        // Dupla: guarda as duas bolhas mais preenchidas para a revisão.
        group.scores.indices.sortedByDescending { group.scores[it] }.take(2)
    } else {
        emptyList()
    }
    val status = group?.status?.name ?: "BLANK"
    if (row.itemId == null) {
        RowAnswer(
            questionId = row.questionId,
            selectedAltIds = marked.mapNotNull { idx ->
                row.altIds.getOrNull(idx)
            },
            status = status,
        )
    } else {
        RowAnswer(
            questionId = row.questionId,
            itemId = row.itemId,
            selectedValue = if (marked.size == 1) marked[0] else -1,
            status = status,
        )
    }
}

private fun confirmFeedback(context: Context) {
    try {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            .startTone(ToneGenerator.TONE_PROP_BEEP, 160)
    } catch (t: Throwable) {
        // sem som, segue só com vibração
    }
    try {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)
                as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.vibrate(
            VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE),
        )
    } catch (t: Throwable) {
        // aparelho sem vibração: a confirmação visual continua valendo
    }
}

// ------------------------------------------------------- peças compartilhadas

/** Voltar com ícone + texto e alvo de toque confortável. */
@Composable
private fun BackButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(
            PraveskaIcons.ArrowBack,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

/** Forma de um item de grupo conectado pela posição (mesma do Design). */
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

/**
 * Selo de estado de uma resposta: símbolo + texto + cor semântica,
 * nunca só cor (✓ acerto, ✗ erro, ? dúvida, — em branco).
 */
@Composable
private fun AnswerStatusSeal(status: String, correct: Boolean) {
    when (status) {
        "BLANK" -> SealChip("— em branco", SealTone.WARNING)
        "DOUBLE" -> SealChip("? dupla", SealTone.DOUBT)
        "DOUBTFUL" -> SealChip("? duvidosa", SealTone.DOUBT)
        else -> if (correct) {
            SealChip("✓ acerto", SealTone.SUCCESS)
        } else {
            SealChip("✗ erro", SealTone.DANGER)
        }
    }
}

/** Texto do estado de uma resposta, para leitor de tela. */
private fun answerStatusText(status: String, correct: Boolean): String {
    val label = readingStatusLabel(status)
    return if (label.isNotBlank()) label else if (correct) "acerto" else "erro"
}

/** Barra simples de relatório: trilha + preenchimento proporcional. */
@Composable
private fun SimpleBar(
    fraction: Double,
    description: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(PraveskaShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .semantics { contentDescription = description },
    ) {
        val filled = barFraction(fraction, 1.0).toFloat()
        if (filled > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(filled)
                    .height(12.dp)
                    .clip(PraveskaShapes.pill)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/** Botão principal grande, com ícone e rótulo, largura toda. */
@Composable
private fun BigActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = PraveskaShapes.pill,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = PraveskaType.labelLargeEmphasized)
    }
}

/** Botão secundário grande, com ícone e rótulo, largura toda. */
@Composable
private fun BigOutlinedButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = PraveskaShapes.pill,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = PraveskaType.labelLargeEmphasized)
    }
}

// --------------------------------------------------------------------- home

@Composable
private fun CorrectionHome(
    assessments: List<Assessment>,
    classes: List<SchoolClass>,
    results: List<CorrectionResult>,
    assessment: Assessment?,
    selectedClassId: String?,
    manualVersion: String,
    finishedBatchCount: Int?,
    onDismissBatchSummary: () -> Unit,
    onSelectAssessment: (String) -> Unit,
    onSelectClass: (String?) -> Unit,
    onSelectVersion: (String) -> Unit,
    onScan: () -> Unit,
    onOpenResult: (String) -> Unit,
    onReport: () -> Unit,
    onTestCard: () -> Unit,
) {
    val own = if (assessment == null) {
        emptyList()
    } else {
        sortedStudentResults(results.filter { it.assessmentId == assessment.id })
    }
    val hero = correctionHero(
        assessments = assessments.map {
            CorrectionAssessmentRef(it.id, it.updatedAt)
        },
        results = results.map {
            CorrectionResultRef(it.id, it.assessmentId, it.createdAt, it.updatedAt)
        },
        selectedAssessmentId = assessment?.id,
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "head") {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Correção",
                        style = PraveskaType.headlineSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    HelpButton("scanner")
                }
                Text(
                    "Escaneie os cartões-resposta preenchidos: o QR " +
                        "identifica a avaliação e a versão; sem QR, vale a " +
                        "escolha abaixo. Toda leitura passa por revisão " +
                        "antes de salvar.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        val summary = finishedBatchCount?.let { batchSummary(it) }
        if (summary != null) {
            item(key = "batch-summary") {
                val semantic = LocalSemanticColors.current
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PraveskaShapes.extraLarge,
                    color = semantic.successContainer,
                    contentColor = semantic.onSuccessContainer,
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                PraveskaIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                summary.title,
                                style = PraveskaType.titleMediumEmphasized,
                                modifier = Modifier.weight(1f),
                            )
                            SealChip(
                                "${summary.count} no lote",
                                SealTone.SUCCESS,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            summary.message,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedButton(
                                onClick = onReport,
                                enabled = assessment != null,
                                modifier = Modifier.weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = PraveskaShapes.pill,
                            ) { Text("Ver relatório") }
                            TextButton(
                                onClick = onDismissBatchSummary,
                                modifier = Modifier.weight(1f)
                                    .heightIn(min = 48.dp),
                            ) { Text("Dispensar") }
                        }
                    }
                }
            }
        }
        if (assessments.isEmpty()) {
            item(key = "empty-assessments") {
                EmptyState(
                    title = "Nenhuma avaliação para corrigir",
                    message = "Crie uma avaliação primeiro, na aba " +
                        "Avaliações, gere os cartões-resposta e volte aqui " +
                        "para escanear os cartões preenchidos.",
                )
            }
        } else {
            item(key = "hero") {
                CorrectionHeroCard(
                    heroKind = hero.kind,
                    heroAssessment = assessments.firstOrNull {
                        it.id == hero.assessmentId
                    },
                    heroResult = results.firstOrNull { it.id == hero.resultId },
                    heroResultAssessment = assessments.firstOrNull {
                        it.id == hero.assessmentId
                    },
                    assessmentResultCount = hero.assessmentResultCount,
                    onScanAssessment = { id ->
                        onSelectAssessment(id)
                        onScan()
                    },
                    onOpenResult = onOpenResult,
                    onReportAssessment = { id ->
                        onSelectAssessment(id)
                        onReport()
                    },
                )
            }
            item(key = "selectors") {
                Column {
                    SectionTitle("Avaliação")
                    ChoiceChips(
                        options = assessments.map {
                            it.id to it.title.ifBlank { "Sem título" }
                        },
                        selected = assessment?.id ?: "",
                        onSelect = onSelectAssessment,
                    )
                    SectionTitle("Turma (ou avulso, sem cadastro)")
                    ChoiceChips(
                        options = listOf("" to "Avulso") +
                            classes.map { it.id to it.name },
                        selected = selectedClassId ?: "",
                        onSelect = { onSelectClass(it.ifBlank { null }) },
                    )
                    val selectedClass = classes.firstOrNull {
                        it.id == selectedClassId
                    }
                    if (selectedClass == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SealChip("Modo avulso", SealTone.WARNING)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Sem turma: os resultados ficam só com " +
                                    "nome/código lidos e podem ser " +
                                    "aproveitados ao cadastrar a turma.",
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SealChip(
                                "Turma: ${selectedClass.name}",
                                SealTone.PRIMARY,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Cartões casam com os alunos desta turma " +
                                    "pelo código ou pelo QR.",
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    SectionTitle("Versão, se o QR não ler")
                    ChoiceChips(
                        options = listOf("A", "B", "C", "D", "Original")
                            .map { it to it },
                        selected = manualVersion,
                        onSelect = onSelectVersion,
                    )
                    Text(
                        "Vale só quando o QR do cartão não é lido; com QR, " +
                            "a versão vem do próprio cartão.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigActionButton(
                        label = "Escanear cartões",
                        icon = PraveskaIcons.Camera,
                        onClick = onScan,
                        enabled = assessment != null,
                    )
                    BigOutlinedButton(
                        label = "Relatório e exportação",
                        icon = PraveskaIcons.Description,
                        onClick = onReport,
                        enabled = assessment != null,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SealChip("Teste", SealTone.NEUTRAL)
                        TextButton(
                            onClick = onTestCard,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Modo de teste: cartão de teste do protótipo")
                        }
                    }
                }
            }
            if (assessment != null) {
                item(key = "results-title") {
                    SectionTitle(
                        "Resultados de “${assessment.title}” (${own.size})",
                    )
                }
                if (own.isEmpty()) {
                    item(key = "results-empty") {
                        EmptyState(
                            title = "Nenhum cartão corrigido ainda",
                            message = "Escaneie os cartões-resposta " +
                                "preenchidos desta avaliação; cada leitura " +
                                "passa pela revisão antes de virar nota aqui.",
                            actionLabel = "Escanear cartões",
                            onAction = onScan,
                        )
                    }
                } else {
                    itemsIndexed(own, key = { _, it -> it.id }) { index, result ->
                        ResultRow(
                            assessment = assessment,
                            result = result,
                            position = connectedPosition(index, own.size),
                            onClick = { onOpenResult(result.id) },
                        )
                    }
                }
            }
        }
        item(key = "bottom-space") { Spacer(Modifier.height(24.dp)) }
    }
}

/** Herói da Correção: próxima avaliação a corrigir ou última correção. */
@Composable
private fun CorrectionHeroCard(
    heroKind: CorrectionHeroKind,
    heroAssessment: Assessment?,
    heroResult: CorrectionResult?,
    heroResultAssessment: Assessment?,
    assessmentResultCount: Int,
    onScanAssessment: (String) -> Unit,
    onOpenResult: (String) -> Unit,
    onReportAssessment: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PraveskaShapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            when (heroKind) {
                CorrectionHeroKind.NEXT_TO_CORRECT -> {
                    Text(
                        "Próximo a corrigir",
                        style = PraveskaType.labelLargeEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        heroAssessment?.title?.ifBlank { "Sem título" }
                            ?: "Avaliação",
                        style = PraveskaType.titleLargeEmphasized,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SealChip("Sem correções ainda", SealTone.WARNING)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Escaneie o primeiro cartão para começar.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    BigActionButton(
                        label = "Escanear cartões",
                        icon = PraveskaIcons.Camera,
                        onClick = {
                            heroAssessment?.id?.let(onScanAssessment)
                        },
                        enabled = heroAssessment != null,
                    )
                }
                CorrectionHeroKind.LAST_CORRECTION -> {
                    Text(
                        "Última correção",
                        style = PraveskaType.labelLargeEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                heroResult?.studentName
                                    ?.ifBlank { "(sem nome)" } ?: "(sem nome)",
                                style = PraveskaType.titleLargeEmphasized,
                            )
                            Text(
                                (heroResultAssessment?.title
                                    ?.ifBlank { "Sem título" }
                                    ?: "Avaliação") +
                                    if (heroResult != null &&
                                        heroResult.studentCode.isNotBlank()
                                    ) {
                                        " · ${heroResult.studentCode}"
                                    } else {
                                        ""
                                    },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(6.dp),
                            ) {
                                SealChip(
                                    "Versão ${heroResult?.version ?: "A"}",
                                    SealTone.PRIMARY,
                                )
                                SealChip(
                                    "$assessmentResultCount correção(ões) " +
                                        "nesta avaliação",
                                    SealTone.NEUTRAL,
                                )
                            }
                        }
                        if (heroResult != null && heroResultAssessment != null) {
                            Spacer(Modifier.width(12.dp))
                            HeroNumber(
                                value = Grading.fmt(
                                    Grading.finalScore(
                                        heroResultAssessment, heroResult,
                                    ),
                                ),
                                label = "de " + Grading.fmt(
                                    Grading.maxScore(heroResultAssessment),
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    BigActionButton(
                        label = "Escanear próximo cartão",
                        icon = PraveskaIcons.Camera,
                        onClick = {
                            heroAssessment?.id?.let(onScanAssessment)
                        },
                        enabled = heroAssessment != null,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedButton(
                            onClick = { heroResult?.id?.let(onOpenResult) },
                            enabled = heroResult != null,
                            modifier = Modifier.weight(1f)
                                .heightIn(min = 48.dp),
                            shape = PraveskaShapes.pill,
                        ) { Text("Ver resultado") }
                        OutlinedButton(
                            onClick = {
                                heroAssessment?.id?.let(onReportAssessment)
                            },
                            enabled = heroAssessment != null,
                            modifier = Modifier.weight(1f)
                                .heightIn(min = 48.dp),
                            shape = PraveskaShapes.pill,
                        ) { Text("Relatório") }
                    }
                }
                CorrectionHeroKind.NONE -> {
                    Text(
                        "Correção",
                        style = PraveskaType.titleLargeEmphasized,
                    )
                }
            }
        }
    }
}

/** Linha de resultado da home: aluno, selos e nota em destaque tabular. */
@Composable
private fun ResultRow(
    assessment: Assessment,
    result: CorrectionResult,
    position: ConnectedPosition,
    onClick: () -> Unit,
) {
    val complete = Grading.isComplete(result)
    Surface(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription =
                    "Resultado de ${result.studentName.ifBlank { "aluno sem nome" }}, " +
                        "versão ${result.version}, nota " +
                        "${Grading.fmt(Grading.finalScore(assessment, result))} de " +
                        "${Grading.fmt(Grading.maxScore(assessment))}" +
                        if (complete) "" else ", cartão incompleto"
            },
        shape = connectedShape(position),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    result.studentName.ifBlank { "(sem nome)" } +
                        if (result.studentCode.isNotBlank()) {
                            " · ${result.studentCode}"
                        } else {
                            ""
                        },
                    style = PraveskaType.titleMediumEmphasized,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SealChip("Versão ${result.version}", SealTone.PRIMARY)
                    if (!complete) {
                        SealChip(
                            "! Cartão incompleto " +
                                "(${result.scannedParts.size} de " +
                                "${result.totalParts} partes)",
                            SealTone.WARNING,
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    Grading.fmt(Grading.finalScore(assessment, result)),
                    style = PraveskaType.tabularTitle,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "de ${Grading.fmt(Grading.maxScore(assessment))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                PraveskaIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ------------------------------------------------------------------ scanner

@Composable
private fun ScanPane(
    batchCount: Int,
    error: String?,
    onBack: () -> Unit,
    onPhoto: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasPermission = granted }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            loadBitmapFromUri(context, uri, 2400)?.let(onPhoto)
                ?: Toast.makeText(
                    context, "Não consegui abrir essa imagem.", Toast.LENGTH_LONG,
                ).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackButton("Correção", onBack)
            Spacer(Modifier.weight(1f))
            BatchCounter(batchCount)
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            val semantic = LocalSemanticColors.current
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = PraveskaShapes.large,
                color = semantic.dangerContainer,
                contentColor = semantic.onDangerContainer,
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        PraveskaIcons.Info,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (!hasPermission) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = PraveskaShapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.size(72.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerLowest,
                                PraveskaShapes.cookie,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            PraveskaIcons.Camera,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Câmera para escanear os cartões",
                        style = PraveskaType.titleMediumEmphasized,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Para escanear os cartões, o Praveska precisa da " +
                            "câmera. Ela é usada só aqui, no seu aparelho, " +
                            "e a permissão é pedida só ao abrir o scanner.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    BigActionButton(
                        label = "Permitir câmera",
                        icon = PraveskaIcons.Camera,
                        onClick = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    BigOutlinedButton(
                        label = "Usar foto da galeria",
                        icon = PraveskaIcons.Image,
                        onClick = { galleryLauncher.launch("image/*") },
                    )
                }
            }
            return@Column
        }
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .clip(PraveskaShapes.extraLarge),
        ) {
            LiveScanner(onCaptured = onPhoto, onGallery = {})
        }
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = PraveskaShapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    PraveskaIcons.AnswerCard,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Aponte para o cartão inteiro: a moldura fica verde " +
                        "quando os marcadores são encontrados e a captura " +
                        "é automática. Um cartão atrás do outro; cada " +
                        "leitura passa pela revisão.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        BigOutlinedButton(
            label = "Usar foto da galeria",
            icon = PraveskaIcons.Image,
            onClick = { galleryLauncher.launch("image/*") },
        )
    }
}

/**
 * Contador grande do lote: pulsa (escala nas molas da fundação) a cada
 * cartão confirmado; com animações desligadas, só troca o número.
 */
@Composable
private fun BatchCounter(batchCount: Int) {
    val animated = PraveskaMotion.animationsEnabled()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(batchCount) {
        if (batchCount > 0 && animated) {
            scale.snapTo(1.18f)
            scale.animateTo(1f, PraveskaMotion.spatialFast())
        }
    }
    Surface(
        shape = PraveskaShapes.pill,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .graphicsLayer(scaleX = scale.value, scaleY = scale.value)
            .semantics {
                contentDescription =
                    "Corrigidos neste lote: $batchCount"
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                PraveskaIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Lote: ",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                batchCount.toString(),
                style = PraveskaType.tabularTitle,
            )
        }
    }
}

// ------------------------------------------------------------------ revisão

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewPane(
    draft: Draft,
    assessments: List<Assessment>,
    classes: List<SchoolClass>,
    results: List<CorrectionResult>,
    queueSize: Int,
    queuePosition: Int,
    queueTotal: Int,
    onRescan: () -> Unit,
    onSave: (CorrectionResult, String?) -> Unit,
) {
    val context = LocalContext.current
    var answers by remember(draft) { mutableStateOf(draft.answers) }
    var name by remember(draft) { mutableStateOf(draft.name) }
    var code by remember(draft) { mutableStateOf(draft.code) }
    var assessmentId by remember(draft) { mutableStateOf(draft.assessmentId) }
    var version by remember(draft) { mutableStateOf(draft.version) }
    var manualGrades by remember(draft) {
        mutableStateOf<Map<String, Double>>(emptyMap())
    }
    var essayGrade by remember(draft) { mutableStateOf<Double?>(null) }
    var overrideText by remember(draft) { mutableStateOf("") }
    var duplicateOf by remember(draft) { mutableStateOf<CorrectionResult?>(null) }

    val assessment = assessments.firstOrNull { it.id == assessmentId }
    if (assessment == null) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Avaliação não encontrada para este cartão.")
            Spacer(Modifier.height(12.dp))
            BigActionButton(
                label = "Voltar ao scanner",
                icon = PraveskaIcons.Camera,
                onClick = onRescan,
            )
        }
        return
    }

    fun relayout(newAssessment: Assessment, newVersion: String) {
        val exam = VersionGenerator.generate(newAssessment, newVersion)
        val student = draft.studentId?.let { id ->
            classes.flatMap { it.students }.firstOrNull { it.id == id }
        }
        val layouts = CardLayoutEngine.layouts(newAssessment, exam, student)
        val layout = layouts.getOrNull(draft.part - 1) ?: layouts.firstOrNull()
            ?: return
        val reading = Omr.readLayout(draft.gray, layout)
            .getOrNull(draft.cardIndex) ?: return
        draft.layout = layout
        draft.reading = reading
        answers = answersFromReading(layout, reading)
    }

    fun buildResult(): CorrectionResult {
        val matchedClass = classes.firstOrNull { cls ->
            cls.students.any {
                it.id == draft.studentId ||
                    (code.isNotBlank() && it.code == code)
            }
        }
        val matchedStudent = matchedClass?.students?.firstOrNull {
            it.id == draft.studentId || (code.isNotBlank() && it.code == code)
        }
        return CorrectionResult(
            assessmentId = assessment.id,
            version = version,
            classId = matchedClass?.id ?: draft.classId,
            studentId = matchedStudent?.id ?: draft.studentId,
            studentName = name.ifBlank { matchedStudent?.name ?: "" },
            studentCode = code,
            answers = answers,
            manualGrades = manualGrades,
            essayGrade = essayGrade,
            finalOverride = overrideText.replace(',', '.').toDoubleOrNull(),
            scannedParts = listOf(draft.part),
            totalParts = draft.totalParts,
        )
    }

    fun trySave() {
        val candidate = buildResult()
        val duplicate = Grading.findDuplicate(results, candidate)
        if (duplicate == null) {
            onSave(candidate, null)
            return
        }
        if (draft.part !in duplicate.scannedParts) {
            // Outra parte do mesmo cartão: mescla no resultado existente.
            val partQuestionIds = draft.layout.rows.map { it.questionId }.toSet()
            val merged = duplicate.copy(
                answers = duplicate.answers.filter {
                    it.questionId !in partQuestionIds
                } + candidate.answers,
                scannedParts = (duplicate.scannedParts + draft.part).sorted(),
                totalParts = maxOf(duplicate.totalParts, draft.totalParts),
                manualGrades = duplicate.manualGrades + candidate.manualGrades,
                essayGrade = candidate.essayGrade ?: duplicate.essayGrade,
                updatedAt = System.currentTimeMillis(),
            )
            onSave(merged, duplicate.id)
            Toast.makeText(
                context,
                "Parte ${draft.part} juntada ao resultado já corrigido.",
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        duplicateOf = duplicate
    }

    // Nota-herói ao vivo: mesma soma de sempre, recalculada a cada
    // correção de linha ou lançamento manual.
    val preview = buildResult()
    val doubts = doubtSummary(answers)
    val queueLabel = cardQueueLabel(queuePosition, queueTotal)
        ?: if (queueSize > 1) "$queueSize cartões na foto" else null
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Índices fixos dos itens antes das linhas (head, hero, foto,
    // identidade, dúvidas, título): a primeira linha é o item 6.
    val firstRowItemIndex = 6

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "head") {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Revisão da leitura",
                        style = PraveskaType.headlineSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    HelpButton("scanner")
                }
                if (queueLabel != null) {
                    Spacer(Modifier.height(6.dp))
                    SealChip(queueLabel, SealTone.PRIMARY)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Confira os círculos sobre a foto e toque numa linha " +
                        "para corrigir a leitura. Verde: acerto; vermelho: " +
                        "erro ou dupla; amarelo: em branco ou duvidosa. " +
                        "Dupla, branco e duvidosa confirmada valem zero " +
                        "na questão.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item(key = "hero") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = PraveskaShapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HeroNumber(
                            value = Grading.fmt(
                                Grading.finalScore(assessment, preview),
                            ),
                            label = "nota de " +
                                Grading.fmt(Grading.maxScore(assessment)),
                            modifier = Modifier.weight(1f),
                        )
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SealChip("Versão $version", SealTone.PRIMARY)
                            if (draft.totalParts > 1) {
                                SealChip(
                                    "Parte ${draft.part} de ${draft.totalParts}",
                                    SealTone.NEUTRAL,
                                )
                            }
                            if (doubts.isEmpty) {
                                SealChip("✓ Sem dúvidas", SealTone.SUCCESS)
                            } else {
                                SealChip(
                                    "? ${doubts.headline()}",
                                    SealTone.DOUBT,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Objetivas " +
                            Grading.fmt(
                                Grading.objectiveScore(assessment, preview),
                            ) +
                            " + discursivas/redação " +
                            Grading.fmt(
                                Grading.manualScore(assessment, preview),
                            ) +
                            if (preview.finalOverride != null) {
                                " · nota final editada à mão"
                            } else {
                                ""
                            },
                        style = PraveskaType.tabularBody,
                    )
                }
            }
        }
        item(key = "photo") {
            CardPhoto(draft, answers)
        }
        item(key = "identity") {
            Column {
                SectionTitle("Avaliação e versão (confira; o QR já preenche)")
                ChoiceChips(
                    options = assessments.map {
                        it.id to it.title.ifBlank { "Sem título" }
                    },
                    selected = assessmentId,
                    onSelect = { id ->
                        assessmentId = id
                        assessments.firstOrNull { it.id == id }
                            ?.let { relayout(it, version) }
                    },
                )
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = listOf("A", "B", "C", "D", "Original").map { it to it },
                    selected = version,
                    onSelect = { v ->
                        version = v
                        relayout(assessment, v)
                    },
                )
                if (draft.totalParts > 1) {
                    Text(
                        "Cartão parte ${draft.part} de ${draft.totalParts}: " +
                            "as outras partes juntam no mesmo resultado " +
                            "ao serem escaneadas.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(8.dp))
                LabeledField("Nome do aluno", name, { name = it })
                Spacer(Modifier.height(8.dp))
                LabeledField("Código/matrícula", code, { code = it })
                if (name.isBlank() && code.isBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SealChip("Avulso", SealTone.WARNING)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Sem nome nem código, o resultado fica avulso " +
                                "e pode ser aproveitado ao cadastrar a turma.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        item(key = "doubts") {
            val semantic = LocalSemanticColors.current
            if (doubts.isEmpty) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PraveskaShapes.large,
                    color = semantic.successContainer,
                    contentColor = semantic.onSuccessContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            PraveskaIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Nenhuma resposta para conferir: a leitura " +
                                "veio limpa.",
                            style = PraveskaType.bodyMediumEmphasized,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PraveskaShapes.large,
                    color = semantic.doubtContainer,
                    contentColor = semantic.onDoubtContainer,
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                PraveskaIcons.Help,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                doubts.headline(),
                                style = PraveskaType.titleMediumEmphasized,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            buildString {
                                val parts = ArrayList<String>()
                                if (doubts.blank > 0) {
                                    parts.add("${doubts.blank} em branco")
                                }
                                if (doubts.double > 0) {
                                    parts.add("${doubts.double} dupla(s)")
                                }
                                if (doubts.doubtful > 0) {
                                    parts.add("${doubts.doubtful} duvidosa(s)")
                                }
                                append(parts.joinToString(" · "))
                                append(
                                    ". Toque numa questão para ir até a " +
                                        "linha dela; toque na linha para " +
                                        "corrigir a leitura.",
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            doubts.indices.forEach { rowIndex ->
                                val row = draft.layout.rows.getOrNull(rowIndex)
                                val answer = answers.getOrNull(rowIndex)
                                if (row != null && answer != null) {
                                    Surface(
                                        shape = PraveskaShapes.pill,
                                        color = MaterialTheme.colorScheme
                                            .surfaceContainerLowest,
                                        contentColor = MaterialTheme
                                            .colorScheme.onSurface,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                            .clickable {
                                                scope.launch {
                                                    listState.animateScrollToItem(
                                                        firstRowItemIndex +
                                                            rowIndex,
                                                    )
                                                }
                                            }
                                            .semantics {
                                                contentDescription =
                                                    "Ir para a questão " +
                                                        "${row.label}, " +
                                                        readingStatusLabel(
                                                            answer.status,
                                                        )
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = 14.dp,
                                                vertical = 10.dp,
                                            ),
                                            verticalAlignment =
                                                Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "? ${row.label} " +
                                                    readingStatusLabel(
                                                        answer.status,
                                                    ),
                                                style = PraveskaType
                                                    .labelLargeEmphasized,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "rows-title") {
            SectionTitle("Respostas lidas (toque para corrigir)")
        }
        itemsIndexed(
            draft.layout.rows,
            key = { index, _ -> "row-$index" },
        ) { i, row ->
            val answer = answers.getOrNull(i)
            val correct = isRowCorrect(row, answer)
            val status = answer?.status ?: "BLANK"
            Surface(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable {
                        answers = answers.mapIndexed { j, current ->
                            if (j != i) current else cycleAnswer(row, current)
                        }
                    }
                    .semantics {
                        contentDescription =
                            "Questão ${row.label}, resposta " +
                                "${answerLabel(row, answer)}, " +
                                "${answerStatusText(status, correct)}. " +
                                "Toque para corrigir a leitura."
                    },
                shape = connectedShape(
                    connectedPosition(i, draft.layout.rows.size),
                ),
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = 16.dp, vertical = 12.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        row.label,
                        style = PraveskaType.titleMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        answerLabel(row, answer),
                        style = PraveskaType.tabularTitle,
                        modifier = Modifier.weight(1f),
                    )
                    AnswerStatusSeal(status, correct)
                }
            }
        }
        item(key = "manual") {
            ManualGrades(
                assessment = assessment,
                manualGrades = manualGrades,
                essayGrade = essayGrade,
                onManual = { manualGrades = it },
                onEssay = { essayGrade = it },
            )
        }
        item(key = "total") {
            Column {
                SectionTitle("Nota final")
                LabeledField(
                    "Nota final editada (vazio = soma automática)",
                    overrideText,
                    { overrideText = it },
                    hint = "ex.: 7,5",
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Objetivas ${Grading.fmt(Grading.objectiveScore(assessment, preview))}" +
                        " + discursivas/redação " +
                        "${Grading.fmt(Grading.manualScore(assessment, preview))}" +
                        " = nota ${Grading.fmt(Grading.finalScore(assessment, preview))}" +
                        " de ${Grading.fmt(Grading.maxScore(assessment))}",
                    style = PraveskaType.tabularTitle,
                )
                Spacer(Modifier.height(12.dp))
                BigActionButton(
                    label = "Salvar e escanear próximo",
                    icon = PraveskaIcons.Check,
                    onClick = { trySave() },
                )
                Spacer(Modifier.height(8.dp))
                BigOutlinedButton(
                    label = "Descartar e reescanear",
                    icon = PraveskaIcons.Close,
                    onClick = onRescan,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    duplicateOf?.let { duplicate ->
        AlertDialog(
            onDismissRequest = { duplicateOf = null },
            title = { Text("Cartão repetido?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Já existe correção desta avaliação para " +
                            duplicate.studentName.ifBlank {
                                duplicate.studentCode.ifBlank { "este aluno" }
                            } +
                            ". Substituir pela leitura nova ou manter a " +
                            "anterior?",
                    )
                    Text(
                        "Nota anterior: " +
                            Grading.fmt(
                                Grading.finalScore(assessment, duplicate),
                            ) +
                            " de ${Grading.fmt(Grading.maxScore(assessment))}" +
                            " (versão ${duplicate.version})",
                        style = PraveskaType.tabularBody,
                    )
                    Text(
                        "Nota da leitura nova: " +
                            Grading.fmt(
                                Grading.finalScore(assessment, preview),
                            ) +
                            " de ${Grading.fmt(Grading.maxScore(assessment))}" +
                            " (versão $version)",
                        style = PraveskaType.tabularBody,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    duplicateOf = null
                    onSave(buildResult(), duplicate.id)
                }) { Text("Substituir") }
            },
            dismissButton = {
                TextButton(onClick = { duplicateOf = null }) {
                    Text("Manter anterior")
                }
            },
        )
    }
}

private fun isRowCorrect(
    row: br.praveska.scanner.CardRowSpec,
    answer: RowAnswer?,
): Boolean {
    if (answer == null) return false
    return if (row.itemId == null) {
        answer.selectedAltIds.toSet() == row.correctAltIds.toSet() &&
            answer.selectedAltIds.isNotEmpty()
    } else {
        answer.selectedValue == row.correctIndices.firstOrNull()
    }
}

private fun answerLabel(
    row: br.praveska.scanner.CardRowSpec,
    answer: RowAnswer?,
): String {
    if (answer == null) return "—"
    return if (row.itemId == null) {
        val letters = answer.selectedAltIds.mapNotNull { id ->
            val idx = row.altIds.indexOf(id)
            row.optionLabels.getOrNull(idx)
        }
        if (letters.isEmpty()) "—" else letters.joinToString(" + ")
    } else {
        row.optionLabels.getOrNull(answer.selectedValue) ?: "—"
    }
}

private fun cycleAnswer(
    row: br.praveska.scanner.CardRowSpec,
    current: RowAnswer,
): RowAnswer {
    return if (row.itemId == null) {
        val currentIdx = current.selectedAltIds.firstOrNull()
            ?.let { row.altIds.indexOf(it) } ?: -1
        val next = currentIdx + 1
        if (next >= row.altIds.size) {
            current.copy(selectedAltIds = emptyList(), status = "BLANK")
        } else {
            current.copy(
                selectedAltIds = listOf(row.altIds[next]),
                status = "OK",
            )
        }
    } else {
        val next = current.selectedValue + 1
        if (next >= row.optionLabels.size) {
            current.copy(selectedValue = -1, status = "BLANK")
        } else {
            current.copy(selectedValue = next, status = "OK")
        }
    }
}

@Composable
private fun CardPhoto(draft: Draft, answers: List<RowAnswer>) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .aspectRatio(draft.photo.width.toFloat() / draft.photo.height.toFloat())
            .clip(PraveskaShapes.large)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                PraveskaShapes.large,
            ),
    ) {
        Image(
            bitmap = draft.photo.asImageBitmap(),
            contentDescription = "Foto do cartão escaneado, com círculos " +
                "sobre as respostas lidas",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            draft.layout.rows.forEachIndexed { i, row ->
                val answer = answers.getOrNull(i)
                val markedIdx = if (row.itemId == null) {
                    answer?.selectedAltIds?.mapNotNull { id ->
                        row.altIds.indexOf(id).takeIf { it >= 0 }
                    } ?: emptyList()
                } else {
                    listOfNotNull(answer?.selectedValue?.takeIf { it >= 0 })
                }
                val color = when {
                    answer == null || answer.status != "OK" -> Color(0xFFF2B705)
                    isRowCorrect(row, answer) -> Color(0xFF22C55E)
                    else -> Color(0xFFEF4444)
                }
                val targets = if (markedIdx.isEmpty()) {
                    row.correctIndices
                } else {
                    markedIdx
                }
                targets.forEach { idx ->
                    val bubble = draft.layout.bubbles.getOrNull(i)?.getOrNull(idx)
                        ?: return@forEach
                    val p = Omr.applyH(
                        draft.reading.homography, bubble.x, bubble.y,
                    )
                    val center = Offset(
                        (p[0] / draft.gray.width * size.width).toFloat(),
                        (p[1] / draft.gray.height * size.height).toFloat(),
                    )
                    val r = (bubble.r * 1.9 /
                        Geometry.CARD_W * size.width).toFloat()
                        .coerceAtLeast(7f)
                    drawCircle(color, r, center, style = Stroke(3f))
                }
            }
        }
    }
}

@Composable
private fun ManualGrades(
    assessment: Assessment,
    manualGrades: Map<String, Double>,
    essayGrade: Double?,
    onManual: (Map<String, Double>) -> Unit,
    onEssay: (Double?) -> Unit,
) {
    val discursive = assessment.questions.filter {
        it.type == br.praveska.model.QuestionType.DISCURSIVE
    }
    if (discursive.isEmpty() && !assessment.essay.enabled) return
    val itemCount = discursive.size + if (assessment.essay.enabled) 1 else 0
    Column {
        SectionTitle("Discursivas e redação (lançamento manual)")
        Text(
            "Lance a nota de cada questão discursiva e da redação; " +
                "não lançada vale zero. O critério cadastrado aparece " +
                "em cada cartão.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        ConnectedGroup {
            discursive.forEachIndexed { index, question ->
                val number = assessment.questions.indexOf(question) + 1
                Item(position = connectedPosition(index, itemCount)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Questão $number",
                                style = PraveskaType.titleMediumEmphasized,
                                modifier = Modifier.weight(1f),
                            )
                            SealChip(
                                "valor ${Grading.fmt(question.value)}",
                                SealTone.NEUTRAL,
                            )
                        }
                        if (question.gradingCriteria.plainText().isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Critério: " +
                                    question.gradingCriteria.plainText(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        NumberField(
                            label = "Nota da questão $number",
                            value = manualGrades[question.id] ?: 0.0,
                            onChange = {
                                onManual(manualGrades + (question.id to it))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            if (assessment.essay.enabled) {
                Item(
                    position = connectedPosition(itemCount - 1, itemCount),
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Redação",
                                style = PraveskaType.titleMediumEmphasized,
                                modifier = Modifier.weight(1f),
                            )
                            SealChip(
                                "valor ${Grading.fmt(assessment.essay.value)}",
                                SealTone.NEUTRAL,
                            )
                        }
                        if (assessment.essay.instructions.plainText()
                                .isNotBlank()
                        ) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Instruções: " +
                                    assessment.essay.instructions
                                        .plainText().take(160),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        NumberField(
                            label = "Nota da redação",
                            value = essayGrade ?: 0.0,
                            onChange = { onEssay(it) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------- detalhe/relatório

@Composable
private fun ResultDetail(
    assessment: Assessment,
    result: CorrectionResult,
    onBack: () -> Unit,
    onSave: (CorrectionResult) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember(result.id) { mutableStateOf(result.studentName) }
    var code by remember(result.id) { mutableStateOf(result.studentCode) }
    var manualGrades by remember(result.id) { mutableStateOf(result.manualGrades) }
    var essayGrade by remember(result.id) { mutableStateOf(result.essayGrade) }
    var overrideText by remember(result.id) {
        mutableStateOf(result.finalOverride?.let { Grading.fmt(it) } ?: "")
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val current = result.copy(
        studentName = name,
        studentCode = code,
        manualGrades = manualGrades,
        essayGrade = essayGrade,
        finalOverride = overrideText.replace(',', '.').toDoubleOrNull(),
    )
    val exam = remember(assessment, result.version) {
        VersionGenerator.generate(assessment, result.version)
    }
    val rows = remember(exam) { CardLayoutEngine.rowsFor(exam) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "head") {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                BackButton("Correção", onBack)
                Text(
                    assessment.title.ifBlank { "Sem título" },
                    style = PraveskaType.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SealChip("Versão ${result.version}", SealTone.PRIMARY)
                    if (!Grading.isComplete(result)) {
                        SealChip(
                            "! Cartão incompleto " +
                                "(${result.scannedParts.size} de " +
                                "${result.totalParts} partes; faltam " +
                                missingParts(result).joinToString(", ") +
                                ")",
                            SealTone.WARNING,
                        )
                    } else {
                        SealChip("✓ Cartão completo", SealTone.SUCCESS)
                    }
                }
            }
        }
        item(key = "hero") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = PraveskaShapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        name.ifBlank { "(sem nome)" } +
                            if (code.isNotBlank()) " · $code" else "",
                        style = PraveskaType.titleLargeEmphasized,
                    )
                    Spacer(Modifier.height(8.dp))
                    HeroNumber(
                        value = Grading.fmt(
                            Grading.finalScore(assessment, current),
                        ),
                        label = "nota de " +
                            Grading.fmt(Grading.maxScore(assessment)) +
                            " (objetivas " +
                            Grading.fmt(
                                Grading.objectiveScore(assessment, current),
                            ) +
                            " + manuais " +
                            Grading.fmt(
                                Grading.manualScore(assessment, current),
                            ) + ")",
                    )
                }
            }
        }
        item(key = "identity") {
            Column {
                SectionTitle("Aluno")
                LabeledField("Nome do aluno", name, { name = it })
                Spacer(Modifier.height(8.dp))
                LabeledField("Código/matrícula", code, { code = it })
            }
        }
        item(key = "answers-title") {
            SectionTitle("Respostas objetivas")
        }
        if (rows.isEmpty()) {
            item(key = "answers-empty") {
                Text(
                    "Esta avaliação não tem questões objetivas no cartão.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            itemsIndexed(rows, key = { index, _ -> "answer-$index" }) { i, row ->
                val answer = result.answers.firstOrNull {
                    it.questionId == row.questionId && it.itemId == row.itemId
                }
                val correct = isRowCorrect(row, answer)
                val status = answer?.status ?: "BLANK"
                Surface(
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .semantics {
                            contentDescription =
                                "Questão ${row.label}, resposta " +
                                    "${answerLabel(row, answer)}, " +
                                    answerStatusText(status, correct)
                        },
                    shape = connectedShape(connectedPosition(i, rows.size)),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = 16.dp, vertical = 12.dp,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            row.label,
                            style = PraveskaType.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            answerLabel(row, answer),
                            style = PraveskaType.tabularTitle,
                            modifier = Modifier.weight(1f),
                        )
                        AnswerStatusSeal(status, correct)
                    }
                }
            }
        }
        item(key = "manual") {
            ManualGrades(
                assessment = assessment,
                manualGrades = manualGrades,
                essayGrade = essayGrade,
                onManual = { manualGrades = it },
                onEssay = { essayGrade = it },
            )
        }
        item(key = "total") {
            Column {
                SectionTitle("Nota final")
                LabeledField(
                    "Nota final editada (vazio = soma automática)",
                    overrideText,
                    { overrideText = it },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Nota ${Grading.fmt(Grading.finalScore(assessment, current))}" +
                        " de ${Grading.fmt(Grading.maxScore(assessment))}" +
                        " (objetivas ${Grading.fmt(Grading.objectiveScore(assessment, current))}" +
                        " + manuais ${Grading.fmt(Grading.manualScore(assessment, current))})",
                    style = PraveskaType.tabularTitle,
                )
                Spacer(Modifier.height(12.dp))
                BigActionButton(
                    label = "Salvar alterações",
                    icon = PraveskaIcons.Check,
                    onClick = {
                        onSave(
                            current.copy(updatedAt = System.currentTimeMillis()),
                        )
                        onBack()
                    },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = PraveskaShapes.pill,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(
                        PraveskaIcons.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Excluir resultado",
                        style = PraveskaType.labelLargeEmphasized,
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Excluir resultado?") },
            text = { Text("A correção deste aluno será apagada.") },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun ReportPane(
    assessment: Assessment,
    results: List<CorrectionResult>,
    repository: Repository,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val report = remember(assessment, results) {
        Reports.build(assessment, results)
    }
    var busy by remember { mutableStateOf(false) }

    val csvSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            writeToUri(context, uri, Reports.csv(assessment, results)
                .toByteArray(Charsets.UTF_8))
        }
    }
    val xlsxSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        ),
    ) { uri ->
        if (uri != null) {
            writeToUri(context, uri, Reports.xlsx(assessment, results))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "head") {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                BackButton("Correção", onBack)
                Text(
                    "Relatório — ${assessment.title.ifBlank { "Sem título" }}",
                    style = PraveskaType.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (results.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "Nenhuma correção ainda",
                    message = "Escaneie os cartões desta avaliação para " +
                        "ver média, distribuição, acerto por questão e " +
                        "exportar os resultados.",
                    actionLabel = "Voltar para escanear",
                    onAction = onBack,
                )
            }
        } else {
            item(key = "hero") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PraveskaShapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HeroNumber(
                                value = Grading.fmt(report.mean),
                                label = "média da turma, de " +
                                    Grading.fmt(Grading.maxScore(assessment)),
                                modifier = Modifier.weight(1f),
                            )
                            SealChip(
                                "${report.count} correção(ões)",
                                SealTone.PRIMARY,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ReportStat(
                                "Mediana",
                                Grading.fmt(report.median),
                                Modifier.weight(1f),
                            )
                            ReportStat(
                                "Menor nota",
                                Grading.fmt(report.min),
                                Modifier.weight(1f),
                            )
                            ReportStat(
                                "Maior nota",
                                Grading.fmt(report.max),
                                Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            item(key = "dist") {
                val fractions = distributionFractions(report.distribution)
                Column {
                    SectionTitle("Distribuição das notas")
                    ConnectedGroup {
                        report.distribution.forEachIndexed { index, (label, count) ->
                            Item(
                                position = connectedPosition(
                                    index, report.distribution.size,
                                ),
                            ) {
                                Column {
                                    Row(
                                        verticalAlignment =
                                            Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            label,
                                            style = PraveskaType
                                                .titleMediumEmphasized,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            "$count aluno(s)",
                                            style = PraveskaType.tabularBody,
                                            color = MaterialTheme.colorScheme
                                                .onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    SimpleBar(
                                        fraction = fractions.getOrElse(index) {
                                            0.0
                                        },
                                        description = "Faixa $label: " +
                                            "$count aluno(s)",
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "students-title") {
                SectionTitle("Resultado por aluno")
            }
            val sorted = sortedStudentResults(results)
            itemsIndexed(sorted, key = { _, it -> it.id }) { index, result ->
                Surface(
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .semantics {
                            contentDescription =
                                "${result.studentName.ifBlank { "Aluno sem nome" }}, " +
                                    "versão ${result.version}, nota " +
                                    Grading.fmt(
                                        Grading.finalScore(assessment, result),
                                    )
                        },
                    shape = connectedShape(
                        connectedPosition(index, sorted.size),
                    ),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = 16.dp, vertical = 12.dp,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                result.studentName.ifBlank { "(sem nome)" } +
                                    if (result.studentCode.isNotBlank()) {
                                        " (${result.studentCode})"
                                    } else {
                                        ""
                                    },
                                style = PraveskaType.titleMediumEmphasized,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(6.dp),
                            ) {
                                SealChip(
                                    "Versão ${result.version}",
                                    SealTone.PRIMARY,
                                )
                                if (!Grading.isComplete(result)) {
                                    SealChip(
                                        "! Cartão incompleto",
                                        SealTone.WARNING,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            Grading.fmt(
                                Grading.finalScore(assessment, result),
                            ),
                            style = PraveskaType.tabularTitle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            item(key = "questions") {
                Column {
                    SectionTitle("Acerto por questão e distratores")
                    if (report.questionStats.isEmpty()) {
                        Text(
                            "Esta avaliação não tem questões objetivas.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        ConnectedGroup {
                            report.questionStats.forEachIndexed { index, stat ->
                                Item(
                                    position = connectedPosition(
                                        index, report.questionStats.size,
                                    ),
                                ) {
                                    Column {
                                        Row(
                                            verticalAlignment =
                                                Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "Questão ${stat.number}",
                                                style = PraveskaType
                                                    .titleMediumEmphasized,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                Grading.fmt(
                                                    stat.avgFraction * 100,
                                                ) + "%",
                                                style = PraveskaType
                                                    .tabularTitle,
                                                color = MaterialTheme
                                                    .colorScheme.primary,
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "Aproveitamento médio · " +
                                                "${stat.fullCorrect} de " +
                                                "${stat.attempts} com " +
                                                "acerto total",
                                            style = MaterialTheme.typography
                                                .bodySmall,
                                            color = MaterialTheme.colorScheme
                                                .onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        SimpleBar(
                                            fraction = accuracyFraction(
                                                stat.avgFraction,
                                            ),
                                            description = "Questão " +
                                                "${stat.number}: " +
                                                Grading.fmt(
                                                    stat.avgFraction * 100,
                                                ) +
                                                "% de aproveitamento médio",
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        val top = topDistractors(
                                            stat.distractors,
                                        )
                                        Text(
                                            if (top.isEmpty()) {
                                                "Nenhuma alternativa " +
                                                    "marcada ainda."
                                            } else {
                                                "Mais marcadas: " +
                                                    top.joinToString(" · ") {
                                                        "${it.first}: ${it.second}"
                                                    }
                                            },
                                            color = MaterialTheme.colorScheme
                                                .onSurfaceVariant,
                                            style = MaterialTheme.typography
                                                .bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "export") {
            Column {
                SectionTitle("Exportar")
                Text(
                    "Salvar grava o arquivo onde você escolher; " +
                        "compartilhar manda pelo app que você escolher. " +
                        "O conteúdo é o mesmo de sempre.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                ConnectedGroup {
                    Item(position = ConnectedPosition.FIRST) {
                        ExportRow(
                            title = "Planilha CSV",
                            description = "Notas e respostas por aluno, " +
                                "para abrir em planilha.",
                            saveLabel = "Salvar CSV",
                            shareLabel = "Compartilhar CSV",
                            onSave = { csvSaver.launch("resultados.csv") },
                            onShare = {
                                shareBytes(
                                    context, "resultados.csv", "text/csv",
                                    Reports.csv(assessment, results)
                                        .toByteArray(Charsets.UTF_8),
                                )
                            },
                        )
                    }
                    Item(position = ConnectedPosition.MIDDLE) {
                        ExportRow(
                            title = "Planilha XLSX",
                            description = "Resultados e acerto por " +
                                "questão, em duas abas.",
                            saveLabel = "Salvar XLSX",
                            shareLabel = "Compartilhar XLSX",
                            onSave = { xlsxSaver.launch("resultados.xlsx") },
                            onShare = {
                                shareBytes(
                                    context, "resultados.xlsx",
                                    "application/vnd.openxmlformats-officedocument" +
                                        ".spreadsheetml.sheet",
                                    Reports.xlsx(assessment, results),
                                )
                            },
                        )
                    }
                    Item(position = ConnectedPosition.LAST) {
                        Column {
                            Text(
                                "Relatório em PDF",
                                style = PraveskaType.titleMediumEmphasized,
                            )
                            Text(
                                "Imprimir ou compartilhar o relatório " +
                                    "formatado, com média e alunos.",
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val html = HtmlGenerator(
                                                imageResolver = {
                                                    repository.imageUrl(it)
                                                },
                                            )
                                            .renderReport(
                                                assessment, results,
                                                preview = false,
                                            )
                                        PdfExport.print(
                                            context, html,
                                            "Resultados — ${assessment.title}",
                                            pageWidthMm = assessment.style
                                                .pageWidthMm,
                                            pageHeightMm = assessment.style
                                                .pageHeightMm,
                                        ) { error ->
                                            Toast.makeText(
                                                context, error,
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f)
                                        .heightIn(min = 52.dp),
                                    shape = PraveskaShapes.pill,
                                ) {
                                    Icon(
                                        PraveskaIcons.Print,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Imprimir PDF")
                                }
                                OutlinedButton(
                                    onClick = {
                                        busy = true
                                        val html = HtmlGenerator(
                                                imageResolver = {
                                                    repository.imageUrl(it)
                                                },
                                            )
                                            .renderReport(
                                                assessment, results,
                                                preview = true,
                                            )
                                        PdfExport.sharePdf(
                                            context, html,
                                            "Resultados — ${assessment.title}",
                                            "resultados.pdf",
                                        ) { ok, error ->
                                            busy = false
                                            if (!ok) {
                                                Toast.makeText(
                                                    context,
                                                    error
                                                        ?: "Não consegui gerar o PDF.",
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        }
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f)
                                        .heightIn(min = 52.dp),
                                    shape = PraveskaShapes.pill,
                                ) {
                                    Icon(
                                        PraveskaIcons.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Compartilhar PDF")
                                }
                            }
                        }
                    }
                }
                if (busy) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            PraveskaIcons.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Gerando PDF…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Estatística do relatório (mediana/mín/máx) em cartão tonal tabular. */
@Composable
private fun ReportStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = PraveskaShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                value,
                style = PraveskaType.tabularTitle,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Linha de exportação: título, descrição e salvar/compartilhar claros. */
@Composable
private fun ExportRow(
    title: String,
    description: String,
    saveLabel: String,
    shareLabel: String,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    Column {
        Text(title, style = PraveskaType.titleMediumEmphasized)
        Text(
            description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedButton(
                onClick = onSave,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                shape = PraveskaShapes.pill,
            ) {
                Icon(
                    PraveskaIcons.Export,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(saveLabel)
            }
            OutlinedButton(
                onClick = onShare,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                shape = PraveskaShapes.pill,
            ) {
                Icon(
                    PraveskaIcons.Share,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(shareLabel)
            }
        }
    }
}

private fun writeToUri(context: Context, uri: android.net.Uri, bytes: ByteArray) {
    Thread {
        val ok = try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            true
        } catch (t: Throwable) {
            false
        }
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            Toast.makeText(
                context,
                if (ok) "Arquivo salvo." else "Não consegui salvar o arquivo.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }.start()
}

private fun shareBytes(
    context: Context,
    fileName: String,
    mime: String,
    bytes: ByteArray,
) {
    try {
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar"))
    } catch (t: Throwable) {
        Toast.makeText(
            context, "Não consegui compartilhar o arquivo.", Toast.LENGTH_LONG,
        ).show()
    }
}
