# READEN Package & Scene Specification (v0.1)

## 1. Container Format
A `.readen` file is a standard ZIP archive with the following layout:
- `manifest.json` — Package metadata, entry point, scene list, and asset index.
- `scenes/*.json` — Structured scene graph files (JSON).
- `assets/` — Media files referenced by relative paths (e.g., `assets/audio/...`, `assets/maps/...`).

All paths in `manifest.json` and `scenes/*.json` MUST be relative to the package root and MUST NOT escape the root (no `..` segments or leading `/`).

---

## 2. `manifest.json` Schema
```json
{
  "format_version": "0.1",
  "id": "demo-book",
  "title": "Demo Book",
  "author": "Author Name",
  "entry_scene": "intro",
  "scenes": [
    "scenes/intro.json"
  ],
  "assets": {
    "audio": ["assets/audio/theme.ogg"],
    "maps": ["assets/maps/world.png"]
  }
}
```

| Field | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| `format_version` | `string` | Yes | Must be `"0.1"`. |
| `id` | `string` | Yes | Unique book identifier. |
| `title` | `string` | Yes | Display title. |
| `author` | `string` | Yes | Author name. |
| `entry_scene` | `string` | Yes | Scene `id` where reading begins. |
| `scenes` | `string[]` | Yes | Relative paths to scene JSON files. |
| `assets` | `object` | No | Optional asset lists (`audio?: string[]`, `maps?: string[]`). |

---

## 3. Scene Schema (`scenes/*.json`)
```json
{
  "id": "intro",
  "title": "The Beginning",
  "blocks": [
    { "type": "text", "text": "Opening paragraph." },
    {
      "type": "audio",
      "src": "assets/audio/theme.ogg",
      "transcript": "Soft rain.",
      "mode": "ambient"
    }
  ],
  "map_update": {
    "map_id": "world",
    "location": "harbor",
    "state_layer": "night"
  },
  "set_flags": ["visited_harbor"],
  "choices": [
    {
      "label": "Enter the dock",
      "target": "dock",
      "require_flags": ["has_key"],
      "time_gate": {
        "mode": "story",
        "after": "00:05:00",
        "free_mode_allowed": true
      }
    }
  ],
  "is_ending": false
}
```

### Field Details
- `id` (`string`, required): Unique scene identifier.
- `title` (`string`, required): Scene title.
- `blocks` (`Block[]`, required): Ordered content blocks:
  - `{"type": "text", "text": string}`
  - `{"type": "audio", "src": string, "transcript"?: string, "mode": "ambient" | "voice" | "sfx"}`
- `map_update` (`object`, optional): `{ "map_id": string, "location": string, "state_layer": string }`.
- `set_flags` (`string[]`, optional): Flags/keys granted when visiting this scene.
- `choices` (`Choice[]`, required, may be empty):
  - `label` (`string`, required)
  - `target` (`string`, required): Target scene `id`.
  - `require_flags` (`string[]`, optional): Flags required to unlock choice.
  - `time_gate` (`object`, optional):
    - `mode`: `"story" | "real"`
    - `after` (`string`, optional): Duration/timestamp string.
    - `free_mode_allowed` (`bool`, required)
- `is_ending` (`bool`, optional): Marks a terminal scene.

---

## 4. Validation Invariants
### Errors (Validation Fails)
1. `format_version` must equal `"0.1"`.
2. Every scene file listed in `manifest.scenes` must exist and parse as valid v0.1 scene JSON.
3. No duplicate scene `id` values.
4. `entry_scene` must match an existing scene `id`.
5. Every `choice.target` must match an existing scene `id`.
6. Every file in `manifest.assets.audio`, `manifest.assets.maps`, and every `audio` block's `src` must exist on disk at its relative path.

### Warnings (Validation Succeeds)
1. Unreachable scenes: scenes not reachable from `entry_scene` via `choices[].target`.
2. Ungranted required flags: any flag in `choices[].require_flags` that is never present in any scene's `set_flags`.
