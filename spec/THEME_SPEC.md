# READEN Two-File Theme Specification

A READEN v0.2 book can define an external two-file theme (`theme.json` + a `tilemap` image asset) via `"theme_file": "theme.json"` in `manifest.json` (alongside or instead of inline `"theme"`).

## 1. `theme.json` Schema
```json
{
  "id": "parchment-tiles",
  "palette": {
    "background": "#F4EFE6",
    "text": "#231F1B",
    "accent": "#7A3E26",
    "surface": "#EAE2D3",
    "border": "#8C7A65"
  },
  "font_family": "serif",
  "fallback_style": "default",
  "tilemap": {
    "src": "assets/theme/tilemap.png",
    "regions": {
      "background": { "x": 0, "y": 0, "w": 64, "h": 64 },
      "button": { "x": 64, "y": 0, "w": 64, "h": 32 },
      "frame": { "x": 64, "y": 32, "w": 64, "h": 32 }
    }
  }
}
```

### Fields
- `id` (`string`, required): Theme identifier.
- `palette` (`object`, required): Hex color tokens (`background`, `text`, `accent`, optional `surface`, `border`).
- `font_family` (`string`, optional): Default font (`"sans" | "serif" | "mono"`).
- `font_file` (`string`, optional): Relative path to a `.ttf` or `.otf` font inside `assets/fonts/` (e.g. `assets/fonts/Tinos-Regular.ttf`). Prefer open-source metric clones (`Arimo`, `Tinos`, `Liberation`) over proprietary fonts. Readers may override this in settings.
- `fallback_style` (`string`, optional): Fallback style identifier when a scene's `page_style` is not overridden by the theme.
- `tilemap` (`object`, optional):
  - `src` (`string`, required): Relative path to the tilemap image (e.g., PNG).
  - `regions` (`object`, required): Named rectangles `{ x, y, w, h }` in pixels (`w > 0`, `h > 0`) for `"background"`, `"button"`, `"frame"`, etc.

## 2. Fallback Behavior
- If a scene specifies `page_style` not explicitly styled by the theme, the reader applies the theme's `fallback_style` / accent highlight card.
- If `tilemap` or a specific region is absent, the reader falls back cleanly to `palette` colors.

## 3. `.readentheme` Standalone Package Format
A `.readentheme` file is a self-contained ZIP archive for distributing community themes:
- `theme.json` (required, at archive root)
- Optional `tilemap.png` (or path referenced by `tilemap.src`)
- Optional open-source `fonts/*.ttf` or `fonts/*.otf` (referenced by `font_file`)

Pack and validate via:
```bash
readen-cli pack-theme <theme_dir> -o <name>.readentheme
```
