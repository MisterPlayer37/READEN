#!/usr/bin/env python3
"""AI-orchestrated EPUB/PDF -> READEN convert, cleanup-manifest, and bounded validate loop."""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path
from typing import Dict, List, Optional

from convert import REPO_ROOT, convert_file, run_readen_cli


def build_ai_cleanup_manifest(workspace: Path, report: Dict[str, object]) -> Dict[str, object]:
    tasks: List[Dict[str, object]] = []
    if report.get("table_or_form_pages"):
        tasks.append(
            {
                "kind": "tables_or_forms",
                "pages": report["table_or_form_pages"],
                "instruction": "Converter tabelas/formulários em prosa estruturada ou remover ruído de layout mantendo o sentido.",
            }
        )
    if report.get("ad_suspected_pages"):
        tasks.append(
            {
                "kind": "ads_or_promo",
                "pages": report["ad_suspected_pages"],
                "instruction": "Remover páginas promocionais, links comerciais ou colofões repetitivos.",
            }
        )
    if report.get("ocr_needed_pages"):
        tasks.append(
            {
                "kind": "ocr_needed",
                "pages": report["ocr_needed_pages"],
                "instruction": "Executar OCR nas páginas baseadas em imagem ou substituir por descrição limpa.",
            }
        )
    if report.get("broken_headings"):
        tasks.append(
            {
                "kind": "broken_headings",
                "items": report["broken_headings"],
                "instruction": "Normalizar títulos @title quebrados ou excessivamente longos.",
            }
        )

    prompt = (
        f"Revise '{workspace / 'manuscript.md'}' preservando o texto literário do autor, "
        "mantendo os cabeçalhos '## @scene <id>' e macros READEN válidas. "
        f"Tarefas detectadas: {json.dumps(tasks, ensure_ascii=False)}"
    )
    manifest = {
        "schema_version": "1.0",
        "workspace": str(workspace),
        "needs_ai_cleanup": bool(tasks),
        "tasks": tasks,
        "agent_prompt": prompt,
    }
    (workspace / "ai-cleanup-manifest.json").write_text(
        json.dumps(manifest, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    return manifest


def _apply_bounded_repairs(workspace: Path) -> List[str]:
    """Deterministic bounded repair pass for common manuscript validation errors."""
    manuscript_path = workspace / "manuscript.md"
    if not manuscript_path.is_file():
        return []

    repairs: List[str] = []
    lines = manuscript_path.read_text(encoding="utf-8").splitlines()
    scene_ids = set()
    for ln in lines:
        m = re.match(r"^##\s+@scene\s+(\S+)", ln.strip())
        if m:
            scene_ids.add(m.group(1))

    cleaned_lines: List[str] = []
    for ln in lines:
        # Remove broken \img{...} references that do not exist in workspace
        def _check_img(match: re.Match[str]) -> str:
            rel = match.group(1).strip()
            if (workspace / rel).is_file():
                return match.group(0)
            repairs.append(f"removed missing image macro: {rel}")
            return ""

        new_ln = re.sub(r"\\img\{([^}]+)\}", _check_img, ln)

        # Drop @next pointing to non-existent scene
        m_next = re.match(r"^@next:\s*(\S+)\s*$", new_ln.strip())
        if m_next and m_next.group(1) not in scene_ids:
            repairs.append(f"removed broken @next: {m_next.group(1)}")
            continue

        cleaned_lines.append(new_ln)

    manuscript_path.write_text("\n".join(cleaned_lines).rstrip() + "\n", encoding="utf-8")
    return repairs


def ai_convert_and_validate(
    input_path: Path,
    out_dir: Optional[Path] = None,
    pack: bool = False,
    dist_dir: Optional[Path] = None,
    max_passes: int = 2,
    min_words: int = 80,
) -> Dict[str, object]:
    report = convert_file(
        input_path=input_path,
        out_dir=out_dir,
        pack=False,
        dist_dir=dist_dir,
        min_words=min_words,
    )
    slug = str(report["slug"])
    workspace = out_dir or (REPO_ROOT / "out" / slug)
    cleanup_manifest = build_ai_cleanup_manifest(workspace, report)

    target_dist = dist_dir or (REPO_ROOT / "dist")
    target_dist.mkdir(parents=True, exist_ok=True)
    out_readen = target_dist / f"{slug}.readen"

    last_err = ""
    passes_run = 0
    repairs_applied: List[str] = []

    for attempt in range(1, max_passes + 1):
        passes_run = attempt
        manuscript_path = workspace / "manuscript.md"
        build_proc = run_readen_cli(["build-md", str(manuscript_path), str(workspace), str(out_readen)])
        val_proc = run_readen_cli(["validate", str(workspace)])

        if build_proc.returncode == 0 and val_proc.returncode == 0:
            if not pack and out_readen.exists():
                out_readen.unlink()
            return {
                "status": "ok",
                "workspace": str(workspace),
                "packed_readen": str(out_readen) if pack else None,
                "passes_run": passes_run,
                "repairs_applied": repairs_applied,
                "needs_ai_cleanup": cleanup_manifest["needs_ai_cleanup"],
                "validation": val_proc.stdout.strip(),
            }

        last_err = (
            f"build-md({build_proc.returncode}): {build_proc.stderr.strip()} {build_proc.stdout.strip()} | "
            f"validate({val_proc.returncode}): {val_proc.stderr.strip()} {val_proc.stdout.strip()}"
        )
        if attempt < max_passes:
            repairs_applied.extend(_apply_bounded_repairs(workspace))

    raise RuntimeError(f"Validation failed after {max_passes} pass(es): {last_err}")


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Convert EPUB/PDF to READEN, emit AI cleanup manifest, and run bounded validation."
    )
    parser.add_argument("input", type=Path, help="Path to .epub or .pdf file")
    parser.add_argument("--out-dir", type=Path, default=None, help="Intermediate workspace directory")
    parser.add_argument("--pack", action="store_true", help="Keep compiled .readen archive in --dist-dir")
    parser.add_argument("--dist-dir", type=Path, default=None, help="Output directory for .readen")
    parser.add_argument("--max-passes", type=int, default=2, help="Max bounded repair/validate passes (default: 2)")
    parser.add_argument("--min-words", type=int, default=80, help="Min words before merging short EPUB fragments")
    args = parser.parse_args(argv)

    try:
        summary = ai_convert_and_validate(
            input_path=args.input,
            out_dir=args.out_dir,
            pack=args.pack,
            dist_dir=args.dist_dir,
            max_passes=args.max_passes,
            min_words=args.min_words,
        )
        print(json.dumps(summary, indent=2, ensure_ascii=False))
        return 0
    except Exception as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
