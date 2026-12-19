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
- **Bifurcações discretas:** desvios e *side quests* aparecem como zonas de toque sutis no topo/base (preenchidas com o *tilemap* do cenário), permitindo explorar caminhos alternativos sem quebrar o ritmo da história principal.
- **Atlas Vivo controlado por texto:** um mapa com *pan/zoom* em tela cheia que evolui conforme você avança na leitura — cidades queimam, rotas se revelam e estruturas mudam de estado a partir de eventos na própria prosa.
- **Estímulos sob controle do leitor:** player de áudio minimalista em barra fina, transcrição oculta por padrão e opção de ligar/desligar áudio e *Modo Livre* pelo menu de gesto (deslizar para baixo no centro da tela).
- **Temas da comunidade em dois arquivos:** `theme.json` (paleta, tipografia e *fallback*) + `tilemap.png` (grade com sangria para fundo, bordas e zonas de toque).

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

# Rodar os testes do validador
cargo test
```

### Compilar o leitor Android

Dentro da pasta `android/`:

```bash
./gradlew assembleDebug
```

O APK de debug será gerado em `android/app/build/outputs/apk/debug/app-debug.apk`.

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