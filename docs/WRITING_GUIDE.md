# Guia de Escrita READEN

## 1. Fluxo Principal: Manuscrito Único (`.md`)
Escreva o livro inteiro em um único arquivo Markdown (como [`templates/starter-book/manuscript.md`](../templates/starter-book/manuscript.md)).
Opcionalmente, declare uma **capa** no topo (`@cover_title:`, `@cover_subtitle:`, `@cover_author:`, `@cover_image:`, `@cover_style:`), que será sempre a página 0 (sem ramificações) e apontará para a primeira cena.
Use `## @scene <id>` para cada cena; se `@next:` for omitido, a cena liga automaticamente para a próxima cena do arquivo. O índice (`toc.json`) é gerado automaticamente por ordem de ramificação (`Linha Principal` = ordem 0, desvios = ordem 1..N).

```markdown
## @scene 01_inicio
@title: Cena 1 — Início
@next: 03_continuacao
@branch_top: Explorar o desvio -> 02_desvio

\style{starter_style} \audio{assets/audio/sample_ambient.wav}{ambient} Texto principal da cena.

## @scene 02_desvio
@title: Cena 2 — Desvio
@set_flags: visited_detour

Texto do desvio (auto-next para a cena seguinte).

## @scene 03_continuacao
@title: Cena 3 — Fim
@page_style: highlight_default
@ending: true

\mapupdate{beacon}{on} Texto final da história.
```

Diretivas opcionais por cena: `@title:`, `@next:` (ou `@next: none`), `@branch_top:`, `@branch_bottom:`, `@page_style:`, `@set_flags:` e `@ending: true`.

## 2. Macros de Leitura (Estilo LaTeX)
Dentro da prosa, use macros determinísticas (removidas do texto exibido):
- `\style{<id>}` — Aplica um estilo/tilemap de `manifest.styles` apenas na cena atual.
- `\audio{<caminho>}{<modo>}` — Dispara áudio inline (`ambient`, `voice` ou `sfx`).
- `\mapupdate{<entidade>}{<estado>}` — Atualiza um sprite/camada no `map_atlas`.
- `\img{<caminho>}` (ou `\img{<caminho>}{<legenda>}`) — Exibe imagem inline redimensionada automaticamente.
- `\spoilerimg{<caminho>}` (ou `\spoilerimg{<caminho>}{<rótulo>}`) — Exibe um botão discreto que abre a imagem em tela cheia com zoom/pan.

**Escapamento:** `\\` para barra literal e `\{` / `\}` para chaves literais.
**Compatibilidade:** com `"compat_lenient": true` no `manifest.json`, macros desconhecidas geram apenas aviso no validador e são ignoradas com segurança no leitor.

## 3. Compilar, Validar e Empacotar
```bash
cd engine-rs
# Compila o .md para scenes/*.json, valida e gera o .readen
cargo run -- build-md ../templates/starter-book/manuscript.md ../templates/starter-book ../dist/meu-livro.readen

# Validar ou empacotar manualmente uma pasta já compilada
cargo run -- validate ../templates/starter-book
cargo run -- pack ../templates/starter-book ../dist/meu-livro.readen
```

## 4. Fluxo Assistido por IA e Formato Avançado (`scenes/*.json`)
- Para dividir rascunhos longos com IA preservando a prosa intacta, veja [`templates/authoring-pipeline.md`](../templates/authoring-pipeline.md).
- O formato em pasta (`manifest.json` + `scenes/*.json` + `assets/`) é gerado automaticamente pelo `build-md` e pode ser editado diretamente para casos avançados (ex.: múltiplos blocos de áudio com `transcript` ou `time_gate`).
- **Fontes customizadas (`font_file`):** temas podem embutir fontes `.ttf`/`.otf` em `assets/fonts/`. Prefira clones métricos open-source (ex.: `Arimo`/`Liberation Sans`, `Tinos`/`Liberation Serif`) em vez de fontes proprietárias. Leitores sempre podem desativar `"Usar fonte do livro"` no menu.
