#!/usr/bin/env python3
"""Validate READEN split catalog manifests (catalog/v1/books.json & themes.json)."""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path
from typing import List

REPO_ROOT = Path(__file__).resolve().parents[1]
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")


def validate_manifest(path: Path, expected_branch: str, expected_ext: str) -> List[str]:
    errors: List[str] = []
    if not path.is_file():
        return [f"missing catalog file: {path}"]

    data = json.loads(path.read_text(encoding="utf-8"))
    if data.get("schema_version") != "1":
        errors.append(f"{path}: schema_version must be '1'")
    if data.get("branch") != expected_branch:
        errors.append(f"{path}: branch must be '{expected_branch}'")

    items = data.get("items")
    if not isinstance(items, list) or not items:
        errors.append(f"{path}: items must be a non-empty list")
        return errors

    seen_ids = set()
    for idx, item in enumerate(items):
        prefix = f"{path}[{idx}]"
        if not isinstance(item, dict):
            errors.append(f"{prefix}: item must be an object")
            continue
        item_id = item.get("id")
        if not isinstance(item_id, str) or not item_id.strip():
            errors.append(f"{prefix}: missing non-empty id")
        elif item_id in seen_ids:
            errors.append(f"{prefix}: duplicate id '{item_id}'")
        else:
            seen_ids.add(item_id)

        for field in ("title", "version"):
            val = item.get(field)
            if not isinstance(val, str) or not val.strip():
                errors.append(f"{prefix}: missing non-empty {field}")

        url = item.get("download_url", "")
        expected_prefix = (
            f"https://raw.githubusercontent.com/MisterPlayer37/READEN/refs/heads/{expected_branch}/"
        )
        if not isinstance(url, str) or not url.startswith(expected_prefix) or not url.endswith(expected_ext):
            errors.append(
                f"{prefix}: download_url must start with '{expected_prefix}' and end with '{expected_ext}'"
            )

        sha = item.get("sha256", "")
        if not isinstance(sha, str) or not SHA256_RE.match(sha.lower()):
            errors.append(f"{prefix}: sha256 must be 64 lowercase hex chars")

        size_bytes = item.get("size_bytes")
        if not isinstance(size_bytes, int) or size_bytes <= 0:
            errors.append(f"{prefix}: size_bytes must be a positive integer")

        # Optional companion .readenassets / on-demand asset fields
        assets_url = item.get("assets_url")
        if assets_url is not None:
            if not isinstance(assets_url, str) or not assets_url.startswith("https://") or not assets_url.endswith(".readenassets"):
                errors.append(f"{prefix}: assets_url must be an https:// URL ending with .readenassets")
        assets_sha = item.get("assets_sha256")
        if assets_sha is not None:
            if not isinstance(assets_sha, str) or not SHA256_RE.match(assets_sha.lower()):
                errors.append(f"{prefix}: assets_sha256 must be 64 lowercase hex chars")
        assets_size = item.get("assets_size_bytes")
        if assets_size is not None:
            if not isinstance(assets_size, int) or assets_size <= 0:
                errors.append(f"{prefix}: assets_size_bytes must be a positive integer")
        assets_base = item.get("assets_base_url")
        if assets_base is not None:
            if not isinstance(assets_base, str) or not assets_base.startswith("https://"):
                errors.append(f"{prefix}: assets_base_url must be an https:// URL")

    return errors


def main() -> int:
    books_path = REPO_ROOT / "catalog" / "v1" / "books.json"
    themes_path = REPO_ROOT / "catalog" / "v1" / "themes.json"

    errors = []
    errors.extend(validate_manifest(books_path, "library-books", ".readen"))
    errors.extend(validate_manifest(themes_path, "library-themes", ".readentheme"))

    if errors:
        for err in errors:
            print(f"ERROR: {err}", file=sys.stderr)
        return 1

    books_count = len(json.loads(books_path.read_text(encoding="utf-8"))["items"])
    themes_count = len(json.loads(themes_path.read_text(encoding="utf-8"))["items"])
    print(f"catalog validation: 0 error(s) (books={books_count}, themes={themes_count})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
