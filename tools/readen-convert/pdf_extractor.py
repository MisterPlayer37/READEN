#!/usr/bin/env python3
"""Deterministic PDF -> READEN intermediate extractor."""

from __future__ import annotations

import re
import shutil
import subprocess
import zlib
from dataclasses import dataclass, field
from pathlib import Path
from typing import List


@dataclass
class PdfScene:
    scene_id: str
    title: str
    paragraphs: List[str] = field(default_factory=list)
    source_pages: List[int] = field(default_factory=list)


@dataclass
class PdfExtractionResult:
    title: str
    author: str
    scenes: List[PdfScene]
    total_pages: int
    ocr_needed_pages: List[int]
    table_or_form_pages: List[int]
    ad_suspected_pages: List[int]
    broken_headings: List[str]
    warnings: List[str]


def _slugify(text: str, fallback: str = "cena") -> str:
    s = re.sub(r"[^a-zA-Z0-9]+", "_", text.strip().lower()).strip("_")
    return s[:48] if s else fallback


def _dehyphenate(text: str) -> str:
    # Join words split across line breaks with a hyphen
    text = re.sub(r"([A-Za-zÀ-ÿ0-9])-\r?\n([A-Za-zÀ-ÿ0-9])", r"\1\2", text)
    return text


def _extract_pages_with_pdftotext(pdf_path: Path) -> List[str]:
    proc = subprocess.run(
        ["pdftotext", "-enc", "UTF-8", str(pdf_path), "-"],
        capture_output=True,
        text=True,
        check=False,
    )
    if proc.returncode != 0:
        raise RuntimeError(f"pdftotext failed: {proc.stderr.strip()}")
    raw = proc.stdout
    pages = raw.split("\x0c")
    if pages and not pages[-1].strip():
        pages.pop()
    return pages


def _extract_pages_pure_python(pdf_path: Path) -> List[str]:
    """Minimal fallback parser for uncompressed/FlateDecode PDFs when pdftotext is absent."""
    data = pdf_path.read_bytes()
    streams: List[bytes] = []
    for m in re.finditer(rb"stream\r?\n(.*?)\r?\nendstream", data, re.DOTALL):
        chunk = m.group(1)
        try:
            chunk = zlib.decompress(chunk)
        except Exception:
            pass
        streams.append(chunk)

    pages: List[str] = []
    for st in streams:
        if b"BT" not in st or b"ET" not in st:
            continue
        texts: List[str] = []
        for tm in re.finditer(rb"\(([^()\\]*(?:\\.[^()\\]*)*)\)\s*Tj", st):
            raw_s = tm.group(1).replace(rb"\(", b"(").replace(rb"\)", b")").replace(rb"\\", b"\\")
            texts.append(raw_s.decode("latin-1", errors="replace"))
        for arr in re.finditer(rb"\[(.*?)\]\s*TJ", st, re.DOTALL):
            parts = []
            for sm in re.finditer(rb"\(([^()\\]*(?:\\.[^()\\]*)*)\)", arr.group(1)):
                raw_s = sm.group(1).replace(rb"\(", b"(").replace(rb"\)", b")").replace(rb"\\", b"\\")
                parts.append(raw_s.decode("latin-1", errors="replace"))
            if parts:
                texts.append("".join(parts))
        if texts:
            pages.append("\n".join(texts))

    if not pages:
        # Count /Type /Page objects as blank/image-only pages
        page_count = len(re.findall(rb"/Type\s*/Page\b(?!s)", data))
        pages = [""] * max(1, page_count)
    return pages


def _classify_page(raw_page: str) -> tuple[bool, bool, bool]:
    stripped_non_ws = re.sub(r"\s+", "", raw_page)
    is_ocr_needed = len(stripped_non_ws) < 20

    lines = [ln.strip() for ln in raw_page.splitlines() if ln.strip()]
    if not lines:
        return is_ocr_needed, False, False

    multi_col_lines = sum(1 for ln in lines if len(re.findall(r"\S+\s{3,}\S+", ln)) >= 2)
    pipe_or_tab_lines = sum(1 for ln in lines if "|" in ln or "\t" in ln)
    form_lines = sum(1 for ln in lines if re.search(r"_{3,}|\[\s?\]|[☐☑]", ln))
    is_table_or_form = (
        multi_col_lines >= 3
        or pipe_or_tab_lines >= 3
        or form_lines >= 2
        or (len(lines) >= 4 and (multi_col_lines + pipe_or_tab_lines) / len(lines) >= 0.4)
    )

    lower = raw_page.lower()
    ad_hits = sum(
        1
        for kw in (
            "http://",
            "https://",
            "www.",
            "buy now",
            "compre agora",
            "subscribe",
            "assine",
            "promoção",
            "desconto",
            "all rights reserved",
            "todos os direitos",
            "isbn",
        )
        if kw in lower
    )
    is_ad = ad_hits >= 2
    return is_ocr_needed, is_table_or_form, is_ad


def _split_paragraphs(clean_page: str) -> List[str]:
    blocks = re.split(r"\r?\n\s*\r?\n", clean_page.strip())
    paras: List[str] = []
    for blk in blocks:
        joined = " ".join(ln.strip() for ln in blk.splitlines() if ln.strip())
        if joined:
            paras.append(joined)
    return paras


def extract_pdf(pdf_path: Path) -> PdfExtractionResult:
    warnings: List[str] = []
    if shutil.which("pdftotext"):
        try:
            pages = _extract_pages_with_pdftotext(pdf_path)
        except Exception as exc:
            warnings.append(f"pdftotext failed ({exc}); using pure-Python fallback")
            pages = _extract_pages_pure_python(pdf_path)
    else:
        warnings.append("pdftotext not found; using pure-Python fallback")
        pages = _extract_pages_pure_python(pdf_path)

    ocr_needed_pages: List[int] = []
    table_or_form_pages: List[int] = []
    ad_suspected_pages: List[int] = []
    broken_headings: List[str] = []
    scenes: List[PdfScene] = []

    heading_re = re.compile(
        r"^(?:cap[ií]tulo|chapter|parte|part|se[cç][aã]o|section)\s+[0-9ivxlcdm]+.*$",
        re.IGNORECASE,
    )

    current_scene: PdfScene | None = None

    for page_num, raw_page in enumerate(pages, start=1):
        is_ocr, is_table, is_ad = _classify_page(raw_page)
        if is_ocr:
            ocr_needed_pages.append(page_num)
        if is_table:
            table_or_form_pages.append(page_num)
        if is_ad:
            ad_suspected_pages.append(page_num)

        dehyp = _dehyphenate(raw_page)
        paras = _split_paragraphs(dehyp)
        if not paras:
            if is_ocr:
                if current_scene is None:
                    current_scene = PdfScene(
                        scene_id=f"p{page_num:03d}_pagina_{page_num}",
                        title=f"Página {page_num}",
                        paragraphs=[f"[Página {page_num} requer OCR — texto selecionável ausente.]"],
                        source_pages=[page_num],
                    )
                else:
                    current_scene.paragraphs.append(
                        f"[Página {page_num} requer OCR — texto selecionável ausente.]"
                    )
                    current_scene.source_pages.append(page_num)
            continue

        first_line = paras[0]
        starts_new_chapter = bool(heading_re.match(first_line))
        if first_line.isupper() and len(first_line.split()) > 10:
            broken_headings.append(f"page {page_num}: '{first_line[:60]}'")

        if current_scene is None or starts_new_chapter:
            if current_scene is not None:
                scenes.append(current_scene)
            title = first_line if starts_new_chapter else f"Página {page_num}"
            body = paras[1:] if starts_new_chapter and len(paras) > 1 else paras
            current_scene = PdfScene(
                scene_id=f"p{page_num:03d}_{_slugify(title, f'pagina_{page_num}')}",
                title=title,
                paragraphs=list(body),
                source_pages=[page_num],
            )
        else:
            current_scene.paragraphs.extend(paras)
            current_scene.source_pages.append(page_num)

    if current_scene is not None:
        scenes.append(current_scene)

    if not scenes:
        scenes.append(
            PdfScene(
                scene_id="p001_vazio",
                title="Conteúdo",
                paragraphs=["[Nenhum texto selecionável encontrado no PDF.]"],
                source_pages=[1],
            )
        )

    seen = set()
    for i, sc in enumerate(scenes, start=1):
        cand = sc.scene_id
        while cand in seen:
            cand = f"{sc.scene_id}_{i}"
        seen.add(cand)
        sc.scene_id = cand

    return PdfExtractionResult(
        title=pdf_path.stem,
        author="Autor Desconhecido",
        scenes=scenes,
        total_pages=len(pages),
        ocr_needed_pages=ocr_needed_pages,
        table_or_form_pages=table_or_form_pages,
        ad_suspected_pages=ad_suspected_pages,
        broken_headings=broken_headings,
        warnings=warnings,
    )
