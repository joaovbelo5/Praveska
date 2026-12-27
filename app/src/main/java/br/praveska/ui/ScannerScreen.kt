package br.praveska.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import br.praveska.scanner.EditableCard
import br.praveska.scanner.Geometry
import br.praveska.scanner.GrayImage
import br.praveska.scanner.GroupStatus
import br.praveska.scanner.Omr
import br.praveska.scanner.StabilityTracker
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * Scanner nativo do cartão-resposta (adendo da Fase 2, base da Fase 3):
 * câmera dentro do app com prévia ao vivo, moldura de enquadramento,
 * detecção dos 4 marcadores em tempo real e captura automática quando o
 * cartão está enquadrado e estável — experiência de scanner, sem app de
 * câmera externo e sem importar foto como fluxo principal.
 *
 * Nesta entrega lê o CARTÃO DE TESTE conhecido (20 múltipla escolha A–E,
 * 10 V/F C/E, código de 4 dígitos, versão A–D, 1 ou 2 por folha), com o
 * mesmo motor OMR validado no protótipo. A correção completa por avaliação
 * é a Fase 3; motor, scanner e revisão foram estruturados para ela.
 *
 * A permissão de câmera é pedida só ao abrir esta tela e é a única
 * permissão perigosa do app. Negada, o resto do app funciona normalmente.
 *
 * Redesign R3 (0.9.0): só apresentação e fluxo ao redor do motor —
 * moldura que morfa ao travar nos marcadores, pílula de estado sobre a
 * câmera, retorno visual do toque para focar, botões grandes de uma mão,
 * modo de teste bem sinalizado e revisão com número-herói, dúvidas no
 * topo e linhas conectadas. Captura, detecção, leitura e geometria dos
 * círculos de revisão não mudaram.
 */
@Composable
fun ScannerScreen() {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }

    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var cards by remember { mutableStateOf<List<EditableCard>>(emptyList()) }
    var readError by remember { mutableStateOf<String?>(null) }
    var processing by remember { mutableStateOf(false) }

    fun processBitmap(bitmap: Bitmap) {
        processing = true
        Thread {
            val readings = try {
                Omr.read(bitmapToGray(bitmap))
            } catch (t: Throwable) {
                emptyList()
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                processing = false
                photo = bitmap
                if (readings.isEmpty()) {
                    cards = emptyList()
                    readError = "Não encontrei os marcadores do cartão."
                } else {
                    cards = readings.map { EditableCard(it) }
                    readError = null
                }
            }
        }.start()
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            Thread {
                val bitmap = loadBitmapFromUri(context, uri, maxDim = 2000)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (bitmap != null) {
                        processBitmap(bitmap)
                    } else {
                        Toast.makeText(
                            context, "Não consegui abrir essa imagem.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }.start()
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Scanner de cartão-resposta",
                style = PraveskaType.headlineSmallEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            SealChip("Modo de teste", tone = SealTone.WARNING)
        }
        Spacer(Modifier.height(8.dp))
        // Cartão tonal deixando claro que aqui é só o cartão de teste do
        // protótipo — correção de verdade é na aba Correção.
        Surface(
            shape = PraveskaShapes.large,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    PraveskaIcons.Info,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    "Modo de teste — cartão de teste do protótipo " +
                        "(20 questões A–E, 10 itens C/E, código de 4 dígitos " +
                        "e versão A–D). Para corrigir cartões das suas " +
                        "avaliações, use a aba Correção. Enquadre o cartão " +
                        "na moldura; quando os 4 marcadores forem encontrados " +
                        "e o cartão estiver parado, a leitura acontece sozinha.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        val currentPhoto = photo
        when {
            processing -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = PraveskaShapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = 28.dp, vertical = 24.dp,
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(44.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Lendo o cartão…",
                            style = PraveskaType.titleMediumEmphasized,
                            modifier = Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Procurando os marcadores e as marcações.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            currentPhoto != null && cards.isNotEmpty() -> ReviewContent(
                photo = currentPhoto,
                cards = cards,
                onRescan = {
                    photo = null
                    cards = emptyList()
                    readError = null
                },
                onGallery = { galleryLauncher.launch("image/*") },
            )

            readError != null -> Column(
                modifier = Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = PraveskaShapes.extraLarge,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(44.dp).background(
                                    MaterialTheme.colorScheme.error,
                                    PraveskaShapes.cookie,
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    PraveskaIcons.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                readError ?: "",
                                style = PraveskaType.titleMediumEmphasized,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Para a leitura funcionar, os 4 quadrados pretos " +
                                "dos cantos precisam aparecer inteiros. " +
                                "Enquadre a folha inteira com uma pequena " +
                                "margem, com boa luz e sem sombra, segurando " +
                                "o celular paralelo ao papel. Confira se a " +
                                "impressão saiu em tamanho real (100%) e bem " +
                                "preta.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        photo = null
                        readError = null
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    shape = PraveskaShapes.pill,
                ) {
                    Icon(PraveskaIcons.Camera, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Escanear de novo",
                        style = PraveskaType.labelLargeEmphasized,
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { galleryLauncher.launch("image/*") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = PraveskaShapes.pill,
                ) {
                    Icon(PraveskaIcons.Image, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Ler imagem da galeria")
                }
            }

            !hasPermission -> Column(
                modifier = Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = PraveskaShapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(44.dp).background(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    PraveskaShapes.cookie,
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    PraveskaIcons.Camera,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme
                                        .onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                "Permissão de câmera",
                                style = PraveskaType.titleMediumEmphasized,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "O scanner usa a câmera do aparelho para ler o " +
                                "cartão sem sair do app. A imagem é processada " +
                                "só neste aparelho, sem internet. É a única " +
                                "permissão que o Praveska pede, e só aqui " +
                                "nesta tela.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (permissionDenied) {
                            Spacer(Modifier.height(12.dp))
                            Surface(
                                shape = PraveskaShapes.large,
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme
                                    .onErrorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = 14.dp, vertical = 10.dp,
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement =
                                        Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        PraveskaIcons.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        "Permissão negada: sem ela o scanner " +
                                            "ao vivo não funciona, mas o resto " +
                                            "do app continua normal. Você pode " +
                                            "permitir depois nas configurações " +
                                            "do Android ou ler uma imagem da " +
                                            "galeria.",
                                        style = MaterialTheme.typography
                                            .bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    shape = PraveskaShapes.pill,
                ) {
                    Icon(PraveskaIcons.Camera, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Permitir câmera e escanear",
                        style = PraveskaType.labelLargeEmphasized,
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { galleryLauncher.launch("image/*") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = PraveskaShapes.pill,
                ) {
                    Icon(PraveskaIcons.Image, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Ler imagem da galeria")
                }
            }

            else -> LiveScanner(
                onCaptured = { bitmap -> processBitmap(bitmap) },
                onGallery = { galleryLauncher.launch("image/*") },
            )
        }
    }
}

// ------------------------------------------------------------ scanner ao vivo

@Composable
fun LiveScanner(
    onCaptured: (Bitmap) -> Unit,
    onGallery: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var detected by remember { mutableStateOf(false) }
    var status by remember {
        mutableStateOf("Aponte para o cartão e encaixe na moldura.")
    }
    var torchOn by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    val cameraRef = remember { mutableStateOf<Camera?>(null) }
    val imageCaptureRef = remember { mutableStateOf<ImageCapture?>(null) }
    val previewViewRef = remember { mutableStateOf<PreviewView?>(null) }
    val tracker = remember { StabilityTracker(requiredStableMs = 700) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    // --- R3, só apresentação: morph da moldura e anel do toque p/ focar.
    // Nada aqui participa de captura/detecção; com animações desligadas
    // no sistema, as specs da fundação viram troca instantânea.
    val animationsEnabled = PraveskaMotion.animationsEnabled()
    val frameColor by animateColorAsState(
        targetValue = if (detected) Color(0xFF2ECC71) else Color.White,
        animationSpec = PraveskaMotion.effects(animationsEnabled),
        label = "cor da moldura do scanner",
    )
    val frameStroke by animateFloatAsState(
        targetValue = if (detected) 8f else 4f,
        animationSpec = PraveskaMotion.spatialFast(animationsEnabled),
        label = "espessura da moldura do scanner",
    )
    val frameRadius by animateFloatAsState(
        targetValue = if (detected) 34f else 18f,
        animationSpec = PraveskaMotion.spatialFast(animationsEnabled),
        label = "raio dos cantos da moldura do scanner",
    )
    val cornerLength by animateFloatAsState(
        targetValue = if (detected) 68f else 42f,
        animationSpec = PraveskaMotion.spatialFast(animationsEnabled),
        label = "comprimento dos cantos da moldura do scanner",
    )
    val cornerStroke by animateFloatAsState(
        targetValue = if (detected) 13f else 9f,
        animationSpec = PraveskaMotion.spatialFast(animationsEnabled),
        label = "espessura dos cantos da moldura do scanner",
    )
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTick by remember { mutableIntStateOf(0) }
    val focusAlpha = remember { Animatable(0f) }
    val focusScale = remember { Animatable(1f) }
    LaunchedEffect(focusTick) {
        if (focusTick == 0) return@LaunchedEffect
        if (animationsEnabled) {
            focusAlpha.snapTo(1f)
            focusScale.snapTo(1.35f)
            launch {
                focusScale.animateTo(
                    1f, PraveskaMotion.spatialFast(animationsEnabled),
                )
            }
            delay(550)
            focusAlpha.animateTo(0f, PraveskaMotion.effects(animationsEnabled))
        } else {
            focusScale.snapTo(1f)
            focusAlpha.snapTo(1f)
            delay(650)
            focusAlpha.snapTo(0f)
        }
    }

    fun capture() {
        val imageCapture = imageCaptureRef.value ?: return
        if (capturing) return
        capturing = true
        status = "Capturando…"
        imageCapture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val bitmap = imageProxyToBitmap(image)
                        capturing = false
                        if (bitmap != null) {
                            onCaptured(bitmap)
                        } else {
                            status = "Não consegui capturar. Tente de novo."
                        }
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    status = "Não consegui capturar. Tente de novo."
                }
            },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
            cameraRef.value?.cameraControl?.enableTorch(false)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f)
                .clip(PraveskaShapes.extraLarge)
                .background(Color.Black, PraveskaShapes.extraLarge),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }
                    previewViewRef.value = previewView
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        try {
                            val provider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }
                            val imageCapture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .build()
                            imageCaptureRef.value = imageCapture
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(
                                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST,
                                )
                                .build()
                            var lastAnalysisMs = 0L
                            analysis.setAnalyzer(analysisExecutor) { proxy ->
                                try {
                                    val now = System.currentTimeMillis()
                                    if (now - lastAnalysisMs >= 120) {
                                        lastAnalysisMs = now
                                        val gray = imageProxyToGray(proxy, maxWidth = 640)
                                        val found = if (gray != null) {
                                            Omr.detect(gray)
                                        } else {
                                            emptyList()
                                        }
                                        val centers = found.firstOrNull()?.map { c ->
                                            doubleArrayOf(
                                                c[0] / (gray?.width ?: 1),
                                                c[1] / (gray?.height ?: 1),
                                            )
                                        }
                                        val shouldCapture =
                                            tracker.onFrame(centers, now)
                                        android.os.Handler(
                                            android.os.Looper.getMainLooper(),
                                        ).post {
                                            detected = centers != null
                                            status = when {
                                                centers == null ->
                                                    "Aponte para o cartão e encaixe na moldura."
                                                shouldCapture ->
                                                    "Cartão enquadrado! Lendo…"
                                                else ->
                                                    "Marcadores encontrados — segure firme…"
                                            }
                                            if (shouldCapture) capture()
                                        }
                                    }
                                } catch (t: Throwable) {
                                    // Quadro ruim não derruba o scanner.
                                } finally {
                                    proxy.close()
                                }
                            }
                            provider.unbindAll()
                            cameraRef.value = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview, imageCapture, analysis,
                            )
                        } catch (t: Throwable) {
                            status = "Não consegui abrir a câmera neste aparelho. " +
                                "Você ainda pode ler uma imagem da galeria."
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
            )
            // Moldura/guia do cartão + toque para focar. A posição e o
            // tamanho da guia são os mesmos de antes; o que morfa ao
            // travar nos marcadores é cor, espessura, raio e cantos
            // (valores animados lidos aqui dentro para o Canvas
            // redesenhar a cada quadro da mola).
            Canvas(
                modifier = Modifier.fillMaxSize()
                    .semantics {
                        contentDescription =
                            "Prévia da câmera com moldura de enquadramento. " +
                                "Toque na imagem para focar."
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            // Retorno visual do toque (anel que some
                            // sozinho); o foco em si é o de sempre.
                            focusPoint = offset
                            focusTick++
                            val previewView = previewViewRef.value
                            val camera = cameraRef.value
                            if (previewView != null && camera != null) {
                                try {
                                    val point = previewView.meteringPointFactory
                                        .createPoint(offset.x, offset.y)
                                    camera.cameraControl.startFocusAndMetering(
                                        FocusMeteringAction.Builder(point).build(),
                                    )
                                } catch (t: Throwable) {
                                    // Foco manual é bônus; o automático continua.
                                }
                            }
                        }
                    },
            ) {
                val guideW = size.width * 0.92f
                val guideH = guideW * (Geometry.CARD_H / Geometry.CARD_W).toFloat()
                val left = (size.width - guideW) / 2f
                val top = (size.height - guideH) / 2f
                val color = frameColor
                // Sombra suave atrás da moldura para destacar sobre papel
                // claro ou fundo movimentado (branco sobre preto de
                // propósito, como sempre no scanner).
                drawRoundRect(
                    color = Color(0x55000000),
                    topLeft = Offset(left, top),
                    size = Size(guideW, guideH),
                    cornerRadius = CornerRadius(frameRadius, frameRadius),
                    style = Stroke(width = frameStroke + 7f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(guideW, guideH),
                    cornerRadius = CornerRadius(frameRadius, frameRadius),
                    style = Stroke(width = frameStroke),
                )
                // Cantos reforçados e arredondados, como mira de scanner;
                // crescem e engrossam quando os marcadores travam.
                val corners = listOf(
                    Offset(left, top) to Offset(1f, 1f),
                    Offset(left + guideW, top) to Offset(-1f, 1f),
                    Offset(left + guideW, top + guideH) to Offset(-1f, -1f),
                    Offset(left, top + guideH) to Offset(1f, -1f),
                )
                corners.forEach { (origin, dir) ->
                    drawLine(
                        color, origin,
                        Offset(origin.x + dir.x * cornerLength, origin.y),
                        strokeWidth = cornerStroke, cap = StrokeCap.Round,
                    )
                    drawLine(
                        color, origin,
                        Offset(origin.x, origin.y + dir.y * cornerLength),
                        strokeWidth = cornerStroke, cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = color,
                        radius = cornerStroke / 2f,
                        center = origin,
                    )
                }
                // Anel do toque para focar: aparece no ponto tocado,
                // assenta e some sozinho, sem bloquear novos toques.
                val touched = focusPoint
                val ringAlpha = focusAlpha.value
                if (touched != null && ringAlpha > 0f) {
                    val ringRadius = 38f * focusScale.value
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.35f * ringAlpha),
                        radius = ringRadius,
                        center = touched,
                        style = Stroke(width = 7f),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = ringAlpha),
                        radius = ringRadius,
                        center = touched,
                        style = Stroke(width = 3.5f),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = ringAlpha),
                        radius = 4f,
                        center = touched,
                    )
                }
            }
            // Pílula de estado sobre a câmera: ícone + texto curto
            // (procurando / marcadores encontrados, segure firme / lendo),
            // branco sobre preto de propósito para ler em qualquer luz.
            Surface(
                shape = PraveskaShapes.pill,
                color = Color(0xCC000000),
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = 14.dp, vertical = 9.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when {
                        capturing -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                        )
                        detected -> Icon(
                            PraveskaIcons.Check,
                            contentDescription = null,
                            tint = Color(0xFF2ECC71),
                            modifier = Modifier.size(20.dp),
                        )
                        else -> Icon(
                            PraveskaIcons.Search,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        status,
                        color = Color.White,
                        style = PraveskaType.bodyMediumEmphasized,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Captura manual e lanterna grandes, alcançáveis com uma mão
        // (alvos de pelo menos 64dp, ícone + texto, estado da lanterna
        // explícito); galeria como alternativa secundária clara abaixo.
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = { capture() },
                enabled = !capturing,
                shape = PraveskaShapes.pill,
                modifier = Modifier.weight(1f).heightIn(min = 64.dp),
            ) {
                Icon(PraveskaIcons.Camera, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (capturing) "Capturando…" else "Capturar agora",
                    style = PraveskaType.labelLargeEmphasized,
                )
            }
            FilledTonalButton(
                onClick = {
                    torchOn = !torchOn
                    try {
                        cameraRef.value?.cameraControl?.enableTorch(torchOn)
                    } catch (t: Throwable) {
                        torchOn = false
                        Toast.makeText(
                            context, "Lanterna indisponível neste aparelho.",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                shape = PraveskaShapes.pill,
                modifier = Modifier.weight(1f).heightIn(min = 64.dp),
            ) {
                Icon(FlashlightIcon, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (torchOn) "Lanterna: ligada" else "Lanterna: desligada",
                    style = PraveskaType.labelLargeEmphasized,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onGallery,
            shape = PraveskaShapes.pill,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Icon(PraveskaIcons.Image, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Ler imagem da galeria")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Toque na imagem para focar. A captura é automática quando o " +
                "cartão está enquadrado e parado; o botão é a alternativa manual.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

// ------------------------------------------------------------------ revisão

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewContent(
    photo: Bitmap,
    cards: List<EditableCard>,
    onRescan: () -> Unit,
    onGallery: () -> Unit,
) {
    var refresh by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        // Rolagem única da tela inteira: foto, resumo e lista completa de
        // respostas rolam juntos. Antes a foto em retrato ocupava quase a
        // tela e a lista ficava estrangulada numa faixinha (relato do João
        // na 0.3.0). Cada cartão tem sua seção, com a foto mostrando só os
        // círculos daquele cartão. (R3 mantém isso; só o visual mudou.)
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "review-head") {
                Column(modifier = Modifier.padding(bottom = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            if (cards.size == 1) "Revisão da leitura"
                            else "Revisão da leitura — ${cards.size} cartões",
                            style = PraveskaType.titleLargeEmphasized,
                            modifier = Modifier.weight(1f),
                        )
                        SealChip("Modo de teste", tone = SealTone.WARNING)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Leitura do cartão de teste do protótipo (modo de " +
                            "teste, não é correção de avaliação). Toque numa " +
                            "resposta para corrigir manualmente; os acertos " +
                            "recalculam na hora.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    // Legenda sempre cor + símbolo + texto, nunca só cor.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SealChip("✓ Certa", tone = SealTone.SUCCESS)
                        SealChip("✗ Errada", tone = SealTone.DANGER)
                        SealChip("? / — Conferir", tone = SealTone.DOUBT)
                    }
                }
            }
            cards.forEachIndexed { index, card ->
                item(key = "head-$index-$refresh") {
                    // Dúvidas (status != OK) agrupadas no topo da seção do
                    // cartão, cada uma tocável para corrigir ali mesmo.
                    val doubts = mutableListOf<DoubtEntry>()
                    if (card.reading.version.status != GroupStatus.OK) {
                        doubts += DoubtEntry(
                            label = "Versão",
                            detail = statusLabel(card.reading.version.status),
                        ) {
                            card.version = EditableCard.cycle(card.version, 4)
                            refresh++
                        }
                    }
                    for (d in 0..3) {
                        if (card.reading.code[d].status != GroupStatus.OK) {
                            doubts += DoubtEntry(
                                label = "Código, dígito ${d + 1}",
                                detail = statusLabel(card.reading.code[d].status),
                            ) {
                                card.code[d] = EditableCard.cycle(card.code[d], 10)
                                refresh++
                            }
                        }
                    }
                    for (q in 0 until 20) {
                        if (card.reading.mc[q].status != GroupStatus.OK) {
                            doubts += DoubtEntry(
                                label = "Questão ${q + 1} (múltipla escolha)",
                                detail = statusLabel(card.reading.mc[q].status),
                            ) {
                                card.mc[q] = EditableCard.cycle(card.mc[q], 5)
                                refresh++
                            }
                        }
                    }
                    for (i in 0 until 10) {
                        if (card.reading.vf[i].status != GroupStatus.OK) {
                            doubts += DoubtEntry(
                                label = "Item ${i + 1} (verdadeiro ou falso)",
                                detail = statusLabel(card.reading.vf[i].status),
                            ) {
                                card.vf[i] = EditableCard.cycle(card.vf[i], 2)
                                refresh++
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Surface(
                            shape = PraveskaShapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                if (cards.size > 1) {
                                    Text(
                                        "Cartão ${index + 1}",
                                        style = PraveskaType
                                            .titleMediumEmphasized,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement =
                                        Arrangement.spacedBy(14.dp),
                                ) {
                                    HeroNumber(
                                        value = "${card.mcCorrect() + card.vfCorrect()}/30",
                                        label = "acertos no total",
                                        tone = SealTone.SUCCESS,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement =
                                            Arrangement.spacedBy(6.dp),
                                    ) {
                                        FlowRow(
                                            horizontalArrangement =
                                                Arrangement.spacedBy(6.dp),
                                            verticalArrangement =
                                                Arrangement.spacedBy(6.dp),
                                        ) {
                                            SealChip(
                                                "Código ${card.codeString()}",
                                                tone = SealTone.PRIMARY,
                                            )
                                            SealChip(
                                                "Versão ${card.versionString()}",
                                                tone = SealTone.PRIMARY,
                                            )
                                        }
                                        Text(
                                            "Múltipla escolha " +
                                                "${card.mcCorrect()}/20",
                                            style = PraveskaType.tabularBody,
                                        )
                                        Text(
                                            "Verdadeiro ou falso " +
                                                "${card.vfCorrect()}/10",
                                            style = PraveskaType.tabularBody,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (doubts.isEmpty()) {
                            SealChip(
                                "✓ Nenhuma dúvida de leitura",
                                tone = SealTone.SUCCESS,
                            )
                        } else {
                            val semantic = LocalSemanticColors.current
                            Surface(
                                shape = PraveskaShapes.extraLarge,
                                color = semantic.doubtContainer,
                                contentColor = semantic.onDoubtContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        if (doubts.size == 1) {
                                            "! 1 para conferir"
                                        } else {
                                            "! ${doubts.size} para conferir"
                                        },
                                        style = PraveskaType
                                            .titleMediumEmphasized,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Toque num item para corrigir a " +
                                            "leitura dele; a lista completa " +
                                            "está abaixo, depois da foto.",
                                        style = MaterialTheme.typography
                                            .bodySmall,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Column(
                                        verticalArrangement =
                                            Arrangement.spacedBy(6.dp),
                                    ) {
                                        doubts.forEach { doubt ->
                                            Surface(
                                                shape = PraveskaShapes.medium,
                                                color = MaterialTheme
                                                    .colorScheme.surface,
                                                contentColor = MaterialTheme
                                                    .colorScheme.onSurface,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 56.dp)
                                                    .clickable {
                                                        doubt.onFix()
                                                    }
                                                    .semantics(
                                                        mergeDescendants = true,
                                                    ) {
                                                        contentDescription =
                                                            "${doubt.label}: " +
                                                                "${doubt.detail}. " +
                                                                "Toque para corrigir."
                                                    },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(
                                                        horizontal = 14.dp,
                                                        vertical = 10.dp,
                                                    ),
                                                    verticalAlignment =
                                                        Alignment.CenterVertically,
                                                    horizontalArrangement =
                                                        Arrangement.spacedBy(10.dp),
                                                ) {
                                                    Text(
                                                        "?",
                                                        style = PraveskaType
                                                            .titleMediumEmphasized,
                                                        color = semantic.doubt,
                                                    )
                                                    Column(
                                                        modifier = Modifier
                                                            .weight(1f),
                                                    ) {
                                                        Text(
                                                            doubt.label,
                                                            style = PraveskaType
                                                                .bodyLargeEmphasized,
                                                        )
                                                        Text(
                                                            doubt.detail,
                                                            style = MaterialTheme
                                                                .typography
                                                                .bodyMedium,
                                                            color = MaterialTheme
                                                                .colorScheme
                                                                .onSurfaceVariant,
                                                        )
                                                    }
                                                    Icon(
                                                        PraveskaIcons.Edit,
                                                        contentDescription = null,
                                                        modifier = Modifier
                                                            .size(20.dp),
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
                item(key = "photo-$index-$refresh") {
                    Box(modifier = Modifier.padding(vertical = 10.dp)) {
                        CardPhoto(photo = photo, card = card, refresh = refresh)
                    }
                }
                item(key = "id-title-$index") {
                    Text(
                        "Versão e código (toque para corrigir):",
                        style = PraveskaType.titleSmallEmphasized,
                        modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                    )
                }
                item(key = "version-$index-$refresh") {
                    val status = card.reading.version.status
                    AnswerRow(
                        symbol = card.versionString(),
                        title = "Versão — ${card.versionString()}",
                        detail = if (status == GroupStatus.OK) {
                            "Leitura firme"
                        } else {
                            "${statusLabel(status)} — confira"
                        },
                        tone = if (status == GroupStatus.OK) {
                            RowTone.NEUTRAL
                        } else {
                            RowTone.DOUBT
                        },
                        position = connectedPosition(0, 5),
                    ) {
                        card.version = EditableCard.cycle(card.version, 4)
                        refresh++
                    }
                }
                items(4, key = { d -> "code-$index-$d-$refresh" }) { d ->
                    val status = card.reading.code[d].status
                    val digit = if (card.code[d] in 0..9) {
                        card.code[d].toString()
                    } else {
                        "?"
                    }
                    AnswerRow(
                        symbol = digit,
                        title = "Código, dígito ${d + 1} — $digit",
                        detail = if (status == GroupStatus.OK) {
                            "Leitura firme"
                        } else {
                            "${statusLabel(status)} — confira"
                        },
                        tone = if (status == GroupStatus.OK) {
                            RowTone.NEUTRAL
                        } else {
                            RowTone.DOUBT
                        },
                        position = connectedPosition(d + 1, 5),
                    ) {
                        card.code[d] = EditableCard.cycle(card.code[d], 10)
                        refresh++
                    }
                }
                item(key = "mc-title-$index") {
                    Text(
                        "Múltipla escolha (toque para corrigir):",
                        style = PraveskaType.titleSmallEmphasized,
                        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                    )
                }
                items(20, key = { q -> "mc-$index-$q-$refresh" }) { q ->
                    val ans = card.mc[q]
                    val gab = Geometry.GABARITO_MC[q]
                    val status = card.reading.mc[q].status
                    val marked = if (ans in 0..4) {
                        Geometry.MC_LABELS[ans]
                    } else {
                        "—"
                    }
                    val (symbol, detail, tone) = when {
                        ans < 0 -> Triple(
                            "—",
                            "Em branco • gabarito ${Geometry.MC_LABELS[gab]}" +
                                " — confira",
                            RowTone.DOUBT,
                        )
                        status != GroupStatus.OK -> Triple(
                            "?",
                            "${statusLabel(status)} • gabarito " +
                                "${Geometry.MC_LABELS[gab]} — confira",
                            RowTone.DOUBT,
                        )
                        ans == gab -> Triple(
                            "✓",
                            "Certa • gabarito ${Geometry.MC_LABELS[gab]}",
                            RowTone.SUCCESS,
                        )
                        else -> Triple(
                            "✗",
                            "Errada • gabarito ${Geometry.MC_LABELS[gab]}",
                            RowTone.DANGER,
                        )
                    }
                    AnswerRow(
                        symbol = symbol,
                        title = "Questão ${q + 1} — $marked",
                        detail = detail,
                        tone = tone,
                        position = connectedPosition(q, 20),
                    ) {
                        card.mc[q] = EditableCard.cycle(card.mc[q], 5)
                        refresh++
                    }
                }
                item(key = "vf-title-$index") {
                    Text(
                        "Verdadeiro ou falso (toque para corrigir):",
                        style = PraveskaType.titleSmallEmphasized,
                        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                    )
                }
                items(10, key = { i -> "vf-$index-$i-$refresh" }) { i ->
                    val ans = card.vf[i]
                    val gab = Geometry.GABARITO_VF[i]
                    val status = card.reading.vf[i].status
                    val marked = if (ans in 0..1) {
                        Geometry.VF_LABELS[ans]
                    } else {
                        "—"
                    }
                    val (symbol, detail, tone) = when {
                        ans < 0 -> Triple(
                            "—",
                            "Em branco • gabarito ${Geometry.VF_LABELS[gab]}" +
                                " — confira",
                            RowTone.DOUBT,
                        )
                        status != GroupStatus.OK -> Triple(
                            "?",
                            "${statusLabel(status)} • gabarito " +
                                "${Geometry.VF_LABELS[gab]} — confira",
                            RowTone.DOUBT,
                        )
                        ans == gab -> Triple(
                            "✓",
                            "Certa • gabarito ${Geometry.VF_LABELS[gab]}",
                            RowTone.SUCCESS,
                        )
                        else -> Triple(
                            "✗",
                            "Errada • gabarito ${Geometry.VF_LABELS[gab]}",
                            RowTone.DANGER,
                        )
                    }
                    AnswerRow(
                        symbol = symbol,
                        title = "Item ${i + 1} — $marked",
                        detail = detail,
                        tone = tone,
                        position = connectedPosition(i, 10),
                    ) {
                        card.vf[i] = EditableCard.cycle(card.vf[i], 2)
                        refresh++
                    }
                }
            }
            item(key = "review-end") { Spacer(Modifier.height(8.dp)) }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            Button(
                onClick = onRescan,
                shape = PraveskaShapes.pill,
                modifier = Modifier.weight(1f).heightIn(min = 60.dp),
            ) {
                Icon(PraveskaIcons.Camera, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Escanear outro cartão",
                    style = PraveskaType.labelLargeEmphasized,
                )
            }
            OutlinedButton(
                onClick = onGallery,
                shape = PraveskaShapes.pill,
                modifier = Modifier.weight(1f).heightIn(min = 60.dp),
            ) {
                Icon(PraveskaIcons.Image, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ler da galeria")
            }
        }
    }
}

/**
 * Foto com os círculos de revisão de UM cartão só. R3 só arredonda o
 * cartão da foto e põe borda; a geometria dos círculos é a de sempre.
 */
@Composable
private fun CardPhoto(photo: Bitmap, card: EditableCard, refresh: Int) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .aspectRatio(photo.width.toFloat() / photo.height.toFloat())
            .clip(PraveskaShapes.extraLarge)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                PraveskaShapes.extraLarge,
            )
            .semantics(mergeDescendants = true) {
                contentDescription =
                    "Foto do cartão lido, com círculos nas marcações: " +
                        "verde certa, vermelho errada, amarelo para conferir."
            },
    ) {
        Image(
            bitmap = photo.asImageBitmap(),
            contentDescription = null, // descrição única no Box acima
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scaleX = size.width / photo.width
            val scaleY = size.height / photo.height
            fun circle(bubble: Geometry.Bubble, color: Color) {
                val p = Omr.applyH(card.reading.homography, bubble.x, bubble.y)
                val e = Omr.applyH(
                    card.reading.homography, bubble.x + bubble.r, bubble.y,
                )
                val r = kotlin.math.hypot(e[0] - p[0], e[1] - p[1]) * scaleX
                drawCircle(
                    color = color,
                    radius = max(3.0, r * 1.25).toFloat(),
                    center = Offset((p[0] * scaleX).toFloat(), (p[1] * scaleY).toFloat()),
                    style = Stroke(width = max(2f, size.width / 220f)),
                )
            }
            val green = Color(0, 160, 0)
            val red = Color(220, 0, 0)
            val yellow = Color(235, 170, 0)
            // refresh força redesenho após correção manual.
            @Suppress("UNUSED_EXPRESSION") refresh
            Geometry.VERSION_BUBBLES.forEachIndexed { i, b ->
                if (i == card.version) {
                    circle(
                        b,
                        if (card.reading.version.status == GroupStatus.OK) {
                            green
                        } else {
                            yellow
                        },
                    )
                }
            }
            if (card.version < 0) {
                Geometry.VERSION_BUBBLES.forEach { circle(it, yellow) }
            }
            for (d in 0..3) {
                if (card.code[d] in 0..9) {
                    circle(
                        Geometry.CODE_BUBBLES[d][card.code[d]],
                        if (card.reading.code[d].status == GroupStatus.OK) {
                            green
                        } else {
                            yellow
                        },
                    )
                } else {
                    Geometry.CODE_BUBBLES[d].forEach { circle(it, yellow) }
                }
            }
            for (q in 0 until 20) {
                val gab = Geometry.GABARITO_MC[q]
                val ans = card.mc[q]
                val status = card.reading.mc[q].status
                if (ans in 0..4) {
                    circle(
                        Geometry.MC_BUBBLES[q][ans],
                        when {
                            status == GroupStatus.DOUBTFUL -> yellow
                            ans == gab -> green
                            else -> red
                        },
                    )
                }
                if (ans != gab) circle(Geometry.MC_BUBBLES[q][gab], green)
                if (ans < 0) {
                    Geometry.MC_BUBBLES[q].forEachIndexed { i, b ->
                        if (i != gab) circle(b, yellow)
                    }
                }
            }
            for (i in 0 until 10) {
                val gab = Geometry.GABARITO_VF[i]
                val ans = card.vf[i]
                val status = card.reading.vf[i].status
                if (ans in 0..1) {
                    circle(
                        Geometry.VF_BUBBLES[i][ans],
                        when {
                            status == GroupStatus.DOUBTFUL -> yellow
                            ans == gab -> green
                            else -> red
                        },
                    )
                }
                if (ans != gab) circle(Geometry.VF_BUBBLES[i][gab], green)
                if (ans < 0) {
                    Geometry.VF_BUBBLES[i].forEachIndexed { j, b ->
                        if (j != gab) circle(b, yellow)
                    }
                }
            }
        }
    }
}

/** Tom de uma linha de revisão: cor semântica sempre com símbolo e texto. */
private enum class RowTone { SUCCESS, DANGER, DOUBT, NEUTRAL }

/** Uma dúvida de leitura agrupada no topo da revisão, tocável p/ corrigir. */
private data class DoubtEntry(
    val label: String,
    val detail: String,
    val onFix: () -> Unit,
)

/**
 * Linha conectada de resposta (R3): cantos externos grandes e internos
 * pequenos conforme a posição no grupo, fundo nos tokens semânticos do
 * tema (funciona no claro e no escuro — antes era um cinza fixo claro),
 * símbolo em selo redondo (✓/✗/?/— ou a letra/dígito lido), título e
 * detalhe em texto, e alvo de toque de pelo menos 64dp. Tocar corrige
 * manualmente, como sempre.
 */
@Composable
private fun AnswerRow(
    symbol: String,
    title: String,
    detail: String,
    tone: RowTone,
    position: ConnectedPosition,
    onClick: () -> Unit,
) {
    val semantic = LocalSemanticColors.current
    val (container, content, badge, onBadge) = when (tone) {
        RowTone.SUCCESS -> listOf(
            semantic.successContainer, semantic.onSuccessContainer,
            semantic.success, semantic.onSuccess,
        )
        RowTone.DANGER -> listOf(
            semantic.dangerContainer, semantic.onDangerContainer,
            semantic.danger, semantic.onDanger,
        )
        RowTone.DOUBT -> listOf(
            semantic.doubtContainer, semantic.onDoubtContainer,
            semantic.doubt, semantic.onDoubt,
        )
        RowTone.NEUTRAL -> listOf(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.onSurface,
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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
    Surface(
        shape = shape,
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable { onClick() }
            .semantics(mergeDescendants = true) {
                contentDescription = "$title. $detail. Toque para corrigir."
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(42.dp).background(badge, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    symbol,
                    style = PraveskaType.titleMediumEmphasized,
                    color = onBadge,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = PraveskaType.bodyLargeEmphasized)
                Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
            Icon(
                PraveskaIcons.Edit,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun statusLabel(status: GroupStatus): String = when (status) {
    GroupStatus.OK -> "Leitura firme"
    GroupStatus.BLANK -> "Em branco"
    GroupStatus.DOUBLE -> "Marcação dupla"
    GroupStatus.DOUBTFUL -> "Leitura duvidosa"
}

/**
 * Ícone de lanterna no mesmo traço arredondado de `Icons.kt` (lá não há
 * lanterna; fica local ao scanner, sem biblioteca nova).
 */
private val FlashlightIcon: ImageVector = ImageVector.Builder(
    name = "Flashlight",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathFillType = PathFillType.NonZero,
    ) {
        // Cabeça cônica, corpo e botão da lanterna.
        moveTo(9f, 3.5f); lineTo(15f, 3.5f); lineTo(13.8f, 8f)
        lineTo(10.2f, 8f); close()
        moveTo(10.2f, 8f); lineTo(10.2f, 20.5f)
        moveTo(13.8f, 8f); lineTo(13.8f, 20.5f)
        moveTo(10.2f, 20.5f); lineTo(13.8f, 20.5f)
        moveTo(12f, 11f); lineTo(12f, 14f)
        // Raios de luz saindo da cabeça.
        moveTo(5.5f, 3f); lineTo(7f, 4.8f)
        moveTo(18.5f, 3f); lineTo(17f, 4.8f)
        moveTo(12f, 1.2f); lineTo(12f, 2.2f)
    }
}.build()

// ------------------------------------------------------------ conversão de imagem

fun bitmapToGray(bitmap: Bitmap): GrayImage {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val gray = IntArray(w * h)
    for (i in pixels.indices) {
        val p = pixels[i]
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        gray[i] = (r * 299 + g * 587 + b * 114) / 1000
    }
    return GrayImage(w, h, gray)
}

/** Quadro de análise (YUV) -> cinza reduzido e já girado para a vertical. */
private fun imageProxyToGray(proxy: ImageProxy, maxWidth: Int): GrayImage? {
    val plane = proxy.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val srcW = proxy.width
    val srcH = proxy.height
    val rotation = proxy.imageInfo.rotationDegrees
    val step = max(1, srcW / maxWidth)
    val outW = srcW / step
    val outH = srcH / step
    val raw = IntArray(outW * outH)
    for (y in 0 until outH) {
        val srcY = y * step
        for (x in 0 until outW) {
            val srcX = x * step
            val index = srcY * rowStride + srcX * pixelStride
            raw[y * outW + x] = if (index < buffer.capacity()) {
                buffer.get(index).toInt() and 0xFF
            } else {
                255
            }
        }
    }
    return rotateGray(GrayImage(outW, outH, raw), rotation)
}

private fun rotateGray(image: GrayImage, rotationDegrees: Int): GrayImage {
    val w = image.width
    val h = image.height
    return when ((rotationDegrees % 360 + 360) % 360) {
        90 -> {
            val out = IntArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                out[x * h + (h - 1 - y)] = image.px[y * w + x]
            }
            GrayImage(h, w, out)
        }
        180 -> GrayImage(w, h, image.px.reversedArray())
        270 -> {
            val out = IntArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                out[(w - 1 - x) * h + y] = image.px[y * w + x]
            }
            GrayImage(h, w, out)
        }
        else -> image
    }
}

private fun imageProxyToBitmap(proxy: ImageProxy): Bitmap? {
    val buffer = proxy.planes.firstOrNull()?.buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val rotation = try {
        val exif = ExifInterface(ByteArrayInputStream(bytes))
        when (
            exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
            )
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> proxy.imageInfo.rotationDegrees.toFloat()
        }
    } catch (t: Throwable) {
        proxy.imageInfo.rotationDegrees.toFloat()
    }
    if (rotation != 0f) {
        val matrix = Matrix().apply { postRotate(rotation) }
        bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
    return scaleDown(bitmap, maxDim = 2000)
}

private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
    val largest = max(bitmap.width, bitmap.height)
    if (largest <= maxDim) return bitmap
    val scale = maxDim.toFloat() / largest
    return Bitmap.createScaledBitmap(
        bitmap,
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true,
    )
}

fun loadBitmapFromUri(
    context: android.content.Context,
    uri: Uri,
    maxDim: Int,
): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        val rotation = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                when (
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (t: Throwable) {
            0f
        }
        if (rotation != 0f) {
            val matrix = Matrix().apply { postRotate(rotation) }
            bitmap = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true,
            )
        }
        bitmap
    } catch (t: Throwable) {
        null
    }
}
