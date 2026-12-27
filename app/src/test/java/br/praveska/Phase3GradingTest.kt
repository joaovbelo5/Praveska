package br.praveska

import br.praveska.model.Alternative
import br.praveska.model.Assessment
import br.praveska.model.CorrectionResult
import br.praveska.model.EssayModule
import br.praveska.model.Grading
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.Reports
import br.praveska.model.RowAnswer
import br.praveska.model.SchoolClass
import br.praveska.model.Student
import br.praveska.model.TfItem
import br.praveska.model.contentOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class Phase3GradingTest {

    // Avaliação de referência: MC simples (2) + MC várias corretas (3) +
    // V/F de 3 itens (3) + discursiva (2) + redação (10) = 20.
    private val q1 = Question(
        id = "q1",
        type = QuestionType.MULTIPLE_CHOICE,
        content = contentOf("Quanto é 2+2?"),
        value = 2.0,
        alternatives = listOf(
            Alternative(id = "q1a", content = contentOf("3")),
            Alternative(id = "q1b", content = contentOf("4"), correct = true),
            Alternative(id = "q1c", content = contentOf("5")),
            Alternative(id = "q1d", content = contentOf("6")),
        ),
    )
    private val q2 = Question(
        id = "q2",
        type = QuestionType.MULTIPLE_CHOICE,
        content = contentOf("Quais são pares?"),
        value = 3.0,
        alternatives = listOf(
            Alternative(id = "q2a", content = contentOf("2"), correct = true),
            Alternative(id = "q2b", content = contentOf("3")),
            Alternative(id = "q2c", content = contentOf("4"), correct = true),
            Alternative(id = "q2d", content = contentOf("5")),
        ),
    )
    private val q3 = Question(
        id = "q3",
        type = QuestionType.TRUE_FALSE,
        content = contentOf("Julgue os itens"),
        value = 3.0,
        tfItems = listOf(
            TfItem(id = "q3i1", content = contentOf("item um"), answer = true),
            TfItem(id = "q3i2", content = contentOf("item dois"), answer = false),
            TfItem(id = "q3i3", content = contentOf("item três"), answer = true),
        ),
        tfTrueLabel = "C",
        tfFalseLabel = "E",
    )
    private val q4 = Question(
        id = "q4",
        type = QuestionType.DISCURSIVE,
        content = contentOf("Explique"),
        value = 2.0,
    )
    private val assessment = Assessment(
        id = "prova1",
        title = "Prova de teste",
        questions = listOf(q1, q2, q3, q4),
        essay = EssayModule(enabled = true, value = 10.0),
    )

    private fun mc(questionId: String, vararg altIds: String, status: String = "OK") =
        RowAnswer(
            questionId = questionId,
            selectedAltIds = altIds.toList(),
            status = status,
        )

    private fun tf(itemId: String, value: Int) =
        RowAnswer(questionId = "q3", itemId = itemId, selectedValue = value)

    private fun result(
        id: String = "r1",
        name: String = "Maria Silva",
        code: String = "001",
        studentId: String? = null,
        answers: List<RowAnswer> = emptyList(),
        manualGrades: Map<String, Double> = emptyMap(),
        essayGrade: Double? = null,
        finalOverride: Double? = null,
    ) = CorrectionResult(
        id = id,
        assessmentId = assessment.id,
        studentId = studentId,
        studentName = name,
        studentCode = code,
        answers = answers,
        manualGrades = manualGrades,
        essayGrade = essayGrade,
        finalOverride = finalOverride,
    )

    // ------------------------------------------------------------ notas

    @Test
    fun mcUmaCorretaAcertoErroBrancoDupla() {
        assertEquals(2.0, Grading.questionScore(q1, listOf(mc("q1", "q1b"))), 1e-9)
        assertEquals(0.0, Grading.questionScore(q1, listOf(mc("q1", "q1a"))), 1e-9)
        assertEquals(0.0, Grading.questionScore(q1, listOf(mc("q1", status = "BLANK"))), 1e-9)
        assertEquals(0.0, Grading.questionScore(q1, emptyList()), 1e-9)
        // Dupla zera mesmo contendo a correta.
        assertEquals(
            0.0,
            Grading.questionScore(q1, listOf(mc("q1", "q1b", "q1c", status = "DOUBLE"))),
            1e-9,
        )
    }

    @Test
    fun mcVariasCorretasProporcional() {
        // Todas as corretas: cheio.
        assertEquals(3.0, Grading.questionScore(q2, listOf(mc("q2", "q2a", "q2c"))), 1e-9)
        // Uma de duas corretas, sem erro: metade.
        assertEquals(1.5, Grading.questionScore(q2, listOf(mc("q2", "q2a"))), 1e-9)
        // Uma certa e uma errada se anulam.
        assertEquals(0.0, Grading.questionScore(q2, listOf(mc("q2", "q2a", "q2b"))), 1e-9)
        // Duas certas e uma errada: (2-1)/2 do valor.
        assertEquals(
            1.5,
            Grading.questionScore(q2, listOf(mc("q2", "q2a", "q2c", "q2b"))),
            1e-9,
        )
        // Só erradas nunca fica negativo.
        assertEquals(0.0, Grading.questionScore(q2, listOf(mc("q2", "q2b", "q2d"))), 1e-9)
    }

    @Test
    fun vfFracionadoPorItem() {
        // Gabarito C, E, C: dois certos de três valem 2/3 de 3 = 2.
        val answers = listOf(tf("q3i1", 0), tf("q3i2", 1), tf("q3i3", 1))
        assertEquals(2.0, Grading.questionScore(q3, answers), 1e-9)
        // Tudo certo: cheio. Branco não ganha a fração.
        assertEquals(
            3.0,
            Grading.questionScore(q3, listOf(tf("q3i1", 0), tf("q3i2", 1), tf("q3i3", 0))),
            1e-9,
        )
        assertEquals(1.0, Grading.questionScore(q3, listOf(tf("q3i1", 0))), 1e-9)
        assertEquals(0.0, Grading.questionScore(q3, listOf(tf("q3i1", -1))), 1e-9)
    }

    @Test
    fun manualRedacaoOverrideEClamp() {
        val full = result(
            answers = listOf(
                mc("q1", "q1b"), mc("q2", "q2a", "q2c"),
                tf("q3i1", 0), tf("q3i2", 1), tf("q3i3", 0),
            ),
            manualGrades = mapOf("q4" to 1.5),
            essayGrade = 8.0,
        )
        assertEquals(20.0, Grading.maxScore(assessment), 1e-9)
        assertEquals(8.0, Grading.objectiveScore(assessment, full), 1e-9)
        assertEquals(9.5, Grading.manualScore(assessment, full), 1e-9)
        assertEquals(17.5, Grading.finalScore(assessment, full), 1e-9)

        // Não lançado vale 0; acima do valor e negativo sofrem clamp.
        assertEquals(0.0, Grading.manualScore(assessment, result()), 1e-9)
        val clamped = result(manualGrades = mapOf("q4" to 99.0), essayGrade = -5.0)
        assertEquals(2.0, Grading.manualScore(assessment, clamped), 1e-9)

        // Nota final editada substitui a soma, com clamp >= 0.
        assertEquals(
            12.0,
            Grading.finalScore(assessment, full.copy(finalOverride = 12.0)),
            1e-9,
        )
        assertEquals(
            0.0,
            Grading.finalScore(assessment, full.copy(finalOverride = -3.0)),
            1e-9,
        )
    }

    @Test
    fun completoPorPartesEFormatoPtBr() {
        assertTrue(Grading.isComplete(result()))
        assertTrue(
            Grading.isComplete(
                result().copy(scannedParts = listOf(2, 1), totalParts = 2),
            ),
        )
        assertFalse(
            Grading.isComplete(result().copy(scannedParts = listOf(1), totalParts = 2)),
        )
        assertEquals("7,5", Grading.fmt(7.5))
        assertEquals("10", Grading.fmt(10.0))
        assertEquals("0", Grading.fmt(0.0))
        assertEquals("7,25", Grading.fmt(7.25))
        assertEquals("0,33", Grading.fmt(1.0 / 3.0))
    }

    // ------------------------------------------------- duplicidade/adotar

    @Test
    fun duplicidadePorIdCodigoENome() {
        val existing = listOf(
            result(id = "r1", name = "Maria Silva", code = "001", studentId = "alu1"),
            result(id = "r2", name = "João Souza", code = "002"),
        )
        // Por studentId, mesmo com nome/código diferentes.
        assertEquals(
            "r1",
            Grading.findDuplicate(
                existing,
                result(id = "novo", name = "Outra", code = "999", studentId = "alu1"),
            )?.id,
        )
        // Por código.
        assertEquals(
            "r2",
            Grading.findDuplicate(
                existing,
                result(id = "novo", name = "Outra Pessoa", code = "002"),
            )?.id,
        )
        // Por nome normalizado (acento, caixa e espaços não importam).
        assertEquals(
            "r2",
            Grading.findDuplicate(
                existing,
                result(id = "novo", name = "  joao   SOUZA ", code = ""),
            )?.id,
        )
        // O próprio registro não é duplicado de si mesmo; aluno novo, não.
        assertNull(Grading.findDuplicate(existing, existing[0]))
        assertNull(
            Grading.findDuplicate(
                existing,
                result(id = "novo", name = "Ana Lima", code = "003"),
            ),
        )
        // Outra avaliação não conta.
        assertNull(
            Grading.findDuplicate(
                existing,
                result(id = "novo", name = "Maria Silva", code = "001")
                    .copy(assessmentId = "outra-prova"),
            ),
        )
    }

    @Test
    fun adoptLooseLigaPorCodigoENome() {
        val turma = SchoolClass(
            id = "turma1",
            name = "3º A",
            students = listOf(
                Student(id = "alu1", name = "Maria Silva", code = "001"),
                Student(id = "alu2", name = "João Souza", code = "002"),
            ),
        )
        val loose = listOf(
            result(id = "r1", name = "", code = "002"), // casa por código
            result(id = "r2", name = "maria silva", code = ""), // casa por nome
            result(id = "r3", name = "Sem Turma", code = "777"), // não casa
            result(id = "r4", name = "Já Ligado", code = "001", studentId = "outro"),
        )
        val adopted = Grading.adoptLoose(loose, turma)
        assertEquals("alu2", adopted[0].studentId)
        assertEquals("turma1", adopted[0].classId)
        assertEquals("João Souza", adopted[0].studentName) // nome preenchido
        assertEquals("alu1", adopted[1].studentId)
        assertEquals("001", adopted[1].studentCode) // código preenchido
        assertNull(adopted[2].studentId)
        // Quem já tinha aluno não é tocado.
        assertEquals("outro", adopted[3].studentId)
        assertNull(adopted[3].classId)
    }

    // ------------------------------------------------------- importar alunos

    @Test
    fun parseStudentsListaSimples() {
        val students = Reports.parseStudents(
            """
            Maria Silva

            João Souza
            Maria Silva
            """.trimIndent(),
        )
        // Linha vazia fora, duplicado exato fora, código vazio (não sequencial).
        assertEquals(listOf("Maria Silva", "João Souza"), students.map { it.name })
        assertTrue(students.all { it.code.isEmpty() })
    }

    @Test
    fun parseStudentsCsvComCabecalho() {
        val students = Reports.parseStudents(
            "Matrícula;Nome do aluno\n001;Maria Silva\n002;Souza, João\n",
        )
        assertEquals(2, students.size)
        assertEquals("001", students[0].code)
        assertEquals("Maria Silva", students[0].name)
        // Nome com vírgula funciona no CSV com ";".
        assertEquals("002", students[1].code)
        assertEquals("Souza, João", students[1].name)

        // Cabeçalho invertido e com vírgula como separador.
        val inverted = Reports.parseStudents("nome,codigo\nAna Lima,003\n")
        assertEquals(listOf("Ana Lima" to "003"), inverted.map { it.name to it.code })
    }

    @Test
    fun parseStudentsCodigoNomeENomeCodigo() {
        val codeFirst = Reports.parseStudents("001;Maria Silva\n002;João Souza")
        assertEquals(
            listOf("Maria Silva" to "001", "João Souza" to "002"),
            codeFirst.map { it.name to it.code },
        )
        val nameFirst = Reports.parseStudents("Maria Silva;001\nJoão Souza\t002")
        assertEquals(
            listOf("Maria Silva" to "001", "João Souza" to "002"),
            nameFirst.map { it.name to it.code },
        )
        // CSV com vírgula e código, e nome "Sobrenome, Nome" sem código.
        val comma = Reports.parseStudents("003,Ana Lima")
        assertEquals(listOf("Ana Lima" to "003"), comma.map { it.name to it.code })
        val surname = Reports.parseStudents("Lima, Ana")
        assertEquals(listOf("Lima, Ana" to ""), surname.map { it.name to it.code })
    }

    // ------------------------------------------------------------ CSV/XLSX

    private fun sampleResults() = listOf(
        result(
            id = "r1", name = "Maria Silva", code = "001",
            answers = listOf(
                mc("q1", "q1b"), mc("q2", "q2a", "q2c"),
                tf("q3i1", 0), tf("q3i2", 1), tf("q3i3", 0),
            ),
            manualGrades = mapOf("q4" to 1.5),
            essayGrade = 8.0,
        ),
        result(
            id = "r2", name = "João; \"Souza\"", code = "002",
            answers = listOf(mc("q1", "q1a"), mc("q2", "q2a"), tf("q3i1", 1)),
        ),
    )

    @Test
    fun csvComBomCabecalhoENotasFormatadas() {
        val csv = Reports.csv(assessment, sampleResults())
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.removePrefix("\uFEFF").trim().lines()
        assertEquals(
            "Código;Nome;Versão;Nota objetiva;Nota manual;Nota final;" +
                "Valor máximo;%;Q1;Q2;Q3",
            lines[0].trim(),
        )
        // Maria: objetiva 8, manual 9,5, final 17,5 de 20 = 87,5%.
        assertEquals(
            "001;Maria Silva;A;8;9,5;17,5;20;87,5;B;AC;CEC",
            lines[1].trim(),
        )
        // Nome com ";" e aspas escapado; respostas em letras originais e
        // V/F como sequência de rótulos com "-" no branco.
        assertTrue(lines[2].contains("\"João; \"\"Souza\"\"\""))
        assertTrue(lines[2].trim().endsWith(";A;A;E--"))
    }

    @Test
    fun xlsxZipValidoComAbasEAluno() {
        val bytes = Reports.xlsx(assessment, sampleResults())
        val parts = HashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                parts[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                entry = zip.nextEntry
            }
        }
        assertEquals(
            setOf(
                "[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels",
                "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml",
            ),
            parts.keys,
        )
        assertTrue(parts.getValue("xl/workbook.xml").contains("Resultados"))
        assertTrue(parts.getValue("xl/workbook.xml").contains("Questões"))
        val sheet1 = parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet1.contains("Maria Silva"))
        assertTrue(sheet1.contains("Nota final"))
        // Nota como número (ponto decimal no XML), não texto.
        assertTrue(sheet1.contains("<v>17.5</v>"))
        // Nome com aspas escapado no XML.
        assertTrue(sheet1.contains("João; &quot;Souza&quot;"))
        val sheet2 = parts.getValue("xl/worksheets/sheet2.xml")
        assertTrue(sheet2.contains("% de acerto médio"))
        assertTrue(sheet2.contains("Distratores"))
        assertTrue(sheet2.contains("Q1"))
    }

    // ------------------------------------------------------------ relatório

    @Test
    fun relatorioMediaMedianaDistribuicaoEQuestoes() {
        // Quatro alunos: finais 20, 10, 0 e 5 (override para fechar a conta,
        // respostas para as estatísticas por questão).
        val results = listOf(
            result(
                id = "r1", name = "Um", code = "1",
                answers = listOf(mc("q1", "q1b")),
                finalOverride = 20.0,
            ),
            result(
                id = "r2", name = "Dois", code = "2",
                answers = listOf(mc("q1", "q1b")),
                finalOverride = 10.0,
            ),
            result(
                id = "r3", name = "Três", code = "3",
                answers = listOf(mc("q1", "q1a")),
                finalOverride = 0.0,
            ),
            result(
                id = "r4", name = "Quatro", code = "4",
                answers = listOf(mc("q1", "q1a")),
                finalOverride = 5.0,
            ),
        )
        val report = Reports.build(assessment, results)
        assertEquals(4, report.count)
        assertEquals(8.75, report.mean, 1e-9)
        assertEquals(7.5, report.median, 1e-9) // (5 + 10) / 2
        assertEquals(0.0, report.min, 1e-9)
        assertEquals(20.0, report.max, 1e-9)
        // 0% e 25%... 5/20 = 25% cai na segunda faixa; 10/20 = 50% na
        // terceira; 20/20 = 100% na quarta.
        assertEquals(
            listOf("0–25%" to 1, "25–50%" to 1, "50–75%" to 1, "75–100%" to 1),
            report.distribution,
        )

        // Só questões objetivas, número na ordem original (discursiva fora).
        assertEquals(listOf(1, 2, 3), report.questionStats.map { it.number })
        val q1Stat = report.questionStats[0]
        assertEquals(4, q1Stat.attempts)
        assertEquals(2, q1Stat.fullCorrect)
        assertEquals(0.5, q1Stat.avgFraction, 1e-9)
        // Distratores pelo texto da alternativa, incluindo zeros.
        assertEquals(
            listOf("3" to 2, "4" to 2, "5" to 0, "6" to 0),
            q1Stat.distractors,
        )
        // V/F: distratores são os rótulos.
        val q3Stat = report.questionStats[2]
        assertEquals(listOf("C" to 0, "E" to 0), q3Stat.distractors)

        // Sem correções: relatório zerado, sem quebrar.
        val empty = Reports.build(assessment, emptyList())
        assertEquals(0, empty.count)
        assertEquals(0.0, empty.mean, 1e-9)
        assertEquals(0.0, empty.median, 1e-9)
        assertTrue(empty.distribution.all { it.second == 0 })
    }

    // ------------------------------------------------------------ JSON

    @Test
    fun jsonIdaEVoltaDoCorrectionResult() {
        val original = result(
            studentId = "alu1",
            answers = listOf(
                mc("q1", "q1b", "q1c", status = "DOUBLE"),
                tf("q3i1", 0),
                RowAnswer(questionId = "q3", itemId = "q3i2", selectedValue = -1, status = "BLANK"),
            ),
            manualGrades = mapOf("q4" to 1.5),
            essayGrade = 8.0,
            finalOverride = 12.5,
        ).copy(
            version = "B",
            classId = "turma1",
            scannedParts = listOf(1, 2),
            totalParts = 2,
            createdAt = 111L,
            updatedAt = 222L,
            extra = mapOf("origem" to "scanner", "conferido" to true),
        )
        val restored = CorrectionResult.fromJsonString(original.toJsonString())
        assertEquals(original, restored)

        // Campo desconhecido sobrevive; campos ausentes ganham padrão.
        val future = CorrectionResult.fromJsonString(
            """{"id":"x9","assessmentId":"prova1","campoFuturo":{"a":1}}""",
        )
        assertEquals("x9", future.id)
        assertEquals("A", future.version)
        assertEquals(listOf(1), future.scannedParts)
        assertTrue(future.toJsonString().contains("campoFuturo"))
        assertNotNull(future.extra["campoFuturo"])

        // essayGrade 0 lançado não vira "não lançada".
        val zero = CorrectionResult.fromJsonString("""{"essayGrade":0}""")
        assertEquals(0.0, zero.essayGrade!!, 1e-9)
        assertNull(CorrectionResult.fromJsonString("""{}""").essayGrade)
    }
}
