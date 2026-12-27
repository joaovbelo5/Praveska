package br.praveska

import br.praveska.model.Alternative
import br.praveska.model.Assessment
import br.praveska.model.AssessmentFilter
import br.praveska.model.AssessmentStatus
import br.praveska.model.BankQuestion
import br.praveska.model.CorrectionResult
import br.praveska.model.EssayModule
import br.praveska.model.Question
import br.praveska.model.QuestionType
import br.praveska.model.SchoolClass
import br.praveska.model.Student
import br.praveska.model.assessmentClasses
import br.praveska.model.assessmentStatus
import br.praveska.model.assessmentStatusesPresent
import br.praveska.model.assessmentSubjects
import br.praveska.model.bankCopiesForAssessment
import br.praveska.model.bankSelectionInOrder
import br.praveska.model.bottomNavIndexForSection
import br.praveska.model.classAveragePercent
import br.praveska.model.contentOf
import br.praveska.model.filterAssessments
import br.praveska.model.heroAssessment
import br.praveska.model.parseAssessmentDate
import br.praveska.model.plainText
import br.praveska.model.previewStudentImport
import br.praveska.model.studentResultsFor
import br.praveska.model.toggleBankSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R1 (navegação e listas do redesign): lógica pura das listas — status
 * derivado e parse de data, avaliação-herói, busca/filtros/facetas,
 * seleção múltipla do banco, prévia de importação de alunos, média da
 * turma, histórico do aluno e índice da barra inferior. Todas as datas
 * são relativas a um [now] fixo: 15/03/2027 às 12:00 UTC.
 */
class PhaseR1Test {

    private val now = 1_805_112_000_000L // 15/03/2027 12:00 UTC

    private fun question(
        id: String,
        text: String = "Enunciado $id",
        value: Double = 1.0,
    ) = Question(id = id, content = contentOf(text), value = value)

    private fun assessment(
        id: String,
        title: String = "Avaliação $id",
        school: String = "",
        teacher: String = "",
        subject: String = "",
        className: String = "",
        date: String = "",
        status: String = "rascunho",
        questions: List<Question> = emptyList(),
        essayEnabled: Boolean = false,
        updatedAt: Long = 0L,
    ) = Assessment(
        id = id,
        title = title,
        school = school,
        teacher = teacher,
        subject = subject,
        className = className,
        date = date,
        status = status,
        questions = questions,
        essay = EssayModule(enabled = essayEnabled),
        updatedAt = updatedAt,
    )

    private fun result(
        id: String,
        assessmentId: String = "a1",
        classId: String? = null,
        studentId: String? = null,
        studentName: String = "",
        studentCode: String = "",
        finalOverride: Double? = null,
        manualGrades: Map<String, Double> = emptyMap(),
        updatedAt: Long = 0L,
    ) = CorrectionResult(
        id = id,
        assessmentId = assessmentId,
        classId = classId,
        studentId = studentId,
        studentName = studentName,
        studentCode = studentCode,
        finalOverride = finalOverride,
        manualGrades = manualGrades,
        updatedAt = updatedAt,
    )

    // ------------------------------------------------------------ datas

    @Test
    fun parseAceitaOsFormatosCombinados() {
        val esperado = 1_805_068_800_000L // 15/03/2027 00:00 UTC
        assertEquals(esperado, parseAssessmentDate("15/03/2027"))
        assertEquals(esperado, parseAssessmentDate("15/03/27"))
        assertEquals(esperado, parseAssessmentDate("15-03-2027"))
        assertEquals(esperado, parseAssessmentDate("2027-03-15"))
        assertEquals(esperado, parseAssessmentDate("  15/03/2027  "))
        // Dia e mês com um dígito também parseiam.
        assertEquals(parseAssessmentDate("05/03/2027"), parseAssessmentDate("5/3/2027"))
        // Ano de dois dígitos é 2000–2099.
        assertEquals(parseAssessmentDate("15/03/2099"), parseAssessmentDate("15/03/99"))
    }

    @Test
    fun parseValidaDiaEMesDeVerdade() {
        assertEquals(1_709_164_800_000L, parseAssessmentDate("29/02/2024")) // bissexto
        assertEquals(951_782_400_000L, parseAssessmentDate("29/02/2000")) // divisível por 400
        val invalidas = listOf(
            "31/02/2027", "29/02/2027", "29/02/1900", "31/04/2027",
            "00/03/2027", "15/00/2027", "15/13/2027", "2027-02-31",
            "", "   ", "15 de março de 2027", "março/2027", "15/03",
            "15-03-27", "2027/03/15", "15.03.2027", "15/03/2027 (segunda)",
        )
        for (texto in invalidas) {
            assertNull("deveria ser inválida: '$texto'", parseAssessmentDate(texto))
        }
    }

    // ----------------------------------------------------------- status

    @Test
    fun rotulosDoStatus() {
        assertEquals(
            listOf("Rascunho", "Pronta", "Aplicada", "Corrigida"),
            AssessmentStatus.entries.map { it.label },
        )
    }

    @Test
    fun corrigidaVenceTudoQuandoHaResultado() {
        val prova = assessment(
            "a1", date = "20/03/2027", status = "pronta",
            questions = listOf(question("q1")),
        )
        assertEquals(
            AssessmentStatus.CORRIGIDA,
            assessmentStatus(prova, listOf(result("r1", assessmentId = "a1")), now),
        )
        // Resultado de outra avaliação não conta.
        assertEquals(
            AssessmentStatus.PRONTA,
            assessmentStatus(prova, listOf(result("r2", assessmentId = "outra")), now),
        )
    }

    @Test
    fun statusGravadoEhRespeitado() {
        // Pronta mesmo sem questões; aplicada mesmo com data futura;
        // corrigida mesmo sem resultado salvo.
        assertEquals(
            AssessmentStatus.PRONTA,
            assessmentStatus(assessment("a1", status = "pronta"), emptyList(), now),
        )
        assertEquals(
            AssessmentStatus.APLICADA,
            assessmentStatus(
                assessment(
                    "a2", status = "aplicada", date = "20/03/2027",
                    questions = listOf(question("q1")),
                ),
                emptyList(), now,
            ),
        )
        assertEquals(
            AssessmentStatus.CORRIGIDA,
            assessmentStatus(assessment("a3", status = "corrigida"), emptyList(), now),
        )
        // Caixa e espaços ao redor não importam.
        assertEquals(
            AssessmentStatus.PRONTA,
            assessmentStatus(assessment("a4", status = "  PrOnTa "), emptyList(), now),
        )
    }

    @Test
    fun aplicadaPorDataPassadaComQuestoes() {
        val ontem = assessment(
            "a1", date = "14/03/2027", questions = listOf(question("q1")),
        )
        assertEquals(
            AssessmentStatus.APLICADA,
            assessmentStatus(ontem, emptyList(), now),
        )
        // Hoje ainda não é aplicada; data futura também não.
        val hoje = assessment(
            "a2", date = "15/03/2027", questions = listOf(question("q1")),
        )
        assertEquals(AssessmentStatus.PRONTA, assessmentStatus(hoje, emptyList(), now))
        val futura = assessment(
            "a3", date = "20/03/2027", questions = listOf(question("q1")),
        )
        assertEquals(AssessmentStatus.PRONTA, assessmentStatus(futura, emptyList(), now))
        // Data passada sem questões não vira aplicada: só redação é pronta,
        // vazia continua rascunho.
        val soRedacao = assessment("a4", date = "10/03/2027", essayEnabled = true)
        assertEquals(
            AssessmentStatus.PRONTA,
            assessmentStatus(soRedacao, emptyList(), now),
        )
        val vazia = assessment("a5", date = "10/03/2027")
        assertEquals(
            AssessmentStatus.RASCUNHO,
            assessmentStatus(vazia, emptyList(), now),
        )
        // Data livre que não parseia não dispara a regra.
        val livre = assessment(
            "a6", date = "semana passada", questions = listOf(question("q1")),
        )
        assertEquals(AssessmentStatus.PRONTA, assessmentStatus(livre, emptyList(), now))
    }

    @Test
    fun prontaComQuestoesOuRedacaoERascunhoVazio() {
        assertEquals(
            AssessmentStatus.PRONTA,
            assessmentStatus(
                assessment("a1", questions = listOf(question("q1"))),
                emptyList(), now,
            ),
        )
        assertEquals(
            AssessmentStatus.PRONTA,
            assessmentStatus(assessment("a2", essayEnabled = true), emptyList(), now),
        )
        assertEquals(
            AssessmentStatus.RASCUNHO,
            assessmentStatus(assessment("a3"), emptyList(), now),
        )
        // "rascunho" gravado e status desconhecido não travam a derivação.
        assertEquals(
            AssessmentStatus.PRONTA,
            assessmentStatus(
                assessment(
                    "a4", status = "rascunho",
                    questions = listOf(question("q1")),
                ),
                emptyList(), now,
            ),
        )
        assertEquals(
            AssessmentStatus.PRONTA,
            assessmentStatus(
                assessment(
                    "a5", status = "arquivada",
                    questions = listOf(question("q1")),
                ),
                emptyList(), now,
            ),
        )
    }

    // ------------------------------------------------------------ herói

    @Test
    fun heroiEhAProximaAAsAplicar() {
        val passada = assessment(
            "passada", date = "10/03/2027",
            questions = listOf(question("q1")), updatedAt = 999L,
        )
        val distante = assessment(
            "distante", date = "25/03/2027",
            questions = listOf(question("q1")), updatedAt = 900L,
        )
        val proxima = assessment(
            "proxima", date = "20/03/2027",
            questions = listOf(question("q1")), updatedAt = 100L,
        )
        val hoje = assessment(
            "hoje", date = "15/03/2027",
            questions = listOf(question("q1")), updatedAt = 50L,
        )
        // Hoje conta como próxima (data >= hoje) e vence as futuras.
        assertEquals(
            "hoje",
            heroAssessment(listOf(passada, distante, proxima, hoje), emptyList(), now)?.id,
        )
        assertEquals(
            "proxima",
            heroAssessment(listOf(passada, distante, proxima), emptyList(), now)?.id,
        )
    }

    @Test
    fun heroiIgnoraCorrigidas() {
        val corrigida = assessment(
            "corrigida", date = "16/03/2027",
            questions = listOf(question("q1")), updatedAt = 900L,
        )
        val gravadaCorrigida = assessment(
            "gravada", date = "17/03/2027", status = "corrigida",
            questions = listOf(question("q1")), updatedAt = 800L,
        )
        val proxima = assessment(
            "proxima", date = "20/03/2027",
            questions = listOf(question("q1")), updatedAt = 100L,
        )
        val resultados = listOf(result("r1", assessmentId = "corrigida"))
        assertEquals(
            "proxima",
            heroAssessment(
                listOf(corrigida, gravadaCorrigida, proxima), resultados, now,
            )?.id,
        )
    }

    @Test
    fun heroiDesempataPelaEdicaoMaisRecente() {
        val antiga = assessment(
            "antiga", date = "20/03/2027",
            questions = listOf(question("q1")), updatedAt = 10L,
        )
        val recente = assessment(
            "recente", date = "20/03/2027",
            questions = listOf(question("q1")), updatedAt = 20L,
        )
        assertEquals(
            "recente",
            heroAssessment(listOf(antiga, recente), emptyList(), now)?.id,
        )
        // Empate total: a primeira da lista.
        val gemea = recente.copy(id = "gemea")
        assertEquals(
            "recente",
            heroAssessment(listOf(recente, gemea), emptyList(), now)?.id,
        )
    }

    @Test
    fun heroiSemProximaCaiParaMaisRecente() {
        val passada = assessment(
            "passada", date = "10/03/2027",
            questions = listOf(question("q1")), updatedAt = 100L,
        )
        val semData = assessment("sem-data", updatedAt = 300L)
        val livre = assessment("livre", date = "quando der", updatedAt = 200L)
        assertEquals(
            "sem-data",
            heroAssessment(listOf(passada, semData, livre), emptyList(), now)?.id,
        )
        // Todas corrigidas: o fallback continua sendo a mais recente.
        val futuraCorrigida = assessment(
            "futura", date = "20/03/2027",
            questions = listOf(question("q1")), updatedAt = 50L,
        )
        assertEquals(
            "passada",
            heroAssessment(
                listOf(futuraCorrigida, passada),
                listOf(result("r1", assessmentId = "futura")), now,
            )?.id,
        )
        // Empate de edição no fallback: a primeira da lista.
        val gemea = semData.copy(id = "gemea")
        assertEquals(
            "sem-data",
            heroAssessment(listOf(semData, gemea), emptyList(), now)?.id,
        )
        assertNull(heroAssessment(emptyList(), emptyList(), now))
    }

    // -------------------------------------------------- filtros e facetas

    private val listaDeProvas = listOf(
        assessment(
            "a1", title = "Prova de História", school = "Escola Central",
            teacher = "Ana", subject = "História", className = "9º A",
            date = "10/03/2027",
            questions = listOf(question("q1", "Explique a Revolução Francesa")),
        ),
        assessment(
            "a2", title = "Simulado de Matemática", teacher = "Bruno",
            subject = "Matemática", className = "9º B", date = "20/03/2027",
            questions = listOf(question("q2", "Calcule a área do triângulo")),
        ),
        assessment("a3", title = "Rascunho novo"),
        assessment(
            "a4", title = "Prova final", teacher = "Ana",
            subject = "história", className = " 9º a ", status = "pronta",
            questions = listOf(question("q4", "Discuta o Brasil República")),
        ),
    )

    private fun idsFiltrados(
        filter: AssessmentFilter,
        results: List<CorrectionResult> = emptyList(),
    ): List<String> =
        filterAssessments(listaDeProvas, results, filter, now).map { it.id }

    @Test
    fun buscaPorTermosEmTodosOsCampos() {
        // Todos os termos precisam aparecer, sem diferenciar caixa.
        assertEquals(listOf("a1", "a4"), idsFiltrados(AssessmentFilter(search = "prova história")))
        assertEquals(listOf("a1"), idsFiltrados(AssessmentFilter(search = "ANA revolução")))
        assertEquals(listOf("a1"), idsFiltrados(AssessmentFilter(search = "central")))
        assertEquals(listOf("a2"), idsFiltrados(AssessmentFilter(search = "triângulo 9º")))
        // Termo em avaliações diferentes não combina.
        assertEquals(emptyList<String>(), idsFiltrados(AssessmentFilter(search = "prova triângulo")))
        // Busca vazia ou só espaços não filtra; ordem de entrada preservada.
        assertEquals(
            listOf("a1", "a2", "a3", "a4"),
            idsFiltrados(AssessmentFilter(search = "   ")),
        )
        assertEquals(listOf("a1", "a2", "a3", "a4"), idsFiltrados(AssessmentFilter()))
    }

    @Test
    fun filtroPorDisciplinaETurmaEhIgualdade() {
        assertEquals(
            listOf("a1", "a4"),
            idsFiltrados(AssessmentFilter(subject = " HISTÓRIA ")),
        )
        assertEquals(listOf("a2"), idsFiltrados(AssessmentFilter(subject = "Matemática")))
        // Igualdade, não trecho: "Hist" não casa com "História".
        assertEquals(emptyList<String>(), idsFiltrados(AssessmentFilter(subject = "Hist")))
        assertEquals(
            listOf("a1", "a4"),
            idsFiltrados(AssessmentFilter(className = "9º A")),
        )
        assertEquals(listOf("a2"), idsFiltrados(AssessmentFilter(className = "9º b")))
    }

    @Test
    fun filtroPorStatusDerivadoECombinado() {
        assertEquals(
            listOf("a1"),
            idsFiltrados(AssessmentFilter(status = AssessmentStatus.APLICADA)),
        )
        assertEquals(
            listOf("a2", "a4"),
            idsFiltrados(AssessmentFilter(status = AssessmentStatus.PRONTA)),
        )
        assertEquals(
            listOf("a3"),
            idsFiltrados(AssessmentFilter(status = AssessmentStatus.RASCUNHO)),
        )
        assertEquals(
            listOf("a2"),
            idsFiltrados(
                AssessmentFilter(status = AssessmentStatus.CORRIGIDA),
                listOf(result("r1", assessmentId = "a2")),
            ),
        )
        // Busca + disciplina + status juntos.
        assertEquals(
            listOf("a4"),
            idsFiltrados(
                AssessmentFilter(
                    search = "prova", subject = "História",
                    status = AssessmentStatus.PRONTA,
                ),
            ),
        )
    }

    @Test
    fun facetasDistintasOrdenadasSemCaixa() {
        // "História" e "história" são a mesma faceta (vale a primeira grafia).
        assertEquals(listOf("História", "Matemática"), assessmentSubjects(listaDeProvas))
        assertEquals(listOf("9º A", "9º B"), assessmentClasses(listaDeProvas))
        assertEquals(emptyList<String>(), assessmentSubjects(emptyList()))
        assertEquals(emptyList<String>(), assessmentClasses(listOf(assessment("x"))))
    }

    @Test
    fun statusPresentesNaOrdemDoEnum() {
        assertEquals(
            listOf(
                AssessmentStatus.RASCUNHO,
                AssessmentStatus.PRONTA,
                AssessmentStatus.APLICADA,
            ),
            assessmentStatusesPresent(listaDeProvas, emptyList(), now),
        )
        assertEquals(
            listOf(
                AssessmentStatus.RASCUNHO,
                AssessmentStatus.PRONTA,
                AssessmentStatus.APLICADA,
                AssessmentStatus.CORRIGIDA,
            ),
            assessmentStatusesPresent(
                listaDeProvas,
                listOf(result("r1", assessmentId = "a2")), now,
            ),
        )
        assertEquals(
            emptyList<AssessmentStatus>(),
            assessmentStatusesPresent(emptyList(), emptyList(), now),
        )
    }

    // ------------------------------------------------------------- banco

    private fun bankQuestion(id: String, text: String) = BankQuestion(
        id = id,
        question = Question(
            id = "questao-$id",
            content = contentOf(text),
            alternatives = listOf(
                Alternative(id = "alt-$id-1", content = contentOf("sim"), correct = true),
                Alternative(id = "alt-$id-2", content = contentOf("não")),
            ),
        ),
    )

    private val banco = listOf(
        bankQuestion("b1", "Primeira do banco"),
        bankQuestion("b2", "Segunda do banco"),
        bankQuestion("b3", "Terceira do banco"),
    )

    @Test
    fun selecaoDoBancoAlternaSemMutarOriginal() {
        val vazia = emptySet<String>()
        val comB1 = toggleBankSelection(vazia, "b1")
        assertEquals(setOf("b1"), comB1)
        assertEquals(emptySet<String>(), vazia)
        val comB1EB3 = toggleBankSelection(comB1, "b3")
        assertEquals(setOf("b1", "b3"), comB1EB3)
        assertEquals(setOf("b3"), toggleBankSelection(comB1EB3, "b1"))
        assertEquals(setOf("b1", "b3"), comB1EB3)
    }

    @Test
    fun selecaoDoBancoSegueOrdemDoBanco() {
        // Selecionadas fora de ordem (e com id que não existe mais):
        // sai na ordem do banco, ignorando o desconhecido.
        val selecionadas = bankSelectionInOrder(banco, setOf("b3", "sumiu", "b1"))
        assertEquals(listOf("b1", "b3"), selecionadas.map { it.id })
        assertEquals(
            emptyList<BankQuestion>(),
            bankSelectionInOrder(banco, emptySet()),
        )
    }

    @Test
    fun copiasDoBancoTemIdsNovosEBankId() {
        val copias = bankCopiesForAssessment(banco, setOf("b3", "b1"))
        assertEquals(2, copias.size)
        assertEquals(listOf("b1", "b3"), copias.map { it.bankId })
        assertEquals(
            listOf("Primeira do banco", "Terceira do banco"),
            copias.map { it.content.plainText() },
        )
        val idsOriginais = banco.flatMap { bank ->
            listOf(bank.question.id) + bank.question.alternatives.map { it.id }
        }.toSet()
        for (copia in copias) {
            assertTrue(copia.id !in idsOriginais)
            assertTrue(copia.alternatives.none { it.id in idsOriginais })
        }
        assertEquals(2, copias.map { it.id }.toSet().size)
        assertEquals(
            emptyList<Question>(),
            bankCopiesForAssessment(banco, emptySet()),
        )
    }

    // ------------------------------------------------- importação de alunos

    @Test
    fun previaDeImportacaoSeparaNovosEDuplicados() {
        val existentes = listOf(
            Student(id = "alu1", name = "Maria Silva", code = "001"),
            Student(id = "alu2", name = "João Souza", code = "002"),
        )
        val ana = Student(id = "n1", name = "Ana Lima", code = "003")
        val pedro = Student(id = "n2", name = "Pedro Alves", code = " 001 ")
        val mariaDeNovo = Student(id = "n3", name = "MARIA  silva", code = "999")
        val joaoSemAcento = Student(id = "n4", name = "Joao Souza", code = "")
        val anaDeNovo = Student(id = "n5", name = "Ana Lima", code = "004")
        val carlos = Student(id = "n6", name = "Carlos Reis", code = "003")
        val beatriz = Student(id = "n7", name = "Beatriz Melo", code = "")
        val diego = Student(id = "n8", name = "Diego Prado", code = "")

        val previa = previewStudentImport(
            existentes,
            listOf(ana, pedro, mariaDeNovo, joaoSemAcento, anaDeNovo, carlos, beatriz, diego),
        )
        // Novos na ordem de entrada; código vazio não duplica ninguém.
        assertEquals(listOf(ana, beatriz, diego), previa.newStudents)
        // Duplicados: por código, por nome (caixa/espaços/acento) e dentro
        // da própria lista (nome e código já aceitos nesta importação).
        assertEquals(
            listOf(pedro, mariaDeNovo, joaoSemAcento, anaDeNovo, carlos),
            previa.duplicates,
        )
    }

    @Test
    fun previaSemExistentesEDuplicadoRejeitadoNaoBloqueia() {
        val um = Student(id = "n1", name = "Ana Lima", code = "003")
        val dois = Student(id = "n2", name = "ana lima", code = "004")
        val previa = previewStudentImport(emptyList(), listOf(um, dois))
        assertEquals(listOf(um), previa.newStudents)
        assertEquals(listOf(dois), previa.duplicates)

        // Quem foi rejeitado não entra no conjunto conhecido: o nome dele
        // não torna o próximo duplicado (só existente ou já aceito conta).
        val existentes = listOf(Student(id = "alu1", name = "Maria Silva", code = "001"))
        val rejeitado = Student(id = "n3", name = "Nome Novo", code = "001")
        val mesmoNome = Student(id = "n4", name = "Nome Novo", code = "777")
        val previa2 = previewStudentImport(existentes, listOf(rejeitado, mesmoNome))
        assertEquals(listOf(mesmoNome), previa2.newStudents)
        assertEquals(listOf(rejeitado), previa2.duplicates)
    }

    // ------------------------------------------------------------- turmas

    @Test
    fun mediaDaTurmaEmPercentual() {
        val turma = SchoolClass(id = "t1", name = "9º A")
        val provaA = assessment(
            "a1",
            questions = listOf(question("q1", value = 6.0), question("q2", value = 4.0)),
        ) // máximo 10
        val provaB = assessment("a2", essayEnabled = true).let {
            it.copy(essay = EssayModule(enabled = true, value = 4.0))
        } // máximo 4
        val zerada = assessment("a3", questions = listOf(question("q3", value = 0.0)))
        val resultados = listOf(
            result("r1", assessmentId = "a1", classId = "t1", finalOverride = 8.0),
            result("r2", assessmentId = "a1", classId = "t1", finalOverride = 6.0),
            result("r3", assessmentId = "a2", classId = "t1", finalOverride = 2.0),
            // Ignorados: avaliação removida, avaliação zerada, outra turma,
            // correção avulsa sem turma.
            result("r4", assessmentId = "removida", classId = "t1", finalOverride = 10.0),
            result("r5", assessmentId = "a3", classId = "t1", finalOverride = 0.0),
            result("r6", assessmentId = "a1", classId = "t2", finalOverride = 10.0),
            result("r7", assessmentId = "a1", classId = null, finalOverride = 10.0),
        )
        // (80 + 60 + 50) / 3
        assertEquals(
            190.0 / 3.0,
            classAveragePercent(turma, listOf(provaA, provaB, zerada), resultados)!!,
            1e-9,
        )
    }

    @Test
    fun mediaDaTurmaSemCorrecoesValidasEhNula() {
        val turma = SchoolClass(id = "t1", name = "9º A")
        val prova = assessment("a1", questions = listOf(question("q1", value = 10.0)))
        assertNull(classAveragePercent(turma, listOf(prova), emptyList()))
        assertNull(
            classAveragePercent(
                turma, listOf(prova),
                listOf(
                    result(
                        "r1", assessmentId = "removida",
                        classId = "t1", finalOverride = 10.0,
                    ),
                ),
            ),
        )
        // Nota calculada (sem override) também entra: discursiva 7,5 de 10.
        val discursiva = assessment(
            "a2",
            questions = listOf(
                Question(
                    id = "qd", type = QuestionType.DISCURSIVE,
                    content = contentOf("Explique"), value = 10.0,
                ),
            ),
        )
        assertEquals(
            75.0,
            classAveragePercent(
                turma, listOf(discursiva),
                listOf(
                    result(
                        "r2", assessmentId = "a2", classId = "t1",
                        manualGrades = mapOf("qd" to 7.5),
                    ),
                ),
            )!!,
            1e-9,
        )
    }

    @Test
    fun historicoDoAlunoPorIdEPorCodigoAvulso() {
        val aluno = Student(id = "alu1", name = "Maria Silva", code = "001")
        val porId = result(
            "r1", classId = "t1", studentId = "alu1", updatedAt = 100L,
        )
        val porIdOutraTurma = result(
            "r2", classId = "outra", studentId = "alu1", updatedAt = 300L,
        )
        val avulso = result(
            "r3", classId = null, studentCode = " 001 ", updatedAt = 200L,
        )
        val codigoNaTurma = result(
            "r4", classId = "t1", studentCode = "001", updatedAt = 400L,
        )
        val codigoOutraTurma = result(
            "r5", classId = "t2", studentCode = "001", updatedAt = 500L,
        )
        val outroAluno = result(
            "r6", classId = "t1", studentId = "alu2",
            studentCode = "002", updatedAt = 600L,
        )
        val historico = studentResultsFor(
            aluno, "t1",
            listOf(porId, codigoOutraTurma, avulso, outroAluno, codigoNaTurma, porIdOutraTurma),
        )
        // Do mais recente para o mais antigo; código de outra turma e
        // outro aluno ficam fora.
        assertEquals(
            listOf("r4", "r2", "r3", "r1"),
            historico.map { it.id },
        )
    }

    @Test
    fun historicoSemCodigoSoCasaPorId() {
        val aluno = Student(id = "alu1", name = "Maria Silva", code = "")
        val semCodigo = result(
            "r1", classId = "t1", studentCode = "", updatedAt = 200L,
        )
        val porId = result(
            "r2", classId = null, studentId = "alu1", updatedAt = 100L,
        )
        val empate = result(
            "r3", classId = "t1", studentId = "alu1", updatedAt = 100L,
        )
        // Código vazio não casa com código vazio; empate de updatedAt
        // mantém a ordem de entrada.
        assertEquals(
            listOf("r2", "r3"),
            studentResultsFor(aluno, "t1", listOf(semCodigo, porId, empate)).map { it.id },
        )
        assertEquals(
            emptyList<CorrectionResult>(),
            studentResultsFor(aluno, "t1", emptyList()),
        )
    }

    // ----------------------------------------------------------- navegação

    @Test
    fun indiceDaBarraInferiorPorSecao() {
        // Avaliações, Banco, Correção, Turmas são elas mesmas.
        assertEquals(listOf(0, 1, 2, 3), (0..3).map { bottomNavIndexForSection(it) })
        // Modelos, Ajustes, Ajuda e Sobre moram no "Mais".
        assertEquals(listOf(4, 4, 4, 4), (4..7).map { bottomNavIndexForSection(it) })
        // Fora do intervalo coage para a ponta mais próxima.
        assertEquals(0, bottomNavIndexForSection(-1))
        assertEquals(4, bottomNavIndexForSection(8))
        assertEquals(4, bottomNavIndexForSection(99))
    }
}
