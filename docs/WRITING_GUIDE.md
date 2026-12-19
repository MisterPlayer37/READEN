# Guia de Escrita READEN

## 1. Estrutura de um Livro
Todo livro READEN é uma pasta com:
- `manifest.json`: metadados (`id`, `title`, `author`, `entry_scene`), lista de `scenes`, `theme_file` (ou `theme`), `styles` e `map_atlas`.
- `scenes/*.json`: nós da história conectados por:
  - `next`: caminho linear principal (toque na borda direita).
  - `branches`: desvios opcionais (`slot`: `"top"` ou `"bottom"`), com `require_flags` e `time_gate` opcionais.
- `assets/`: áudios (`.wav`/`.ogg`) e mapas/tilemaps (`.svg`/`.png`).

## 2. Macros de Leitura (Estilo LaTeX)
Dentro de blocos `"type": "text"`, use macros determinísticas (removidas do texto exibido):
- `\style{<id>}` — Aplica um estilo/tilemap definido em `manifest.styles` apenas para aquele nó.
- `\audio{<caminho>}{<modo>}` — Dispara áudio inline (`ambient`, `voice` ou `sfx`).
- `\mapupdate{<entidade>}{<estado>}` — Atualiza o sprite/camada de uma entidade no `map_atlas`.

**Escapamento:** use `\\` para barra literal e `\{` / `\}` para chaves literais.
**Compatibilidade:** com `"compat_lenient": true` no `manifest.json`, macros desconhecidas geram apenas um aviso no validador e são ignoradas com segurança no leitor.

## 3. Dicas Ergonômicas
- **Fluxo linear primeiro:** escreva a espinha dorsal usando `next`; use `branches` apenas para desvios reais.
- **Desvios que retornam:** faça cenas secundárias convergirem de volta ao nó principal via `next`.
- **Atlas vivo reutilizável:** mantenha o `base_svg` fixo e troque apenas estados pequenos (ex.: `off` -> `on`).

## 4. Fluxo Assistido por IA (3 Passos)
1. **Rascunho linear:** escreva a história principal em prosa corrida e marque pontos de desvio com `[ANCHOR: nome_do_ponto]`.
2. **Segmentação pela IA:** peça à IA para fatiar o texto em `scenes/*.json` com IDs estáveis e links `next` lineares, **preservando sua prosa palavra por palavra** (sem reescrever ou resumir).
3. **Ramos paralelos (`side plots`):** escreva desvios em separado definindo `attach_after` (âncora de origem), `slot` (`top`/`bottom`) e destino final:
   - **Convergente (`return_to`):** o desvio volta para a linha principal.
   - **Salto (`skip_to`):** o desvio pula cenas adiante ou leva a um final alternativo.

Use o modelo pronto em `templates/authoring-pipeline.md`.

## 5. Escrita em Arquivo Único (`.md`) + `build-md`
Se preferir escrever o livro inteiro em um único Markdown (`templates/starter-book/manuscript.md`), use cabeçalhos `## @scene <id>` com metadados opcionais (`@title:`, `@next:`, `@branch_top:`, `@branch_bottom:`, `@page_style:`, `@set_flags:`, `@ending: true`). Se `@next:` for omitido, a cena liga automaticamente para a próxima cena do arquivo.

```bash
cd engine-rs
cargo run -- build-md ../templates/starter-book/manuscript.md ../templates/starter-book ../dist/starter-from-md.readen
```

## 6. Validar e Empacotar
```bash
cd engine-rs
cargo run -- validate ../templates/starter-book
cargo run -- pack ../templates/starter-book ../dist/meu-livro.readen
```
