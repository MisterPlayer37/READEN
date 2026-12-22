# READEN Companion Assets Specification (`.readenassets` v0.1)

## 1. Purpose
`.readenassets` is an optional companion ZIP archive that decouples heavy media assets (images, audio, map layers) from a lightweight `.readen` text/graph package. Self-contained `.readen` archives remain 100% supported with zero changes required.

## 2. Container Layout
When created via `readen-cli pack <book_dir> <out.readen> --split-assets`, two files are emitted:
- `<slug>.readen`: lightweight package containing `manifest.json`, `scenes/*.json`, and `toc.json`.
  - `manifest.json` includes an optional `companion_assets` block:
    ```json
    "companion_assets": {
      "file": "my-book.readenassets",
      "sha256": "<64-char-lowercase-hex>",
      "size_bytes": 123456
    }
    ```
- `<slug>.readenassets`: companion ZIP archive containing:
  - `manifest.json` (companion index):
    ```json
    {
      "format_version": "0.1",
      "book_id": "my-book",
      "files": [
        {
          "path": "assets/img/cover.webp",
          "kind": "image",
          "sha256": "<64-char-lowercase-hex>",
          "size_bytes": 45120
        }
      ]
    }
    ```
  - Referenced media files at their exact package-relative paths (`assets/img/...`, `assets/audio/...`, `assets/maps/...`).

## 3. Recommended Media Codecs (API 19 Compatibility)
- **Images:** `.webp` (or `.png` / `.jpg` / `.svg`). Avoid AVIF-only requirements.
- **Audio:** `.m4a` (AAC-LC mono) or `.wav` for full Android 4.4.2 (API 19) compatibility. Avoid Opus-only requirements.

## 4. Reader Lookup Precedence & Offline Policy
Readers resolve any relative asset path (`assets/...`) in strict order:
1. **Embedded in `.readen`** (extracted cache of the book archive).
2. **Local `.readenassets` cache** (`filesDir/assets_packs/<book_id>/`), verified by SHA-256 on import.
3. **Opt-in on-demand fetch** from `assets_base_url` (only when the user explicitly enables on-demand media loading; zero automatic network calls on startup or reading).

## 5. Catalog Metadata (`catalog/v1/books.json`)
A book entry in `catalog/v1/books.json` may optionally declare:
- `assets_url` (`string`): HTTPS download URL for the companion `.readenassets` bundle.
- `assets_sha256` (`string`): 64-char lowercase SHA-256 hex digest of the `.readenassets` file.
- `assets_size_bytes` (`integer`): exact byte size of the `.readenassets` file.
- `assets_base_url` (`string`): HTTPS base URL for opt-in on-demand per-asset fetching.
