# Pipeline de Escrita Assistida por IA (READEN)

## 1. Rascunho da Trama Principal (com Âncoras)
Escreva o texto normalmente e insira marcadores `[ANCHOR: ...]` onde um desvio poderá existir:

```text
[ANCHOR: portao_sul]
O vento corta os arcos de pedra na entrada da torre. A noite se aproxima rápido.

[ANCHOR: patio_central]
No centro do pátio, uma porta pesada de ferro bloqueia a escadaria.
```

---

## 2. Rascunho de Desvio (`Side Plot`)
Defina onde o ramo se conecta e se ele retorna (`return_to`) ou avança (`skip_to`):

```yaml
branch_id: arquivo_antigo
attach_after: portao_sul
slot: top              # top | bottom
label: "Investigar o arquivo"
require_flags: []
set_flags: ["has_iron_key"]
return_to: patio_central   # ou skip_to: topo_torre
```

```text
\style{tile_map_1} Entre pergaminhos ressecados, você encontra uma chave de ferro frio sobre a mesa de pedra.
```

---

## 3. Prompt Pronto (Copiar e Colar)
```text
Converta o rascunho principal e os desvios abaixo para o formato READEN v0.3 (`scenes/*.json` e lista `scenes` no `manifest.json`).

REGRAS OBRIGATÓRIAS:
1. Preserve minha prosa EXATAMENTE como escrita (palavra por palavra, pontuação e macros `\style`, `\audio`, `\mapupdate`). Não reescreva nem resuma.
2. Crie IDs de cena curtos e estáveis em snake_case (ex.: `01_portao_sul`).
3. Conecte a trama principal com `next` linear.
4. Conecte cada desvio na cena correspondente ao `[ANCHOR: ...]` via `branches` (`label`, `target`, `slot`), ligando o último nó do desvio ao `return_to` ou `skip_to` via `next`.
5. Ao final, rode `cargo run -- validate ../<pasta_do_livro>` em `engine-rs/` e garanta 0 erros.
```
