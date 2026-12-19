use std::fs;
use std::path::Path;

use anyhow::{Context, Result, bail};

use crate::manifest::{CoverSpec, Manifest};
use crate::packer::pack_book;
use crate::scene::{Block, Branch, BranchSlot, Scene};
use crate::validator::{ValidationReport, build_toc};

struct RawScene {
    id: String,
    title: Option<String>,
    next: Option<String>,
    explicit_no_next: bool,
    branches: Vec<Branch>,
    page_style: Option<String>,
    set_flags: Vec<String>,
    is_ending: bool,
    paragraphs: Vec<String>,
}

pub struct ParsedManuscript {
    pub cover: Option<CoverSpec>,
    pub scenes: Vec<Scene>,
}

fn parse_branch_spec(raw: &str, slot: BranchSlot) -> Result<Branch> {
    let (label, target) = if let Some((left, right)) = raw.split_once("->") {
        (left.trim().to_string(), right.trim().to_string())
    } else if let Some((left, right)) = raw.split_once('|') {
        (right.trim().to_string(), left.trim().to_string())
    } else {
        let single = raw.trim().to_string();
        (single.clone(), single)
    };

    if target.is_empty() || label.is_empty() {
        bail!("invalid branch specification '{raw}'");
    }

    Ok(Branch {
        label,
        target,
        slot: Some(slot),
        require_flags: Vec::new(),
        time_gate: None,
    })
}

pub fn parse_manuscript_full(md: &str) -> Result<ParsedManuscript> {
    let mut raw_scenes: Vec<RawScene> = Vec::new();
    let mut current: Option<RawScene> = None;
    let mut para_buf: Vec<String> = Vec::new();

    let mut cover_title: Option<String> = None;
    let mut cover_subtitle: Option<String> = None;
    let mut cover_author: Option<String> = None;
    let mut cover_image: Option<String> = None;
    let mut cover_style: Option<String> = None;

    let flush_para = |scene: &mut RawScene, buf: &mut Vec<String>| {
        if !buf.is_empty() {
            scene.paragraphs.push(buf.join(" "));
            buf.clear();
        }
    };

    for line in md.lines() {
        let trimmed = line.trim();
        if let Some(rest) = trimmed.strip_prefix("## @scene") {
            if let Some(mut prev) = current.take() {
                flush_para(&mut prev, &mut para_buf);
                raw_scenes.push(prev);
            }
            let id = rest.trim().to_string();
            if id.is_empty() {
                bail!("empty scene id in '## @scene'");
            }
            current = Some(RawScene {
                id,
                title: None,
                next: None,
                explicit_no_next: false,
                branches: Vec::new(),
                page_style: None,
                set_flags: Vec::new(),
                is_ending: false,
                paragraphs: Vec::new(),
            });
            continue;
        }

        if current.is_none() {
            if let Some(val) = trimmed.strip_prefix("@cover_title:") {
                cover_title = Some(val.trim().to_string());
            } else if let Some(val) = trimmed.strip_prefix("@cover_subtitle:") {
                cover_subtitle = Some(val.trim().to_string());
            } else if let Some(val) = trimmed.strip_prefix("@cover_author:") {
                cover_author = Some(val.trim().to_string());
            } else if let Some(val) = trimmed.strip_prefix("@cover_image:") {
                cover_image = Some(val.trim().to_string());
            } else if let Some(val) = trimmed.strip_prefix("@cover_style:") {
                cover_style = Some(val.trim().to_string());
            }
            continue;
        }

        let Some(scene) = current.as_mut() else {
            continue;
        };

        if let Some(val) = trimmed.strip_prefix("@title:") {
            flush_para(scene, &mut para_buf);
            scene.title = Some(val.trim().to_string());
        } else if let Some(val) = trimmed.strip_prefix("@next:") {
            flush_para(scene, &mut para_buf);
            let target = val.trim();
            if target.eq_ignore_ascii_case("none") || target.eq_ignore_ascii_case("null") {
                scene.explicit_no_next = true;
                scene.next = None;
            } else if !target.is_empty() {
                scene.next = Some(target.to_string());
            }
        } else if let Some(val) = trimmed.strip_prefix("@branch_top:") {
            flush_para(scene, &mut para_buf);
            scene.branches.push(parse_branch_spec(val, BranchSlot::Top)?);
        } else if let Some(val) = trimmed.strip_prefix("@branch_bottom:") {
            flush_para(scene, &mut para_buf);
            scene
                .branches
                .push(parse_branch_spec(val, BranchSlot::Bottom)?);
        } else if let Some(val) = trimmed.strip_prefix("@page_style:") {
            flush_para(scene, &mut para_buf);
            let style = val.trim();
            if !style.is_empty() {
                scene.page_style = Some(style.to_string());
            }
        } else if let Some(val) = trimmed.strip_prefix("@set_flags:") {
            flush_para(scene, &mut para_buf);
            for flag in val.split(',').map(str::trim).filter(|s| !s.is_empty()) {
                scene.set_flags.push(flag.to_string());
            }
        } else if let Some(val) = trimmed.strip_prefix("@ending:") {
            flush_para(scene, &mut para_buf);
            scene.is_ending = val.trim().eq_ignore_ascii_case("true");
        } else if trimmed.is_empty() {
            flush_para(scene, &mut para_buf);
        } else {
            para_buf.push(trimmed.to_string());
        }
    }

    if let Some(mut last) = current.take() {
        flush_para(&mut last, &mut para_buf);
        raw_scenes.push(last);
    }

    if raw_scenes.is_empty() {
        bail!("manuscript contains no '## @scene <id>' sections");
    }

    let mut scenes = Vec::with_capacity(raw_scenes.len() + 1);

    let has_cover = cover_title.is_some()
        || cover_subtitle.is_some()
        || cover_author.is_some()
        || cover_image.is_some()
        || cover_style.is_some();

    let cover_spec = if has_cover {
        let title = cover_title.unwrap_or_else(|| "READEN".to_string());
        let mut cover_blocks = Vec::new();
        let mut prefix = String::new();
        if let Some(st) = &cover_style {
            prefix.push_str(&format!("\\style{{{st}}} "));
        }
        if let Some(img) = &cover_image {
            prefix.push_str(&format!("\\img{{{img}}} "));
        }
        if let Some(sub) = &cover_subtitle {
            prefix.push_str(sub);
        }
        if !prefix.trim().is_empty() {
            cover_blocks.push(Block::Text {
                text: prefix.trim().to_string(),
            });
        }
        if let Some(auth) = &cover_author {
            cover_blocks.push(Block::Text {
                text: format!("Por {auth}"),
            });
        }

        let first_story_id = raw_scenes[0].id.clone();
        scenes.push(Scene {
            id: "cover".to_string(),
            title: title.clone(),
            blocks: cover_blocks,
            next: Some(first_story_id),
            branches: Vec::new(),
            page_style: Some("cover".to_string()),
            map_update: None,
            set_flags: Vec::new(),
            choices: Vec::new(),
            is_ending: None,
            is_cover: Some(true),
        });

        Some(CoverSpec {
            title,
            subtitle: cover_subtitle,
            author: cover_author,
            image: cover_image,
            style: cover_style,
        })
    } else {
        None
    };

    for i in 0..raw_scenes.len() {
        let r = &raw_scenes[i];
        let next = if r.next.is_some() {
            r.next.clone()
        } else if r.explicit_no_next || r.is_ending {
            None
        } else {
            raw_scenes.get(i + 1).map(|s| s.id.clone())
        };

        let blocks = r
            .paragraphs
            .iter()
            .map(|p| Block::Text { text: p.clone() })
            .collect();

        let is_cover = if r.id == "cover" { Some(true) } else { None };

        scenes.push(Scene {
            id: r.id.clone(),
            title: r.title.clone().unwrap_or_else(|| r.id.clone()),
            blocks,
            next,
            branches: r.branches.clone(),
            page_style: r.page_style.clone(),
            map_update: None,
            set_flags: r.set_flags.clone(),
            choices: Vec::new(),
            is_ending: if r.is_ending { Some(true) } else { None },
            is_cover,
        });
    }

    Ok(ParsedManuscript {
        cover: cover_spec,
        scenes,
    })
}

pub fn build_from_markdown(
    manuscript_path: &Path,
    book_dir: &Path,
    out_file: &Path,
) -> Result<ValidationReport> {
    let md = fs::read_to_string(manuscript_path)
        .with_context(|| format!("failed to read '{}'", manuscript_path.display()))?;
    let parsed = parse_manuscript_full(&md)?;

    let manifest_path = book_dir.join("manifest.json");
    let manifest_raw = fs::read_to_string(&manifest_path)
        .with_context(|| format!("failed to read '{}'", manifest_path.display()))?;
    let mut manifest: Manifest = serde_json::from_str(&manifest_raw)
        .with_context(|| format!("invalid JSON in '{}'", manifest_path.display()))?;

    let scenes_dir = book_dir.join("scenes");
    fs::create_dir_all(&scenes_dir)
        .with_context(|| format!("failed to create '{}'", scenes_dir.display()))?;

    let mut scene_paths = Vec::with_capacity(parsed.scenes.len());
    for scene in &parsed.scenes {
        let rel = format!("scenes/{}.json", scene.id);
        let full = book_dir.join(&rel);
        let json = serde_json::to_string_pretty(scene)?;
        fs::write(&full, format!("{json}\n"))
            .with_context(|| format!("failed to write '{}'", full.display()))?;
        scene_paths.push(rel);
    }

    manifest.scenes = scene_paths;
    manifest.cover = parsed.cover;
    if parsed.scenes.iter().any(|s| s.id == "cover" || s.is_cover == Some(true)) {
        manifest.entry_scene = "cover".to_string();
    } else if !parsed.scenes.iter().any(|s| s.id == manifest.entry_scene) {
        manifest.entry_scene = parsed.scenes[0].id.clone();
    }

    let manifest_json = serde_json::to_string_pretty(&manifest)?;
    fs::write(&manifest_path, format!("{manifest_json}\n"))
        .with_context(|| format!("failed to write '{}'", manifest_path.display()))?;

    let toc = build_toc(&manifest, &parsed.scenes);
    let toc_json = serde_json::to_string_pretty(&toc)?;
    fs::write(book_dir.join("toc.json"), format!("{toc_json}\n"))?;

    pack_book(book_dir, out_file)
}

pub fn init_book(book_dir: &Path) -> Result<()> {
    fs::create_dir_all(book_dir.join("assets/audio"))?;
    fs::create_dir_all(book_dir.join("assets/images"))?;
    fs::create_dir_all(book_dir.join("scenes"))?;

    let dir_name = book_dir
        .file_name()
        .and_then(|s| s.to_str())
        .filter(|s| !s.is_empty())
        .unwrap_or("my-readen-book");

    let manifest = format!(
        r#"{{
  "format_version": "0.3",
  "id": "{dir_name}",
  "title": "Novo Livro READEN",
  "author": "Autor",
  "entry_scene": "cover",
  "compat_lenient": true,
  "scenes": []
}}
"#
    );
    fs::write(book_dir.join("manifest.json"), manifest)?;

    let manuscript = r#"@cover_title: Novo Livro READEN
@cover_subtitle: Rascunho Inicial
@cover_author: Autor
@cover_style: paper

## @scene 01_inicio
@title: Capítulo 1 — Início
@next: 03_final
@branch_top: Explorar desvio -> 02_desvio

\style{paper} Escreva aqui o início da sua história. Toque na borda direita para avançar ou na faixa superior para o desvio.

## @scene 02_desvio
@title: Desvio Opcional

\style{night} Esta cena secundária retorna automaticamente ao capítulo final.

## @scene 03_final
@title: Capítulo Final
@ending: true

\style{high_contrast} Fim do modelo inicial. Edite manuscript.md e compile com readen-cli build-md.
"#;
    fs::write(book_dir.join("manuscript.md"), manuscript)?;
    Ok(())
}
