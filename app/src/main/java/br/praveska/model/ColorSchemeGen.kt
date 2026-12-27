package br.praveska.model

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * R0 (fundação do redesign) — geração de esquema de cores Material 3 a
 * partir de uma cor-semente, em lógica pura testável na JVM.
 *
 * Método: paletas tonais em CIELCh (L* = tom, como no HCT do Material),
 * com redução de croma até caber no sRGB. Os tons de cada papel seguem
 * a tabela padrão do Material 3 (claro e escuro), o que garante o
 * contraste dos pares principais para qualquer semente — inclusive as
 * escolhidas pela pessoa nos Ajustes. Nenhuma dependência nova: a
 * ciência de cor é curta e fica auditável aqui.
 *
 * Cores são ARGB em [Int] (0xAARRGGBB), sem depender do Compose, para
 * os testes conferirem contraste sem Android.
 */
object ColorSchemeGen {

    /** Semente da marca: violeta-azulado profundo (família do índigo). */
    const val BRAND_SEED: Int = 0xFF4B44A6.toInt()

    /** Amostras oferecidas para a cor personalizada nos Ajustes. */
    val CUSTOM_SAMPLES: List<Pair<String, Int>> = listOf(
        "Violeta" to 0xFF4B44A6.toInt(),
        "Azul" to 0xFF1D5FBF.toInt(),
        "Turquesa" to 0xFF00796B.toInt(),
        "Verde" to 0xFF2E7D32.toInt(),
        "Lima" to 0xFF7A8C00.toInt(),
        "Âmbar" to 0xFFB26A00.toInt(),
        "Laranja" to 0xFFD35400.toInt(),
        "Vermelho" to 0xFFB3261E.toInt(),
        "Rosa" to 0xFFB03060.toInt(),
        "Magenta" to 0xFF8E24AA.toInt(),
        "Marrom" to 0xFF6D4C41.toInt(),
        "Cinza-azulado" to 0xFF546E7A.toInt(),
    )

    /**
     * Fonte de cor efetiva: "device" (dinâmica) só vale no Android 12+
     * (API 31); abaixo disso cai para a marca, como explicado na tela.
     * Valores desconhecidos também caem para a marca.
     */
    fun effectiveSource(requested: String, sdkInt: Int): String = when (requested) {
        "custom" -> "custom"
        "device" -> if (sdkInt >= 31) "device" else "brand"
        else -> "brand"
    }

    /** Esquema completo (todos os papéis do Material 3) para a semente. */
    fun scheme(seedArgb: Int, dark: Boolean): Map<String, Int> {
        val (_, seedChroma, seedHue) = rgbToLch(seedArgb)
        val primary = Palette(seedHue, seedChroma.coerceIn(36.0, 56.0))
        val secondary = Palette(seedHue, 18.0)
        val tertiary = Palette(seedHue + 60.0, 28.0)
        val neutral = Palette(seedHue, 6.0)
        val neutralVariant = Palette(seedHue, 11.0)
        val error = Palette(27.0, 62.0)

        fun fixed(p: Palette) = mapOf(
            "Fixed" to p.tone(90.0),
            "FixedDim" to p.tone(80.0),
            "OnFixed" to p.tone(10.0),
            "OnFixedVariant" to p.tone(30.0),
        )

        val roles = mutableMapOf<String, Int>()
        fun family(name: String, p: Palette) {
            if (!dark) {
                roles[name] = p.tone(40.0)
                roles["on${name.cap()}"] = p.tone(100.0)
                roles["${name}Container"] = p.tone(90.0)
                roles["on${name.cap()}Container"] = p.tone(30.0)
            } else {
                roles[name] = p.tone(80.0)
                roles["on${name.cap()}"] = p.tone(20.0)
                roles["${name}Container"] = p.tone(30.0)
                roles["on${name.cap()}Container"] = p.tone(90.0)
            }
            fixed(p).forEach { (suffix, color) ->
                // primaryFixed / primaryFixedDim / onPrimaryFixed /
                // onPrimaryFixedVariant
                val key = if (suffix.startsWith("On")) {
                    "on${name.cap()}${suffix.removePrefix("On")}"
                } else {
                    "$name$suffix"
                }
                roles[key] = color
            }
        }
        family("primary", primary)
        family("secondary", secondary)
        family("tertiary", tertiary)
        // Erro não tem papéis "fixed" no Material 3.
        if (!dark) {
            roles["error"] = error.tone(40.0)
            roles["onError"] = error.tone(100.0)
            roles["errorContainer"] = error.tone(90.0)
            roles["onErrorContainer"] = error.tone(30.0)
        } else {
            roles["error"] = error.tone(80.0)
            roles["onError"] = error.tone(20.0)
            roles["errorContainer"] = error.tone(30.0)
            roles["onErrorContainer"] = error.tone(90.0)
        }

        if (!dark) {
            roles["background"] = neutral.tone(98.0)
            roles["onBackground"] = neutral.tone(10.0)
            roles["surface"] = neutral.tone(98.0)
            roles["onSurface"] = neutral.tone(10.0)
            roles["surfaceVariant"] = neutralVariant.tone(90.0)
            roles["onSurfaceVariant"] = neutralVariant.tone(30.0)
            roles["outline"] = neutralVariant.tone(50.0)
            roles["outlineVariant"] = neutralVariant.tone(80.0)
            roles["inverseSurface"] = neutral.tone(20.0)
            roles["inverseOnSurface"] = neutral.tone(95.0)
            roles["inversePrimary"] = primary.tone(80.0)
            roles["surfaceDim"] = neutral.tone(87.0)
            roles["surfaceBright"] = neutral.tone(98.0)
            roles["surfaceContainerLowest"] = neutral.tone(100.0)
            roles["surfaceContainerLow"] = neutral.tone(96.0)
            roles["surfaceContainer"] = neutral.tone(94.0)
            roles["surfaceContainerHigh"] = neutral.tone(92.0)
            roles["surfaceContainerHighest"] = neutral.tone(90.0)
        } else {
            roles["background"] = neutral.tone(6.0)
            roles["onBackground"] = neutral.tone(90.0)
            roles["surface"] = neutral.tone(6.0)
            roles["onSurface"] = neutral.tone(90.0)
            roles["surfaceVariant"] = neutralVariant.tone(30.0)
            roles["onSurfaceVariant"] = neutralVariant.tone(80.0)
            roles["outline"] = neutralVariant.tone(60.0)
            roles["outlineVariant"] = neutralVariant.tone(30.0)
            roles["inverseSurface"] = neutral.tone(90.0)
            roles["inverseOnSurface"] = neutral.tone(20.0)
            roles["inversePrimary"] = primary.tone(40.0)
            roles["surfaceDim"] = neutral.tone(6.0)
            roles["surfaceBright"] = neutral.tone(24.0)
            roles["surfaceContainerLowest"] = neutral.tone(4.0)
            roles["surfaceContainerLow"] = neutral.tone(10.0)
            roles["surfaceContainer"] = neutral.tone(12.0)
            roles["surfaceContainerHigh"] = neutral.tone(17.0)
            roles["surfaceContainerHighest"] = neutral.tone(22.0)
        }
        roles["scrim"] = neutral.tone(0.0)
        roles["shadow"] = neutral.tone(0.0)
        roles["surfaceTint"] = roles.getValue("primary")
        return roles
    }

    /**
     * Cores semânticas (acerto, erro, dúvida, aviso) geradas das próprias
     * sementes, nos dois temas. Nunca são o único sinal: quem usa junta
     * ícone e/ou texto (ver componentes no sistema de design).
     */
    fun semantic(dark: Boolean): Map<String, Int> {
        val seeds = mapOf(
            "success" to 0xFF2E7D32.toInt(),
            "danger" to 0xFFB3261E.toInt(),
            "doubt" to 0xFF7A5C00.toInt(),
            "warning" to 0xFFB26A00.toInt(),
        )
        val out = mutableMapOf<String, Int>()
        seeds.forEach { (name, seed) ->
            val (_, _, hue) = rgbToLch(seed)
            val p = Palette(hue, 52.0)
            if (!dark) {
                out[name] = p.tone(38.0)
                out["on${name.cap()}"] = p.tone(100.0)
                out["${name}Container"] = p.tone(90.0)
                out["on${name.cap()}Container"] = p.tone(28.0)
            } else {
                out[name] = p.tone(78.0)
                out["on${name.cap()}"] = p.tone(18.0)
                out["${name}Container"] = p.tone(28.0)
                out["on${name.cap()}Container"] = p.tone(90.0)
            }
        }
        return out
    }

    /** Razão de contraste WCAG entre duas cores ARGB (1.0 a 21.0). */
    fun contrastRatio(a: Int, b: Int): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        val (hi, lo) = if (la >= lb) la to lb else lb to la
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun relativeLuminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun String.cap(): String = replaceFirstChar { it.uppercase() }

    /** Paleta tonal: matiz e croma fixos, tom (L*) variável. */
    private class Palette(hueDegrees: Double, private val chroma: Double) {
        private val hue = ((hueDegrees % 360.0) + 360.0) % 360.0

        fun tone(tone: Double): Int {
            val l = tone.coerceIn(0.0, 100.0)
            // Reduz o croma até a cor caber no sRGB (busca binária).
            var lo = 0.0
            var hi = chroma
            repeat(24) {
                val mid = (lo + hi) / 2
                if (lchToRgb(l, mid, hue) != null) lo = mid else hi = mid
            }
            return lchToRgb(l, lo, hue) ?: lchToRgb(l, 0.0, hue) ?: 0xFF000000.toInt()
        }
    }

    /** ARGB -> (L*, croma, matiz em graus) em CIELCh D65. */
    fun rgbToLch(argb: Int): Triple<Double, Double, Double> {
        fun lin(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = lin(16); val g = lin(8); val b = lin(0)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
        val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
        fun f(t: Double) = if (t > 0.008856) t.pow(1.0 / 3.0) else 7.787 * t + 16.0 / 116.0
        val fx = f(x); val fy = f(y); val fz = f(z)
        val l = 116.0 * fy - 16.0
        val a = 500.0 * (fx - fy)
        val bb = 200.0 * (fy - fz)
        val chroma = hypot(a, bb)
        var hue = Math.toDegrees(atan2(bb, a))
        if (hue < 0) hue += 360.0
        return Triple(l, chroma, hue)
    }

    /** CIELCh -> ARGB, ou null se estiver fora do sRGB. */
    private fun lchToRgb(l: Double, chroma: Double, hueDegrees: Double): Int? {
        val h = Math.toRadians(hueDegrees)
        val a = chroma * cos(h)
        val b = chroma * sin(h)
        val fy = (l + 16.0) / 116.0
        val fx = fy + a / 500.0
        val fz = fy - b / 200.0
        fun inv(t: Double): Double {
            val t3 = t * t * t
            return if (t3 > 0.008856) t3 else (t - 16.0 / 116.0) / 7.787
        }
        val x = inv(fx) * 0.95047
        val y = if (l > 7.9996) fy.pow(3.0) else l / 903.3
        val z = inv(fz) * 1.08883
        val r = 3.2406 * x - 1.5372 * y - 0.4986 * z
        val g = -0.9689 * x + 1.8758 * y + 0.0415 * z
        val bl = 0.0557 * x - 0.2040 * y + 1.0570 * z
        fun enc(c: Double): Int? {
            if (c < -0.001 || c > 1.001) return null
            val s = if (c <= 0.0031308) 12.92 * c else 1.055 * c.coerceAtLeast(0.0).pow(1.0 / 2.4) - 0.055
            return (s * 255.0).roundToInt().coerceIn(0, 255)
        }
        val ri = enc(r) ?: return null
        val gi = enc(g) ?: return null
        val bi = enc(bl) ?: return null
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }
}
