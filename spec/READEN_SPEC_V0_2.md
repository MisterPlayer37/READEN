# READEN Package & Node Graph Specification (v0.2)

## 1. Overview & Navigation Model
READEN v0.2 models interactive books as a **static node graph (`from/to`)** with linear reading (`back` / `next`) and optional branch exits:
- **Left edge zone**: Back (history stack).
- **Right edge zone**: Next (`scene.next` linear forward).
- **Top / Bottom blue zones**: Optional branch exits (`scene.branches` with `slot`: `"top"`, `"bottom"`, or `"split"`).
- **Top corner pink zone**: Interactive overlay toggle (e.g., Living Atlas Map) with a close button inside overlays.

`.readen` remains a standard ZIP archive containing `manifest.json`, `scenes/*.json`, and relative `assets/` paths.

---

## 2. `manifest.json` Schema (v0.2)
Extends v0.1 with `format_version: "0.2"`, `map_atlas`, and `theme`:

```json
{
  "format_version": "0.2",
  "id": "demo-torre-cinzas",
  "title": "A Torre de Cinzas",
  "author": "READEN",
  "entry_scene": "gate",
  "scenes": ["scenes/gate.json"],
  "assets": {
    "audio": ["assets/audio/wind_loop.wav"],
    "maps": ["assets/maps/atlas_base.svg"]
  },
  "map_atlas": {
    "base_svg": "assets/maps/atlas_base.svg",
    "entities": {
      "tower_alquimist": {
        "x": 120,
        "y": 40,
        "states": {
          "intact": "assets/maps/tower_alquimist.svg",
          "tower_alquimist_destroyed": "assets/maps/tower_alquimist_destroyed.svg"
        }
      }
    }
  },
  "theme": {
    "id": "ash-parchment",
    "palette": {
      "background": "#FAF8F5",
      "text": "#1A1A1A",
      "accent": "#8A4B38"
    },
    "fallback_style": "default"
  }
}
```

### Living Atlas (`map_atlas`)
- `base_svg` (`string`, required): Relative path to the base zoomable/pannable SVG map.
- `entities` (`object`, required): Map of `<entity_id>` -> `{ x: number, y: number, states: { <state_id>: <svg_path> } }`.

### Themes (`theme` / `theme_file`, optional)
- `theme_file` (`string`, optional): Relative path to an external `theme.json` (see [THEME_SPEC.md](THEME_SPEC.md) for two-file `theme.json` + `tilemap` format).
- `id` (`string`, required): Theme identifier.
- `palette` (`object`, required): Key-value color tokens.
- `fallback_style` (`string`, optional): Fallback style when a scene's `page_style` is not overridden by the theme.

---

## 3. Scene / Node Schema (`scenes/*.json`)
```json
{
  "id": "summit",
  "title": "Topo da Torre",
  "page_style": "highlight_ember",
  "blocks": [
    { "type": "text", "text": "O farol de brasas colapsa em chamas." },
    {
      "type": "map_update",
      "entity_id": "tower_alquimist",
      "asset_state": "tower_alquimist_destroyed"
    }
  ],
  "next": null,
  "branches": [
    {
      "label": "Investigar o arquivo",
      "target": "archive",
      "slot": "top",
      "require_flags": ["has_iron_key"],
      "time_gate": { "mode": "story", "after": "dusk", "free_mode_allowed": true }
    }
  ],
  "set_flags": [],
  "is_ending": true
}
```

### v0.2 Node Fields
- `next` (`string`, optional): Target scene `id` for linear forward navigation.
- `branches` (`Branch[]`, optional): Edge-zone branch exits (`label`, `target`, optional `slot`: `"top" | "bottom" | "split"`, optional `require_flags`, optional `time_gate`).
- `page_style` (`string`, optional): Per-page highlight fallback if the active `theme` omits a special page style.
- Inline `blocks` cues:
  - `{"type": "text", "text": string}`
  - `{"type": "audio", "src": string, "transcript"?: string, "mode": "ambient" | "voice" | "sfx"}`
  - `{"type": "map_update", "entity_id": string, "asset_state": string}` — Swaps the named entity's sprite/layer in `map_atlas`.

---

## 4. Validation Invariants (v0.2)
All v0.1 invariants apply, plus:
1. `format_version` must be `"0.1"` or `"0.2"`.
2. If `next` is set, `next` must reference an existing scene `id`.
3. Every `branches[].target` must reference an existing scene `id`.
4. If `map_atlas` is present, `base_svg` and every `entities[*].states[*]` SVG path must be a safe relative path and exist on disk.
5. Every inline `map_update` block's `entity_id` and `asset_state` must exist in `manifest.map_atlas.entities`.
6. Reachability warnings traverse `next`, `branches[].target`, and `choices[].target`.
