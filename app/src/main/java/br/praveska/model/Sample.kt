package br.praveska.model

import br.praveska.eq.EqNode

/** Id da imagem de exemplo (gráfico gerado pelo app na primeira abertura). */
const val SAMPLE_IMAGE_ID = "exemplo-grafico"

private fun t(text: String) = Segment.Text(text)

private fun mc(
    prompt: String,
    options: List<String>,
    correct: Int,
    subject: String,
    value: Double,
) = Question(
    type = QuestionType.MULTIPLE_CHOICE,
    content = listOf(t(prompt)),
    value = value,
    subject = subject,
    alternatives = options.mapIndexed { i, text ->
        Alternative(content = listOf(t(text)), correct = i == correct)
    },
)
private fun eq(latex: String, display: Boolean = false, visual: EqNode? = null) =
    Segment.Equation(latex, display, visual?.toJsonString())

/**
 * Avaliação de exemplo, pronta e editável na primeira abertura:
 * demonstra os 4 tipos, equação (LaTeX e visual), imagem com legenda,
 * texto formatado e a proposta de redação completa.
 */
fun sampleAssessment(now: Long = System.currentTimeMillis()): Assessment {
    val bhaskaraVisual = EqNode.Row(
        listOf(
            EqNode.Text("x ="),
            EqNode.Frac(
                EqNode.Text("-b \\pm \\sqrt{b^2 - 4ac}"),
                EqNode.Text("2a"),
            ),
        ),
    )
    return Assessment(
        // Id fixo: as versões embaralhadas do exemplo são as mesmas no app
        // e nos PDFs de exemplo gerados fora do aparelho.
        id = "avaliacao-exemplo",
        title = "Avaliação de exemplo — edite à vontade",
        school = "Escola Exemplo",
        teacher = "Prof. Exemplo",
        subject = "Matemática e Ciências",
        className = "9º A",
        grade = "9º ano",
        term = "1º bimestre",
        date = "",
        duration = "50 minutos",
        instructions = listOf(
            t(
                "Leia atentamente cada questão antes de responder.\n" +
                    "- Use caneta azul ou preta.\n" +
                    "- Não é permitido o uso de calculadora.\n" +
                    "- Confira a **versão da prova** indicada na capa.",
            ),
        ),
        questions = listOf(
            Question(
                type = QuestionType.MULTIPLE_CHOICE,
                content = listOf(
                    t("As raízes da equação "),
                    eq("x^2 - 5x + 6 = 0"),
                    t(" podem ser obtidas pela fórmula de Bhaskara:"),
                    eq(bhaskaraVisual.toLatex(), display = true, visual = bhaskaraVisual),
                    t("Quais são as raízes dessa equação?"),
                ),
                value = 2.0,
                subject = "Matemática",
                topic = "Equação do 2º grau",
                skill = "EF09MA09",
                difficulty = "média",
                resolution = listOf(
                    t("Δ = 25 − 24 = 1, logo x = (5 ± 1)/2, ou seja, **x = 2 ou x = 3**."),
                ),
                alternatives = listOf(
                    Alternative(content = listOf(eq("x = 1 \\text{ ou } x = 6"))),
                    Alternative(content = listOf(eq("x = 2 \\text{ ou } x = 3")), correct = true),
                    Alternative(content = listOf(eq("x = -2 \\text{ ou } x = -3"))),
                    Alternative(content = listOf(eq("x = 5 \\text{ ou } x = 6"))),
                    Alternative(content = listOf(t("Não possui raízes reais."))),
                ),
            ),
            Question(
                type = QuestionType.MULTIPLE_CHOICE,
                content = listOf(
                    t("O gráfico mostra as notas de uma turma em uma avaliação. "),
                    t("Observando o gráfico, qual foi a nota mais frequente?"),
                    Segment.Image(
                        imageId = SAMPLE_IMAGE_ID,
                        size = "medium",
                        align = "center",
                        caption = "Quantidade de alunos por nota",
                        source = "Dados fictícios para demonstração",
                    ),
                ),
                value = 1.5,
                subject = "Matemática",
                topic = "Estatística",
                difficulty = "fácil",
                resolution = listOf(t("A barra mais alta é a da nota **8**, com 12 alunos.")),
                alternatives = listOf(
                    Alternative(content = listOf(t("Nota 6"))),
                    Alternative(content = listOf(t("Nota 7"))),
                    Alternative(content = listOf(t("Nota 8")), correct = true),
                    Alternative(content = listOf(t("Nota 9"))),
                    Alternative(content = listOf(t("Nota 10"))),
                ),
            ),
            Question(
                type = QuestionType.TRUE_FALSE,
                content = listOf(
                    t("Julgue os itens a seguir como **C** (certo) ou **E** (errado), " +
                        "considerando a função "),
                    eq("f(x) = 2x + 1"),
                    t("."),
                ),
                value = 2.0,
                subject = "Matemática",
                topic = "Função afim",
                resolution = listOf(t("f(0) = 1; a função é crescente; f(3) = 7; a raiz é x = −1/2.")),
                tfItems = listOf(
                    TfItem(content = listOf(eq("f(0) = 1")), answer = true),
                    TfItem(content = listOf(t("A função é decrescente.")), answer = false),
                    TfItem(content = listOf(eq("f(3) = 7")), answer = true),
                    TfItem(content = listOf(t("A raiz da função é x = 2.")), answer = false),
                ),
            ),
            Question(
                type = QuestionType.MULTIPLE_CHOICE,
                content = listOf(
                    t("Na reação de combustão completa do metano, representada por "),
                    eq("\\mathrm{CH_4 + 2O_2 \\rightarrow CO_2 + 2H_2O}"),
                    t(", os produtos formados são:"),
                ),
                value = 1.5,
                subject = "Química",
                topic = "Reações químicas",
                resolution = listOf(t("Combustão completa de hidrocarboneto gera **CO₂ e H₂O**.")),
                alternatives = listOf(
                    Alternative(content = listOf(t("Monóxido de carbono e hidrogênio."))),
                    Alternative(content = listOf(t("Dióxido de carbono e água.")), correct = true),
                    Alternative(content = listOf(t("Carbono e oxigênio."))),
                    Alternative(content = listOf(t("Metano e água."))),
                ),
            ),
            // Questões objetivas extras: a folha de gabarito de exemplo
            // (Fase 3) fica com tamanho realista para imprimir e escanear.
            mc("Quanto é 15% de 200?", listOf("15", "20", "30", "35", "45"), 2, "Matemática", 1.0),
            mc("Qual é o próximo número da sequência 2, 6, 12, 20, 30, …?",
                listOf("36", "40", "42", "44", "48"), 2, "Matemática", 1.0),
            mc("A água é formada por quais elementos?",
                listOf("Hidrogênio e oxigênio", "Hidrogênio e carbono",
                    "Oxigênio e nitrogênio", "Carbono e oxigênio"), 0, "Ciências", 1.0),
            mc("Qual órgão do corpo humano produz a insulina?",
                listOf("Fígado", "Pâncreas", "Rim", "Baço", "Pulmão"), 1, "Ciências", 1.0),
            mc("Em que ano o Brasil se tornou independente de Portugal?",
                listOf("1500", "1789", "1822", "1889", "1930"), 2, "História", 1.0),
            mc("Qual é a capital do estado do Pará?",
                listOf("Manaus", "Belém", "São Luís", "Macapá"), 1, "Geografia", 1.0),
            mc("Assinale a frase com concordância verbal correta.",
                listOf("Fazem dois anos que estudo aqui.",
                    "Haviam muitos alunos na sala.",
                    "Existem vagas para o curso.",
                    "Fazem-se necessário mais tempo."), 2, "Português", 1.0),
            mc("Um carro percorre 180 km em 3 horas. Qual é a velocidade média?",
                listOf("40 km/h", "50 km/h", "60 km/h", "70 km/h", "90 km/h"), 2,
                "Matemática", 1.0),
            Question(
                type = QuestionType.TRUE_FALSE,
                content = listOf(t("Julgue os itens sobre o Sistema Solar.")),
                value = 2.0,
                subject = "Ciências",
                resolution = listOf(t("O Sol é uma estrela; a Lua é o satélite natural da Terra; Vênus é o planeta mais quente; Júpiter é o maior planeta.")),
                tfItems = listOf(
                    TfItem(content = listOf(t("O Sol é uma estrela.")), answer = true),
                    TfItem(content = listOf(t("A Lua é um planeta.")), answer = false),
                    TfItem(content = listOf(t("Vênus é o planeta mais quente do Sistema Solar.")), answer = true),
                    TfItem(content = listOf(t("Marte é o maior planeta do Sistema Solar.")), answer = false),
                ),
            ),
            Question(
                type = QuestionType.DISCURSIVE,
                content = listOf(
                    t("Explique, com suas palavras, por que a soma dos ângulos internos " +
                        "de qualquer triângulo é sempre "),
                    eq("180^\\circ"),
                    t(". Se quiser, faça um desenho para apoiar sua explicação."),
                ),
                value = 3.0,
                subject = "Matemática",
                topic = "Geometria",
                discursiveLines = 10,
                gradingCriteria = listOf(
                    t("Resposta esperada: traçar uma reta paralela a um dos lados pelo " +
                        "vértice oposto e usar ângulos alternos internos. " +
                        "Critérios: ideia central (1,5), justificativa (1,0), clareza (0,5)."),
                ),
            ),
        ),
        essay = EssayModule(
            enabled = true,
            theme = listOf(t("O uso do celular na sala de aula: aliado ou distração?")),
            motivatingTexts = listOf(
                MotivatingText(
                    content = listOf(
                        t("> O celular pode ser uma ferramenta de pesquisa, registro e " +
                            "criação. O problema não é o aparelho, mas o uso sem propósito " +
                            "durante a aula."),
                    ),
                    source = "Texto fictício para demonstração",
                ),
                MotivatingText(
                    content = listOf(
                        t("Pesquisas recentes mostram que turmas que combinam regras claras " +
                            "para o uso do celular relatam menos conflitos e mais atenção " +
                            "nas atividades."),
                    ),
                    source = "Dados fictícios para demonstração",
                ),
            ),
            instructions = listOf(
                t("Escreva um texto dissertativo-argumentativo sobre o tema, com " +
                    "introdução, desenvolvimento e conclusão. Use a folha de rascunho " +
                    "e depois passe a limpo na folha definitiva."),
            ),
            draftLines = 20,
            finalLines = 30,
            value = 10.0,
        ),
        createdAt = now,
        updatedAt = now,
    )
}
