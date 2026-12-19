# AGENTS.md — READEN Workspace Contract

## Repo Map & Ownership
- `spec/` — Format & DSL specification (source of truth). **Read-only** unless explicitly instructed.
- `src-book/` — Authoring source for `.readen` books (e.g., `src-book/demo/`).
- `assets/` — Media assets (`audio/`, `maps/`).
- `engine-rs/` — Rust (stable, edition 2024) CLI validator & packer workspace.
- `dist/` — Generated `.readen` packages only. **Never commit** compiled `.readen` files or `target/`.
- `android/` — Placeholder for the Alpha Android APK reader (do not scaffold yet).
- `docs/` — High-level project documentation.

## `.readen` Format Principle
- Versioned ZIP container.
- Contains `manifest.json`, scene files, and state rules (flags, keys, time-locks).
- All asset references use relative paths within the package.

## Mandatory Pre-Commit Checks
Once `engine-rs/` contains Rust code, every commit must pass:
1. `cargo test` (in `engine-rs/`)
2. CLI validation pass on `src-book/` packages

## Token-Saving & Output Rules
- Report concise diffs and status only; avoid unnecessary code dumps.
- Keep everything minimal, modular, and deterministic.
