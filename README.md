# Praveska

**Crie, personalize, imprima e corrija avaliações escolares — tudo no celular, sem conta e sem internet.**

O Praveska é um aplicativo Android completo para professores montarem provas com acabamento profissional, gerarem o PDF no estilo ENEM, imprimirem com cartão-resposta destacável e corrigirem a turma inteira escaneando os cartões com a câmera do próprio aparelho. Os dados ficam só no celular: não há conta, não há servidor e nenhuma informação sai do aparelho, exceto nos arquivos que o professor decide compartilhar.

## O ciclo completo

1. **Criar** — monte a avaliação com questões de múltipla escolha, certo/errado, discursivas e proposta de redação completa, com textos de apoio, imagens e equações matemáticas.
2. **Personalizar** — escolha um modelo pronto ou ajuste cada detalhe da prova impressa: capa, colunas, fontes, cores, cabeçalho, rodapé e muito mais, com pré-visualização paginada em tempo real.
3. **Gerar e imprimir** — exporte o PDF do aluno, a versão do professor com gabarito e resoluções, e a pilha de cartões-resposta da turma, já identificados por nome ou matrícula.
4. **Corrigir pela câmera** — aponte o celular para o cartão preenchido: o app lê as bolhas, identifica aluno e versão pelo QR code, calcula a nota e mostra a revisão para conferência, um cartão atrás do outro.
5. **Acompanhar** — veja médias da turma, acerto por questão e alternativas mais marcadas, e exporte os resultados em planilha ou PDF.

## Principais recursos

### Editor de avaliações
- Quatro tipos de questão: **múltipla escolha** (2 a 8 alternativas, uma ou mais corretas), **certo/errado** por itens, **discursiva** com pauta configurável e **redação** completa (tema, textos motivadores, folha de rascunho e folha definitiva).
- Texto rico com negrito, itálico, listas e citações; imagens da galeria com tamanho, alinhamento, legenda e fonte.
- **Equações matemáticas** em dois modos que editam a mesma equação: LaTeX digitado com paleta de símbolos, ou editor visual de montar frações, raízes, matrizes, somatórios e integrais, com prévia ao vivo renderizada pelo KaTeX embutido, 100% offline.
- **Versões embaralhadas A, B, C e D** geradas automaticamente, com gabarito próprio para cada versão.
- Salvamento automático contínuo, duplicar, excluir com desfazer e reordenar questões arrastando.

### Prova impressa totalmente personalizável
- Nove modelos prontos, incluindo **Expressiva**, **Expressiva econômica** (preto e branco puro, ideal para fotocópia), **ENEM clássica** e **Escolar acolhedora**, além de fonte ampliada e alto contraste para acessibilidade.
- Motor de modelos em três camadas: modelo pronto, ajustes comuns e ajuste fino por elemento — página, margens, colunas, tipografia, capa, numeração, alternativas, cabeçalho e rodapé com variáveis, cores e marca d'água.
- Fontes embutidas de licença aberta (Liberation Serif, Liberation Sans e Atkinson Hyperlegible) e importação de fonte própria TTF/OTF.
- Versão do professor com gabarito e resoluções, e pré-visualização fiel folha a folha antes de imprimir.

### Cartão-resposta e correção pela câmera
- Cartão gerado automaticamente a partir das questões e da versão da prova, em folha separada destacável ou na última página do caderno, um ou dois por folha A4.
- Identificação por bolhas de matrícula ou cartão pré-impresso com nome e código do aluno; QR code identifica avaliação, versão e parte, sem carregar o gabarito.
- Scanner nativo com prévia ao vivo, guia de enquadramento, detecção dos marcadores e captura automática; leitura tolerante a perspectiva, iluminação irregular e foto de tela.
- Revisão obrigatória de cada cartão, com foto anotada, dúvidas destacadas e correção manual linha a linha. Correção em lote com contador, aviso de cartão repetido e resumo ao encerrar.
- Notas automáticas com pesos por questão, pontuação proporcional em múltipla escolha com várias corretas e certo/errado fracionado por item; lançamento manual das discursivas e da redação.

### Organização e relatórios
- **Banco de questões** com busca, tags e filtros por disciplina, série, habilidade e dificuldade; insira questões em qualquer avaliação como cópia independente.
- **Turmas e alunos** com importação de lista colada ou arquivo CSV, histórico de notas por aluno e médias por turma. Também funciona em modo avulso, sem cadastro.
- Relatórios com média, mediana, distribuição de notas, percentual de acerto por questão e distratores mais marcados; exportação em **CSV, XLSX e PDF**.

### Compartilhamento e segurança dos dados
- Exportar e importar avaliações (`.praveska`) e modelos (`.praveska-modelo`) por arquivo, com imagens e fontes embutidas — ideal para trocar provas com colegas.
- **Backup e restauração completos** em arquivo único, com lembrete configurável dentro do app. Trocar de celular é restaurar o backup.
- Ajuda embutida pesquisável, primeiro uso guiado, tema claro/escuro e cor do app configurável.

## Privacidade

O Praveska foi feito para funcionar sem rede: não pede conta, não tem servidor, não coleta telemetria e não envia dados para lugar nenhum. A única permissão sensível é a **câmera**, pedida apenas ao abrir o scanner do cartão-resposta; sem ela, todo o resto do aplicativo funciona normalmente. Avaliações, turmas, notas e configurações vivem no armazenamento do próprio aparelho e só saem dele nos arquivos que o usuário exporta ou compartilha.

## Tecnologia

- **Kotlin + Jetpack Compose + Material 3**, com sistema de design próprio em Material 3 Expressive.
- Android 8 ou superior (`minSdk 26`), pacote `br.praveska`.
- Persistência em SQLite com entidades serializadas em JSON versionado — o mesmo formato da exportação por arquivo, o que torna backup, compartilhamento e migração simples e seguros.
- Renderização da prova em HTML/CSS com **KaTeX** embutido nos assets, gerando prévia paginada e PDF no próprio aparelho.
- Leitura do cartão-resposta por motor OMR próprio, com detecção de marcadores, correção de perspectiva e classificação de bolhas marcada, em branco, dupla ou duvidosa; QR code com ZXing.
- Mais de 130 testes automatizados cobrindo embaralhamento, notas, geometria e leitura do cartão, backup, modelos e exportações.

## Estrutura do projeto

```
app/src/main/java/br/praveska/
├── model/     Regras de negócio: questões, notas, modelos, banco, backup, ajuda
├── html/      Geração do HTML da prova impressa
├── eq/        Modelo e edição de equações
├── scanner/   Geometria, leitura OMR e desenho do cartão-resposta
├── data/      Persistência em SQLite
└── ui/        Telas em Jetpack Compose e exportação de PDF
app/src/main/assets/
├── katex/     KaTeX embutido (JS, CSS e fontes)
└── fonts/     Liberation e Atkinson Hyperlegible embutidas
app/src/test/  Testes automatizados
```

## Como compilar

Abra o projeto no Android Studio e compile normalmente, ou use o Gradle pela linha de comando:

```
./gradlew assembleRelease
```

A assinatura de release lê as credenciais de um arquivo `signing.properties` local, que não faz parte do repositório. Sem ele, compile a variante de depuração com `./gradlew assembleDebug`.

## Estado do projeto

Versão **1.0.0**. O aplicativo passou por fases de construção e redesign com testes em aparelho real: editor, pré-visualização, equações, imagens, geração de PDF e leitura do cartão em tela foram validados em uso. A validação física completa — imprimir o cartão em 100%, preencher com caneta e escanear — é o teste de campo recomendado antes do primeiro uso em prova valendo nota, como em qualquer sistema de correção por leitura óptica.

Limitações conhecidas: o PDF salvo ou compartilhado é gerado a partir das folhas da pré-visualização em alta resolução, então o texto não é selecionável no arquivo; imprimir pelo diálogo do sistema gera PDF vetorial. Tabelas no texto rico e recorte de imagem ainda não estão disponíveis.

## Licenças de terceiros

- **KaTeX** — licença MIT, em `app/src/main/assets/katex/LICENSE-MIT.txt`.
- **Liberation Fonts** e **Atkinson Hyperlegible** — SIL Open Font License, licenças em `app/src/main/assets/fonts/`.
- **ZXing** — Apache License 2.0.
