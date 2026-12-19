# READEN Package & Inline Tag Specification (v0.3)

## 1. Overview
READEN v0.3 extends v0.2 with **inline prose tags** and **per-node tilemap styles** (`styles` in `manifest.json`), while remaining backward-compatible with v0.1 and v0.2 packages.

---

## 2. Inline Tags in Text Blocks
Text blocks (`{"type": "text", "text": "..."}`) may embed inline directives that are stripped from displayed prose by the reader:
- `@style(<style_id>)` — Applies `manifest.styles[<style_id>]` (or `manifest.tilemaps[<style_id>]`) to the current node.
- `@map(<entity_id>, <asset_state>)` — Swaps a Living Atlas entity state in `manifest.map_atlas.entities`.
- `@audio(<src>, <mode>)` — Triggers an inline audio cue (`mode`: `"ambient" | "voice" | "sfx"`).

Example:
```json
{
  "type": "text",
  "text": "@style(tile_map_castle_3) @map(tower_alquimist, tower_alquimist_destroyed) O farol de brasas colapsa em chamas."
}
```

---

## 3. `manifest.json` `styles` Schema
```json
"styles": {
  "tile_map_1": {
    "tilemap": "assets/theme/tilemap_1.png",
    "palette": {
      "background": "#ECE8DF",
      "text": "#1D1B18",
      "accent": "#5A4A3A",
      "audio_bar": "#DFD9CC"
    },
    "regions": {
      "bg": { "x": 0, "y": 0, "w": 64, "h": 64 },
      "branch_top": { "x": 64, "y": 0, "w": 64, "h": 24 },
      "branch_bottom": { "x": 64, "y": 24, "w": 64, "h": 24 },
      "audio_bar": { "x": 0, "y": 64, "w": 64, "h": 24 }
    }
  }
}
```

### Style Resolution Fallback
1. Node `@style(<id>)` -> `manifest.styles[<id>]`
2. Book `manifest.theme` / `manifest.theme_file`
3. App default palette

---

## 4. Cover Declaration & N-Order TOC
- **Cover (`is_cover: true` / `manifest.cover`)**:
  - Always page 0 (`entry_scene: "cover"` in `build-md`), linking linearly via `next` to the first story node.
  - **Strictly forbids branches**: `branches` and `choices` MUST be empty on the cover scene (validation fails otherwise).
- **Auto-generated TOC (`toc.json`)**:
  - `order = 0` (`Linha Principal`): linear `next` chain starting from the first story node.
  - `order = k` (`k >= 1`, `Ramificações — Ordem k`): unvisited nodes reached via `branches`/`choices` from `order = k - 1` nodes (plus their linear `next` chains), guarded against cycles.

## 5. Validation Invariants (v0.3)
All v0.2 invariants apply, plus:
1. `format_version` must be `"0.1"`, `"0.2"`, or `"0.3"`.
2. Every `tilemap` path in `manifest.styles` / `manifest.tilemaps` must be a safe relative path and exist on disk; every region rect must have `w > 0` and `h > 0`.
3. Every `@style(<id>)` tag must reference a defined key in `manifest.styles` or `manifest.tilemaps`.
4. Every `@map(<entity>, <state>)` tag must reference a valid entity and state in `manifest.map_atlas`.
5. Every `@audio(<src>, <mode>)` tag must reference an existing audio file and valid mode (`ambient`, `voice`, `sfx`).
