# READEN — Leitura 2.0

![Status](https://img.shields.io/badge/status-Beta-blue)
![Formato](https://img.shields.io/badge/formato-.readen%20v0.3-emerald)
![Engine](https://img.shields.io/badge/CLI-Rust-orange)
![Android](https://img.shields.io/badge/Android-Jetpack%20Compose-3DDC84)

> Um sistema de leitura imersiva e formato aberto pensado para **acessibilidade cognitiva**, **TDAH** e **baixa visualização mental (afantasia)** — sem transformar livros em jogos cheios de botões.

---

## O que é o READEN?

O **Projeto READEN** propõe uma experiência literária contínua onde texto, espaço, áudio e estética trabalham juntos de forma discreta e opcional.

Diferente de livros-jogo tradicionais ou *visual novels* pesadas, o READEN trata cada obra como um **grafo estático de nós (`from/to`)** empacotado em um arquivo `.readen` (ZIP declarativo), lido por um aplicativo leve, offline e focado em concentração:

- **Navegação tátil invisível:** `20%` à esquerda volta no histórico real; `40%` à direita avança linearmente. Sem setas poluindo a leitura.
- **Paginação reativa (`v0.1.5-beta`):** cenas longas são fatiadas automaticamente em blocos paginados (*Paged* por padrão) de acordo com tela, tamanho de fonte e espaçamento — preservando âncoras, restaurando o bloco exato ao voltar de ramificações e ocultando escolhas até o último bloco da cena (com opção *Rolagem contínua* no menu).
- **Formatação inline rica:** suporte a `**negrito**`, `*itálico*`, `__sublinhado__`, `^título^` e equivalentes LaTeX (`\textbf{}`, `\textit{}`, `\underline{}`) diretamente nos blocos de texto.
- **Menu sem conflito de rolagem:** deslizar para baixo a partir da faixa superior (~64dp) abre o menu de leitura em qualquer ponto do capítulo (com menu rolável também no `android-legacy/` API 19).
- **Bifurcações discretas:** desvios e *side quests* aparecem como zonas de toque sutis no topo/base (preenchidas com o *tilemap* do cenário), permitindo explorar caminhos alternativos sem quebrar o ritmo da história principal.
- **Atlas Vivo controlado por texto:** um mapa com *pan/zoom* em tela cheia que evolui conforme você avança na leitura — cidades queimam, rotas se revelam e estruturas mudam de estado a partir de eventos na própria prosa.
- **Estímulos sob controle do leitor:** player de áudio minimalista em barra fina, transcrição oculta por padrão e opção de ligar/desligar áudio e *Modo Livre* pelo menu.
- **Temas `.readentheme` e dois arquivos:** pacotes autocontidos (`theme.json`, opcional `tilemap.png` e fontes open-source) com alternância direta entre **Padrão do livro** e **Personalizado**.

---

## Estrutura do Repositório

```text
READEN/
├── android/               # Leitor moderno (Kotlin, Jetpack Compose, Material 3, minSdk 26)
├── android-legacy/        # Port experimental para e-readers antigos (Android 4.4.2, 32-bit)
├── engine-rs/             # readen-cli em Rust (validador, empacotador e compilador build-md)
├── spec/                  # Especificações do formato (.readen v0.1 / v0.2 / v0.3 e macros)
├── docs/                  # Guias de escrita (WRITING_GUIDE.md) e tilemaps (TILEMAP_GUIDE.md)
├── templates/             # Livro-modelo (starter-book/) e template de autoria assistida
└── src-book/              # Obras de demonstração e testes (demo/, theme-test/)
```

---

## Macros de Leitura (estilo LaTeX)

Em vez de espalhar lógica no aplicativo, o autor escreve **macros declarativas** diretamente no manuscrito. Leitores mais antigos ignoram macros desconhecidas com aviso (sem travar), garantindo compatibilidade independente entre livros e aplicativo:

| Macro | Função | Exemplo |
| :--- | :--- | :--- |
| `\style{id}` | Troca o conjunto visual / *tilemap* da cena | `\style{tile_map_castle_3}` |
| `\audio{arquivo}{modo}` | Associa áudio (`ambient`, `voice`, `sfx`) | `\audio{wind_loop}{ambient}` |
| `\mapupdate{entidade}{estado}` | Atualiza um elemento no Atlas Vivo | `\mapupdate{tower_alquimist}{tower_alquimist_destroyed}` |
| `\img{caminho}` | Exibe imagem inline redimensionada automaticamente | `\img{assets/img/brasao.webp}` |
| `\spoilerimg{caminho}` | Botão discreto no texto que abre a imagem em tela cheia | `\spoilerimg{assets/img/mapa_secreto.png}` |

---

## Como escrever e empacotar uma história

Você não precisa editar dezenas de arquivos JSON na mão. O fluxo recomendado permite escrever **100% do livro em um único arquivo Markdown (`.md`)**:

```markdown
## @scene patio_sul
@title: Portão Sul
@branch_top: arquivo_secreto

\style{tile_map_1}
\audio{wind_loop}{ambient}

O vento corta os arcos de pedra na entrada da Torre de Cinzas. Ao longe, o sino da guarda bate uma vez.

\mapupdate{tower_alquimist}{tower_alquimist_destroyed}
```

### Comandos do `readen-cli`

Dentro da pasta `engine-rs/`:

```bash
# Compilar um manuscrito único (.md) para um pacote .readen validado
cargo run -- build-md ../templates/starter-book/manuscript.md ../templates/starter-book ../dist/meu-livro.readen

# Validar uma pasta de livro (nós, ramificações, macros e assets)
cargo run -- validate ../src-book/demo

# Empacotar uma pasta já estruturada
cargo run -- pack ../src-book/demo ../dist/demo.readen

# Empacotar com pacote complementar .readenassets (mídia separada com SHA-256)
cargo run -- pack ../src-book/demo ../dist/demo.readen --split-assets

# Rodar os testes do validador
cargo test
```

### Otimização de Mídia e Catálogos Separados (`v0.1.5-beta`)

- **Imagens WebP:** execute `./tools/optimize_assets_webp.sh <pasta_img> [qualidade]` para converter `.png`/`.jpg` em `.webp`.
- **Áudio API 19:** para compatibilidade com Android 4.4.2 (`android-legacy/`), prefira `.m4a` (AAC-LC mono, `ffmpeg -i in.wav -c:a aac -ac 1 -b:a 64k out.m4a`).
- **Pacotes `.readenassets` e branches de catálogo:** livros podem separar mídia em `.readenassets` (`spec/READEN_ASSETS_SPEC.md`); catálogos estáticos ficam isolados em `library-books`, `library-themes` e opcionalmente `library-assets`, sempre 100% *opt-in*.

### Compilar o leitor Android

Dentro da pasta `android/`:

```bash
./gradlew assembleDebug
```

O APK de debug será gerado em `android/app/build/outputs/apk/debug/app-debug.apk`.

### Conversão de EPUB / PDF para `.readen` (`tools/readen-convert/`)

Os aplicativos Android não embutem parsers de EPUB/PDF — toda conversão acontece fora do leitor, gerando pacotes `.readen` validados:

```bash
# Extração determinística para workspace intermediário (out/<slug>/)
python3 tools/readen-convert/convert.py livro.epub --pack

# Fluxo com manifesto de limpeza para IA + validação limitada via readen-cli
python3 tools/readen-convert/ai_convert.py livro.pdf --pack
```

- **Workspace intermediário (`out/<slug>/`):** gera `manuscript.md`, `manifest.json`, `assets/img/` (imagens deduplicadas) e `import-report.json` (páginas com tabelas/formulários, anúncios suspeitos ou necessidade de OCR).
- **Quarentena de fontes:** fontes embutidas no EPUB são isoladas automaticamente em `out/<slug>/quarantine_fonts/` e nunca entram no `.readen` ou `.readentheme`.

---

## Documentação

- [`docs/WRITING_GUIDE.md`](docs/WRITING_GUIDE.md) — Guia prático de escrita em `.md` único e uso das macros.
- [`docs/TILEMAP_GUIDE.md`](docs/TILEMAP_GUIDE.md) — Padrão de grade, sangria e recortes para temas em `tilemap.png`.
- [`spec/`](spec/) — Especificação técnica do contêiner `.readen` e do subconjunto de macros.
- [`templates/starter-book/`](templates/starter-book/) — Esqueleto pronto para duplicar e testar sua primeira história.

---

## Status do Projeto

O READEN está em fase **Beta**.
- **Estável:** `readen-cli` (`validate`, `pack`, `build-md`), especificação v0.2/v0.3 e leitor Android moderno (`android/`).
- **Experimental:** suporte ao `android-legacy/` (Android 4.4.2 / 32-bit), pausado enquanto a experiência principal é refinada nos dispositivos atuais.

Contribuições com **novos temas**, **histórias de demonstração**, testes em diferentes telas e melhorias no leitor são muito bem-vindas!

---

## Licença

Distribuído sob a licença definida no arquivo `LICENSE` deste repositório.