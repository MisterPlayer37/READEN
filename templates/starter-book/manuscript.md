@cover_title: Livro Modelo READEN
@cover_subtitle: Edição de Demonstração
@cover_author: Seu Nome

## @scene 01_inicio
@title: Cena 1 — Início
@next: 03_continuacao
@branch_top: Explorar o desvio opcional -> 02_desvio

\style{starter_style} \audio{assets/audio/sample_ambient.wav}{ambient} Substitua este parágrafo pelo início da sua história. Toque na borda direita para avançar ou na zona superior para explorar o desvio.

## @scene 02_desvio
@title: Cena 2 — Desvio
@set_flags: visited_detour

Este é um nó secundário opcional. Ao avançar na borda direita, o leitor retorna ao fluxo principal.

## @scene 03_continuacao
@title: Cena 3 — Continuação
@page_style: highlight_default
@ending: true

\mapupdate{beacon}{on} Esta cena demonstra a atualização do atlas vivo e o destaque de página. Edite ou adicione novos nós neste arquivo.
