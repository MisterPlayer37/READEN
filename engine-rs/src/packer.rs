use std::collections::BTreeSet;
use std::fs::{self, File};
use std::io::{Read, Write};
use std::path::Path;

use anyhow::{Context, Result, bail};
use serde::Serialize;
use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipArchive, ZipWriter};

use crate::manifest::Manifest;
use crate::scene::Block;
use crate::validator::{
    ValidationReport, build_toc, extract_inline_asset_paths, validate_book,
};

#[derive(Debug, Serialize)]
pub struct InspectSummary {
    pub id: String,
    pub title: String,
    pub format_version: String,
    pub scene_count: usize,
    pub asset_count: usize,
}

fn write_zip_entry(
    zip: &mut ZipWriter<File>,
    book_dir: &Path,
    rel_path: &str,
    options: SimpleFileOptions,
) -> Result<()> {
    let full_path = book_dir.join(rel_path);
    let bytes = fs::read(&full_path)
        .with_context(|| format!("failed to read '{}'", full_path.display()))?;
    zip.start_file(rel_path, options)
        .with_context(|| format!("failed to add '{rel_path}' to zip"))?;
    zip.write_all(&bytes)
        .with_context(|| format!("failed to write '{rel_path}' to zip"))?;
    Ok(())
}

pub fn pack_book(book_dir: &Path, out_file: &Path) -> Result<ValidationReport> {
    let report = validate_book(book_dir);
    if !report.is_ok() {
        bail!("validation failed:\n{}", report.errors.join("\n"));
    }

    let manifest = report
        .manifest
        .as_ref()
        .context("missing manifest after validation")?;

    if let Some(parent) = out_file.parent()
        && !parent.as_os_str().is_empty()
    {
        fs::create_dir_all(parent)
            .with_context(|| format!("failed to create '{}'", parent.display()))?;
    }

    let file = File::create(out_file)
        .with_context(|| format!("failed to create '{}'", out_file.display()))?;
    let mut zip = ZipWriter::new(file);
    let options = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

    let mut entries: BTreeSet<String> = BTreeSet::new();
    entries.insert("manifest.json".to_string());
    for scene_path in &manifest.scenes {
        entries.insert(scene_path.clone());
    }
    if let Some(assets) = &manifest.assets {
        for a in &assets.audio {
            entries.insert(a.clone());
        }
        for m in &assets.maps {
            entries.insert(m.clone());
        }
    }
    if let Some(atlas) = &manifest.map_atlas {
        entries.insert(atlas.base_svg.clone());
        for entity in atlas.entities.values() {
            for svg_path in entity.states.values() {
                entries.insert(svg_path.clone());
            }
        }
    }
    if let Some(theme_file) = &manifest.theme_file {
        entries.insert(theme_file.clone());
    }
    if let Some(tilemap_src) = &report.theme_tilemap_src {
        entries.insert(tilemap_src.clone());
    }
    if let Some(font_file) = &report.theme_font_file
        && book_dir.join(font_file).is_file()
    {
        entries.insert(font_file.clone());
    }
    if let Some(theme) = &manifest.theme
        && let Some(ff) = &theme.font_file
        && book_dir.join(ff).is_file()
    {
        entries.insert(ff.clone());
    }
    for style in manifest.styles.values().chain(manifest.tilemaps.values()) {
        if let Some(tm) = &style.tilemap {
            entries.insert(tm.clone());
        }
        if let Some(ff) = &style.font_file
            && book_dir.join(ff).is_file()
        {
            entries.insert(ff.clone());
        }
    }
    if let Some(cover) = &manifest.cover
        && let Some(img) = &cover.image
    {
        entries.insert(img.clone());
    }
    for scene in &report.scenes {
        for block in &scene.blocks {
            match block {
                Block::Audio { src, .. } => {
                    entries.insert(src.clone());
                }
                Block::Text { text } => {
                    for p in extract_inline_asset_paths(text) {
                        if book_dir.join(&p).is_file() {
                            entries.insert(p);
                        }
                    }
                }
                Block::MapUpdate { .. } => {}
            }
        }
    }

    for entry in entries {
        write_zip_entry(&mut zip, book_dir, &entry, options)?;
    }

    let toc = build_toc(manifest, &report.scenes);
    let toc_json = serde_json::to_string_pretty(&toc)?;
    zip.start_file("toc.json", options)
        .context("failed to add toc.json to zip")?;
    zip.write_all(toc_json.as_bytes())
        .context("failed to write toc.json to zip")?;

    zip.finish().context("failed to finalize .readen archive")?;
    Ok(report)
}

pub fn inspect_package(package_path: &Path) -> Result<InspectSummary> {
    let file = File::open(package_path)
        .with_context(|| format!("failed to open '{}'", package_path.display()))?;
    let mut archive = ZipArchive::new(file)
        .with_context(|| format!("failed to read zip '{}'", package_path.display()))?;

    let mut manifest_entry = archive
        .by_name("manifest.json")
        .context("package missing manifest.json")?;
    let mut raw = String::new();
    manifest_entry
        .read_to_string(&mut raw)
        .context("failed to read manifest.json")?;
    let manifest: Manifest =
        serde_json::from_str(&raw).context("failed to parse manifest.json")?;

    let asset_count = manifest
        .assets
        .as_ref()
        .map(|a| a.audio.len() + a.maps.len())
        .unwrap_or(0);

    Ok(InspectSummary {
        id: manifest.id,
        title: manifest.title,
        format_version: manifest.format_version,
        scene_count: manifest.scenes.len(),
        asset_count,
    })
}
