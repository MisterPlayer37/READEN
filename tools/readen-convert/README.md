# readen-convert

Deterministic EPUB / PDF -> READEN workspace converter with an AI-ready cleanup manifest and bounded `readen-cli` validation loop.

## Usage

### 1. Deterministic extraction only
```bash
python3 tools/readen-convert/convert.py path/to/book.epub --out-dir out/my-book
python3 tools/readen-convert/convert.py path/to/book.pdf --pack
```

Outputs under `out/<slug>/`:
- `manuscript.md` — READEN single-file manuscript (`@cover_*`, `## @scene`, `\img{...}`)
- `manifest.json` — minimal v0.3 manifest
- `assets/img/` — deduplicated images
- `quarantine_fonts/` — embedded fonts isolated outside the package (never bundled)
- `import-report.json` — stats, merged fragments, quarantined fonts, OCR/table/ad page flags

### 2. AI-orchestrated convert + bounded validate loop
```bash
python3 tools/readen-convert/ai_convert.py path/to/book.epub --pack
```

Runs `convert.py`, writes `ai-cleanup-manifest.json` when `needs_ai_cleanup` is `true`, and runs up to 2 bounded `readen-cli build-md` + `validate` passes before failing loudly on non-zero exit.

## Tests
```bash
python3 -m unittest discover -s tools/readen-convert -p "test_*.py" -v
```
