package br.praveska.model

/**
 * Ajuda embutida (Fase 4): conteúdo em pt-BR, puro e testável, exibido na
 * tela de Ajuda (pesquisável) e nos botões de ajuda contextuais das telas
 * complexas. Cada tópico tem id estável para o botão certo abrir o trecho
 * certo.
 */
data class HelpTopic(
    val id: String,
    val title: String,
    val body: String,
)

object HelpContent {

    val topics: List<HelpTopic> = listOf(
        HelpTopic(
            id = "ciclo",
            title = "Como o Praveska funciona",
            body = "O ciclo é: criar a avaliação, gerar o PDF, imprimir, aplicar a " +
                "prova, corrigir os cartões-resposta com a câmera do celular e ver " +
                "notas e relatórios. Tudo fica salvo só neste aparelho: sem conta, " +
                "sem servidor e sem internet. Para trocar de celular ou guardar uma " +
                "cópia de segurança, use o backup por arquivo em Mais › Ajustes. " +
                "A barra de baixo leva a Avaliações, Banco, Correção e Turmas; " +
                "Modelos, Ajustes, esta Ajuda e o Sobre ficam no botão Mais. Para " +
                "compartilhar uma avaliação ou um modelo com outro professor, " +
                "exporte o arquivo (.praveska ou .praveska-modelo) e envie como " +
                "você quiser; a outra pessoa importa no Praveska dela.",
        ),
        HelpTopic(
            id = "questoes",
            title = "Tipos de questão",
            body = "São quatro tipos. Múltipla escolha: de 2 a 8 alternativas, com uma " +
                "ou mais corretas. Verdadeiro ou falso: itens julgados um a um, com " +
                "rótulos editáveis (C/E, V/F ou os que você escrever). Discursiva: " +
                "espaço pautado configurável e critério de correção, com a nota " +
                "lançada à mão depois. Redação: proposta completa, com tema, textos " +
                "motivadores com fonte, instruções, folha de rascunho e folha " +
                "definitiva. Cada questão tem valor (peso), disciplina, conteúdo, " +
                "habilidade, dificuldade, fonte e resolução para a versão do " +
                "professor. O texto aceita negrito, itálico, sublinhado, listas, " +
                "citações, imagens e equações: ao tocar num texto, a barra de " +
                "formatação aparece sobre o teclado. As questões são cartões: " +
                "toque para expandir e editar no lugar, segure a alça de pontos " +
                "e arraste para reordenar (ou use as setas subir/descer), e " +
                "excluir tem desfazer. Tudo salva automaticamente, com o " +
                "indicador Salvo no topo do editor.",
        ),
        HelpTopic(
            id = "equacoes",
            title = "Equações: os dois editores",
            body = "Dá para escrever equação de dois jeitos, editando a mesma equação. " +
                "No modo LaTeX, você digita o código (por exemplo \\frac{a}{b}) com " +
                "ajuda de uma paleta de símbolos e estruturas. No modo visual, você " +
                "monta tocando nas estruturas (fração, raiz, potência, índice, " +
                "somatório, integral, limite, matriz, sistema) e preenchendo os " +
                "espaços, sem escrever código. Os dois mostram a pré-visualização ao " +
                "vivo, grande no topo do editor de equação, e convertem um no " +
                "outro sem perder o que você montou. A equação pode ir no meio do texto " +
                "ou em bloco separado, no enunciado, nas alternativas e na resolução.",
        ),
        HelpTopic(
            id = "versoes",
            title = "Versões embaralhadas A, B, C e D",
            body = "Cada avaliação gera as versões A, B, C e D (e a Original) com as " +
                "questões objetivas, as alternativas e os itens de verdadeiro ou " +
                "falso embaralhados de forma determinística: a mesma versão sempre " +
                "sai igual. Cada versão tem gabarito próprio, a capa e o " +
                "cartão-resposta mostram a versão, e o scanner reconhece a versão " +
                "de cada cartão automaticamente pelo QR code. A numeração do cartão " +
                "segue a ordem impressa daquela versão, não a ordem do editor — por " +
                "isso uma questão de certo ou errado pode ser a número 1 na Versão A " +
                "mesmo sendo a terceira no editor.",
        ),
        HelpTopic(
            id = "modelos",
            title = "Modelos e personalização",
            body = "Quase tudo no visual da prova é parâmetro: página, margens, colunas, " +
                "fontes (inclusive importar uma fonte TTF/OTF sua), tamanhos por " +
                "elemento, capa com elementos ligáveis e reordenáveis, estilo do " +
                "número da questão, alternativas em círculo, caixa ou sem moldura, " +
                "cores, marca d'água e pautas. Avaliação nova nasce no modelo " +
                "Expressiva, o novo padrão, com capa de faixa de acento e selo de " +
                "versão, letra em círculo e margem do corretor. Os outros modelos " +
                "prontos são Expressiva econômica (preto e branco puro, para " +
                "fotocópia), ENEM clássica (cara de caderno oficial), Escolar " +
                "acolhedora (fonte maior e mais respiro, para anos iniciais), " +
                "ENEM, Escolar, Concurso C/E, Fonte ampliada e Alto contraste — " +
                "todos só pontos de partida editáveis. Os modelos antigos ENEM e " +
                "Escolar continuam exatamente iguais, no tema impresso Clássico, " +
                "que é o visual anterior; prova e modelo que você já tinha " +
                "renderizam igual, sem mudança nenhuma. Na aba Aparência, o tema " +
                "impresso (Clássico, Expressiva, Expressiva econômica, ENEM " +
                "clássica ou Escolar acolhedora) pode ser trocado em qualquer " +
                "avaliação ou modelo: os temas novos redesenham a capa, o caderno " +
                "e o entorno do cartão-resposta, sem mexer na geometria de " +
                "leitura do cartão e sem tirar nenhum outro ajuste. A margem do " +
                "corretor, no grupo Pautas do avançado, reserva uma faixa lateral " +
                "ao lado das pautas da discursiva e da redação para anotações e " +
                "nota de quem corrige; em zero ela fica desligada. Aplicar um " +
                "modelo copia os parâmetros para a avaliação: editar um lado não " +
                "altera o outro. Dá para salvar os ajustes de uma avaliação como " +
                "modelo novo e exportar/importar modelos por arquivo. Na aba " +
                "Aparência, a prévia da página reage aos ajustes na hora, sem " +
                "sair da aba, e o avançado fica em grupos recolhíveis por " +
                "elemento (capa, questões, alternativas, pautas…).",
        ),
        HelpTopic(
            id = "variaveis",
            title = "Variáveis de cabeçalho e rodapé",
            body = "No cabeçalho e no rodapé você pode usar variáveis entre chaves, que " +
                "o app troca pelos dados da avaliação: {escola}, {disciplina}, " +
                "{turma}, {serie}, {periodo}, {professor}, {titulo}, {versao}, " +
                "{data}, {duracao}, {pagina} e {total_paginas}. Campos " +
                "personalizados criados na aba Dados entram como {campo:Nome}, por " +
                "exemplo {campo:Coordenador}. Atenção: imprimindo pelo diálogo do " +
                "sistema, {pagina} e {total_paginas} saem vazios, porque a " +
                "impressão do Android não conta as páginas; no PDF salvo pelo app a " +
                "numeração sai folha a folha.",
        ),
        HelpTopic(
            id = "banco",
            title = "Banco de questões",
            body = "Questões que você reaproveita ficam no banco, com tags, série e " +
                "busca por texto, disciplina, habilidade, dificuldade e tipo. " +
                "Dá para selecionar várias questões de uma vez e inserir todas numa " +
                "avaliação escolhida na hora. Inserir cria uma cópia " +
                "independente: editar a cópia não mexe no original, a menos que você " +
                "peça para atualizar o original. Excluir do banco não afeta nenhuma " +
                "avaliação já montada.",
        ),
        HelpTopic(
            id = "cartao",
            title = "Cartão-resposta: modos e impressão",
            body = "O cartão é gerado da própria avaliação e da versão, com bolhas " +
                "para as questões objetivas e QR code que identifica avaliação, " +
                "versão e aluno (sem o gabarito). Na aba Cartão-resposta da " +
                "avaliação você escolhe: página separada destacável ou última página " +
                "do caderno; um ou dois cartões por folha A4; e a identificação do " +
                "aluno, por bolhas de matrícula preenchidas por ele ou por cartões " +
                "pré-impressos com nome e código a partir da turma. Se a prova tiver " +
                "questões demais para um cartão, ele se divide em partes, cada uma " +
                "com seus marcadores e QR. Para imprimir: tamanho real, 100%, sem " +
                "\"ajustar à página\" nem \"reduzir para caber\", senão as bolhas " +
                "encolhem. Oriente os alunos a preencher cada bolha por completo, " +
                "com caneta azul ou preta, sem rasurar.",
        ),
        HelpTopic(
            id = "scanner",
            title = "Scanner e revisão da leitura",
            body = "No destino Correção, a câmera dentro do app enquadra o cartão: a " +
                "moldura muda de forma e fica verde quando os quatro marcadores dos " +
                "cantos são encontrados e a captura é automática com o cartão " +
                "estável (também há botão manual grande, lanterna e toque para " +
                "focar, com um anel mostrando onde focou). O QR code diz qual é " +
                "a avaliação, a versão e o aluno; se ele não ler, você escolhe " +
                "manualmente. Toda leitura passa pela revisão, com a nota em " +
                "destaque, as respostas em dúvida (em branco, dupla ou duvidosa) " +
                "agrupadas no topo para conferir primeiro, a foto e círculos " +
                "sobre as bolhas: verde certa, vermelha errada, amarela em dúvida. " +
                "Toque numa linha para corrigir à mão; nada é lançado sem " +
                "conferência. No lote, você escaneia um cartão atrás do outro, " +
                "com som e vibração de confirmação e um contador grande que " +
                "pulsa a cada cartão; ao encerrar, um resumo mostra quantos " +
                "foram corrigidos. Se o mesmo cartão aparecer de novo, o app " +
                "avisa e pergunta se substitui ou mantém. Dois cartões na mesma " +
                "foto são revisados em fila, um de cada vez. Cartões antigos, " +
                "impressos sem a letra dentro da bolha, continuam legíveis.",
        ),
        HelpTopic(
            id = "notas",
            title = "Notas e regras de pontuação",
            body = "A nota das objetivas usa o valor de cada questão. Múltipla escolha " +
                "com várias corretas pontua proporcionalmente, com penalidade por " +
                "alternativa errada marcada. Verdadeiro ou falso divide o valor da " +
                "questão entre os itens. Bolha em branco, dupla ou duvidosa " +
                "confirmada na revisão vale zero naquela linha. Discursivas e " +
                "redação têm lançamento manual, com o critério visível na tela, e a " +
                "nota final pode ser editada à mão. O resultado fica salvo por aluno " +
                "e avaliação, podendo ser revisto e excluído depois.",
        ),
        HelpTopic(
            id = "turmas",
            title = "Turmas, alunos e modo avulso",
            body = "Você pode cadastrar turmas e alunos (nome e código), importando " +
                "colando a lista ou por arquivo CSV/texto — antes de confirmar, " +
                "uma prévia mostra quem entra e quem já está na turma (duplicado). " +
                "Dá para gerar cartões " +
                "pré-impressos da lista e acompanhar o histórico de notas por aluno " +
                "e as médias por turma. Ou pode corrigir no modo avulso, sem " +
                "cadastrar ninguém: o cartão se identifica pelas bolhas de matrícula " +
                "ou por um nome digitado na revisão. Os dois modos convivem: se " +
                "depois você cadastrar a turma, as correções avulsas daquele aluno " +
                "são aproveitadas automaticamente.",
        ),
        HelpTopic(
            id = "relatorios",
            title = "Relatórios e exportações",
            body = "Para cada avaliação corrigida, o app mostra o resultado por aluno, " +
                "média, mediana e distribuição da turma, o percentual de acerto por " +
                "questão e as alternativas mais marcadas, para você ver onde a turma " +
                "tropeçou. Dá para exportar em planilha CSV ou XLSX (uma coluna por " +
                "questão, na ordem original, para comparar versões) e em PDF de " +
                "resultados, salvando ou compartilhando pelo seletor do sistema.",
        ),
        HelpTopic(
            id = "backup",
            title = "Backup, restauração e trocar de celular",
            body = "Como os dados ficam só neste aparelho, o backup é a sua cópia de " +
                "segurança: um arquivo único (.praveska-backup) com tudo — " +
                "avaliações, banco de questões, modelos, fontes importadas, imagens, " +
                "turmas, resultados e configurações. Em Mais › Ajustes você faz o backup " +
                "salvando ou compartilhando o arquivo (guarde num lugar seguro: " +
                "nuvem, computador, e-mail para você mesmo) e restaura escolhendo o " +
                "arquivo. Antes de restaurar, o app mostra o resumo do conteúdo e " +
                "pede confirmação, porque restaurar substitui todos os dados atuais " +
                "pelos do backup. Arquivo inválido ou de versão mais nova é recusado " +
                "sem apagar nada. O lembrete de backup avisa dentro do app quando " +
                "passar do prazo que você configurar, sem notificação.",
        ),
        HelpTopic(
            id = "compartilhar",
            title = "Compartilhar com outro professor",
            body = "Avaliação e modelo viajam por arquivo: exportar gera um .praveska " +
                "(avaliação completa, com imagens e fonte) ou .praveska-modelo " +
                "(só o modelo), para enviar por WhatsApp, e-mail ou como quiser. " +
                "Quem importa recebe uma cópia nova e editável, sem sobrescrever " +
                "nada do que já tinha. Se o arquivo for do tipo errado para a tela, " +
                "o app avisa e indica a tela certa.",
        ),
        HelpTopic(
            id = "faq-dados",
            title = "Perguntas frequentes: dados e privacidade",
            body = "Onde ficam meus dados? Só neste aparelho, no armazenamento do app. " +
                "Precisa de internet? Não: criar, gerar PDF, corrigir e exportar " +
                "funcionam offline. Precisa de conta? Não. O que acontece se eu " +
                "desinstalar ou perder o celular? Sem backup, os dados vão junto — " +
                "por isso faça backup de vez em quando e guarde o arquivo fora do " +
                "aparelho. A câmera é a única permissão sensível, pedida só ao abrir " +
                "o scanner; sem ela, o resto do app funciona normalmente.",
        ),
        HelpTopic(
            id = "faq-leitura",
            title = "Perguntas frequentes: a leitura falhou, e agora?",
            body = "Se o scanner não encontrar os marcadores, ele não inventa resultado: " +
                "mostra a orientação para refotografar. Confira se a folha inteira " +
                "está no enquadramento, com boa luz, sem sombra sobre o cartão e sem " +
                "dobrar o papel. Impressão reduzida (\"ajustar à página\") encolhe " +
                "as bolhas e atrapalha: imprima em 100%. Bolha preenchida só com um " +
                "risquinho ou um X pode cair como duvidosa na revisão, onde você " +
                "confirma tocando na linha. Dois cartões na mesma folha são lidos de " +
                "uma vez e revisados em fila.",
        ),
    )

    fun byId(id: String): HelpTopic? = topics.firstOrNull { it.id == id }

    /** Busca simples por título e corpo, sem diferenciar maiúsculas. */
    fun search(query: String): List<HelpTopic> {
        val terms = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (terms.isEmpty()) return topics
        return topics.filter { topic ->
            val haystack = (topic.title + " " + topic.body).lowercase()
            terms.all { it in haystack }
        }
    }
}
