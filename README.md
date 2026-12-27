<div align="center">

# 📝 Praveska

### Crie, personalize, imprima e corrija avaliações escolares — tudo no celular, sem conta e sem internet.

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Versão](https://img.shields.io/github/v/release/joaovbelo5/Praveska?style=for-the-badge&color=4B44A6&label=vers%C3%A3o)](https://github.com/joaovbelo5/Praveska/releases)
[![Licença MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-yellow?style=for-the-badge)](LICENSE)
[![Offline](https://img.shields.io/badge/100%25-offline-2ea44f?style=for-the-badge)](#-privacidade-e-seguran%C3%A7a)

**[⬇️ Baixar o APK](https://github.com/joaovbelo5/Praveska/releases/latest)** · [✨ Recursos](#-recursos) · [🔄 Como funciona](#-como-funciona) · [🏗️ Arquitetura](#%EF%B8%8F-arquitetura) · [🛠️ Compilar](#%EF%B8%8F-como-compilar) · [📄 Licença](#-licen%C3%A7a)

</div>

---

O **Praveska** é um aplicativo Android completo para professores montarem provas com acabamento profissional, gerarem o PDF no estilo ENEM, imprimirem com cartão-resposta destacável e corrigirem a turma inteira escaneando os cartões com a câmera do próprio aparelho. Sem conta, sem servidor, sem telemetria: os dados vivem no celular e só saem dele nos arquivos que o professor decide compartilhar.

## 🔄 Como funciona

| Etapa | O que acontece |
|:---:|---|
| ✍️ **Criar** | Monte a avaliação com múltipla escolha, certo/errado, discursivas e proposta de redação, com textos de apoio, imagens e equações matemáticas. |
| 🎨 **Personalizar** | Escolha um modelo pronto ou ajuste cada detalhe da prova impressa, com pré-visualização paginada em tempo real. |
| 🖨️ **Imprimir** | Gere o PDF do aluno, a versão do professor com gabarito e a pilha de cartões-resposta identificados da turma. |
| 📷 **Corrigir** | Aponte a câmera para o cartão preenchido: o app lê as bolhas, identifica aluno e versão pelo QR code e calcula a nota. |
| 📊 **Acompanhar** | Médias da turma, acerto por questão e distratores mais marcados, com exportação em CSV, XLSX e PDF. |

## ✨ Recursos

### ✍️ Editor de avaliações
- **Quatro tipos de questão**: múltipla escolha (2 a 8 alternativas, uma ou mais corretas), certo/errado por itens, discursiva com pauta configurável e redação completa (tema, textos motivadores, rascunho e folha definitiva).
- **Texto rico** com negrito, itálico, listas e citações; imagens da galeria com tamanho, alinhamento, legenda e fonte.
- **Equações matemáticas** em dois modos que editam a mesma equação: LaTeX digitado com paleta de símbolos, ou editor visual de montar frações, raízes, matrizes, somatórios e integrais — prévia ao vivo com KaTeX embutido, 100% offline.
- **Versões embaralhadas A, B, C e D** geradas automaticamente, cada uma com gabarito próprio.
- Salvamento automático contínuo, duplicar, excluir com desfazer e reordenar arrastando.

### 🎨 Prova impressa totalmente personalizável
- **Nove modelos prontos**: Expressiva, Expressiva econômica (preto e branco puro, ideal para fotocópia), ENEM clássica, Escolar acolhedora, fonte ampliada, alto contraste e mais.
- **Motor de modelos em três camadas**: modelo pronto, ajustes comuns e ajuste fino por elemento — página, margens, colunas, tipografia, capa, numeração, alternativas, cabeçalho e rodapé com variáveis, cores e marca d'água.
- Fontes embutidas de licença aberta (Liberation Serif, Liberation Sans e Atkinson Hyperlegible) e importação de fonte própria TTF/OTF.
- Versão do professor com gabarito e resoluções; pré-visualização fiel, folha a folha, antes de imprimir.

### 📷 Cartão-resposta e correção pela câmera
- Cartão gerado automaticamente a partir das questões e da versão, em folha separada destacável ou na última página do caderno, um ou dois por folha A4.
- Identificação por bolhas de matrícula ou cartão pré-impresso com nome e código; QR code identifica avaliação, versão e parte — sem carregar o gabarito.
- **Scanner nativo** com prévia ao vivo, guia de enquadramento, detecção dos marcadores e captura automática; leitura tolerante a perspectiva, iluminação irregular e foto de tela.
- Revisão obrigatória de cada cartão, com foto anotada, dúvidas destacadas e correção manual linha a linha; correção em lote com contador e aviso de cartão repetido.
- Notas automáticas com pesos por questão, pontuação proporcional em múltipla escolha com várias corretas e certo/errado fracionado por item; lançamento manual das discursivas e da redação.

### 🗂️ Organização e relatórios
- **Banco de questões** com busca, tags e filtros por disciplina, série, habilidade e dificuldade.
- **Turmas e alunos** com importação de lista colada ou arquivo CSV, histórico de notas e médias; modo avulso sem cadastro também funciona.
- Relatórios com média, mediana, distribuição de notas, acerto por questão e distratores; exportação em **CSV, XLSX e PDF**.

### 💾 Compartilhamento e backup
- Exportar e importar avaliações (`.praveska`) e modelos (`.praveska-modelo`) por arquivo, com imagens e fontes embutidas.
- **Backup e restauração completos** em arquivo único, com lembrete configurável dentro do app.
- Ajuda embutida pesquisável, primeiro uso guiado, tema claro/escuro e cor do app configurável.

## 🔒 Privacidade e segurança

| | |
|---|---|
| 🌐 **Rede** | O app não faz requisições de rede: não há conta, servidor nem telemetria. |
| 📷 **Permissões** | A única permissão sensível é a câmera, pedida apenas ao abrir o scanner. Sem ela, todo o resto funciona. |
| 🗄️ **Dados** | Avaliações, turmas, notas e configurações ficam no armazenamento do aparelho. |
| 📤 **Saída de dados** | Só nos arquivos que o usuário exporta ou compartilha explicitamente. |

## 🏗️ Arquitetura

O Praveska é um app nativo de módulo único, organizado por responsabilidade:

```
app/src/main/java/br/praveska/
├── model/     Regras de negócio puras e testáveis: questões, embaralhamento,
│              notas, modelos de impressão, banco, backup, relatórios
├── html/      Geração do HTML/CSS da prova impressa
├── eq/        Modelo de equações e conversão para LaTeX
├── scanner/   Geometria do cartão, motor OMR e desenho do cartão-resposta
├── data/      Persistência em SQLite
└── ui/        Telas em Jetpack Compose e exportação de PDF
app/src/main/assets/
├── katex/     KaTeX embutido (JS, CSS e fontes)
└── fonts/     Liberation e Atkinson Hyperlegible embutidas
app/src/test/  Testes automatizados (JVM)
```

### 🧩 Decisões técnicas

- **Kotlin + Jetpack Compose + Material 3**, com sistema de design próprio em Material 3 Expressive: esquema de cor completo gerado de uma cor-semente, formas, tipografia e movimento consistentes em todas as telas.
- **Persistência enxuta**: SQLite direto, sem ORM. Cada entidade (avaliação, modelo, questão do banco, turma, resultado) é uma linha com o JSON completo e versionado da entidade — o mesmo formato usado na exportação por arquivo e no backup, o que torna compartilhamento, restauração e migração simples e seguros. A leitura é tolerante: campos desconhecidos são preservados entre versões.
- **Conteúdo como segmentos**: o enunciado de cada questão é uma lista de segmentos (texto, equação, imagem), serializável e com renderização idêntica na prévia e no PDF.
- **Impressão via HTML/CSS**: a prova é gerada como documento HTML com KaTeX embutido e paginada em folhas; a pré-visualização e o PDF salvo usam exatamente a mesma renderização, e a impressão pelo diálogo do sistema é vetorial.
- **Embaralhamento determinístico**: as versões A–D derivam de uma semente estável (avaliação + versão), então o gabarito de cada versão é sempre reproduzível e o cartão-resposta gerado corresponde à prova impressa.
- **Motor OMR próprio**: detecção dos quatro marcadores do cartão, correção de perspectiva para um espaço de coordenadas normalizado, amostragem das bolhas em anel (imune à letra impressa dentro da bolha) e classificação em marcada, em branco, dupla ou duvidosa, com validação geométrica rigorosa contra falsos cartões. QR code com ZXing.
- **Sem dependências pesadas**: XLSX gerado no aparelho com OOXML mínimo escrito à mão, ícones próprios em vetor, fontes e KaTeX embutidos nos assets. O APK fica em torno de 13 MB.

### 🧪 Testes

Mais de **130 testes automatizados** na JVM cobrem embaralhamento mantendo a alternativa correta, cálculo de notas com pesos e frações, geometria e capacidade do cartão-resposta, leitura OMR sintética (perspectiva, gradiente, ruído, dupla, branco, duvidosa, dois cartões por folha), ida e volta completa gerar cartão → preencher → ler → corrigir, backup e restauração, exportação e importação de arquivos, modelos de impressão e geração de relatórios.

## 🛠️ Como compilar

**Pré-requisitos**: Android Studio recente ou JDK 17+ com o Android SDK (API 35).

```bash
git clone https://github.com/joaovbelo5/Praveska.git
cd Praveska
./gradlew assembleDebug
```

| Item | Valor |
|---|---|
| 📦 Pacote | `br.praveska` |
| 📱 Android mínimo | 8.0 (API 26) |
| 🎯 Android alvo | API 35 |
| 🔢 Versão | 1.0.0 |
| 🐘 Gradle | 8.7 |
| 🤖 Android Gradle Plugin | 8.6.1 |
| 💜 Kotlin | 2.2.10 |

A assinatura de release lê as credenciais de um arquivo `signing.properties` local, que não faz parte do repositório. Para gerar um APK instalável sem ele, use a variante `assembleDebug`.

## ⬇️ Instalação

Baixe o `Praveska.apk` na [página de releases](https://github.com/joaovbelo5/Praveska/releases/latest) e abra o arquivo no celular. Como a instalação é fora da Play Store, o Android vai pedir a permissão de **fontes desconhecidas** na primeira vez. Requer Android 8.0 ou superior.

> 💡 **Dica de campo**: antes da primeira prova valendo nota, faça o teste completo uma vez — imprima o cartão-resposta em 100% (sem "ajustar à página"), preencha com caneta e escaneie. É a validação recomendada para qualquer sistema de correção por leitura óptica.

## ⚠️ Limitações conhecidas

- O PDF salvo ou compartilhado é gerado a partir das folhas da pré-visualização em alta resolução, então o texto não é selecionável no arquivo; imprimir pelo diálogo do sistema gera PDF vetorial.
- Tabelas no texto rico e recorte de imagem ainda não estão disponíveis.

## 📚 Licenças de terceiros

| Componente | Licença |
|---|---|
| [KaTeX](https://katex.org) | MIT — `app/src/main/assets/katex/LICENSE-MIT.txt` |
| Liberation Fonts | SIL Open Font License — `app/src/main/assets/fonts/` |
| Atkinson Hyperlegible | SIL Open Font License — `app/src/main/assets/fonts/` |
| [ZXing](https://github.com/zxing/zxing) | Apache License 2.0 |

## 📄 Licença

Este projeto é distribuído sob a **licença MIT**. Veja o arquivo [LICENSE](LICENSE) para o texto completo.

<div align="center">

Feito para professores que querem a prova pronta, impressa e corrigida — sem sair do celular. 🍎

</div>
