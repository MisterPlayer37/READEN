#!/usr/bin/env python3
"""Deterministic EPUB / PDF -> READEN workspace converter."""

from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
from pathlib import Path
from typing import Dict, List, Optional

from epub_extractor import extract_epub
from pdf_extractor import extract_pdf

REPO_ROOT = Path(__file__).resolve().parents[2]
ENGINE_RS_DIR = REPO_ROOT / "engine-rs"


def _slugify(text: str, fallback: str = "book") -> str:
    s = re.sub(r"[^a-zA-Z0-9]+", "-", text.strip().lower()).strip("-")
    return s[:64] if s else fallback


def find_readen_cli() -> List[str]:
    release_bin = ENGINE_RS_DIR / "target" / "release" / "readen-cli"
    debug_bin = ENGINE_RS_DIR / "target" / "debug" / "readen-cli"
    if release_bin.is_file():
        return [str(release_bin)]
    if debug_bin.is_file():
        return [str(debug_bin)]
    return ["cargo", "run", "--manifest-path", str(ENGINE_RS_DIR / "Cargo.toml"), "--offline", "--quiet", "--"]


def run_readen_cli(args: List[str]) -> subprocess.CompletedProcess[str]:
    cmd = find_readen_cli() + args
    return subprocess.run(cmd, capture_output=True, text=True, check=False)


def _write_manuscript(
    out_path: Path,
    title: str,
    author: str,
    subtitle: str,
    scenes: List[Dict[str, object]],
) -> None:
    lines: List[str] = [
        f"@cover_title: {title}",
        f"@cover_subtitle: {subtitle}",
        f"@cover_author: {author}",
        "",
    ]
    for i, sc in enumerate(scenes):
        lines.append(f"## @scene {sc['scene_id']}")
        lines.append(f"@title: {sc['title']}")
        if i == len(scenes) - 1:
            lines.append("@ending: true")
        lines.append("")
        for para in sc["paragraphs"]:
            lines.append(str(para))
            lines.append("")
    out_path.write_text("\n".join(lines).rstrip() + "\n", encoding="utf-8")


def _write_manifest(out_path: Path, slug: str, title: str, author: str) -> None:
    manifest = {
        "format_version": "0.3",
        "id": slug,
        "title": title,
        "author": author,
        "entry_scene": "cover",
        "scenes": ["scenes/cover.json"],
        "theme": {
            "id": "paper",
            "palette": {
                "background": "#FAF8F5",
                "text": "#1A1A1A",
                "accent": "#8A4B38",
                "audio_bar": "#EDE8DF",
            },
            "font_family": "serif",
            "fallback_style": "paper",
        },
    }
    out_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def convert_file(
    input_path: Path,
    out_dir: Optional[Path] = None,
    pack: bool = False,
    dist_dir: Optional[Path] = None,
    min_words: int = 80,
) -> Dict[str, object]:
    if not input_path.is_file():
        raise FileNotFoundError(f"Input file not found: {input_path}")

    ext = input_path.suffix.lower()
    if ext not in {".epub", ".pdf"}:
        raise ValueError(f"Unsupported input format '{ext}'; expected .epub or .pdf")

    slug = _slugify(input_path.stem)
    workspace = out_dir or (REPO_ROOT / "out" / slug)
    assets_img_dir = workspace / "assets" / "img"
    quarantine_fonts_dir = workspace / "quarantine_fonts"
    workspace.mkdir(parents=True, exist_ok=True)
    assets_img_dir.mkdir(parents=True, exist_ok=True)
    quarantine_fonts_dir.mkdir(parents=True, exist_ok=True)

    if ext == ".epub":
        res = extract_epub(input_path, assets_img_dir, quarantine_fonts_dir, min_words=min_words)
        scenes_data = [
            {
                "scene_id": s.scene_id,
                "title": s.title,
                "paragraphs": s.paragraphs,
            }
            for s in res.scenes
        ]
        title = res.title
        author = res.author
        subtitle = "Edição convertida (EPUB)"
        report: Dict[str, object] = {
            "schema_version": "1.0",
            "source_file": str(input_path),
            "source_type": "epub",
            "slug": slug,
            "title": title,
            "author": author,
            "stats": {
                "scene_count": len(scenes_data),
                "deduplicated_images": len(set(res.image_map.values())),
                "raw_image_refs": len(res.image_map),
                "merged_fragment_count": len(res.merged_fragments),
                "quarantined_font_count": len(res.quarantined_fonts),
            },
            "quarantined_fonts": res.quarantined_fonts,
            "merged_fragments": res.merged_fragments,
            "table_or_form_pages": [],
            "ad_suspected_pages": [],
            "ocr_needed_pages": [],
            "broken_headings": res.broken_headings,
            "warnings": res.warnings,
        }
    else:
        res = extract_pdf(input_path)
        scenes_data = [
            {
                "scene_id": s.scene_id,
                "title": s.title,
                "paragraphs": s.paragraphs,
            }
            for s in res.scenes
        ]
        title = res.title
        author = res.author
        subtitle = "Edição convertida (PDF)"
        report = {
            "schema_version": "1.0",
            "source_file": str(input_path),
            "source_type": "pdf",
            "slug": slug,
            "title": title,
            "author": author,
            "stats": {
                "scene_count": len(scenes_data),
                "total_pages": res.total_pages,
                "ocr_needed_count": len(res.ocr_needed_pages),
                "table_or_form_count": len(res.table_or_form_pages),
                "ad_suspected_count": len(res.ad_suspected_pages),
                "quarantined_font_count": 0,
            },
            "quarantined_fonts": [],
            "merged_fragments": [],
            "table_or_form_pages": res.table_or_form_pages,
            "ad_suspected_pages": res.ad_suspected_pages,
            "ocr_needed_pages": res.ocr_needed_pages,
            "broken_headings": res.broken_headings,
            "warnings": res.warnings,
        }

    needs_ai_cleanup = bool(
        report["table_or_form_pages"]
        or report["ad_suspected_pages"]
        or report["ocr_needed_pages"]
        or report["broken_headings"]
    )
    report["needs_ai_cleanup"] = needs_ai_cleanup

    manuscript_path = workspace / "manuscript.md"
    manifest_path = workspace / "manifest.json"
    report_path = workspace / "import-report.json"

    _write_manuscript(manuscript_path, title, author, subtitle, scenes_data)
    _write_manifest(manifest_path, slug, title, author)
    report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    if pack:
        out_dist = dist_dir or (REPO_ROOT / "dist")
        out_dist.mkdir(parents=True, exist_ok=True)
        out_readen = out_dist / f"{slug}.readen"
        proc = run_readen_cli(["build-md", str(manuscript_path), str(workspace), str(out_readen)])
        if proc.returncode != 0:
            raise RuntimeError(
                f"readen-cli build-md failed ({proc.returncode}): {proc.stderr.strip()} {proc.stdout.strip()}"
            )
        report["packed_readen"] = str(out_readen)
        report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    return report


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="Convert .epub or .pdf into a READEN workspace.")
    parser.add_argument("input", type=Path, help="Path to .epub or .pdf file")
    parser.add_argument("--out-dir", type=Path, default=None, help="Intermediate output directory (default: out/<slug>)")
    parser.add_argument("--pack", action="store_true", help="Compile and pack dist/<slug>.readen via readen-cli")
    parser.add_argument("--dist-dir", type=Path, default=None, help="Output directory for .readen package (default: dist)")
    parser.add_argument("--min-words", type=int, default=80, help="Minimum words before merging short EPUB fragments")
    args = parser.parse_args(argv)

    report = convert_file(
        input_path=args.input,
        out_dir=args.out_dir,
        pack=args.pack,
        dist_dir=args.dist_dir,
        min_words=args.min_words,
    )
    print(json.dumps(report, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
