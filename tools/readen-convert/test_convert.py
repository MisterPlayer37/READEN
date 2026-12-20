#!/usr/bin/env python3
"""Unit and smoke tests for tools/readen-convert."""

from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import ai_convert  # noqa: E402
import convert  # noqa: E402


def _build_minimal_epub(dest: Path) -> None:
    """Create a fragmented EPUB with out-of-order spine, nav.xhtml, duplicate images, and quarantined fonts."""
    png_bytes = (
        b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01"
        b"\x08\x02\x00\x00\x00\x90wS\xde\x00\x00\x00\x0cIDATx\x9cc```\x00\x00"
        b"\x00\x04\x00\x01\xf6\x178U\x00\x00\x00\x00IEND\xaeB`\x82"
    )
    container_xml = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        '<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">'
        "<rootfiles>"
        '<rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>'
        "</rootfiles></container>"
    )
    content_opf = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        '<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">'
        '<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">'
        "<dc:identifier id=\"uid\">urn:uuid:epub-test-01</dc:identifier>"
        "<dc:title>Livro Fragmentado</dc:title>"
        "<dc:creator>Autor Teste</dc:creator>"
        "</metadata>"
        "<manifest>"
        '<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>'
        '<item id="p2" href="text/ch2.xhtml" media-type="application/xhtml+xml"/>'
        '<item id="p1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>'
        '<item id="frag" href="text/epigraph.xhtml" media-type="application/xhtml+xml"/>'
        '<item id="img1" href="images/a.png" media-type="image/png"/>'
        '<item id="img2" href="images/b_dup.png" media-type="image/png"/>'
        '<item id="f1" href="fonts/font_rsrc_01.otf" media-type="font/otf"/>'
        '<item id="f2" href="fonts/custom.ttf" media-type="font/ttf"/>'
        "</manifest>"
        "<spine>"
        '<itemref idref="frag"/>'
        '<itemref idref="p1"/>'
        '<itemref idref="p2"/>'
        "</spine>"
        "</package>"
    )
    nav_xhtml = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        '<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">'
        "<body><nav epub:type=\"toc\"><ol>"
        '<li><a href="text/epigraph.xhtml">Epígrafe</a></li>'
        '<li><a href="text/ch1.xhtml">Primeiro Capítulo</a></li>'
        '<li><a href="text/ch2.xhtml">Segundo Capítulo</a></li>'
        "</ol></nav></body></html>"
    )
    epigraph = "<html><body><p>Curta epígrafe.</p></body></html>"
    long_text = " ".join(["palavra"] * 90)
    ch1 = (
        f"<html><body><p>{long_text}</p>"
        '<img src="../images/a.png"/></body></html>'
    )
    ch2 = (
        f"<html><body><p>Texto do segundo capítulo. {long_text}</p>"
        '<img src="../images/b_dup.png"/></body></html>'
    )

    with zipfile.ZipFile(dest, "w") as zf:
        zf.writestr("META-INF/container.xml", container_xml)
        zf.writestr("OEBPS/content.opf", content_opf)
        zf.writestr("OEBPS/nav.xhtml", nav_xhtml)
        zf.writestr("OEBPS/text/epigraph.xhtml", epigraph)
        zf.writestr("OEBPS/text/ch1.xhtml", ch1)
        zf.writestr("OEBPS/text/ch2.xhtml", ch2)
        zf.writestr("OEBPS/images/a.png", png_bytes)
        zf.writestr("OEBPS/images/b_dup.png", png_bytes)
        zf.writestr("OEBPS/fonts/font_rsrc_01.otf", b"OTTOFAKEFONT")
        zf.writestr("OEBPS/fonts/custom.ttf", b"\x00\x01\x00\x00FAKEFONT")


def _build_synthetic_pdf(dest: Path) -> None:
    """Build a valid multi-page PDF with dehyphenation, table/form page, and blank OCR page."""
    # Page 1: normal prose with hyphenated line break
    s1 = b"BT /F1 12 Tf 72 720 Td (Capitulo 1 Inicio) Tj 0 -20 Td (Esta pala-) Tj 0 -16 Td (vra continua na linha seguinte com texto suficiente.) Tj ET"
    # Page 2: table / form heavy page
    s2 = b"BT /F1 10 Tf 72 720 Td (ColA | ColB | ColC) Tj 0 -14 Td (10   | 20   | 30) Tj 0 -14 Td (40   | 50   | 60) Tj 0 -14 Td (Nome: __________) Tj 0 -14 Td ([ ] Aceito) Tj ET"
    # Page 3: image-only / blank text (OCR needed)
    s3 = b"BT ET"

    objs = [
        b"1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
        b"2 0 obj\n<< /Type /Pages /Kids [3 0 R 4 0 R 5 0 R] /Count 3 >>\nendobj\n",
        b"3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 6 0 R /Resources << /Font << /F1 9 0 R >> >> >>\nendobj\n",
        b"4 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 7 0 R /Resources << /Font << /F1 9 0 R >> >> >>\nendobj\n",
        b"5 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 8 0 R /Resources << /Font << /F1 9 0 R >> >> >>\nendobj\n",
        f"6 0 obj\n<< /Length {len(s1)} >>\nstream\n".encode("ascii") + s1 + b"\nendstream\nendobj\n",
        f"7 0 obj\n<< /Length {len(s2)} >>\nstream\n".encode("ascii") + s2 + b"\nendstream\nendobj\n",
        f"8 0 obj\n<< /Length {len(s3)} >>\nstream\n".encode("ascii") + s3 + b"\nendstream\nendobj\n",
        b"9 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
    ]
    out = bytearray(b"%PDF-1.4\n")
    offsets = [0]
    for o in objs:
        offsets.append(len(out))
        out.extend(o)
    xref_pos = len(out)
    out.extend(f"xref\n0 {len(objs) + 1}\n0000000000 65535 f \n".encode("ascii"))
    for off in offsets[1:]:
        out.extend(f"{off:010d} 00000 n \n".encode("ascii"))
    out.extend(
        f"trailer\n<< /Size {len(objs) + 1} /Root 1 0 R >>\nstartxref\n{xref_pos}\n%%EOF\n".encode("ascii")
    )
    dest.write_bytes(bytes(out))


class ReadenConvertTests(unittest.TestCase):
    def test_epub_spine_merge_image_dedup_and_font_quarantine(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = Path(tmp)
            epub_path = tmp_path / "sample.epub"
            out_dir = tmp_path / "out"
            _build_minimal_epub(epub_path)

            report = convert.convert_file(epub_path, out_dir=out_dir, min_words=50)

            self.assertEqual(report["source_type"], "epub")
            self.assertEqual(report["title"], "Livro Fragmentado")
            self.assertEqual(report["author"], "Autor Teste")
            # Short epigraph merged into ch1 -> 2 scenes total
            self.assertEqual(report["stats"]["scene_count"], 2)
            self.assertEqual(report["stats"]["merged_fragment_count"], 1)
            # Identical images deduplicated to 1 file
            self.assertEqual(report["stats"]["deduplicated_images"], 1)
            img_files = list((out_dir / "assets" / "img").iterdir())
            self.assertEqual(len(img_files), 1)
            # Fonts quarantined outside assets/
            self.assertEqual(report["stats"]["quarantined_font_count"], 2)
            q_files = sorted(p.name for p in (out_dir / "quarantine_fonts").iterdir())
            self.assertEqual(q_files, ["custom.ttf", "font_rsrc_01.otf"])
            self.assertFalse((out_dir / "assets" / "fonts").exists())

            manuscript = (out_dir / "manuscript.md").read_text(encoding="utf-8")
            self.assertIn("Curta epígrafe.", manuscript)
            self.assertLess(
                manuscript.index("Primeiro Capítulo"),
                manuscript.index("Segundo Capítulo"),
            )
            self.assertNotIn("font_rsrc_01.otf", manuscript)

    def test_pdf_dehyphenation_table_and_ocr_flagging(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = Path(tmp)
            pdf_path = tmp_path / "doc.pdf"
            out_dir = tmp_path / "out_pdf"
            _build_synthetic_pdf(pdf_path)

            report = convert.convert_file(pdf_path, out_dir=out_dir)

            self.assertEqual(report["source_type"], "pdf")
            self.assertIn(2, report["table_or_form_pages"])
            self.assertIn(3, report["ocr_needed_pages"])
            self.assertTrue(report["needs_ai_cleanup"])
            manuscript = (out_dir / "manuscript.md").read_text(encoding="utf-8")
            self.assertIn("palavra continua na linha seguinte", manuscript)

    def test_ai_convert_validate_pass_and_fail_exit_codes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = Path(tmp)
            epub_path = tmp_path / "valid.epub"
            out_dir = tmp_path / "out_ai"
            dist_dir = tmp_path / "dist"
            _build_minimal_epub(epub_path)

            rc = ai_convert.main(
                [
                    str(epub_path),
                    "--out-dir",
                    str(out_dir),
                    "--pack",
                    "--dist-dir",
                    str(dist_dir),
                ]
            )
            self.assertEqual(rc, 0)
            self.assertTrue((dist_dir / "valid.readen").is_file())
            self.assertTrue((out_dir / "ai-cleanup-manifest.json").is_file())

            # Negative test: broken workspace fails readen-cli validate loudly with non-zero exit
            broken_dir = tmp_path / "broken_book"
            broken_dir.mkdir()
            (broken_dir / "manifest.json").write_text(
                json.dumps(
                    {
                        "format_version": "0.3",
                        "id": "broken",
                        "title": "Broken",
                        "author": "Test",
                        "entry_scene": "missing_scene",
                        "scenes": [],
                    }
                ),
                encoding="utf-8",
            )
            val_proc = convert.run_readen_cli(["validate", str(broken_dir)])
            self.assertNotEqual(val_proc.returncode, 0)

            # Negative test: ai_convert exits 1 when input is invalid/missing
            rc_fail = ai_convert.main([str(tmp_path / "does_not_exist.epub")])
            self.assertNotEqual(rc_fail, 0)


if __name__ == "__main__":
    unittest.main()
