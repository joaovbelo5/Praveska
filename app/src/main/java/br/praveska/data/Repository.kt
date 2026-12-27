package br.praveska.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import br.praveska.model.AppSettings
import br.praveska.model.Assessment
import br.praveska.model.Backup
import br.praveska.model.BackupData
import br.praveska.model.BackupFont
import br.praveska.model.BankQuestion
import br.praveska.model.CorrectionResult
import br.praveska.model.SchoolClass
import br.praveska.model.Student
import br.praveska.model.ExamTemplate
import br.praveska.model.SAMPLE_IMAGE_ID
import br.praveska.model.Transfer
import br.praveska.model.newId
import br.praveska.model.sampleAssessment
import java.io.File
import java.io.FileOutputStream

/**
 * Persistência local (decisão documentada): SQLite manual, sem Room, para o
 * app não depender de mais bibliotecas nesta fase. Cada avaliação é uma
 * linha com o JSON versionado completo — o mesmo formato que backup e
 * exportação usarão nas fases seguintes. Imagens ficam em arquivos no
 * armazenamento interno do app (files/images/<id>.jpg).
 */
data class ImportedFont(val id: String, val name: String, val extension: String)

/**
 * Persistência local: SQLite manual. Cada entidade é uma linha com o JSON
 * versionado completo — o mesmo formato da exportação por arquivo.
 * Imagens em files/images/<id>.jpg, fontes importadas em files/fonts/.
 *
 * Migração v1 -> v2 (Fase 2): só CRIA as tabelas novas (modelos, banco de
 * questões, fontes). Avaliações e imagens da Fase 1 ficam intactas, e o
 * JSON antigo lê com os parâmetros novos nos padrões (ver ExamStyle).
 */
class Repository(context: Context) {

    private val appContext = context.applicationContext
    private val helper = object : SQLiteOpenHelper(appContext, "praveska.db", null, 3) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE assessments (" +
                    "id TEXT PRIMARY KEY, title TEXT NOT NULL, " +
                    "updated_at INTEGER NOT NULL, json TEXT NOT NULL)",
            )
            db.execSQL("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT)")
            createPhase2Tables(db)
            createPhase3Tables(db)
        }

        override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
            if (old < 2) createPhase2Tables(db)
            if (old < 3) createPhase3Tables(db)
        }

        private fun createPhase3Tables(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS classes (" +
                    "id TEXT PRIMARY KEY, name TEXT NOT NULL, " +
                    "updated_at INTEGER NOT NULL, json TEXT NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS results (" +
                    "id TEXT PRIMARY KEY, assessment_id TEXT NOT NULL, " +
                    "updated_at INTEGER NOT NULL, json TEXT NOT NULL)",
            )
        }

        private fun createPhase2Tables(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS templates (" +
                    "id TEXT PRIMARY KEY, name TEXT NOT NULL, " +
                    "updated_at INTEGER NOT NULL, json TEXT NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS bank_questions (" +
                    "id TEXT PRIMARY KEY, updated_at INTEGER NOT NULL, " +
                    "json TEXT NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS imported_fonts (" +
                    "id TEXT PRIMARY KEY, name TEXT NOT NULL, extension TEXT NOT NULL)",
            )
        }
    }

    private val imagesDir: File
        get() = File(appContext.filesDir, "images").apply { mkdirs() }

    /** Primeira abertura: semeia a avaliação de exemplo e sua imagem. */
    fun seedIfNeeded() {
        val db = helper.writableDatabase
        fun metaFlag(key: String): Boolean =
            db.query("meta", arrayOf("value"), "key = ?", arrayOf(key), null, null, null)
                .use { it.moveToFirst() }
        fun setMetaFlag(key: String) {
            db.insert(
                "meta", null,
                ContentValues().apply { put("key", key); put("value", "1") },
            )
        }
        if (!metaFlag("seeded")) {
            createSampleImage()
            save(sampleAssessment())
            setMetaFlag("seeded")
        }
        // Fase 3: turma de exemplo uma única vez, inclusive para quem já
        // usava o app; se a pessoa excluir tudo depois, não volta.
        if (!metaFlag("seeded_class")) {
            if (listClasses().isEmpty()) saveClass(sampleClass())
            setMetaFlag("seeded_class")
        }
    }

    fun list(): List<Assessment> {
        val db = helper.readableDatabase
        val result = mutableListOf<Assessment>()
        db.query(
            "assessments", arrayOf("json"), null, null, null, null, "updated_at DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                runCatching { Assessment.fromJsonString(cursor.getString(0)) }
                    .getOrNull()?.let { result.add(it) }
            }
        }
        return result
    }

    fun save(assessment: Assessment) {
        val db = helper.writableDatabase
        db.insertWithOnConflict(
            "assessments", null,
            ContentValues().apply {
                put("id", assessment.id)
                put("title", assessment.title)
                put("updated_at", assessment.updatedAt)
                put("json", assessment.toJsonString())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun delete(id: String) {
        helper.writableDatabase.delete("assessments", "id = ?", arrayOf(id))
    }

    // ------------------------------------------------- turmas e resultados

    fun listClasses(): List<SchoolClass> {
        val result = mutableListOf<SchoolClass>()
        helper.readableDatabase.query(
            "classes", arrayOf("json"), null, null, null, null, "name COLLATE NOCASE",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                runCatching { SchoolClass.fromJsonString(cursor.getString(0)) }
                    .getOrNull()?.let { result.add(it) }
            }
        }
        return result
    }

    fun saveClass(schoolClass: SchoolClass) {
        helper.writableDatabase.insertWithOnConflict(
            "classes", null,
            ContentValues().apply {
                put("id", schoolClass.id)
                put("name", schoolClass.name)
                put("updated_at", schoolClass.updatedAt)
                put("json", schoolClass.toJsonString())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun deleteClass(id: String) {
        helper.writableDatabase.delete("classes", "id = ?", arrayOf(id))
    }

    fun listResults(): List<CorrectionResult> {
        val result = mutableListOf<CorrectionResult>()
        helper.readableDatabase.query(
            "results", arrayOf("json"), null, null, null, null, "updated_at DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                runCatching { CorrectionResult.fromJsonString(cursor.getString(0)) }
                    .getOrNull()?.let { result.add(it) }
            }
        }
        return result
    }

    fun saveResult(result: CorrectionResult) {
        helper.writableDatabase.insertWithOnConflict(
            "results", null,
            ContentValues().apply {
                put("id", result.id)
                put("assessment_id", result.assessmentId)
                put("updated_at", result.updatedAt)
                put("json", result.toJsonString())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun deleteResult(id: String) {
        helper.writableDatabase.delete("results", "id = ?", arrayOf(id))
    }


    // ---------------------------------------------------------------- modelos

    fun listTemplates(): List<ExamTemplate> {
        val result = mutableListOf<ExamTemplate>()
        helper.readableDatabase.query(
            "templates", arrayOf("json"), null, null, null, null, "updated_at DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                runCatching { ExamTemplate.fromJsonString(cursor.getString(0)) }
                    .getOrNull()?.let { result.add(it) }
            }
        }
        return result
    }

    fun saveTemplate(template: ExamTemplate) {
        helper.writableDatabase.insertWithOnConflict(
            "templates", null,
            ContentValues().apply {
                put("id", template.id)
                put("name", template.name)
                put("updated_at", template.updatedAt)
                put("json", template.toJsonString())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun deleteTemplate(id: String) {
        helper.writableDatabase.delete("templates", "id = ?", arrayOf(id))
    }

    // --------------------------------------------------------- banco de questões

    fun listBank(): List<BankQuestion> {
        val result = mutableListOf<BankQuestion>()
        helper.readableDatabase.query(
            "bank_questions", arrayOf("json"), null, null, null, null,
            "updated_at DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                runCatching { BankQuestion.fromJsonString(cursor.getString(0)) }
                    .getOrNull()?.let { result.add(it) }
            }
        }
        return result
    }

    fun saveBankQuestion(bank: BankQuestion) {
        helper.writableDatabase.insertWithOnConflict(
            "bank_questions", null,
            ContentValues().apply {
                put("id", bank.id)
                put("updated_at", bank.updatedAt)
                put("json", bank.toJsonString())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun deleteBankQuestion(id: String) {
        helper.writableDatabase.delete("bank_questions", "id = ?", arrayOf(id))
    }

    // ----------------------------------------------------------------- fontes

    private val fontsDir: File
        get() = File(appContext.filesDir, "fonts").apply { mkdirs() }

    fun listFonts(): List<ImportedFont> {
        val result = mutableListOf<ImportedFont>()
        helper.readableDatabase.query(
            "imported_fonts", arrayOf("id", "name", "extension"),
            null, null, null, null, "name COLLATE NOCASE",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    ImportedFont(cursor.getString(0), cursor.getString(1), cursor.getString(2)),
                )
            }
        }
        return result.filter { fontFile(it.id, it.extension).exists() }
    }

    fun fontFile(fontId: String, extension: String): File =
        File(fontsDir, "$fontId.$extension")

    fun fontUrl(fontId: String): String? {
        val font = listFonts().firstOrNull { it.id == fontId } ?: return null
        return "file://${fontFile(font.id, font.extension).absolutePath}"
    }

    /**
     * Importa fonte TTF/OTF escolhida pelo usuário (seletor do sistema,
     * sem permissão). Valida a assinatura do arquivo; devolve a fonte ou
     * null se não for uma fonte válida.
     */
    fun importFont(uri: Uri, displayName: String): ImportedFont? {
        return try {
            val bytes = appContext.contentResolver.openInputStream(uri)
                ?.use { it.readBytes() } ?: return null
            storeFont(bytes, displayName)
        } catch (e: Exception) {
            null
        }
    }

    /** Guarda bytes de fonte já validados (importação de arquivo também). */
    fun storeFont(bytes: ByteArray, displayName: String): ImportedFont? {
        val extension = fontExtension(bytes) ?: return null
        if (bytes.size > 15 * 1024 * 1024) return null
        val id = newId()
        val name = displayName.substringBeforeLast('.').ifBlank { "Fonte importada" }
        fontFile(id, extension).writeBytes(bytes)
        helper.writableDatabase.insertWithOnConflict(
            "imported_fonts", null,
            ContentValues().apply {
                put("id", id); put("name", name); put("extension", extension)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        return ImportedFont(id, name, extension)
    }

    fun deleteFont(font: ImportedFont) {
        helper.writableDatabase.delete("imported_fonts", "id = ?", arrayOf(font.id))
        fontFile(font.id, font.extension).delete()
    }

    private fun fontExtension(bytes: ByteArray): String? {
        if (bytes.size < 4) return null
        val magic = String(bytes.copyOfRange(0, 4), Charsets.ISO_8859_1)
        return when {
            magic == "OTTO" -> "otf"
            magic == "true" || magic == "ttcf" -> "ttf"
            bytes[0] == 0.toByte() && bytes[1] == 1.toByte() &&
                bytes[2] == 0.toByte() && bytes[3] == 0.toByte() -> "ttf"
            else -> null
        }
    }

    // ------------------------------------------------- exportar/importar arquivo

    /** Bytes da avaliação pronta para salvar/compartilhar (.praveska). */
    fun exportAssessmentBytes(assessment: Assessment): ByteArray {
        val media = Transfer.referencedImageIds(assessment).mapNotNull { id ->
            val file = imageFile(id)
            if (file.exists()) id to file.readBytes() else null
        }.toMap()
        return Transfer.exportAssessment(
            assessment, media, exportFonts(assessment.style),
        )
    }

    fun exportTemplateBytes(template: ExamTemplate): ByteArray =
        Transfer.exportTemplate(template, exportFonts(template.style))

    private fun exportFonts(
        style: br.praveska.model.ExamStyle,
    ): Map<String, Pair<String, ByteArray>> {
        val fontId = Transfer.referencedFontId(style) ?: return emptyMap()
        val font = listFonts().firstOrNull { it.id == fontId } ?: return emptyMap()
        val file = fontFile(font.id, font.extension)
        if (!file.exists()) return emptyMap()
        return mapOf(font.id to (font.extension to file.readBytes()))
    }

    /**
     * Importa avaliação de arquivo: entra como cópia nova (ids novos de
     * avaliação, questões, imagens e fonte), sem sobrescrever nada.
     * Lança [Transfer.TransferException] com mensagem amigável.
     */
    fun importAssessmentBytes(bytes: ByteArray): Assessment {
        val bundle = Transfer.importAssessment(bytes)
        val imageIdMap = mutableMapOf<String, String>()
        bundle.media.forEach { (oldId, data) ->
            val newImageId = newId()
            imageFile(newImageId).writeBytes(data)
            imageIdMap[oldId] = newImageId
        }
        val imported = remapAssessment(bundle.assessment, imageIdMap)
            .let { remapStyleFont(it, bundle.fonts) }
        val now = System.currentTimeMillis()
        val copy = imported.copy(
            id = newId(),
            questions = imported.questions.map {
                it.copy(bankId = null)
            },
            createdAt = now,
            updatedAt = now,
        )
        save(copy)
        return copy
    }

    /** Importa modelo de arquivo como cópia nova editável. */
    fun importTemplateBytes(bytes: ByteArray): ExamTemplate {
        val bundle = Transfer.importTemplate(bytes)
        var template = bundle.template
        val fontId = Transfer.referencedFontId(template.style)
        if (fontId != null) {
            bundle.fonts[fontId]?.let { (_, data) ->
                storeFont(data, template.style.customFontName.ifBlank { "Fonte importada" })
                    ?.let { stored ->
                        template = template.copy(
                            style = template.style.copy(
                                fontFamily = "custom:${stored.id}",
                                customFontName = stored.name,
                            ),
                        )
                    }
            }
        }
        val now = System.currentTimeMillis()
        val copy = template.copy(
            id = newId(), builtin = false, createdAt = now, updatedAt = now,
        )
        saveTemplate(copy)
        return copy
    }

    private fun remapStyleFont(
        assessment: Assessment,
        fonts: Map<String, Pair<String, ByteArray>>,
    ): Assessment {
        val fontId = Transfer.referencedFontId(assessment.style) ?: return assessment
        val data = fonts[fontId]?.second ?: return assessment
        val stored = storeFont(
            data,
            assessment.style.customFontName.ifBlank { "Fonte importada" },
        ) ?: return assessment
        return assessment.copy(
            style = assessment.style.copy(
                fontFamily = "custom:${stored.id}",
                customFontName = stored.name,
            ),
        )
    }

    private fun remapAssessment(
        assessment: Assessment,
        imageIdMap: Map<String, String>,
    ): Assessment {
        fun remap(content: br.praveska.model.Content) = content.map { segment ->
            if (segment is br.praveska.model.Segment.Image) {
                segment.copy(imageId = imageIdMap[segment.imageId] ?: segment.imageId)
            } else {
                segment
            }
        }
        return assessment.copy(
            logoImageId = assessment.logoImageId?.let { imageIdMap[it] ?: it },
            instructions = remap(assessment.instructions),
            questions = assessment.questions.map { q ->
                q.copy(
                    id = newId(),
                    content = remap(q.content),
                    resolution = remap(q.resolution),
                    gradingCriteria = remap(q.gradingCriteria),
                    alternatives = q.alternatives.map {
                        it.copy(id = newId(), content = remap(it.content))
                    },
                    tfItems = q.tfItems.map {
                        it.copy(id = newId(), content = remap(it.content))
                    },
                )
            },
            essay = assessment.essay.copy(
                theme = remap(assessment.essay.theme),
                instructions = remap(assessment.essay.instructions),
                motivatingTexts = assessment.essay.motivatingTexts.map {
                    it.copy(id = newId(), content = remap(it.content))
                },
            ),
        )
    }

    // ---------------------------------------------------------------- imagens

    fun imageFile(imageId: String): File = File(imagesDir, "$imageId.jpg")

    fun imageUrl(imageId: String): String? {
        val f = imageFile(imageId)
        return if (f.exists()) "file://${f.absolutePath}" else null
    }

    /**
     * Importa imagem escolhida pelo usuário (seletor do sistema, sem
     * permissão): decodifica, reduz para no máximo 1600 px e salva JPEG.
     * Devolve o id da imagem ou null se não conseguir ler.
     */
    fun importImage(uri: Uri): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null
            val id = newId()
            FileOutputStream(imageFile(id)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            bitmap.recycle()
            id
        } catch (e: Exception) {
            null
        }
    }

    /** Gráfico de barras da avaliação de exemplo, desenhado pelo próprio app. */
    private fun createSampleImage() {
        val file = imageFile(SAMPLE_IMAGE_ID)
        if (file.exists()) return
        val w = 900
        val h = 560
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(60, 60, 60); strokeWidth = 3f
        }
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(26, 58, 92) }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 40, 40); textSize = 34f; textAlign = Paint.Align.CENTER
        }
        val notes = listOf(6 to 4, 7 to 8, 8 to 12, 9 to 7, 10 to 3)
        val left = 90f
        val bottom = h - 80f
        val top = 60f
        val maxV = 12f
        canvas.drawLine(left, top, left, bottom, axis)
        canvas.drawLine(left, bottom, w - 40f, bottom, axis)
        val slot = (w - 40f - left) / notes.size
        notes.forEachIndexed { i, (note, count) ->
            val barH = (bottom - top) * (count / maxV)
            val x = left + slot * i + slot * 0.22f
            canvas.drawRect(x, bottom - barH, x + slot * 0.56f, bottom, bar)
            canvas.drawText(count.toString(), x + slot * 0.28f, bottom - barH - 12f, label)
            canvas.drawText(note.toString(), x + slot * 0.28f, bottom + 46f, label)
        }
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bitmap.recycle()
    }

    // ------------------------------------------- configurações e backup (Fase 4)

    private fun metaValue(key: String): String? =
        helper.readableDatabase.query(
            "meta", arrayOf("value"), "key = ?", arrayOf(key), null, null, null,
        ).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun putMeta(key: String, value: String) {
        helper.writableDatabase.insertWithOnConflict(
            "meta", null,
            ContentValues().apply { put("key", key); put("value", value) },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    /**
     * Configurações do app, guardadas na tabela meta (sem migração nova).
     * Na primeira leitura depois de atualizar para a Fase 4, quem já usava
     * o app (flag de semeadura presente) não vê o primeiro uso guiado;
     * quem instala do zero vê. Chamar ANTES de [seedIfNeeded] para a
     * distinção funcionar.
     */
    fun loadSettings(): AppSettings {
        metaValue("app_settings")?.let { raw ->
            runCatching { AppSettings.fromJsonString(raw) }.getOrNull()?.let { return it }
        }
        val existingUser = metaValue("seeded") != null
        val fresh = AppSettings(onboardingSeen = existingUser)
        saveSettings(fresh)
        return fresh
    }

    fun saveSettings(settings: AppSettings) {
        putMeta("app_settings", settings.toJsonString())
    }

    /** Bytes do backup completo, prontos para salvar/compartilhar. */
    fun exportBackupBytes(settings: AppSettings, appVersion: String): ByteArray {
        val media = imagesDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("jpg", ignoreCase = true) }
            ?.associate { it.nameWithoutExtension to it.readBytes() }
            ?: emptyMap()
        val fonts = listFonts()
        return Backup.export(
            assessments = list(),
            templates = listTemplates(),
            bank = listBank(),
            classes = listClasses(),
            results = listResults(),
            fonts = fonts.map { BackupFont(it.id, it.name, it.extension) },
            settings = settings,
            media = media,
            fontBytes = fonts.associate { it.id to fontFile(it.id, it.extension).readBytes() },
            appVersion = appVersion,
        )
    }

    /** Valida o backup inteiro sem tocar nos dados (para o resumo). */
    fun parseBackup(bytes: ByteArray): BackupData = Backup.import(bytes)

    /**
     * Restaura um backup já validado e confirmado: substitui TODOS os
     * dados atuais (tabelas, imagens e fontes) pelos do arquivo, numa
     * transação só para o banco. Devolve as configurações restauradas,
     * já com o primeiro uso marcado como visto e o último backup na data
     * do arquivo, para o lembrete não disparar à toa.
     */
    fun restoreBackup(data: BackupData): AppSettings {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            listOf(
                "assessments", "templates", "bank_questions",
                "classes", "results", "imported_fonts",
            ).forEach { db.delete(it, null, null) }
            data.assessments.forEach { a ->
                db.insert(
                    "assessments", null,
                    ContentValues().apply {
                        put("id", a.id); put("title", a.title)
                        put("updated_at", a.updatedAt); put("json", a.toJsonString())
                    },
                )
            }
            data.templates.forEach { t ->
                db.insert(
                    "templates", null,
                    ContentValues().apply {
                        put("id", t.id); put("name", t.name)
                        put("updated_at", t.updatedAt); put("json", t.toJsonString())
                    },
                )
            }
            data.bank.forEach { b ->
                db.insert(
                    "bank_questions", null,
                    ContentValues().apply {
                        put("id", b.id); put("updated_at", b.updatedAt)
                        put("json", b.toJsonString())
                    },
                )
            }
            data.classes.forEach { c ->
                db.insert(
                    "classes", null,
                    ContentValues().apply {
                        put("id", c.id); put("name", c.name)
                        put("updated_at", c.updatedAt); put("json", c.toJsonString())
                    },
                )
            }
            data.results.forEach { r ->
                db.insert(
                    "results", null,
                    ContentValues().apply {
                        put("id", r.id); put("assessment_id", r.assessmentId)
                        put("updated_at", r.updatedAt); put("json", r.toJsonString())
                    },
                )
            }
            data.fonts.forEach { f ->
                db.insert(
                    "imported_fonts", null,
                    ContentValues().apply {
                        put("id", f.id); put("name", f.name); put("extension", f.extension)
                    },
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        // Arquivos: imagens e fontes passam a ser exatamente as do backup.
        imagesDir.listFiles()?.forEach { if (it.isFile) it.delete() }
        data.media.forEach { (id, bytes) -> imageFile(id).writeBytes(bytes) }
        fontsDir.listFiles()?.forEach { if (it.isFile) it.delete() }
        data.fonts.forEach { f ->
            data.fontBytes[f.id]?.let { fontFile(f.id, f.extension).writeBytes(it) }
        }
        // Não ressemear exemplos por cima do que foi restaurado.
        putMeta("seeded", "1")
        putMeta("seeded_class", "1")
        val restored = data.settings.copy(
            onboardingSeen = true,
            lastBackupAt = maxOf(data.settings.lastBackupAt, data.exportedAt),
            backupSnoozedUntil = 0L,
        )
        saveSettings(restored)
        return restored
    }
}

/** Turma de exemplo da primeira abertura, para demonstrar cartões pré-impressos. */
private fun sampleClass(): SchoolClass = SchoolClass(
    id = "turma-exemplo",
    name = "9º A (exemplo)",
    students = listOf(
        Student(id = "aluno-exemplo-1", name = "Ana Beatriz Souza", code = "1001"),
        Student(id = "aluno-exemplo-2", name = "Bruno Carvalho", code = "1002"),
        Student(id = "aluno-exemplo-3", name = "Carla Mendes", code = "1003"),
        Student(id = "aluno-exemplo-4", name = "Diego Ferreira", code = "1004"),
        Student(id = "aluno-exemplo-5", name = "Elisa Rocha", code = "1005"),
    ),
)
