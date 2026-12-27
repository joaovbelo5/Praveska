package br.praveska

import br.praveska.model.AppSettings
import br.praveska.model.ColorSchemeGen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R0 (fundação do redesign): geração de esquema a partir de semente,
 * contraste mínimo dos pares principais, persistência/leitura tolerante
 * da configuração de cor e fallback da cor dinâmica abaixo do Android 12.
 */
class PhaseR0Test {

    private val mainPairs = listOf(
        "onPrimary" to "primary",
        "onPrimaryContainer" to "primaryContainer",
        "onSecondary" to "secondary",
        "onSecondaryContainer" to "secondaryContainer",
        "onTertiary" to "tertiary",
        "onTertiaryContainer" to "tertiaryContainer",
        "onError" to "error",
        "onErrorContainer" to "errorContainer",
        "onBackground" to "background",
        "onSurface" to "surface",
        "onSurfaceVariant" to "surfaceVariant",
        "onSurface" to "surfaceContainer",
        "onSurfaceVariant" to "surfaceContainerHigh",
        "inverseOnSurface" to "inverseSurface",
        "onPrimaryFixed" to "primaryFixed",
        "onPrimaryFixedVariant" to "primaryFixedDim",
    )

    private val allRoles = listOf(
        "primary", "onPrimary", "primaryContainer", "onPrimaryContainer",
        "inversePrimary", "primaryFixed", "primaryFixedDim", "onPrimaryFixed",
        "onPrimaryFixedVariant",
        "secondary", "onSecondary", "secondaryContainer", "onSecondaryContainer",
        "secondaryFixed", "secondaryFixedDim", "onSecondaryFixed",
        "onSecondaryFixedVariant",
        "tertiary", "onTertiary", "tertiaryContainer", "onTertiaryContainer",
        "tertiaryFixed", "tertiaryFixedDim", "onTertiaryFixed",
        "onTertiaryFixedVariant",
        "error", "onError", "errorContainer", "onErrorContainer",
        "background", "onBackground", "surface", "onSurface",
        "surfaceVariant", "onSurfaceVariant", "surfaceTint",
        "inverseSurface", "inverseOnSurface",
        "outline", "outlineVariant", "scrim", "shadow",
        "surfaceDim", "surfaceBright", "surfaceContainerLowest",
        "surfaceContainerLow", "surfaceContainer", "surfaceContainerHigh",
        "surfaceContainerHighest",
    )

    @Test
    fun esquemaCompletoClaroEEscuroDaMarca() {
        for (dark in listOf(false, true)) {
            val scheme = ColorSchemeGen.scheme(ColorSchemeGen.BRAND_SEED, dark)
            assertEquals(allRoles.toSet(), scheme.keys)
            scheme.values.forEach { assertEquals(0xFF, it ushr 24) }
        }
    }

    @Test
    fun contrasteMinimoDosParesPrincipaisParaQualquerSemente() {
        val seeds = listOf(ColorSchemeGen.BRAND_SEED) +
            ColorSchemeGen.CUSTOM_SAMPLES.map { it.second } +
            listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFFF00.toInt())
        for (seed in seeds) {
            for (dark in listOf(false, true)) {
                val scheme = ColorSchemeGen.scheme(seed, dark)
                for ((fg, bg) in mainPairs) {
                    val ratio = ColorSchemeGen.contrastRatio(
                        scheme.getValue(fg), scheme.getValue(bg),
                    )
                    assertTrue(
                        "semente %08X dark=$dark $fg/$bg contraste $ratio".format(seed),
                        ratio >= 4.5,
                    )
                }
                // Contorno precisa se destacar da superfície (não é texto).
                val outlineRatio = ColorSchemeGen.contrastRatio(
                    scheme.getValue("outline"), scheme.getValue("surface"),
                )
                assertTrue("outline/surface $outlineRatio", outlineRatio >= 3.0)
            }
        }
    }

    @Test
    fun coresSemanticasComContrasteNosDoisTemas() {
        for (dark in listOf(false, true)) {
            val semantic = ColorSchemeGen.semantic(dark)
            for (name in listOf("success", "danger", "doubt", "warning")) {
                val on = "on" + name.replaceFirstChar { it.uppercase() }
                val ratio = ColorSchemeGen.contrastRatio(
                    semantic.getValue(on), semantic.getValue(name),
                )
                assertTrue("$name dark=$dark contraste $ratio", ratio >= 4.5)
                val containerRatio = ColorSchemeGen.contrastRatio(
                    semantic.getValue(on + "Container"),
                    semantic.getValue(name + "Container"),
                )
                assertTrue(
                    "$name container dark=$dark contraste $containerRatio",
                    containerRatio >= 4.5,
                )
            }
        }
    }

    @Test
    fun corDinamicaCaiParaMarcaAbaixoDoAndroid12() {
        assertEquals("brand", ColorSchemeGen.effectiveSource("device", 26))
        assertEquals("brand", ColorSchemeGen.effectiveSource("device", 30))
        assertEquals("device", ColorSchemeGen.effectiveSource("device", 31))
        assertEquals("device", ColorSchemeGen.effectiveSource("device", 35))
        assertEquals("custom", ColorSchemeGen.effectiveSource("custom", 26))
        assertEquals("brand", ColorSchemeGen.effectiveSource("brand", 35))
        assertEquals("brand", ColorSchemeGen.effectiveSource("desconhecido", 35))
    }

    @Test
    fun configuracaoDeCorPersisteEVaiNoBackup() {
        val settings = AppSettings(
            theme = "dark",
            colorSource = "custom",
            customSeed = 0xFF00796B.toInt(),
        )
        val restored = AppSettings.fromJsonString(settings.toJsonString())
        assertEquals("dark", restored.theme)
        assertEquals("custom", restored.colorSource)
        assertEquals(0xFF00796B.toInt(), restored.customSeed)
    }

    @Test
    fun leituraToleranteDeConfiguracaoAntigaEInvalida() {
        // Configuração da v0.5.0, sem os campos novos: marca é o padrão.
        val old = AppSettings.fromJsonString(
            """{"theme":"light","backupReminder":"weekly","onboardingSeen":true}""",
        )
        assertEquals("light", old.theme)
        assertEquals("brand", old.colorSource)
        assertEquals(0, old.customSeed)

        // Valores inválidos caem para o padrão, sem quebrar a leitura.
        val invalid = AppSettings.fromJsonString(
            """{"theme":"roxo","colorSource":"arco-iris","customSeed":"azul"}""",
        )
        assertEquals("system", invalid.theme)
        assertEquals("brand", invalid.colorSource)
        assertEquals(0, invalid.customSeed)

        // Campo futuro continua preservado em extra.
        val future = AppSettings.fromJsonString(
            """{"colorSource":"device","campoFuturo":42}""",
        )
        assertEquals("device", future.colorSource)
        assertEquals(42L, (future.extra["campoFuturo"] as Number).toLong())
        assertTrue(future.toJsonString().contains("campoFuturo"))
    }
}
