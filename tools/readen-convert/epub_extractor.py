#!/usr/bin/env python3
"""Deterministic EPUB -> READEN intermediate extractor."""

from __future__ import annotations

import hashlib
import posixpath
import re
import zipfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import Dict, List, Optional, Tuple
from xml.etree import ElementTree as ET

from bs4 import BeautifulSoup, Tag

FONT_EXTENSIONS = {".ttf", ".otf", ".woff", ".woff2", ".eot"}
IMAGE_EXTENSIONS = {".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg"}


@dataclass
class EpubScene:
    scene_id: str
    title: str
    paragraphs: List[str] = field(default_factory=list)
    word_count: int = 0
    source_hrefs: List[str] = field(default_factory=list)


@dataclass
class EpubExtractionResult:
    title: str
    author: str
    identifier: str
    scenes: List[EpubScene]
    image_map: Dict[str, str]
    quarantined_fonts: List[str]
    merged_fragments: List[Dict[str, object]]
    broken_headings: List[str]
    warnings: List[str]


def _slugify(text: str, fallback: str = "scene") -> str:
    s = re.sub(r"[^a-zA-Z0-9]+", "_", text.strip().lower()).strip("_")
    return s[:48] if s else fallback


def _local_name(tag: str) -> str:
    return tag.split("}", 1)[-1] if "}" in tag else tag


def _find_opf_path(zf: zipfile.ZipFile) -> str:
    container_bytes = zf.read("META-INF/container.xml")
    root = ET.fromstring(container_bytes)
    for elem in root.iter():
        if _local_name(elem.tag) == "rootfile":
            full_path = elem.attrib.get("full-path")
            if full_path:
                return full_path
    raise ValueError("META-INF/container.xml missing rootfile full-path")


def _parse_toc_titles(
    zf: zipfile.ZipFile, opf_dir: str, manifest_by_id: Dict[str, Tuple[str, str, str]]
) -> Dict[str, str]:
    titles: Dict[str, str] = {}

    # 1. EPUB3 nav.xhtml
    for _, (href, media_type, props) in manifest_by_id.items():
        if "nav" in props.split() or (href.endswith(".xhtml") and "nav" in href.lower()):
            full = posixpath.normpath(posixpath.join(opf_dir, href))
            if full in zf.namelist():
                soup = BeautifulSoup(zf.read(full).decode("utf-8", errors="replace"), "lxml")
                nav = soup.find("nav", attrs={"epub:type": "toc"}) or soup.find("nav")
                if nav:
                    nav_dir = posixpath.dirname(full)
                    for a in nav.find_all("a", href=True):
                        target = posixpath.normpath(
                            posixpath.join(nav_dir, a["href"].split("#", 1)[0])
                        )
                        txt = " ".join(a.get_text(" ", strip=True).split())
                        if txt and target not in titles:
                            titles[target] = txt

    # 2. EPUB2 toc.ncx fallback
    for _, (href, media_type, _) in manifest_by_id.items():
        if media_type == "application/x-dtbncx+xml" or href.lower().endswith(".ncx"):
            full = posixpath.normpath(posixpath.join(opf_dir, href))
            if full in zf.namelist():
                ncx_dir = posixpath.dirname(full)
                root = ET.fromstring(zf.read(full))
                for np in root.iter():
                    if _local_name(np.tag) == "navPoint":
                        label_text = ""
                        src_path = ""
                        for child in np.iter():
                            lname = _local_name(child.tag)
                            if lname == "text" and child.text:
                                label_text = " ".join(child.text.split())
                            elif lname == "content" and child.attrib.get("src"):
                                src_path = posixpath.normpath(
                                    posixpath.join(ncx_dir, child.attrib["src"].split("#", 1)[0])
                                )
                        if label_text and src_path and src_path not in titles:
                            titles[src_path] = label_text

    return titles


def _is_font_item(path: str, media_type: str) -> bool:
    ext = posixpath.splitext(path.lower())[1]
    if ext in FONT_EXTENSIONS:
        return True
    mt = media_type.lower()
    return mt.startswith("font/") or "font" in mt or "opentype" in mt or "truetype" in mt


def _is_image_item(path: str, media_type: str) -> bool:
    ext = posixpath.splitext(path.lower())[1]
    if ext in IMAGE_EXTENSIONS:
        return True
    return media_type.lower().startswith("image/")


def extract_epub(
    epub_path: Path,
    assets_img_dir: Path,
    quarantine_fonts_dir: Path,
    min_words: int = 80,
) -> EpubExtractionResult:
    assets_img_dir.mkdir(parents=True, exist_ok=True)
    quarantine_fonts_dir.mkdir(parents=True, exist_ok=True)

    with zipfile.ZipFile(epub_path, "r") as zf:
        opf_path = _find_opf_path(zf)
        opf_dir = posixpath.dirname(opf_path)
        opf_root = ET.fromstring(zf.read(opf_path))

        title = epub_path.stem
        author = "Autor Desconhecido"
        identifier = _slugify(epub_path.stem, "book")

        manifest_by_id: Dict[str, Tuple[str, str, str]] = {}
        spine_ids: List[str] = []

        for elem in opf_root.iter():
            lname = _local_name(elem.tag)
            if lname == "title" and elem.text and elem.text.strip():
                title = " ".join(elem.text.split())
            elif lname == "creator" and elem.text and elem.text.strip():
                author = " ".join(elem.text.split())
            elif lname == "identifier" and elem.text and elem.text.strip():
                identifier = _slugify(elem.text, identifier)
            elif lname == "item":
                item_id = elem.attrib.get("id", "")
                href = elem.attrib.get("href", "")
                mt = elem.attrib.get("media-type", "")
                props = elem.attrib.get("properties", "")
                if item_id and href:
                    manifest_by_id[item_id] = (href, mt, props)
            elif lname == "itemref":
                idref = elem.attrib.get("idref", "")
                if idref:
                    spine_ids.append(idref)

        # Quarantine all embedded fonts (from manifest AND zip scan)
        quarantined_fonts: List[str] = []
        seen_font_paths = set()
        for _, (href, mt, _) in manifest_by_id.items():
            full = posixpath.normpath(posixpath.join(opf_dir, href))
            if _is_font_item(full, mt) and full in zf.namelist():
                seen_font_paths.add(full)
        for name in zf.namelist():
            if _is_font_item(name, ""):
                seen_font_paths.add(name)

        for fpath in sorted(seen_font_paths):
            out_name = posixpath.basename(fpath)
            dest = quarantine_fonts_dir / out_name
            if dest.exists():
                stem, ext = posixpath.splitext(out_name)
                digest = hashlib.sha256(zf.read(fpath)).hexdigest()[:8]
                dest = quarantine_fonts_dir / f"{stem}_{digest}{ext}"
            dest.write_bytes(zf.read(fpath))
            quarantined_fonts.append(fpath)

        toc_titles = _parse_toc_titles(zf, opf_dir, manifest_by_id)

        # Deduplicate images by SHA-256 hash
        hash_to_rel_img: Dict[str, str] = {}
        image_map: Dict[str, str] = {}
        used_img_names = set()

        def register_image(zip_img_path: str) -> Optional[str]:
            norm = posixpath.normpath(zip_img_path)
            if norm in image_map:
                return image_map[norm]
            if norm not in zf.namelist():
                return None
            raw = zf.read(norm)
            digest = hashlib.sha256(raw).hexdigest()
            if digest in hash_to_rel_img:
                rel = hash_to_rel_img[digest]
                image_map[norm] = rel
                return rel
            base = posixpath.basename(norm)
            stem, ext = posixpath.splitext(base)
            clean_base = f"{_slugify(stem, 'img')}{ext.lower()}"
            candidate = clean_base
            idx = 2
            while candidate in used_img_names:
                candidate = f"{_slugify(stem, 'img')}_{idx}{ext.lower()}"
                idx += 1
            used_img_names.add(candidate)
            (assets_img_dir / candidate).write_bytes(raw)
            rel = f"assets/img/{candidate}"
            hash_to_rel_img[digest] = rel
            image_map[norm] = rel
            return rel

        warnings: List[str] = []
        broken_headings: List[str] = []
        raw_scenes: List[EpubScene] = []

        for idx, idref in enumerate(spine_ids, start=1):
            if idref not in manifest_by_id:
                warnings.append(f"spine idref '{idref}' missing from manifest")
                continue
            href, mt, _ = manifest_by_id[idref]
            full = posixpath.normpath(posixpath.join(opf_dir, href))
            if full not in zf.namelist():
                warnings.append(f"spine file '{full}' missing from archive")
                continue
            if _is_font_item(full, mt) or _is_image_item(full, mt):
                continue

            doc_dir = posixpath.dirname(full)
            soup = BeautifulSoup(zf.read(full).decode("utf-8", errors="replace"), "lxml")
            body = soup.body or soup

            heading_tag = body.find(["h1", "h2", "h3"])
            heading_text = (
                " ".join(heading_tag.get_text(" ", strip=True).split())
                if heading_tag
                else ""
            )
            scene_title = toc_titles.get(full) or heading_text or f"Cena {idx}"
            if len(scene_title) > 100 or scene_title.isupper() and len(scene_title.split()) > 8:
                broken_headings.append(f"{full}: '{scene_title[:60]}'")

            paragraphs: List[str] = []
            for elem in body.find_all(["p", "h1", "h2", "h3", "blockquote", "li", "img", "image"]):
                if not isinstance(elem, Tag):
                    continue
                if elem.name in ("img", "image"):
                    # Avoid duplicating if already processed inside <p>
                    if elem.find_parent(["p", "blockquote", "li"]):
                        continue
                    src = elem.get("src") or elem.get("xlink:href") or elem.get("href")
                    if src:
                        rel = register_image(posixpath.join(doc_dir, src.split("#", 1)[0]))
                        if rel:
                            paragraphs.append(f"\\img{{{rel}}}")
                    continue

                if elem == heading_tag and scene_title == heading_text:
                    continue

                # Check inline images inside paragraph
                for img in elem.find_all(["img", "image"]):
                    src = img.get("src") or img.get("xlink:href") or img.get("href")
                    if src:
                        rel = register_image(posixpath.join(doc_dir, src.split("#", 1)[0]))
                        if rel:
                            paragraphs.append(f"\\img{{{rel}}}")

                text = " ".join(elem.get_text(" ", strip=True).split())
                if text:
                    paragraphs.append(text)

            wc = sum(len(p.split()) for p in paragraphs if not p.startswith("\\img{"))
            if not paragraphs:
                continue

            raw_scenes.append(
                EpubScene(
                    scene_id=f"s{idx:03d}_{_slugify(scene_title, 'cena')}",
                    title=scene_title,
                    paragraphs=paragraphs,
                    word_count=wc,
                    source_hrefs=[full],
                )
            )

        # Merge short fragmented scenes into the next scene (or previous if last)
        merged_scenes: List[EpubScene] = []
        merged_fragments: List[Dict[str, object]] = []
        pending: Optional[EpubScene] = None

        for sc in raw_scenes:
            if pending is not None:
                merged_fragments.append(
                    {
                        "from_href": pending.source_hrefs[0],
                        "into_href": sc.source_hrefs[0],
                        "words": pending.word_count,
                    }
                )
                sc.paragraphs = pending.paragraphs + sc.paragraphs
                sc.word_count += pending.word_count
                sc.source_hrefs = pending.source_hrefs + sc.source_hrefs
                pending = None

            if sc.word_count < min_words:
                pending = sc
            else:
                merged_scenes.append(sc)

        if pending is not None:
            if merged_scenes:
                prev = merged_scenes[-1]
                merged_fragments.append(
                    {
                        "from_href": pending.source_hrefs[0],
                        "into_href": prev.source_hrefs[-1],
                        "words": pending.word_count,
                    }
                )
                prev.paragraphs.extend(pending.paragraphs)
                prev.word_count += pending.word_count
                prev.source_hrefs.extend(pending.source_hrefs)
            else:
                merged_scenes.append(pending)

        # Ensure unique scene_ids
        seen_ids = set()
        for i, sc in enumerate(merged_scenes, start=1):
            base_id = f"c{i:03d}_{_slugify(sc.title, 'cena')}"
            cand = base_id
            while cand in seen_ids:
                cand = f"{base_id}_{i}"
            seen_ids.add(cand)
            sc.scene_id = cand

        return EpubExtractionResult(
            title=title,
            author=author,
            identifier=identifier,
            scenes=merged_scenes,
            image_map=image_map,
            quarantined_fonts=quarantined_fonts,
            merged_fragments=merged_fragments,
            broken_headings=broken_headings,
            warnings=warnings,
        )
