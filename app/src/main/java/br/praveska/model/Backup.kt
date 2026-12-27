package br.praveska.model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Fase 4 — configurações do app, backup/restauração completos e lembrete
 * de backup. Lógica pura (sem Android), testável na JVM: quem chama
 * fornece/lê os bytes de imagens e fontes e persiste o resultado.
 *
 * Backup: ZIP com extensão `.praveska-backup` contendo `manifest.json`
 * (formato + versão), `backup.json` (avaliações, banco de questões,
 * modelos, turmas, resultados, fontes importadas e configurações, tudo
 * no mesmo JSON versionado das entidades), imagens em `media/<id>.jpg`
 * e fontes em `fonts/<id>.ttf|otf`. É o caminho de trocar de celular:
 * restaurar SUBSTITUI todos os dados atuais, mas só depois de validar o
 * arquivo inteiro e mostrar um resumo para a pessoa confirmar. Arquivo
 * inválido ou de versão futura é recusado sem tocar em nada.
 */

/** Configurações do app (tema, lembrete de backup, primeiro uso). */
data class AppSettings(
    /** "system", "light" ou "dark". */
    val theme: String = "system",
    /**
     * Fonte da cor do app (R0): "brand" (marca, padrão), "device"
     * (cores dinâmicas do aparelho, Android 12+) ou "custom"
     * (semente escolhida em [customSeed]).
     */
    val colorSource: String = "brand",
    /** Semente ARGB da cor personalizada; 0 = nenhuma escolhida. */
    val customSeed: Int = 0,
    /** "off", "weekly" ou "monthly". */
    val backupReminder: String = "weekly",
    /** Último backup feito (epoch ms); 0 = nunca. */
    val lastBackupAt: Long = 0L,
    /** Lembrete adiado até este instante (epoch ms); 0 = não adiado. */
    val backupSnoozedUntil: Long = 0L,
    /** Primeiro uso guiado já visto (ou dispensado). */
    val onboardingSeen: Boolean = false,
    /** Quando as configurações nasceram neste aparelho (base do lembrete). */
    val createdAt: Long = System.currentTimeMillis(),
    val extra: Map<String, Any?> = emptyMap(),
) {
    fun toJson(): Map<String, Any?> = extra + mapOf(
        "theme" to theme,
        "colorSource" to colorSource,
        "customSeed" to customSeed,
        "backupReminder" to backupReminder,
        "lastBackupAt" to lastBackupAt,
        "backupSnoozedUntil" to backupSnoozedUntil,
        "onboardingSeen" to onboardingSeen,
        "createdAt" to createdAt,
    )

    fun toJsonString(): String = Json.stringify(toJson())

    companion object {
        private val KNOWN = setOf(
            "theme", "colorSource", "customSeed",
            "backupReminder", "lastBackupAt", "backupSnoozedUntil",
            "onboardingSeen", "createdAt",
        )

        fun fromJson(raw: Any?): AppSettings {
            val m = raw.asMap()
            return AppSettings(
                theme = m.str("theme", "system")
                    .takeIf { it in setOf("system", "light", "dark") } ?: "system",
                colorSource = m.str("colorSource", "brand")
                    .takeIf { it in setOf("brand", "device", "custom") } ?: "brand",
                customSeed = m.int("customSeed"),
                backupReminder = m.str("backupReminder", "weekly")
                    .takeIf { it in setOf("off", "weekly", "monthly") } ?: "weekly",
                lastBackupAt = m.long("lastBackupAt"),
                backupSnoozedUntil = m.long("backupSnoozedUntil"),
                onboardingSeen = m.bool("onboardingSeen"),
                createdAt = m.long("createdAt").takeIf { it > 0 }
                    ?: System.currentTimeMillis(),
                extra = m.filterKeys { it !in KNOWN },
            )
        }

        fun fromJsonString(text: String): AppSettings = fromJson(Json.parse(text))
    }
}

/** Lembrete de backup dentro do app (sem permissão de notificação). */
object BackupReminder {

    const val DAY_MS = 24L * 60 * 60 * 1000
    const val SNOOZE_MS = 3 * DAY_MS

    fun periodMs(reminder: String): Long? = when (reminder) {
        "weekly" -> 7 * DAY_MS
        "monthly" -> 30 * DAY_MS
        else -> null
    }

    /**
     * O aviso aparece quando passou o período desde o último backup (ou
     * desde que o app começou neste aparelho, se nunca houve backup) e o
     * adiamento já venceu. Desligado nunca avisa.
     */
    fun isDue(settings: AppSettings, now: Long = System.currentTimeMillis()): Boolean {
        val period = periodMs(settings.backupReminder) ?: return false
        if (now < settings.backupSnoozedUntil) return false
        val base = if (settings.lastBackupAt > 0) settings.lastBackupAt
        else settings.createdAt
        return now - base >= period
    }

    fun snooze(settings: AppSettings, now: Long = System.currentTimeMillis()): AppSettings =
        settings.copy(backupSnoozedUntil = now + SNOOZE_MS)

    fun markBackedUp(settings: AppSettings, now: Long = System.currentTimeMillis()): AppSettings =
        settings.copy(lastBackupAt = now, backupSnoozedUntil = 0L)
}

/** Fonte importada dentro do backup (bytes vão em `fonts/<id>.<ext>`). */
data class BackupFont(val id: String, val name: String, val extension: String)

/** Tudo que o backup carrega, já validado e pronto para restaurar. */
data class BackupData(
    val exportedAt: Long,
    val appVersion: String,
    val assessments: List<Assessment>,
    val templates: List<ExamTemplate>,
    val bank: List<BankQuestion>,
    val classes: List<SchoolClass>,
    val results: List<CorrectionResult>,
    val fonts: List<BackupFont>,
    val settings: AppSettings,
    /** imageId -> bytes JPEG. */
    val media: Map<String, ByteArray>,
    /** fontId -> bytes da fonte. */
    val fontBytes: Map<String, ByteArray>,
) {
    val studentCount: Int get() = classes.sumOf { it.students.size }

    /** Resumo em pt-BR para a tela de confirmação da restauração. */
    fun summaryLines(): List<String> = listOf(
        "${assessments.size} ${plural(assessments.size, "avaliação", "avaliações")}",
        "${bank.size} ${plural(bank.size, "questão", "questões")} no banco",
        "${templates.size} ${plural(templates.size, "modelo", "modelos")} de prova",
        "${classes.size} ${plural(classes.size, "turma", "turmas")} " +
            "($studentCount ${plural(studentCount, "aluno", "alunos")})",
        "${results.size} ${plural(results.size, "resultado", "resultados")} de correção",
        "${media.size} ${plural(media.size, "imagem", "imagens")} e " +
            "${fonts.size} ${plural(fonts.size, "fonte importada", "fontes importadas")}",
    )

    private fun plural(n: Int, singular: String, plural: String) =
        if (n == 1) singular else plural
}

object Backup {

    const val FORMAT = "praveska-backup"
    const val FORMAT_VERSION = 1
    const val EXTENSION = "praveska-backup"

    /** Erro amigável de backup/restauração, pronto para mostrar. */
    class BackupException(message: String) : Exception(message)

    fun export(
        assessments: List<Assessment>,
        templates: List<ExamTemplate>,
        bank: List<BankQuestion>,
        classes: List<SchoolClass>,
        results: List<CorrectionResult>,
        fonts: List<BackupFont>,
        settings: AppSettings,
        media: Map<String, ByteArray>,
        fontBytes: Map<String, ByteArray>,
        appVersion: String = "",
        exportedAt: Long = System.currentTimeMillis(),
    ): ByteArray {
        val payload = mapOf(
            "exportedAt" to exportedAt,
            "appVersion" to appVersion,
            "assessments" to assessments.map { it.toJson() },
            "templates" to templates.map { it.toJson() },
            "bank" to bank.map { it.toJson() },
            "classes" to classes.map { it.toJson() },
            "results" to results.map { it.toJson() },
            "fonts" to fonts.map {
                mapOf("id" to it.id, "name" to it.name, "extension" to it.extension)
            },
            "settings" to settings.toJson(),
        )
        val entries = mutableMapOf(
            "manifest.json" to Json.stringify(
                mapOf(
                    "format" to FORMAT,
                    "formatVersion" to FORMAT_VERSION,
                    "app" to "Praveska",
                    "exportedAt" to exportedAt,
                ),
            ).toByteArray(Charsets.UTF_8),
            "backup.json" to Json.stringify(payload).toByteArray(Charsets.UTF_8),
        )
        media.forEach { (id, bytes) -> entries["media/$id.jpg"] = bytes }
        fonts.forEach { font ->
            fontBytes[font.id]?.let { entries["fonts/${font.id}.${font.extension}"] = it }
        }
        return zipOf(entries)
    }

    /**
     * Lê e valida o backup INTEIRO sem tocar nos dados atuais. Qualquer
     * problema vira [BackupException] com mensagem em pt-BR; quem chama
     * só substitui os dados depois de a pessoa confirmar o resumo.
     */
    fun import(bytes: ByteArray): BackupData {
        val entries = unzip(bytes)
        val manifestRaw = entries["manifest.json"]
            ?: throw BackupException(
                "Este arquivo não é um backup do Praveska. " +
                    "Escolha um arquivo .$EXTENSION exportado pelo app.",
            )
        val manifest = try {
            Json.parse(manifestRaw.toString(Charsets.UTF_8)).asMap()
        } catch (e: Exception) {
            throw BackupException("Este backup do Praveska está danificado.")
        }
        when (val format = manifest.str("format")) {
            FORMAT -> Unit
            Transfer.FORMAT_ASSESSMENT -> throw BackupException(
                "Este arquivo é uma avaliação, não um backup completo. " +
                    "Importe pela tela de Avaliações.",
            )
            Transfer.FORMAT_TEMPLATE -> throw BackupException(
                "Este arquivo é um modelo, não um backup completo. " +
                    "Importe pela tela de Modelos.",
            )
            else -> throw BackupException(
                "Este arquivo não é um backup do Praveska (formato \"$format\").",
            )
        }
        val version = manifest.int("formatVersion", 0)
        if (version > FORMAT_VERSION) {
            throw BackupException(
                "Este backup foi criado por uma versão mais nova do Praveska " +
                    "(formato $version). Atualize o app para restaurar.",
            )
        }
        if (version < 1) throw BackupException("Este backup do Praveska está danificado.")

        val payloadRaw = entries["backup.json"]
            ?: throw BackupException("Este backup está incompleto: falta o conteúdo.")
        val payload = try {
            Json.parse(payloadRaw.toString(Charsets.UTF_8)).asMap()
        } catch (e: Exception) {
            throw BackupException("O conteúdo deste backup está danificado e não pôde ser lido.")
        }
        if (payload.isEmpty()) {
            throw BackupException("O conteúdo deste backup está danificado e não pôde ser lido.")
        }

        fun <T> parseList(key: String, what: String, parse: (Any?) -> T): List<T> =
            try {
                payload[key].asList().map(parse)
            } catch (e: Exception) {
                throw BackupException("O backup está danificado na parte de $what.")
            }

        val fonts = parseList("fonts", "fontes importadas") { raw ->
            val m = raw.asMap()
            BackupFont(
                id = m.str("id"),
                name = m.str("name", "Fonte importada"),
                extension = m.str("extension", "ttf").lowercase()
                    .takeIf { it in setOf("ttf", "otf") } ?: "ttf",
            )
        }.filter { it.id.isNotBlank() }
        val fontBytes = fonts.mapNotNull { font ->
            entries["fonts/${font.id}.${font.extension}"]?.let { font.id to it }
        }.toMap()

        return BackupData(
            exportedAt = payload.long("exportedAt", manifest.long("exportedAt")),
            appVersion = payload.str("appVersion"),
            assessments = parseList("assessments", "avaliações") { Assessment.fromJson(it) },
            templates = parseList("templates", "modelos") { ExamTemplate.fromJson(it) }
                .filter { !it.builtin },
            bank = parseList("bank", "banco de questões") { BankQuestion.fromJson(it) },
            classes = parseList("classes", "turmas") { SchoolClass.fromJson(it) },
            results = parseList("results", "resultados") { CorrectionResult.fromJson(it) },
            fonts = fonts.filter { fontBytes.containsKey(it.id) },
            settings = AppSettings.fromJson(payload["settings"]),
            media = entries.filterKeys { it.startsWith("media/") }
                .mapKeys { it.key.removePrefix("media/").removeSuffix(".jpg") }
                .filterKeys { it.isNotBlank() && !it.contains("/") },
            fontBytes = fontBytes,
        )
    }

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
            throw BackupException(
                "Este arquivo não é um backup do Praveska. " +
                    "Escolha um arquivo .$EXTENSION exportado pelo app.",
            )
        }
        val entries = mutableMapOf<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                var total = 0L
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val data = zip.readBytes()
                        total += data.size
                        if (total > 500L * 1024 * 1024) {
                            throw BackupException("Este backup é grande demais para restaurar.")
                        }
                        entries[entry.name] = data
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException("Este backup do Praveska está danificado.")
        }
        if (entries.isEmpty()) {
            throw BackupException("Este backup do Praveska está vazio ou danificado.")
        }
        return entries
    }
}
