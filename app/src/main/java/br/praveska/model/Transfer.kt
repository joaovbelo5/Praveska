package br.praveska.model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exportar/importar por arquivo (Fase 2) — é assim que avaliações e
 * modelos são compartilhados entre professores, sem conta e sem servidor.
 *
 * Formato: um ZIP com extensão própria contendo `manifest.json`
 * (formato + versão), o JSON da avaliação/modelo, as imagens em
 * `media/<id>.jpg` e a fonte importada em `fonts/<id>.ttf|otf`, quando
 * houver. Versionado: arquivo de versão futura é recusado com mensagem
 * clara, nunca importado pela metade. Importar sempre entra como cópia
 * nova (ids novos), sem sobrescrever nada.
 *
 * Lógica pura (sem Android), testável na JVM: quem chama fornece/lê os
 * bytes de mídia e fontes.
 */
object Transfer {

    const val FORMAT_ASSESSMENT = "praveska-assessment"
    const val FORMAT_TEMPLATE = "praveska-template"
    const val FORMAT_VERSION = 1
    const val EXT_ASSESSMENT = "praveska"
    const val EXT_TEMPLATE = "praveska-modelo"

    /** Erro amigável de importação, pronto para mostrar ao usuário. */
    class TransferException(message: String) : Exception(message)

    data class AssessmentBundle(
        val assessment: Assessment,
        /** imageId -> bytes JPEG. */
        val media: Map<String, ByteArray>,
        /** fontId -> (extensão, bytes). */
        val fonts: Map<String, Pair<String, ByteArray>>,
    )

    data class TemplateBundle(
        val template: ExamTemplate,
        val fonts: Map<String, Pair<String, ByteArray>>,
    )

    // ------------------------------------------------------------ exportar

    fun exportAssessment(
        assessment: Assessment,
        media: Map<String, ByteArray>,
        fonts: Map<String, Pair<String, ByteArray>> = emptyMap(),
        exportedAt: Long = System.currentTimeMillis(),
    ): ByteArray = zipOf(
        mapOf(
            "manifest.json" to manifest(FORMAT_ASSESSMENT, exportedAt),
            "assessment.json" to assessment.toJsonString().toByteArray(Charsets.UTF_8),
        ) + media.mapKeys { "media/${it.key}.jpg" } +
            fonts.mapKeys { "fonts/${it.key}.${it.value.first}" }
                .mapValues { it.value.second },
    )

    fun exportTemplate(
        template: ExamTemplate,
        fonts: Map<String, Pair<String, ByteArray>> = emptyMap(),
        exportedAt: Long = System.currentTimeMillis(),
    ): ByteArray = zipOf(
        mapOf(
            "manifest.json" to manifest(FORMAT_TEMPLATE, exportedAt),
            "template.json" to template.toJsonString().toByteArray(Charsets.UTF_8),
        ) + fonts.mapKeys { "fonts/${it.key}.${it.value.first}" }
            .mapValues { it.value.second },
    )

    /** Ids de imagem referenciados pela avaliação (logo + conteúdo). */
    fun referencedImageIds(assessment: Assessment): Set<String> {
        val ids = mutableSetOf<String>()
        assessment.logoImageId?.let { ids.add(it) }
        fun scan(content: Content) {
            content.forEach { if (it is Segment.Image) ids.add(it.imageId) }
        }
        scan(assessment.instructions)
        assessment.questions.forEach { q ->
            scan(q.content)
            scan(q.resolution)
            scan(q.gradingCriteria)
            q.alternatives.forEach { scan(it.content) }
            q.tfItems.forEach { scan(it.content) }
        }
        scan(assessment.essay.theme)
        scan(assessment.essay.instructions)
        assessment.essay.motivatingTexts.forEach { scan(it.content) }
        return ids
    }

    /** Id da fonte importada usada pelo estilo, se houver. */
    fun referencedFontId(style: ExamStyle): String? =
        style.fontFamily.removePrefix("custom:")
            .takeIf { style.fontFamily.startsWith("custom:") && it.isNotBlank() }

    // ------------------------------------------------------------ importar

    fun importAssessment(bytes: ByteArray): AssessmentBundle {
        val entries = unzip(bytes)
        checkManifest(entries, FORMAT_ASSESSMENT, "avaliação")
        val json = entries["assessment.json"]
            ?: throw TransferException(
                "Este arquivo não contém uma avaliação do Praveska.",
            )
        val assessment = try {
            Assessment.fromJsonString(json.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw TransferException(
                "A avaliação dentro do arquivo está danificada e não pôde ser lida.",
            )
        }
        return AssessmentBundle(
            assessment = assessment,
            media = entries.filterKeys { it.startsWith("media/") }
                .mapKeys { it.key.removePrefix("media/").removeSuffix(".jpg") },
            fonts = fontEntries(entries),
        )
    }

    fun importTemplate(bytes: ByteArray): TemplateBundle {
        val entries = unzip(bytes)
        checkManifest(entries, FORMAT_TEMPLATE, "modelo")
        val json = entries["template.json"]
            ?: throw TransferException(
                "Este arquivo não contém um modelo do Praveska.",
            )
        val template = try {
            ExamTemplate.fromJsonString(json.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw TransferException(
                "O modelo dentro do arquivo está danificado e não pôde ser lido.",
            )
        }
        return TemplateBundle(template = template, fonts = fontEntries(entries))
    }

    /** Detecta o tipo do arquivo pelo manifesto, para a interface rotear. */
    fun peekFormat(bytes: ByteArray): String? {
        return try {
            val entries = unzip(bytes)
            val manifest = entries["manifest.json"]?.toString(Charsets.UTF_8)
                ?: return null
            Json.parse(manifest).asMap().strOrNull("format")
        } catch (e: Exception) {
            null
        }
    }

    // ------------------------------------------------------------ internos

    private fun manifest(format: String, exportedAt: Long): ByteArray =
        Json.stringify(
            mapOf(
                "format" to format,
                "formatVersion" to FORMAT_VERSION,
                "app" to "Praveska",
                "exportedAt" to exportedAt,
            ),
        ).toByteArray(Charsets.UTF_8)

    private fun checkManifest(
        entries: Map<String, ByteArray>,
        expectedFormat: String,
        what: String,
    ) {
        val raw = entries["manifest.json"]
            ?: throw TransferException(
                "Este arquivo não é um arquivo do Praveska. " +
                    "Escolha um arquivo .$EXT_ASSESSMENT ou .$EXT_TEMPLATE exportado pelo app.",
            )
        val manifest = try {
            Json.parse(raw.toString(Charsets.UTF_8)).asMap()
        } catch (e: Exception) {
            throw TransferException("Este arquivo do Praveska está danificado.")
        }
        val format = manifest.str("format")
        if (format != expectedFormat) {
            throw TransferException(
                if (format == FORMAT_TEMPLATE) {
                    "Este arquivo é um modelo, não uma avaliação. " +
                        "Importe pela tela de Modelos."
                } else if (format == FORMAT_ASSESSMENT) {
                    "Este arquivo é uma avaliação, não um modelo. " +
                        "Importe pela tela de Avaliações."
                } else {
                    "Este arquivo não é um arquivo do Praveska."
                },
            )
        }
        val version = manifest.int("formatVersion", 0)
        if (version > FORMAT_VERSION) {
            throw TransferException(
                "Este arquivo de $what foi criado por uma versão mais nova do " +
                    "Praveska (formato $version). Atualize o app para importar.",
            )
        }
        if (version < 1) {
            throw TransferException("Este arquivo do Praveska está danificado.")
        }
    }

    private fun fontEntries(
        entries: Map<String, ByteArray>,
    ): Map<String, Pair<String, ByteArray>> =
        entries.filterKeys { it.startsWith("fonts/") }.map { (name, bytes) ->
            val file = name.removePrefix("fonts/")
            val id = file.substringBeforeLast('.')
            val ext = file.substringAfterLast('.', "ttf").lowercase()
            id to (ext to bytes)
        }.toMap()

    private fun zipOf(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        if (bytes.size < 4 || bytes[0] != 'P'.code.toByte() ||
            bytes[1] != 'K'.code.toByte()
        ) {
            throw TransferException(
                "Este arquivo não é um arquivo do Praveska. " +
                    "Escolha um arquivo .$EXT_ASSESSMENT ou .$EXT_TEMPLATE exportado pelo app.",
            )
        }
        val entries = mutableMapOf<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                var total = 0L
                while (entry != null) {
                    if (!entry.isDirectory) {
                        // Proteção contra arquivo gigante/zip bomb.
                        val data = zip.readBytes()
                        total += data.size
                        if (total > 200L * 1024 * 1024) {
                            throw TransferException(
                                "Este arquivo é grande demais para importar.",
                            )
                        }
                        entries[entry.name] = data
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: TransferException) {
            throw e
        } catch (e: Exception) {
            throw TransferException("Este arquivo do Praveska está danificado.")
        }
        if (entries.isEmpty()) {
            throw TransferException("Este arquivo do Praveska está vazio ou danificado.")
        }
        return entries
    }
}
