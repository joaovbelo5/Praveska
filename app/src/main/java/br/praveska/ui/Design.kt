package br.praveska.ui

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.praveska.model.ColorSchemeGen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sistema de design do Praveska — fundação do redesign (R0), num lugar só.
 *
 * Tokens: cor (esquema Material 3 completo gerado da semente em
 * [ColorSchemeGen], mais cores semânticas), tipografia (escala Material 3
 * com estilos enfatizados próprios, porque na biblioteca 1.4.0 os
 * enfatizados ainda são internos), formas (família 16–28 dp, pílulas e a
 * forma-assinatura cookie/trevo) e movimento (molas expressivas, com
 * respeito a animações desligadas no sistema).
 *
 * A biblioteca é a Material 3 1.4.0 (Compose BOM 2026.05.00): a 1.5.0
 * exige AGP 9.1/compileSdk 37 e o Gradle novo não roda nesta máquina
 * (daemon quebra), então 1.4.0 é a estável mais recente utilizável aqui.
 * Nela, `MaterialExpressiveTheme`, `MotionScheme.expressive()` e os
 * estilos enfatizados ainda são internos (conferido no AAR), por isso os
 * equivalentes abaixo usam os mesmos tokens sobre o `MaterialTheme`
 * estável. Quando a 1.5+ entrar, basta trocar os equivalentes pelos
 * oficiais.
 */

// ---------------------------------------------------------------- cor

/** Cores semânticas: sempre acompanhadas de ícone e/ou texto, nunca só cor. */
data class SemanticColors(
    val success: Color, val onSuccess: Color,
    val successContainer: Color, val onSuccessContainer: Color,
    val danger: Color, val onDanger: Color,
    val dangerContainer: Color, val onDangerContainer: Color,
    val doubt: Color, val onDoubt: Color,
    val doubtContainer: Color, val onDoubtContainer: Color,
    val warning: Color, val onWarning: Color,
    val warningContainer: Color, val onWarningContainer: Color,
)

val LocalSemanticColors = staticCompositionLocalOf<SemanticColors> {
    error("SemanticColors só existe dentro do PraveskaTheme")
}

private fun semanticColors(dark: Boolean): SemanticColors {
    val m = ColorSchemeGen.semantic(dark)
    fun c(key: String) = Color(m.getValue(key))
    return SemanticColors(
        success = c("success"), onSuccess = c("onSuccess"),
        successContainer = c("successContainer"),
        onSuccessContainer = c("onSuccessContainer"),
        danger = c("danger"), onDanger = c("onDanger"),
        dangerContainer = c("dangerContainer"),
        onDangerContainer = c("onDangerContainer"),
        doubt = c("doubt"), onDoubt = c("onDoubt"),
        doubtContainer = c("doubtContainer"),
        onDoubtContainer = c("onDoubtContainer"),
        warning = c("warning"), onWarning = c("onWarning"),
        warningContainer = c("warningContainer"),
        onWarningContainer = c("onWarningContainer"),
    )
}

private fun schemeFromSeed(seedArgb: Int, dark: Boolean): ColorScheme {
    val m = ColorSchemeGen.scheme(seedArgb, dark)
    fun c(key: String) = Color(m.getValue(key))
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c("primary"), onPrimary = c("onPrimary"),
        primaryContainer = c("primaryContainer"),
        onPrimaryContainer = c("onPrimaryContainer"),
        inversePrimary = c("inversePrimary"),
        primaryFixed = c("primaryFixed"), primaryFixedDim = c("primaryFixedDim"),
        onPrimaryFixed = c("onPrimaryFixed"),
        onPrimaryFixedVariant = c("onPrimaryFixedVariant"),
        secondary = c("secondary"), onSecondary = c("onSecondary"),
        secondaryContainer = c("secondaryContainer"),
        onSecondaryContainer = c("onSecondaryContainer"),
        secondaryFixed = c("secondaryFixed"),
        secondaryFixedDim = c("secondaryFixedDim"),
        onSecondaryFixed = c("onSecondaryFixed"),
        onSecondaryFixedVariant = c("onSecondaryFixedVariant"),
        tertiary = c("tertiary"), onTertiary = c("onTertiary"),
        tertiaryContainer = c("tertiaryContainer"),
        onTertiaryContainer = c("onTertiaryContainer"),
        tertiaryFixed = c("tertiaryFixed"),
        tertiaryFixedDim = c("tertiaryFixedDim"),
        onTertiaryFixed = c("onTertiaryFixed"),
        onTertiaryFixedVariant = c("onTertiaryFixedVariant"),
        error = c("error"), onError = c("onError"),
        errorContainer = c("errorContainer"),
        onErrorContainer = c("onErrorContainer"),
        background = c("background"), onBackground = c("onBackground"),
        surface = c("surface"), onSurface = c("onSurface"),
        surfaceVariant = c("surfaceVariant"),
        onSurfaceVariant = c("onSurfaceVariant"),
        surfaceTint = c("surfaceTint"),
        inverseSurface = c("inverseSurface"),
        inverseOnSurface = c("inverseOnSurface"),
        outline = c("outline"), outlineVariant = c("outlineVariant"),
        scrim = c("scrim"),
        surfaceDim = c("surfaceDim"), surfaceBright = c("surfaceBright"),
        surfaceContainerLowest = c("surfaceContainerLowest"),
        surfaceContainerLow = c("surfaceContainerLow"),
        surfaceContainer = c("surfaceContainer"),
        surfaceContainerHigh = c("surfaceContainerHigh"),
        surfaceContainerHighest = c("surfaceContainerHighest"),
    )
}

// ---------------------------------------------------------- tipografia

private fun TextStyle.emphasized(): TextStyle =
    copy(fontWeight = FontWeight.SemiBold)

private fun TextStyle.tabular(): TextStyle =
    copy(fontFeatureSettings = "tnum")

/**
 * Escala Material 3 (fonte do sistema) com os enfatizados do Expressive
 * como estilos nomeados. Números tabulares onde há contagem/nota.
 */
object PraveskaType {
    val base = Typography()

    val displayLargeEmphasized = base.displayLarge.emphasized()
    val displayMediumEmphasized = base.displayMedium.emphasized()
    val displaySmallEmphasized = base.displaySmall.emphasized()
    val headlineLargeEmphasized = base.headlineLarge.emphasized()
    val headlineMediumEmphasized = base.headlineMedium.emphasized()
    val headlineSmallEmphasized = base.headlineSmall.emphasized()
    val titleLargeEmphasized = base.titleLarge.emphasized()
    val titleMediumEmphasized = base.titleMedium.emphasized()
    val titleSmallEmphasized = base.titleSmall.emphasized()
    val bodyLargeEmphasized = base.bodyLarge.emphasized()
    val bodyMediumEmphasized = base.bodyMedium.emphasized()
    val bodySmallEmphasized = base.bodySmall.emphasized()
    val labelLargeEmphasized = base.labelLarge.emphasized()
    val labelMediumEmphasized = base.labelMedium.emphasized()
    val labelSmallEmphasized = base.labelSmall.emphasized()

    /** Número-herói (média da turma, total de cartões): grande e tabular. */
    val heroNumber = base.displayMedium.emphasized().tabular()
    /** Nota/contagem em linha: tabular para não dançar ao atualizar. */
    val tabularBody = base.bodyMedium.tabular()
    val tabularTitle = base.titleMedium.tabular()
}

// -------------------------------------------------------------- formas

/**
 * Forma-assinatura cookie/trevo: círculo ondulado de [lobes] lóbulos,
 * equivalente estável às MaterialShapes (que na 1.4.0 ainda não são
 * públicas). Usada com parcimônia: ícone, selos e destaques.
 */
class CookieShape(private val lobes: Int = 9, private val depth: Float = 0.055f) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) / 2f
        val path = Path()
        val steps = lobes * 24
        for (i in 0..steps) {
            val angle = 2.0 * PI * i / steps
            val radius = r * (1f - depth + depth * cos(lobes * angle).toFloat())
            val x = cx + radius * cos(angle).toFloat()
            val y = cy + radius * sin(angle).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

object PraveskaShapes {
    val extraSmall = RoundedCornerShape(8.dp)
    val small = RoundedCornerShape(12.dp)
    val medium = RoundedCornerShape(16.dp)
    val large = RoundedCornerShape(20.dp)
    val extraLarge = RoundedCornerShape(28.dp)
    val pill = RoundedCornerShape(50)
    val cookie = CookieShape()
    val clover = CookieShape(lobes = 4, depth = 0.10f)

    val material = Shapes(
        extraSmall = extraSmall,
        small = small,
        medium = medium,
        large = large,
        extraLarge = extraLarge,
    )
}

// ------------------------------------------------------------ movimento

/**
 * Molas expressivas (equivalentes aos tokens do MotionScheme, internos
 * na 1.4.0). Se a pessoa desligou animações no sistema
 * (escala de duração do animador = 0), tudo vira instantâneo.
 */
object PraveskaMotion {
    @Composable
    fun animationsEnabled(): Boolean {
        val context = LocalContext.current
        return remember(context) {
            val scale = try {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                )
            } catch (t: Throwable) {
                1f
            }
            scale > 0f
        }
    }

    /** Espacial padrão: posição/tamanho, com leve ultrapassagem. */
    fun <T> spatial(enabled: Boolean = true): FiniteAnimationSpec<T> =
        if (enabled) {
            spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(durationMillis = 0)
        }

    /** Espacial rápida: toques e morphs pequenos. */
    fun <T> spatialFast(enabled: Boolean = true): FiniteAnimationSpec<T> =
        if (enabled) {
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
        } else {
            tween(durationMillis = 0)
        }

    /** Efeitos (cor/opacidade): sem ultrapassagem. */
    fun <T> effects(enabled: Boolean = true): FiniteAnimationSpec<T> =
        if (enabled) {
            spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)
        } else {
            tween(durationMillis = 0)
        }
}

// ---------------------------------------------------------------- tema

/**
 * Tema do app inteiro: combina claro/escuro/sistema com a fonte de cor
 * (marca padrão, cores do aparelho no Android 12+ ou semente
 * personalizada). Independente do modelo da prova impressa.
 */
@Composable
fun PraveskaTheme(
    theme: String = "system",
    colorSource: String = "brand",
    customSeed: Int = 0,
    content: @Composable () -> Unit,
) {
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val source = ColorSchemeGen.effectiveSource(colorSource, Build.VERSION.SDK_INT)
    val colorScheme = remember(source, dark, customSeed, context) {
        when (source) {
            "device" -> if (dark) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
            "custom" -> schemeFromSeed(
                if (customSeed != 0) customSeed else ColorSchemeGen.BRAND_SEED,
                dark,
            )
            else -> schemeFromSeed(ColorSchemeGen.BRAND_SEED, dark)
        }
    }
    CompositionLocalProvider(LocalSemanticColors provides semanticColors(dark)) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = PraveskaShapes.material,
            typography = PraveskaType.base,
            content = content,
        )
    }
}

// ------------------------------------------------- componentes (R1+)

enum class SealTone { NEUTRAL, SUCCESS, DANGER, DOUBT, WARNING, PRIMARY }

/**
 * Chip de selo: estado com ícone/texto e cor semântica (nunca só cor).
 * Ex.: "✓ Corrigido", "! Em dúvida", "A" (versão).
 */
@Composable
fun SealChip(text: String, tone: SealTone = SealTone.NEUTRAL, modifier: Modifier = Modifier) {
    val semantic = LocalSemanticColors.current
    val (container, content) = when (tone) {
        SealTone.SUCCESS -> semantic.successContainer to semantic.onSuccessContainer
        SealTone.DANGER -> semantic.dangerContainer to semantic.onDangerContainer
        SealTone.DOUBT -> semantic.doubtContainer to semantic.onDoubtContainer
        SealTone.WARNING -> semantic.warningContainer to semantic.onWarningContainer
        SealTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer to
            MaterialTheme.colorScheme.onPrimaryContainer
        SealTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh to
            MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = PraveskaShapes.pill,
        color = container,
        contentColor = content,
    ) {
        Text(
            text,
            style = PraveskaType.labelMediumEmphasized,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Número-herói com rótulo: média, total de cartões, acertos. */
@Composable
fun HeroNumber(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    tone: SealTone = SealTone.PRIMARY,
) {
    val semantic = LocalSemanticColors.current
    val color = when (tone) {
        SealTone.SUCCESS -> semantic.success
        SealTone.DANGER -> semantic.danger
        SealTone.DOUBT -> semantic.doubt
        SealTone.WARNING -> semantic.warning
        else -> MaterialTheme.colorScheme.primary
    }
    Column(modifier = modifier) {
        Text(value, style = PraveskaType.heroNumber, color = color)
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Grupo conectado: itens empilhados com cantos externos grandes e
 * internos pequenos, como manda o Expressive. Cada item é um
 * [ConnectedItem]; o grupo cuida das formas pela posição.
 */
@Composable
fun ConnectedGroup(
    modifier: Modifier = Modifier,
    content: @Composable ConnectedGroupScope.() -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ConnectedGroupScope(this).content()
    }
}

class ConnectedGroupScope internal constructor(
    private val column: androidx.compose.foundation.layout.ColumnScope,
) {
    @Composable
    fun Item(
        position: ConnectedPosition,
        modifier: Modifier = Modifier,
        onClick: (() -> Unit)? = null,
        content: @Composable () -> Unit,
    ) {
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
            modifier = modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                content()
            }
        }
    }
}

enum class ConnectedPosition { SINGLE, FIRST, MIDDLE, LAST }

/** Posição de um item num grupo conectado de [count] itens. */
fun connectedPosition(index: Int, count: Int): ConnectedPosition = when {
    count <= 1 -> ConnectedPosition.SINGLE
    index == 0 -> ConnectedPosition.FIRST
    index == count - 1 -> ConnectedPosition.LAST
    else -> ConnectedPosition.MIDDLE
}

/**
 * Folha de ações (bottom sheet) pronta para as próximas fases: título,
 * ações grandes tocáveis e cancelar. Substitui diálogos de escolha.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(
    title: String,
    actions: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(title, style = PraveskaType.titleLargeEmphasized)
            Spacer(Modifier.height(12.dp))
            actions.forEach { (label, action) ->
                Surface(
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { action() },
                    shape = PraveskaShapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Amostra de cor selecionável (grade da cor personalizada): círculo na
 * cor da semente, anel e ✓ quando escolhida, nome para leitor de tela.
 */
@Composable
fun ColorSwatch(
    name: String,
    seedArgb: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ring = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Color(seedArgb))
            .then(
                if (selected) {
                    Modifier.border(3.dp, ring, CircleShape)
                } else {
                    Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    )
                },
            )
            .clickable(onClick = onClick)
            .semantics {
                role = Role.RadioButton
                contentDescription = if (selected) "$name (escolhida)" else name
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            // ✓ legível também sobre amostras claras (branco/creme).
            val luminance = 0.2126f * ((seedArgb shr 16) and 0xFF) / 255f +
                0.7152f * ((seedArgb shr 8) and 0xFF) / 255f +
                0.0722f * (seedArgb and 0xFF) / 255f
            Text(
                "✓",
                color = if (luminance > 0.6f) Color(0xFF1A1A1A) else Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
