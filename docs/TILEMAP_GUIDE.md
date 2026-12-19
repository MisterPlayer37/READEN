# Guia de Tilemaps READEN

## 1. Layout Padrão da Folha (`512x512` px)
- **Dimensão:** `512x512` px (PNG com canal alfa).
- **Grade base:** células de `64x64` px.
- **Sangria (bleed):** mantenha `4px` de margem interna em cada região para evitar serrilhado ao escalar.

Use `templates/starter-book/assets/maps/tilemap_template.png` como gabarito direto no seu editor de imagem.

## 2. Retângulos de Corte (`theme.json` / `styles`)
| Região | X | Y | Largura (`w`) | Altura (`h`) | Uso |
| :--- | :---: | :---: | :---: | :---: | :--- |
| `bg_canvas` | 4 | 4 | 248 | 248 | Fundo da página de leitura |
| `zone_branch_top` | 260 | 4 | 248 | 56 | Zona de toque superior (ramo) |
| `zone_branch_bottom` | 260 | 68 | 248 | 56 | Zona de toque inferior (ramo) |
| `audio_bar_bg` | 260 | 132 | 248 | 56 | Barra compacta de áudio |
| `frame_accent` | 4 | 260 | 184 | 184 | Moldura de destaque (`page_style`) |

## 3. Troca por Nó e Fallback
1. Declare estilos nomeados em `manifest.json -> styles` apontando para seu PNG e retângulos (`bg`, `branch_top`, `branch_bottom`, `audio_bar`, `frame`).
2. Na cena, insira `\style{nome_do_estilo}` no início do texto.
3. **Fallback:** se `\style{...}` ou alguma região estiver ausente, o leitor usa `theme.json` (`manifest.theme`) e, por fim, a paleta padrão do aplicativo.
