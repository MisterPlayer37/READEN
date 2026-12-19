# READEN Reading Macros Specification

READEN supports a strict, deterministic subset of LaTeX-style inline macros for reading enrichment, alongside backward-compatible v0.3 `@tag(...)` directives.

## 1. Supported Macros
| Macro | Arguments | Effect |
| :--- | :--- | :--- |
| `\style{<id>}` | 1 (`style_id`) | Applies `manifest.styles[<id>]` to the current node. |
| `\audio{<src>}{<mode>}` | 2 (`src`, `ambient \| voice \| sfx`) | Triggers an inline audio cue. |
| `\mapupdate{<entity>}{<state>}` | 2 (`entity_id`, `asset_state`) | Updates a Living Atlas entity state. |
| `\img{<src>}[{<caption>}]` | 1 or 2 (`src`, optional `caption`) | Renders an inline auto-resized image in the prose. |
| `\spoilerimg{<src>}[{<label>}]` | 1 or 2 (`src`, optional `label`) | Renders an inline button that opens the image in a full-screen pan/zoom overlay. |

### Image Macro Rules
- `<src>` must be a safe relative path within the `.readen` package (e.g., `assets/images/scene.png`).
- Missing images: fail validation when strict (`compat_lenient: false`), emit a warning when `compat_lenient: true`, and render a safe fallback label at runtime without crashing.

## 2. Escaping Rules
- `\\` renders a literal backslash (`\`) and prevents macro expansion.
- `\{` and `\}` render literal `{` and `}` characters.

## 3. Forward & Backward Compatibility Policy
- **Unknown macros** (e.g., `\haptic{pulse}` from a newer spec):
  - **Reader (`android/`)**: Treated as a **safe no-op** and stripped from display prose; never crashes.
  - **Validator (`engine-rs/`)**: When `"compat_lenient": true` is set in `manifest.json`, unknown macros emit a **warning** instead of a hard error.
- **Prior syntax**: `@style(...)`, `@audio(..., ...)`, and `@map(..., ...)` remain valid for backward compatibility.
