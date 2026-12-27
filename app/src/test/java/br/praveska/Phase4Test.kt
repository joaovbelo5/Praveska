package br.praveska

import br.praveska.model.AppSettings
import br.praveska.model.Backup
import br.praveska.model.BackupFont
import br.praveska.model.BackupReminder
import br.praveska.model.BankQuestion
import br.praveska.model.CorrectionResult
import br.praveska.model.ExamTemplate
import br.praveska.model.HelpContent
import br.praveska.model.Json
import br.praveska.model.Question
import br.praveska.model.RowAnswer
import br.praveska.model.SchoolClass
import br.praveska.model.Student
import br.praveska.model.Transfer
import br.praveska.model.sampleAssessment
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Testes da Fase 4 (acabamento): backup, lembrete, ajuda, configurações. */
class Phase4Test {

    private fun fullState(): Triple<ByteArray, AppSettings, Long> {
        val exportedAt = 1_767_000_000_000L
        val settings = AppSettings(
            theme = "dark",
            backupReminder = "monthly",
            lastBackupAt = exportedAt - 1000,
            onboardingSeen = true,
            createdAt = exportedAt - 90 * BackupReminder.DAY_MS,
        )
        val assessment = sampleAssessment(now = exportedAt - 5000)
        val bytes = Backup.export(
            assessments = listOf(assessment),
            templates = listOf(ExamTemplate(id = "modelo-1", name = "Meu modelo")),
            bank = listOf(
                BankQuestion(
                    id = "banco-1",
                    question = Question.newMultipleChoice(),
                    tags = listOf("funções"),
                    grade = "9º ano",
                ),
            ),
            classes = listOf(
                SchoolClass(
                    id = "turma-1",
                    name = "9º A",
                    students = listOf(
                        Student(id = "aluno-1", name = "Ana", code = "1001"),
                        Student(id = "aluno-2", name = "Bruno", code = "1002"),
                    ),
                ),
            ),
            results = listOf(
                CorrectionResult(
                    id = "resultado-1",
                    assessmentId = assessment.id,
                    version = "B",
                    classId = "turma-1",
                    studentId = "aluno-1",
                    studentName = "Ana",
                    studentCode = "1001",
                    answers = listOf(
                        RowAnswer(questionId = "q1", selectedAltIds = listOf("a1")),
                    ),
                    manualGrades = mapOf("q-disc" to 2.5),
                    essayGrade = 8.0,
                ),
            ),
            fonts = listOf(BackupFont(id = "fonte-1", name = "Minha Fonte", extension = "ttf")),
            settings = settings,
            media = mapOf("exemplo-grafico" to byteArrayOf(1, 2, 3, 4)),
            fontBytes = mapOf("fonte-1" to byteArrayOf(0, 1, 0, 0, 9, 9)),
            appVersion = "0.5.0",
            exportedAt = exportedAt,
        )
        return Triple(bytes, settings, exportedAt)
    }

    @Test
    fun backupIdaEVoltaCompleta() {
        val (bytes, settings, exportedAt) = fullState()
        val restored = Backup.import(bytes)
        assertEquals(exportedAt, restored.exportedAt)
        assertEquals("0.5.0", restored.appVersion)
        assertEquals(1, restored.assessments.size)
        assertEquals("avaliacao-exemplo", restored.assessments[0].id)
        assertEquals(
            sampleAssessment(now = exportedAt - 5000).questions.size,
            restored.assessments[0].questions.size,
        )
        assertEquals(listOf("Meu modelo"), restored.templates.map { it.name })
        assertEquals(1, restored.bank.size)
        assertEquals(listOf("funções"), restored.bank[0].tags)
        assertEquals(1, restored.classes.size)
        assertEquals(2, restored.studentCount)
        assertEquals(1, restored.results.size)
        assertEquals(8.0, restored.results[0].essayGrade!!, 0.001)
        assertEquals(2.5, restored.results[0].manualGrades["q-disc"]!!, 0.001)
        assertEquals(settings.theme, restored.settings.theme)
        assertEquals(settings.backupReminder, restored.settings.backupReminder)
        assertTrue(restored.settings.onboardingSeen)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), restored.media["exemplo-grafico"])
        assertEquals(listOf("Minha Fonte"), restored.fonts.map { it.name })
        assertArrayEquals(byteArrayOf(0, 1, 0, 0, 9, 9), restored.fontBytes["fonte-1"])
        // Resumo para a confirmação menciona as quantidades.
        val summary = restored.summaryLines().joinToString(" ")
        assertTrue(summary.contains("1 avaliação"))
        assertTrue(summary.contains("2 alunos"))
        assertTrue(summary.contains("1 resultado"))
    }

    @Test
    fun backupVazioTambemRestaura() {
        val bytes = Backup.export(
            assessments = emptyList(), templates = emptyList(), bank = emptyList(),
            classes = emptyList(), results = emptyList(), fonts = emptyList(),
            settings = AppSettings(), media = emptyMap(), fontBytes = emptyMap(),
        )
        val restored = Backup.import(bytes)
        assertTrue(restored.assessments.isEmpty())
        assertTrue(restored.classes.isEmpty())
        assertTrue(restored.results.isEmpty())
    }

    @Test
    fun backupInvalidoEhRecusadoSemExcecaoEstranha() {
        // Não é ZIP.
        assertBackupFails("isto não é um backup".toByteArray(), "não é um backup")
        // ZIP sem manifesto.
        assertBackupFails(zipOf(mapOf("oi.txt" to "oi".toByteArray())), "não é um backup")
        // Arquivo de avaliação no lugar do backup: orienta a tela certa.
        val assessmentFile = Transfer.exportAssessment(sampleAssessment(), emptyMap())
        assertBackupFails(assessmentFile, "tela de Avaliações")
        // Manifesto de backup sem conteúdo.
        val noPayload = zipOf(
            mapOf(
                "manifest.json" to Json.stringify(
                    mapOf("format" to Backup.FORMAT, "formatVersion" to 1),
                ).toByteArray(),
            ),
        )
        assertBackupFails(noPayload, "incompleto")
        // Conteúdo danificado.
        val damaged = zipOf(
            mapOf(
                "manifest.json" to Json.stringify(
                    mapOf("format" to Backup.FORMAT, "formatVersion" to 1),
                ).toByteArray(),
                "backup.json" to "{quebrado".toByteArray(),
            ),
        )
        assertBackupFails(damaged, "danificado")
    }

    @Test
    fun backupDeVersaoFuturaEhRecusado() {
        val future = zipOf(
            mapOf(
                "manifest.json" to Json.stringify(
                    mapOf(
                        "format" to Backup.FORMAT,
                        "formatVersion" to Backup.FORMAT_VERSION + 1,
                    ),
                ).toByteArray(),
                "backup.json" to "{}".toByteArray(),
            ),
        )
        assertBackupFails(future, "versão mais nova")
    }

    private fun assertBackupFails(bytes: ByteArray, messagePart: String) {
        try {
            Backup.import(bytes)
            fail("Deveria ter recusado o arquivo")
        } catch (e: Backup.BackupException) {
            assertTrue(
                "Mensagem '${e.message}' deveria conter '$messagePart'",
                e.message!!.contains(messagePart),
            )
        }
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

    @Test
    fun lembreteRespeitaPrazoAdiarEDesligado() {
        val day = BackupReminder.DAY_MS
        val start = 1_767_000_000_000L
        val weekly = AppSettings(
            backupReminder = "weekly", lastBackupAt = start, createdAt = start,
        )
        assertFalse(BackupReminder.isDue(weekly, start + 6 * day))
        assertTrue(BackupReminder.isDue(weekly, start + 7 * day))
        // Adiar empurra o aviso por 3 dias, mesmo vencido.
        val snoozed = BackupReminder.snooze(weekly, start + 7 * day)
        assertFalse(BackupReminder.isDue(snoozed, start + 9 * day))
        assertTrue(BackupReminder.isDue(snoozed, start + 10 * day))
        // Backup feito zera o relógio e o adiamento.
        val done = BackupReminder.markBackedUp(snoozed, start + 10 * day)
        assertEquals(0L, done.backupSnoozedUntil)
        assertFalse(BackupReminder.isDue(done, start + 16 * day))
        assertTrue(BackupReminder.isDue(done, start + 17 * day))
        // Mensal e desligado.
        val monthly = weekly.copy(backupReminder = "monthly")
        assertFalse(BackupReminder.isDue(monthly, start + 29 * day))
        assertTrue(BackupReminder.isDue(monthly, start + 30 * day))
        assertFalse(
            BackupReminder.isDue(weekly.copy(backupReminder = "off"), start + 365 * day),
        )
        // Nunca fez backup: conta desde que o app começou no aparelho.
        val never = AppSettings(
            backupReminder = "weekly", lastBackupAt = 0L, createdAt = start,
        )
        assertFalse(BackupReminder.isDue(never, start + 3 * day))
        assertTrue(BackupReminder.isDue(never, start + 8 * day))
    }

    @Test
    fun configuracoesLeemComPadroesECamposFuturos() {
        // JSON sem nenhum campo (app antigo) lê com padrões.
        val defaults = AppSettings.fromJsonString("{}")
        assertEquals("system", defaults.theme)
        assertEquals("weekly", defaults.backupReminder)
        assertFalse(defaults.onboardingSeen)
        // Valor inválido cai no padrão, campo futuro é preservado.
        val weird = AppSettings.fromJsonString(
            """{"theme":"roxo","backupReminder":"anual","campoFuturo":42}""",
        )
        assertEquals("system", weird.theme)
        assertEquals("weekly", weird.backupReminder)
        assertTrue(weird.toJsonString().contains("campoFuturo"))
        // Ida e volta.
        val original = AppSettings(theme = "light", onboardingSeen = true, lastBackupAt = 123L)
        val restored = AppSettings.fromJsonString(original.toJsonString())
        assertEquals("light", restored.theme)
        assertTrue(restored.onboardingSeen)
        assertEquals(123L, restored.lastBackupAt)
    }

    @Test
    fun ajudaTemTopicosEssenciaisEBuscaFunciona() {
        val ids = HelpContent.topics.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        listOf(
            "ciclo", "questoes", "equacoes", "versoes", "modelos", "variaveis",
            "banco", "cartao", "scanner", "notas", "turmas", "relatorios",
            "backup", "compartilhar",
        ).forEach { id ->
            val topic = HelpContent.byId(id)
            assertTrue("Falta o tópico $id", topic != null)
            assertTrue(topic!!.body.length > 80)
        }
        // Instruções críticas de impressão e preenchimento estão na ajuda.
        assertTrue(HelpContent.byId("cartao")!!.body.contains("100%"))
        assertTrue(HelpContent.byId("cartao")!!.body.contains("ajustar à página"))
        assertTrue(HelpContent.byId("backup")!!.body.contains(".praveska-backup"))
        // Busca acha por palavra do corpo e devolve tudo sem consulta.
        assertTrue(HelpContent.search("").size == HelpContent.topics.size)
        assertTrue(HelpContent.search("scanner").any { it.id == "scanner" })
        assertTrue(HelpContent.search("xyzzy-inexistente").isEmpty())
    }
}
