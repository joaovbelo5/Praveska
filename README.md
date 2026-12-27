# Praveska — app Android (Redesign R4: prova impressa, 1.0.0)

Criação, gerenciamento e geração de avaliações escolares em PDF estilo
ENEM, com equações nos dois modos (LaTeX com paleta e editor visual),
versões embaralhadas A/B/C/D, pré-visualização paginada, motor de modelos
com personalização total, banco de questões, exportar/importar por arquivo
scanner nativo do cartão-resposta com correção completa por avaliação
(cartão gerado da prova, notas, turmas, relatórios) e acabamento para
outras pessoas usarem sozinhas (backup/restauração completos, primeiro
uso guiado, ajuda embutida, tema claro/escuro e acessibilidade). Plano completo e
decisões em `../PLANO_APP_ANDROID_PRAVESKA.md`. A leitura do cartão pela
câmera foi validada no protótipo da Fase 0 (`../prototipo-cartao/`).

## O que a Fase 1 entrega

- **Avaliações**: lista com busca, criar, duplicar, excluir com confirmação,
  autosave contínuo e avaliação de exemplo editável na primeira abertura
  (demonstra os 4 tipos, equação, imagem e redação).
- **Editor de questões**: múltipla escolha (2–8 alternativas, uma ou mais
  corretas), verdadeiro/falso (itens com gabarito C/E, rótulos editáveis),
  discursiva (pauta configurável) e módulo de redação (tema, textos
  motivadores com fonte, rascunho e folha definitiva). Cada questão com
  valor, disciplina/conteúdo/habilidade/dificuldade/fonte e resolução para
  a versão do professor. Reordenar, duplicar e excluir.
- **Texto rico** em segmentos: texto com marcação leve (**negrito**,
  *itálico*, __sublinhado__, listas e citações pela barra de formatação),
  equações inline/em bloco e imagens da galeria com tamanho, alinhamento,
  legenda e fonte.
- **Equações nos dois modos**, editando a mesma equação: LaTeX digitado com
  paleta de símbolos/estruturas e editor visual de montar (fração, raiz,
  potência, índice, somatório, integral, limite, matriz 2×2/3×3, sistema,
  parênteses), com pré-visualização KaTeX ao vivo nos dois. O visual gera o
  LaTeX e guarda a árvore para continuar editando; LaTeX livre reabre no
  modo LaTeX.
- **Versões embaralhadas** A/B/C/D com semente determinística (id da
  avaliação + versão): questões objetivas, alternativas e itens de V/F
  embaralhados; discursivas depois, na ordem; redação por último. Cada
  versão tem gabarito próprio e identificação na capa.
- **PDF estilo ENEM** gerado no aparelho: capa (logo, escola, campos do
  aluno, instruções, versão), caderno em 1 ou 2 colunas, fonte
  serifada/sem serifa e tamanho configuráveis, pautas, proposta de redação
  + rascunho + definitiva, e versão do professor com gabarito e
  resoluções. Imprimir, salvar pelo seletor do sistema ou compartilhar.
- **Pré-visualização paginada** em folhas A4 com zoom, na versão escolhida,
  usando a mesma renderização HTML/CSS + KaTeX do PDF.

## O que a Fase 2 entrega (0.3.0, correções na 0.3.1)

- **Motor de modelos em três camadas**: modelos prontos (ENEM, Escolar,
  Concurso C/E, Fonte ampliada, Alto contraste), ajustes comuns e avançado
  por elemento. Modelo é entidade própria (criar, duplicar inclusive um
  pronto, renomear, excluir, editar com prévia na avaliação de exemplo,
  aplicar a uma avaliação, salvar os ajustes atuais como novo modelo).
  Aplicar COPIA os parâmetros para dentro da avaliação: editar um lado não
  altera o outro.
- **Parâmetros** (todos na pré-visualização e no PDF, aluno e professor):
  página A4/Carta/Ofício, orientação, margens por lado, colunas 1/2 com
  espaçamento e linha divisória, numeração de páginas (posição e formato
  com {pagina}/{total_paginas}); tipografia com fontes embutidas de
  licença aberta (Liberation Serif, Liberation Sans e Atkinson
  Hyperlegible, SIL OFL, licenças em `assets/fonts/`) e **importar fonte
  própria TTF/OTF** guardada no app; tamanho/entrelinha por elemento
  (capa, instruções, enunciado, alternativas); capa com elementos
  ligáveis/desligáveis e reordenáveis e campos do aluno configuráveis
  (nome, turma, número, data, assinatura); questões com estilo do número
  ("Questão 1", "1.", "Q1", "1"), separadores, espaçamento, quebra de
  página por questão e cabeçalhos de seção (campo "Seção" da questão);
  alternativas com letra em círculo/caixa/sem moldura, vertical ou em
  grade; cabeçalho/rodapé com variáveis ({escola}, {disciplina}, {turma},
  {serie}, {periodo}, {professor}, {titulo}, {versao}, {data}, {duracao},
  {pagina}, {total_paginas}, {campo:Nome}); cores, marca d'água com
  opacidade, bordas/faixas; pautas configuráveis (altura da linha e estilo
  das folhas de redação). Campos personalizados de metadados (aba Dados)
  aparecem na capa e como variáveis.
- **Banco de questões**: enviar questão da avaliação ao banco, criar direto
  nele, tags, busca por texto e filtros por disciplina/série/habilidade/
  dificuldade/tipo/tag; inserir na avaliação como cópia independente, com
  opção de atualizar o original depois de editar a cópia; excluir do banco
  sem afetar avaliações. Navegação: Avaliações · Banco de questões ·
  Modelos · Scanner.
- **Exportar/importar por arquivo**: avaliação completa (`.praveska`, com
  imagens e fonte importada embutidas) e modelo isolado
  (`.praveska-modelo`), formato ZIP versionado com manifesto
  (`model/Transfer.kt`); compartilhar e salvar pelo seletor do sistema,
  importar pelo seletor com validação e erro amigável (arquivo inválido,
  tipo trocado, versão futura). Importar sempre entra como cópia nova.
- **Scanner nativo** (adendo do João, base da Fase 3): câmera dentro do
  app com prévia ao vivo (CameraX 1.4.2), moldura de enquadramento,
  detecção dos 4 marcadores em tempo real com o núcleo OMR validado do
  protótipo (`scanner/Omr.kt`, geometria 1000x707), moldura verde quando
  detectado, captura automática com o cartão enquadrado e estável por
  ~0,7 s, captura manual, lanterna e toque para focar. Lê o **cartão de
  teste conhecido** (20 MC A–E, 10 V/F C/E, código de 4 dígitos, versão
  A–D, 1 ou 2 por folha) e mostra a revisão equivalente à do protótipo
  (foto com círculos verde/vermelho/amarelo, código/versão, acertos,
  correção manual tocável, orientação para reescanear sem inventar
  resultado), deixando claro na tela que é prévia da correção da Fase 3.
  Importar da galeria continua como alternativa secundária. A permissão
  de câmera é pedida só ao abrir o scanner e é a **única permissão
  perigosa do app**; negada, o resto funciona normalmente.
- **Correção 0.3.1 — scanner "brigado" e revisão estrangulada**: no
  teste do João (2026-12-26) escaneando o cartão de teste na tela de
  outro celular, a 0.3.0 leu **2 cartões** num cartão só: um falso
  segundo conjunto, girado em diagonal sobre o cartão de verdade
  (código `????`, versão `?`), com os círculos de revisão dos dois
  conjuntos sobrepostos na foto. Causa: os limiares de aceitação do
  conjunto de 4 marcadores eram frouxos (proporção com até 38% de
  erro, ângulos de 52° a 128°, marcador maior só 1,22× os demais,
  tamanho do marcador sem relação com o cartão) e o segundo cartão era
  aceito sem checar sobreposição nem alinhamento com o primeiro —
  bolhas preenchidas e elementos da moldura/tela formavam um
  quadrilátero espúrio que passava. A 0.3.1 endurece a validação
  (`scanner/Omr.kt`): proporção com até 26% de erro, lados e ângulos
  mais apertados, convexidade, marcador maior entre 1,35× e 2,80× a
  mediana dos menores, tamanhos dos menores consistentes e lado de
  cada marcador compatível com a geometria (42/904 e 56/904 da largura
  entre centros, o que exclui bolha preenchida e bloco de moldura);
  o segundo cartão ainda precisa ser **disjunto** do primeiro
  (sobreposição ≤ 15%), de largura parecida e alinhado (bordas
  superiores a até ~31°), com limiar de qualidade mais exigente — na
  dúvida, um cartão só. A detecção ao vivo/captura automática usa o
  mesmo critério. Regressão sintética nova no `OmrTest`: cartão válido
  cercado por moldura de celular e quadrados falsos em diagonal lê
  exatamente 1 cartão, e a folha com 2 cartões de verdade continua
  lendo 2. Na revisão, a foto em retrato ocupava quase a tela e a
  lista de respostas ficava numa faixinha de rolagem; agora a tela de
  revisão rola como um todo (foto, resumo e lista completa, alvos de
  toque de pelo menos 56dp) e cada cartão tem sua seção com a foto
  mostrando só os círculos dele.
- **Dados preservados**: banco SQLite v2 só cria as tabelas novas
  (modelos, banco, fontes); avaliações e imagens da Fase 1 ficam intactas
  e o JSON antigo lê com os parâmetros novos nos padrões do visual antigo
  (testado). Instala por cima da 0.2.2 com a mesma chave.


## O que a Fase 3 entrega (0.4.0)

- **Folha de gabarito gerada por avaliação**: cartão-resposta automático
  das questões objetivas e da versão (A/B/C/D/Original), bolhas de
  múltipla escolha respeitando o nº de alternativas de cada questão,
  itens V/F com os rótulos configurados, versão em destaque e QR code
  com ID da avaliação/versão/parte/aluno (**sem gabarito no QR**).
  Configuração na aba "Cartão-resposta" da avaliação: página separada
  destacável ou última página do caderno; 1 ou 2 cartões por folha A4;
  identificação por bolhas de matrícula (3–8 dígitos) ou pré-impresso
  com nome e código a partir da turma escolhida. O cartão entra na
  pré-visualização e em todas as saídas de PDF, e há saída separada
  "só cartões" (imprimir/compartilhar a pilha da turma). Na última
  página do caderno o cartão é genérico, com bolhas de matrícula.
- **Limite prático por cartão** (bolha legível, r=12 no espaço
  1000×707): com matrícula de 4 dígitos, 36 linhas objetivas de 5
  alternativas (48 com 3, 24 com 6–8, 72 só V/F); pré-impresso, 48
  linhas de 5 alternativas. Acima da capacidade, o cartão é dividido
  em partes equilibradas ("Parte 1 de n"), cada uma com marcadores e
  QR próprios; as partes escaneadas se juntam no mesmo resultado.
- **Scanner corrigindo cartão real**: QR identifica avaliação, versão,
  parte e aluno; sem QR, vale a escolha manual. Lê matrícula ou código
  pré-impresso, classifica marcada/em branco/dupla/duvidosa e corrige
  contra o gabarito daquela versão. Revisão obrigatória com foto,
  círculos verde/vermelho/amarelo e correção tocável linha a linha.
  Lote um cartão atrás do outro, com som/vibração de confirmação,
  contador e aviso de cartão repetido (substituir ou manter). O cartão
  de teste do protótipo continua legível como modo de teste rotulado,
  dentro da aba Correção.
- **Notas**: cálculo automático com o valor de cada objetiva (MC com
  várias corretas pontua proporcionalmente com penalidade por erro;
  V/F divide o valor entre os itens; dupla/branco/duvidosa confirmada
  valem zero), lançamento manual das discursivas e da redação com
  critério visível, nota final editável e resultado salvo por aluno e
  avaliação.
- **Turmas e alunos**: cadastro com nome e código, importar colando
  lista ou por arquivo CSV/texto, cartões pré-impressos da lista,
  histórico de notas por aluno e médias por turma. Modo avulso
  convive: corrigir sem cadastro por matrícula ou nome digitado na
  revisão, e correções avulsas são aproveitadas ao cadastrar/importar
  a turma depois.
- **Relatórios e exportação**: resultado por aluno, média/mediana/
  distribuição da turma, % de acerto por questão e alternativas mais
  marcadas (distratores); exportar CSV (separador `;`, BOM UTF-8),
  XLSX gerado no aparelho sem biblioteca pesada (OOXML mínimo escrito
  à mão) e PDF de resultados, salvando ou compartilhando pelo seletor
  do sistema.
- **Navegação final do plano**: Avaliações · Banco de questões ·
  Correção · Turmas · Modelos. Avaliação de exemplo com questões
  objetivas suficientes para demonstrar cartão e correção e turma de
  exemplo pequena (5 alunos fictícios), semeada uma única vez também
  para quem já usava o app.
- QR code com ZXing Core 3.5.4 (Apache-2.0), única biblioteca nova;
  permissão normal `VIBRATE` para a confirmação do lote (não é
  permissão perigosa; a única perigosa continua sendo a câmera).
- Banco SQLite v3: migração só cria as tabelas `classes` e `results`;
  avaliações, modelos, banco, fontes e imagens das fases anteriores
  ficam intactos, e o JSON antigo lê com a configuração de cartão nos
  padrões (habilitada, página separada, 1 por folha, bolhas, 4 dígitos).
- **Correção 0.4.1 — letras dentro das bolhas**: no PDF gerado pelo
  João em 2026-12-26, os rótulos acima de cada bolha (C/E, A–E
  repetidos em toda linha) encostavam no topo da bolha de baixo e
  poluíam a grade; ele pediu as letras dentro do círculo. Agora a
  letra/dígito fica centrado dentro de cada bolha, em cinza escuro
  (#444) e negrito — múltipla escolha A–H, V/F com os rótulos
  configurados (rótulo longo encolhe para caber), dígitos da matrícula
  e versão A–D; a bolha "Original" leva "O" dentro e a palavra inteira
  acima dela (não cabe legível no círculo), único rótulo fora de
  bolha. Vale também para o cartão de teste. **Centros e raios das
  bolhas não mudaram.** Para a letra impressa não virar marcação, a
  amostragem do OMR (`scanner/Omr.kt`) deixou de medir o disco central
  e passou a medir um **anel interno (0,62r–0,84r)**, fora do miolo da
  letra e dentro da borda do círculo, contra o papel ao redor e a
  tinta dos marcadores; um excesso de escuridão no centro além do que
  a letra sozinha produz também conta (rabisco concentrado no meio).
  **Compatibilidade**: cartões já impressos sem letra dentro (0.4.0 ou
  protótipo) leem pelo mesmo critério — anel de papel na bolha vazia,
  anel escuro na preenchida — provado em teste sintético que lê o
  mesmo cartão com e sem as letras, com perspectiva, gradiente e
  ruído, incluindo branco, dupla e duvidosa (preenchimento fraco).

## O que a Fase 4 entrega (0.5.0)

- **Backup e restauração completos** (`model/Backup.kt`): arquivo único
  `.praveska-backup` (ZIP versionado com manifesto) com TUDO — avaliações,
  banco de questões, modelos, fontes importadas, imagens, turmas/alunos,
  resultados/notas e configurações do app, no mesmo JSON versionado das
  entidades. Fazer backup salva ou compartilha pelo seletor do sistema;
  restaurar valida o arquivo inteiro antes de tocar em qualquer dado,
  mostra o resumo (data, quantidades) e pede confirmação clara, porque
  substitui todos os dados atuais — é o caminho de trocar de celular.
  Arquivo inválido, de outro tipo (avaliação/modelo, com orientação da
  tela certa) ou de versão futura é recusado com mensagem em pt-BR sem
  apagar nada. A restauração grava as tabelas numa transação, troca
  imagens/fontes pelas do arquivo e não ressemeia os exemplos por cima.
- **Lembrete de backup** configurável (semanal/mensal/desligado, padrão
  semanal): aviso discreto dentro do app, na tela de Avaliações, quando
  passar do prazo desde o último backup (ou desde que o app começou no
  aparelho), com botão direto para fazer backup e opção de adiar 3 dias.
  Sem permissão de notificação e sem nenhuma permissão nova. A data do
  último backup aparece em Ajustes.
- **Primeiro uso guiado**: boas-vindas curtas e puláveis para quem abre
  pela primeira vez, explicando o ciclo criar → gerar PDF → imprimir →
  corrigir pela câmera → notas/relatórios, onde ficam os dados (só no
  aparelho) e com atalhos para a avaliação de exemplo e para criar a
  primeira avaliação. Quem já usava o app antes da Fase 4 não vê o
  diálogo ao atualizar; dá para rever quando quiser em Ajustes.
- **Ajuda embutida** (`model/Help.kt`): tela de ajuda pesquisável em
  Ajustes, em pt-BR, cobrindo tipos de questão, os dois editores de
  equação, versões embaralhadas (incluindo por que a numeração do cartão
  segue a versão impressa), modelos e variáveis de cabeçalho/rodapé,
  banco de questões, cartão-resposta (modos, imprimir em 100% sem
  "ajustar à página", preencher a bolha inteira), scanner e revisão
  (dupla/duvidosa, lote, repetido, cartão antigo sem letra dentro),
  notas e regras de pontuação, turmas e modo avulso, relatórios e
  exportações, backup/restauração, compartilhamento por arquivo e
  perguntas frequentes. Botões "? Ajuda" contextuais nas telas complexas
  (editor, modelos, banco, correção, turmas) abrem o tópico certo num
  diálogo, sem sair da tela.
- **Acessibilidade e ajustes finos**: tema do app claro/escuro/seguir o
  aparelho (independente do modelo da prova), com as cores fixas das
  telas trocadas por cores do tema e contraste conferido nos dois;
  descrições de conteúdo nas imagens e ações principais com texto;
  alvos de toque de pelo menos 48dp nas ações novas e nos steppers;
  abas roláveis para fonte grande do sistema não espremer os rótulos;
  estados vazios úteis com ação direta (avaliações, banco, turmas,
  resultados); tela de Ajustes reunindo tema, backup, lembrete, primeiro
  uso, ajuda e **Sobre** com a versão do app. Nenhum comportamento
  aprovado mudou em nome de polimento: PDF folha a folha, scanner com
  validação endurecida e letras dentro das bolhas com leitura por anel
  seguem intactos.
- **Configurações** (`AppSettings`) ficam na tabela `meta` existente —
  sem migração de banco nova; o JSON antigo lê com padrões e campos
  futuros são preservados. Instala por cima da 0.4.1 com a mesma chave,
  preservando todos os dados.

## Decisões de arquitetura

- **Kotlin + Jetpack Compose + Material 3**, Android 8+ (minSdk 26).
  Zero permissões: imagens pelo seletor do sistema, dados no
  armazenamento do app, PDF salvo/compartilhado por intents.
- **Persistência**: SQLite manual (sem Room); cada entidade (avaliação,
  modelo, questão do banco) é uma linha com o JSON completo e versionado
  (`schemaVersion`), o mesmo formato da exportação por arquivo. Imagens em
  `files/images/`, fontes importadas em `files/fonts/`.
  Leitura tolerante: campos desconhecidos são preservados, então os campos
  das próximas fases entram sem migração destrutiva.
- **Conteúdo**: lista de segmentos (texto/equação/imagem) — serializável e
  com renderização idêntica na prévia e no PDF.
- **Estilo** num objeto extensível (`ExamStyle` em `model/Style.kt` +
  extras preservados): é o motor de modelos da Fase 2. A geometria da
  página configurada (tamanho/orientação) alimenta a paginação da prévia
  e a captura folha a folha do PDF salvo (`PdfExportLogic.PageGeometry`),
  sem mudar o caminho determinístico da 0.2.2 — A4 continua idêntico.
- **KaTeX 0.16.11 embutido** nos assets (JS, CSS e fontes, licença MIT em
  `app/src/main/assets/katex/LICENSE-MIT.txt`), 100% offline.
- **Salvar/compartilhar PDF** desenha as folhas A4 paginadas da
  pré-visualização num `android.graphics.pdf.PdfDocument`, de forma
  determinística e sequencial (`ui/PdfExport.kt` + lógica pura testável
  em `ui/PdfExportLogic.kt`): o documento paginado é carregado uma vez,
  cada folha `.page` é extraída e vira um documento HTML separado
  (mesmo CSS, equações KaTeX já renderizadas); cada documento é
  carregado sozinho no WebView de exportação, espera página, fontes,
  imagens, dois ciclos de `requestAnimationFrame` e o estado visual
  (`postVisualStateCallback`, com tempo limite de segurança), e só
  então é desenhado num bitmap **novo** de ~300 dpi, guardado como PNG
  em memória. A montagem final decodifica um bitmap novo por página,
  retidos até a escrita terminar. O arquivo é gerado em cache e só
  então abre o seletor do sistema (salvar) ou o compartilhamento via
  FileProvider. Imprimir continua pelo diálogo do sistema
  (PrintManager + adaptador do WebView). Nenhum erro de exportação
  fecha o app: falhas viram mensagem em pt-BR sugerindo imprimir e
  salvar como PDF pelo diálogo.
  - Histórico: a 0.2.0 gerava o arquivo chamando `onLayout`/`onWrite` do
    adaptador de impressão com callbacks criados por uma classe no pacote
    `android.print` (`PdfWriter.java`), contorno para os construtores
    package-private dos callbacks. No aparelho real do João (moto g84,
    2026-12-26) salvar/compartilhar fechava o app — sem logcat, a causa
    provável é `IllegalAccessError`: em tempo de execução o pacote é
    nome + classloader, então a classe do app não acessa os construtores
    package-private do framework. O contorno foi removido na 0.2.1 e o
    resto do app, aprovado no aparelho, não foi alterado.
  - A 0.2.1 parou de fechar, mas no reteste do João (2026-12-26) o PDF
    gerado repetia só a última folha (a folha definitiva) em todas as
    páginas. Causa confirmada no código: todas as páginas eram
    desenhadas a partir do **mesmo bitmap reutilizado** e sobrescrito a
    cada folha; o canvas de página do `PdfDocument` grava a referência
    do bitmap e só rasteriza na escrita do arquivo, então todas as
    páginas mostravam o conteúdo final dele. Somava-se a corrida de
    isolar a folha via JavaScript no documento inteiro e desenhar após
    um atraso fixo, sem esperar a rasterização. A 0.2.2 corrige os
    dois: documento separado por folha, espera determinística antes de
    desenhar e nenhum bitmap reutilizado entre páginas.

## Redesign Material 3 Expressive — R0 fundação (0.6.0)

Plano em `../PLANO_REDESIGN_UI_UX_IMPRESSAO.md`. A R0 é só a fundação:
nenhuma tela foi redesenhada, a prova impressa não mudou (papel é a R4)
e a geometria do cartão-resposta continua intocada. O que entrou:

- **Bibliotecas**: Compose BOM 2026.05.00 (Material 3 **1.4.0**, Compose
  UI 1.11.1), Kotlin 2.2.10 com o plugin do Compose, AGP 8.6.1,
  compileSdk 35, Gradle 8.7. A Material 3 1.5.0 (mais recente estável)
  exige AGP 9.1/compileSdk 37, e o Gradle 8.14+/9 não roda nesta
  máquina (o daemon quebra na conexão local; conferido com 8.14.3 e
  9.8.1), então a 1.4.0 é a estável mais recente utilizável aqui. Nela,
  `MaterialExpressiveTheme`, `MotionScheme.expressive()`, os estilos
  tipográficos enfatizados e as `MaterialShapes` ainda são internos
  (conferido no AAR), por isso o sistema de design traz equivalentes
  estáveis com os mesmos tokens; quando a 1.5+ entrar, troca-se o
  equivalente pelo oficial sem mexer nas telas.
- **Sistema de design num lugar só** (`ui/Design.kt` +
  `model/ColorSchemeGen.kt`): esquema de cor Material 3 completo
  (todos os papéis, claro e escuro) gerado da semente violeta-azulada
  da marca `#4B44A6` por paletas tonais CIELCh com contraste testado;
  cores semânticas de acerto/erro/dúvida/aviso (sempre com ícone/texto);
  tipografia Material 3 com enfatizados nomeados e números tabulares;
  formas 16–28 dp, pílulas e a forma-assinatura cookie/trevo
  (`CookieShape`); movimento com molas expressivas respeitando
  animações desligadas no sistema.
- **Cor configurável em Ajustes**: marca (padrão), cores do aparelho
  (dinâmica, Android 12+; abaixo disso cai para a marca com explicação
  na tela) ou cor personalizada por grade de 12 amostras, com o
  esquema gerado e contraste garantido para qualquer semente. Combina
  com claro/escuro/sistema, persiste nas configurações e vai no
  backup; configurações antigas leem com padrão marca.
- **Tema novo no app inteiro** sem redesenhar telas: as telas atuais
  passam a usar os tokens novos. O scanner mantém o branco sobre preto
  proposital.
- **Ícone novo**: cookie violeta com folha de gabarito e bolhas
  marcadas, adaptativo e com versão monocromática temática
  (Android 13+), conferido visualmente em máscara circular e squircle.
- **Componentes prontos para R1–R5** (documentados em `Design.kt`,
  ainda pouco usados): grupo conectado, chip de selo, número-herói,
  folha de ações e amostra de cor; o estado vazio existente continua
  em `Common.kt`.

Fica para depois: R1 navegação de 5 destinos e listas, R2 editor,
R3 correção, R4 prova impressa (modelo Expressiva como padrão futuro),
R5 acabamento do redesign.

## Testes

`PraveskaTest` (Fase 1), `Phase2Test` (migração do JSON da Fase 1,
serialização de estilo/modelo, aplicar modelo sem amarrar, variáveis,
banco busca/filtros/cópia, exportar/importar ida-e-volta com imagem e
fonte, erros amigáveis, HTML refletindo parâmetros, geometria de página),
`OmrTest` (sintéticos do protótipo: reto, 180°, perspectiva com gradiente
e ruído, dupla/branco/duvidosa, 2 cartões, sem marcadores, e a
regressão da moldura de celular que não pode criar um segundo cartão) e
`ScannerTest` (estabilidade/captura automática e detecção ao vivo),
`Phase3GradingTest` (notas com pesos, várias corretas, V/F fracionado,
lançamento manual e nota editada, duplicidade, adoção de avulsos,
importação de lista/CSV, exportação CSV/XLSX e relatório) e
`Phase3CardTest` (linhas do cartão por versão embaralhada, capacidade e
partes, geometria sem sobreposição, pré-impresso, payload/QR ida-e-volta,
ida-e-volta completa gerar cartão → imagem sintética preenchida →
ler → corrigir contra o gabarito da versão, e desde a 0.4.1 as letras
dentro das bolhas no desenho e a leitura com/sem letra dentro). `Phase4Test` cobre backup ida-e-volta completa (avaliações, banco,
modelos, fontes, imagens, turmas, resultados e configurações), backup
vazio, arquivo inválido/danificado/de outro tipo e de versão futura
recusados com mensagem clara, lógica do lembrete (prazos, adiar,
desligado, nunca fez backup), configurações com padrões e campos
futuros preservados, e conteúdo/busca da ajuda. `PhaseR0Test` cobre a
geração de esquema claro/escuro com todos os papéis, o contraste
mínimo (≥ 4,5) dos pares principais e das cores semânticas para a
marca, as 12 amostras e sementes extremas, o fallback da cor dinâmica
abaixo do Android 12 e a persistência/leitura tolerante da
configuração de cor. São 67 testes JVM no total (61 das fases 0–4 +
6 da R0).
`PraveskaTest` cobre na JVM: embaralhamento mantendo a
alternativa correta correta e determinismo por semente, serialização
ida-e-volta da avaliação completa (incluindo campos futuros), geração de
LaTeX pelo editor visual, geração do HTML (escape do texto do usuário,
equações, imagens, colunas, capa, redação, aluno sem gabarito) e a lógica
de exportação de PDF (fatiamento de folhas, tamanho de bitmap, nome de
arquivo seguro, preparo do HTML, cabeçalho/rodapé nas folhas e os
documentos de folha única da captura sequencial: um por fatia, na
ordem, cada um contendo só a sua folha).

## Redesign Material 3 Expressive — R1 navegação e listas (0.7.0)

Plano em `../PLANO_REDESIGN_UI_UX_IMPRESSAO.md`. A R1 troca a navegação e
redesenha as listas; editor, Correção, Modelos e Ajustes mantêm o visual
da R0 (são R2/R3/R5) e a prova impressa continua intocada (R4). O que
entrou:

- **Barra inferior com cinco destinos**: Avaliações · Banco · Correção
  (em destaque no centro, na forma-assinatura, por ser a ação de campo
  com uma mão) · Turmas · Mais. "Mais" abre uma folha com Modelos,
  Ajustes, Ajuda e Sobre — tudo que estava nas seis abas continua
  alcançável em no máximo dois toques, e voltar de uma tela do Mais
  retorna ao último destino principal. A ajuda ganhou tela própria
  (antes morava dentro de Ajustes, onde continua também) e o Sobre idem.
  Troca de destino com movimento de mola, respeitando animações
  desligadas; busca, filtros, seleção e rolagem de cada destino são
  preservados ao trocar de aba.
- **Componentes de lista** (`ui/Common.kt`, `ui/Icons.kt`): barra
  superior grande que colapsa ao rolar, busca em pílula com limpar,
  botão flutuante estendido da ação principal que encolhe ao rolar,
  estado vazio com a forma-assinatura e ação direta, e um conjunto
  próprio de ícones em traço arredondado (sem depender da biblioteca
  material-icons, que inflaria o APK).
- **Avaliações**: herói com a próxima a aplicar (menor data futura ainda
  não corrigida) ou a mais recente, com capa miniatura gerada do modelo
  (faixa na cor de acento e selo de versão), disciplina, turma, data e
  ações rápidas Abrir / Gerar PDF (abre direto na prévia) / Corrigir
  (abre a Correção já naquela avaliação). Lista em cartões conectados
  com selo de situação em cor + texto (Rascunho, Pronta, Aplicada,
  Corrigida — derivada das questões, da data e das correções salvas,
  sem mudar dado nenhum), contagem de questões e valor total. Busca em
  pílula e filtros em chips por disciplina, turma e situação. Aviso de
  backup como cartão tonal no topo da lista, com o mesmo comportamento.
  Excluir virou desfazer por snackbar (restaura a mesma avaliação);
  duplicar, compartilhar e exportar ficam na folha de ações do cartão;
  importar continua no topo.
- **Banco de questões**: cartões conectados com selos de tipo,
  disciplina, série, habilidade, dificuldade e tags; busca em pílula e
  filtros em chips; **seleção múltipla** para inserir várias questões de
  uma vez — na aba Banco, escolhendo a avaliação de destino numa folha;
  dentro do editor, inserindo direto na avaliação aberta. Criar questão
  pelo botão flutuante com folha de tipos. Excluir com desfazer.
- **Turmas**: cartões conectados com selo-forma de iniciais, contagens
  de alunos e correções e média da turma quando houver resultados;
  busca por nome. Detalhe com resumo (alunos, correções, média em
  número-herói), alunos em grupo conectado, histórico de cada aluno em
  linha do tempo e médias por avaliação com barra simples. **Importação
  com prévia**: colar lista ou arquivo mostra antes quem entra e quem é
  duplicado (mesmo código ou mesmo nome normalizado), e confirmar
  importa só os novos, aproveitando as correções avulsas como antes.
- **Lógica pura nova** em `model/ListLogic.kt` (situação derivada,
  herói, filtros, seleção do banco, prévia de importação, média da
  turma, histórico, mapeamento da barra), coberta por `PhaseR1Test` (26 testes novos; 93 no total, os 67
  anteriores sem regressão).
- Ajuda embutida e primeiro uso atualizados para a navegação nova
  (onde ficam Modelos, Ajustes, Ajuda e backup).

## Redesign Material 3 Expressive — R2 editor (0.8.0)

Plano em `../PLANO_REDESIGN_UI_UX_IMPRESSAO.md`. A R2 redesenha só o
editor da avaliação; Correção é a R3, prova impressa a R4 e acabamento
a R5. Dados, formatos e comportamento aprovado não mudam. O que entrou:

- **Abas em botões conectados** roláveis (Dados · Questões · Redação ·
  Cartão-resposta · Aparência · Prévia e PDF), aba atual em cor + texto
  enfatizado, trazida para a vista ao trocar; botão **Prévia** sempre
  visível no cabeçalho, a um toque de qualquer aba; **autosave visível
  e calmo** ("Salvando…" → "✓ Salvo", sem piscar a cada tecla).
- **Questões em cartões conectados arrastáveis**: segurar a alça de
  pontos e arrastar reordena ao vivo (o cartão acompanha o dedo e troca
  com o vizinho ao passar do centro dele, vizinhos deslizando nas molas
  da fundação); botões subir/descer sempre visíveis no cabeçalho como
  alternativa acessível. Recolhido mostra número em selo-forma, selos de
  tipo/valor/disciplina/dificuldade/seção e trecho do enunciado;
  expandir edita no lugar. Excluir tem **desfazer** por snackbar,
  restaurando na posição original; duplicar, enviar ao banco e atualizar
  o original continuam claros. Alternativas e itens V/F em superfícies
  conectadas, correta em verde semântico com selo "✓ Correta".
- **Barra de formatação flutuante sobre o teclado** ao editar texto
  rico: negrito, itálico, sublinhado, lista, citação, equação e imagem,
  alvos grandes e estado ativo visível (liga/desliga mantendo a
  seleção); fora do editor (banco), a barra aparece inline abaixo do
  campo. Segmentos de conteúdo em superfícies conectadas com selo do
  tipo e mover/excluir por ícone.
- **Equações**: prévia grande ao vivo fixa no topo dos dois modos,
  alternância Visual/LaTeX em botões conectados, estruturas como blocos
  tocáveis com símbolo e nome, paleta de símbolos em blocos maiores e
  editor visual com blocos claros por estrutura/espaço e selecionado em
  destaque — mesmo modelo de dados, mesmos templates e snippets,
  alternar de modo não perde a equação.
- **Aparência com prévia ao vivo** da página reagindo aos ajustes comuns
  sem sair da aba (debounce de ~350 ms, recolhível); controles
  expressivos (segmentados com ✓, steppers grandes de fonte/entrelinha,
  amostras de cor com nome, interruptores de linha inteira) e avançado
  em **grupos recolhíveis por elemento** (colunas, tipografia, capa,
  questões, alternativas, cabeçalho/rodapé, cores/marca d'água/bordas,
  pautas) — nenhum parâmetro de personalização some. Aplicar modelo
  mostra selo "✓ Aplicado"; salvar ajustes como modelo continua claro.
  O editor de modelo ganha os mesmos controles (sem a prévia ao vivo,
  que é da avaliação).
- **Cartão-resposta** com controles redesenhados, selos de
  linhas/capacidade/partes e avisos em cartões tonais (última página
  genérica, imprimir em 100%); geometria de leitura intocada.
- **Prévia e PDF** com apresentação nova: versão, aluno/professor e
  saída (prova completa ou só cartões) em escolhas segmentadas claras,
  páginas em cartão arredondado com selo da versão e zoom de pinça,
  ações grandes com ícone — e exatamente o mesmo comportamento de
  imprimir (vetorial), salvar e compartilhar (folha a folha).
- **Lógica pura nova** em `model/EditorLogic.kt` (reordenação e troca
  do arrasto, desfazer exclusão, selos/resumo, formatação liga/desliga
  com estado ativo, estado do autosave), coberta por `PhaseR2Test`
  (13 testes novos; 106 no total, os 93 anteriores sem regressão).
  Ajuda embutida atualizada (arrastar, barra de formatação, prévia ao
  vivo).

## Redesign Material 3 Expressive — R3 correção (0.9.0)

Plano em `../PLANO_REDESIGN_UI_UX_IMPRESSAO.md`. A R3 redesenha a
Correção inteira — apresentação e fluxo ao redor do motor. **O motor de
leitura não foi tocado**: geometria, marcadores, limiares endurecidos da
0.3.1, amostragem em anel das letras nas bolhas da 0.4.1, QR, regras de
nota, duplicidade, partes, lote e adoção de avulsos seguem exatamente os
aprovados. Prova impressa continua intocada (R4) e acabamento é a R5. O
que entrou:

- **Home da Correção com herói**: avaliação selecionada sem correções
  vira "Próximo a corrigir"; havendo correções, o herói é a última
  correção (aluno, avaliação, selos de versão/contagem, nota em
  número-herói, ações Escanear próximo cartão / Ver resultado /
  Relatório). Seletores de avaliação/turma/versão manual com o modo
  avulso explicitado; ações rápidas grandes; modo de teste rotulado.
  Resultados em linhas conectadas com selo de versão, selo de cartão
  incompleto e nota tabular em destaque; estados vazios úteis.
- **Scanner ao redor do motor**: moldura com cantos expressivos que
  morfam ao travar nos marcadores (cor branca→verde, espessura, raio e
  cantos reforçados animados nas molas da fundação, respeitando
  animações desligadas; posição/tamanho da guia idênticos), estado em
  pílula escura sobre a câmera com ícone+texto, toque para focar com
  anel de retorno visual, captura manual e lanterna grandes (64dp) para
  uma mão e galeria como alternativa secundária clara. Branco sobre
  preto mantido de propósito; captura automática com o mesmo critério
  de estabilidade, som/vibração mantidos, câmera pedida só ao abrir o
  scanner. O modo de teste ficou ainda mais claramente rotulado (selo +
  cartão tonal), com revisão própria redesenhada (acertos em
  número-herói, dúvidas agrupadas no topo, linhas conectadas) e a
  rolagem única da 0.3.1 preservada.
- **Revisão**: nota como número-herói atualizando ao corrigir, dúvidas
  (em branco/dupla/duvidosa) agrupadas e destacadas no topo com chips
  que rolam até a linha, foto com círculos verde/vermelho/amarelo na
  mesma geometria, linhas conectadas com cor+ícone+texto (✓/✗/?/—),
  alvo de toque de pelo menos 56dp, nome/código editáveis,
  avaliação/versão conferíveis, regras de nota em texto curto,
  discursiva/redação com lançamento manual e critério visível, nota
  final editável, salvar/descartar grandes. Fila de dois cartões na
  mesma foto clara ("Cartão 1 de 2 na foto").
- **Lote**: contador grande pulsando a cada confirmação, aviso de
  cartão repetido mostrando nota anterior e nova antes de
  substituir/manter, partes juntando ao mesmo resultado como antes e
  resumo do lote ao encerrar ("Lote encerrado: N cartões corrigidos",
  dispensável).
- **Resultado e relatório na tela**: detalhe com nota-herói e respostas
  em linhas conectadas; relatório com média em número-herói,
  mediana/menor/maior, distribuição e acerto por questão com barras
  simples, distratores mais marcadas, alunos em linhas conectadas e
  exportações CSV/XLSX/PDF com apresentação nova e mesmo
  conteúdo/formato de antes.
- **Lógica pura nova** em `model/CorrectionLogic.kt` (agrupamento de
  dúvidas, herói da correção, frações de barra, distratores, resumo do
  lote, fila, partes faltantes), coberta por `PhaseR3Test` (19 testes
  novos; 125 no total, os 106 anteriores sem regressão, em especial
  OMR/nota/duplicidade). Ajuda embutida da correção atualizada.


## Redesign Material 3 Expressive — R4 prova impressa (1.0.0)

Plano em `../PLANO_REDESIGN_UI_UX_IMPRESSAO.md`. A R4 traduz a identidade
do app para o papel. **Geometria de leitura do cartão intocada**: centros,
raios, marcadores, QR, letras dentro das bolhas e capacidade/partes são
exatamente os aprovados (provado em teste comparando os temas); o redesign
do cartão é só o entorno. **Modelos antigos e avaliações existentes
renderizam igual**: o novo parâmetro `printTheme` nasce `"classico"` no
JSON antigo e o caminho clássico gera o mesmo HTML/CSS e os mesmos
comandos de desenho de antes. Personalização continua total — tema é
camada de hierarquia sobre os parâmetros, nenhum some. O que entrou:

- **Modelos prontos novos** (sem remover os atuais; nove no total):
  **Expressiva** (novo padrão de avaliação nova; violeta da marca
  `#4B44A6`, sans, 2 colunas), **Expressiva econômica** (preto e branco
  puro, traços finos, mesmas métricas do ENEM atual para empatar
  páginas), **ENEM clássica** (evolução do ENEM, serifada densa) e
  **Escolar acolhedora** (1 coluna, fonte maior, mais respiro). ENEM e
  Escolar atuais ficam exatamente como estavam (tema Clássico); Concurso
  C/E, Fonte ampliada e Alto contraste mantêm os parâmetros e ganham a
  hierarquia nova. Avaliação nova nasce no modelo Expressiva; as já
  gravadas não mudam.
- **Tema impresso configurável** em Aparência (Clássico/Expressiva/
  Econômica/ENEM clássica/Acolhedora) e **margem do corretor**
  configurável (0 = desligada; faixa lateral rotulada nas pautas da
  discursiva), ambos serializados com leitura tolerante.
- **Capa**: faixa de acento, hierarquia título/escola, selo de versão na
  forma-assinatura, caixa de identificação arredondada tonal, instruções
  em bloco tonal claro que fotocopia bem, logo com respiro — respeitando
  elementos ligáveis/reordenáveis e campos configurados.
- **Caderno**: número da questão em selo arredondado, valor discreto,
  seções com faixa de acento, citações com barra lateral, imagens com
  legenda/fonte calmas, equações com respiro, alternativas com letra em
  círculo ecoando o cartão (respeitando o marcador configurado), V/F em
  caixas bem separadas, discursiva com pauta suave e margem do corretor,
  redação com tema em destaque e folhas próprias, cabeçalho/rodapé
  enxutos com régua fina e quebras sem questão órfã feia.
- **Entorno do cartão-resposta**: eyebrow "CARTÃO-RESPOSTA" com réguas de
  acento, identificação em caixa arredondada, selo de versão (e de parte)
  em destaque, blocos tonais claríssimos atrás da matrícula e das colunas
  de questões, exemplo visual certo/errado no rodapé e linha de recorte
  elegante com "✂ recorte aqui" entre 2 cartões — tudo fora da área dos
  marcadores e sem encostar nas bolhas.
- **Professor e relatório impresso**: gabarito limpo com selo de versão,
  resoluções em bloco tonal com respiro, valores destacados; relatório
  com média em número-herói, mediana/mín/máx em cartões tonais,
  distribuição e acerto por questão com barras simples.
- **Regras de impressão**: A4/Carta/Ofício, 1 ou 2 colunas, margens dos
  modelos novos ≥ 14 mm, cor opcional e nunca carregando informação
  sozinha, sem degradê/sombra. Densidade medida na avaliação de exemplo
  (mesmo HTML do app, KaTeX pré-renderizado com Node, PDF com
  WeasyPrint, páginas conferidas visualmente): ENEM atual 7 páginas,
  Expressiva 7 (+0, meta era no máximo +1), Expressiva econômica 7
  (empate), ENEM clássica 7, Escolar acolhedora 10 (fonte maior, 1
  coluna), gabarito separado 2 por folha em 1 página, última página 7,
  professor 7, relatório 2.
- **Lógica/testes**: `PhaseR4Test` (7 testes novos; 132 no total, os 125
  anteriores sem regressão) cobre modelos/padrão, JSON antigo clássico,
  HTML dos temas com clássico sem nenhum elemento novo, relatório com
  herói/barras, geometria do cartão idêntica entre temas com entorno fora
  dos marcadores e leitura sintética fotografada do cartão com o entorno
  novo. Ajuda embutida de modelos atualizada. Fica a R5 (acabamento).

## Build

`./build-apk.sh` compila offline reaproveitando a toolchain em
`~/workspace/android-build/` (Gradle 8.7, AGP 8.6.1, Kotlin 2.2.10,
Compose BOM 2026.05.00, Maven local; o `lintVitalRelease` é pulado
nesta máquina porque as dependências do lint não estão no Maven local), roda os testes JVM, gera os PDFs de
exemplo da avaliação de amostra (se Node e WeasyPrint estiverem
disponíveis) e copia o APK assinado para
`~/workspace/your_files/praveska/Praveska-Redesign-R4-Impressao.apk` (e
`Praveska.apk`, o arquivo atual, o mesmo arquivo). Os PDFs de exemplo incluem a mesma avaliação nos modelos ENEM e Fonte
ampliada, da Fase 3 folha de gabarito separada (2 por folha), última
página do caderno, pilha de cartões pré-impressos da turma de exemplo e
relatório fictício, e da R4 Expressiva aluno/professor, Expressiva
econômica, ENEM clássica, Escolar acolhedora, gabarito separado (2 por
folha), gabarito na última página e relatório novo.
Numa máquina normal com Android Studio, o projeto abre e compila direto.

- Pacote `br.praveska`, versão 1.0.0 (versionCode 14), Android 8+
  (minSdk 26). Única permissão perigosa: câmera, só para o scanner
  (mais `VIBRATE`, permissão normal, para a confirmação do lote).
- Chave de assinatura própria em `.signing/` (fora do código versionável,
  senhas em `signing.properties` ignorado pelo git). **Faça backup dessa
  pasta**: sem ela, uma versão nova não instala por cima desta.

## Limitações honestas

- Testado no aparelho real do João em 2026-12-26: editor,
  pré-visualização, equações e imagens aprovados; salvar/compartilhar
  PDF da 0.2.0 fechava o app e o da 0.2.1 repetia a última folha em
  todas as páginas (ver histórico acima). A correção da 0.2.2 foi
  compilada, assinada e testada na JVM, mas **o reteste gerando o PDF
  no aparelho é a validação final** — o desenho das folhas fora da tela
  pode se comportar diferente em outro aparelho/WebView.
- O PDF salvo/compartilhado é rasterizado a ~300 dpi a partir das folhas
  da pré-visualização (texto não selecionável no arquivo); imprimir pelo
  diálogo do sistema continua vetorial. A paginação da pré-visualização
  (e do arquivo salvo) é calculada por script em folhas A4; a do PDF
  impresso é a do CSS de impressão. Podem diferir em casos de borda
  (questão muito longa, imagem grande).
- O teste de papel (imprimir a folha de gabarito em 100%, preencher com
  caneta e escanear) foi adiado pelo João em 2026-12-26 e continua sendo
  a validação física pendente; a leitura foi provada em tela e em
  simulação.
- Na impressão pelo diálogo do sistema, {pagina}/{total_paginas} do
  cabeçalho/rodapé saem vazios (o CSS de impressão do WebView não conta
  páginas); no PDF salvo/compartilhado a numeração é folha a folha.
- A câmera ao vivo, a captura automática e a fonte importada só o uso no
  aparelho real valida; aqui foi compilado, assinado e testado na JVM.
- Tabelas no texto rico e recorte de imagem ficam para depois; nesta fase
  a imagem entra com tamanho/alinhamento/legenda.
