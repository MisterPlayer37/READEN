use std::collections::{HashMap, HashSet, VecDeque};
use std::fs;
use std::path::{Component, Path};

use serde::Serialize;

use crate::manifest::{Manifest, Theme};
use crate::scene::{Block, Scene};

#[derive(Debug, Clone, Serialize)]
pub struct TocEntry {
    pub id: String,
    pub title: String,
    pub order: usize,
    pub kind: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub return_target: Option<String>,
}

#[derive(Debug, Clone, Serialize)]
pub struct Toc {
    pub entries: Vec<TocEntry>,
}

#[derive(Debug, Default)]
pub struct ValidationReport {
    pub errors: Vec<String>,
    pub warnings: Vec<String>,
    pub manifest: Option<Manifest>,
    pub scenes: Vec<Scene>,
    pub theme_tilemap_src: Option<String>,
    pub theme_font_file: Option<String>,
}

impl ValidationReport {
    pub fn is_ok(&self) -> bool {
        self.errors.is_empty()
    }
}

pub fn is_safe_relative_path(raw: &str) -> bool {
    if raw.is_empty() {
        return false;
    }
    let path = Path::new(raw);
    if path.is_absolute() {
        return false;
    }
    path.components()
        .all(|c| !matches!(c, Component::ParentDir | Component::RootDir | Component::Prefix(_)))
}

fn check_font_file(
    book_dir: &Path,
    rel_path: &str,
    context: &str,
    lenient: bool,
    errors: &mut Vec<String>,
    warnings: &mut Vec<String>,
) {
    let lower = rel_path.to_ascii_lowercase();
    if !lower.ends_with(".ttf") && !lower.ends_with(".otf") {
        let msg = format!("{context}: font_file '{rel_path}' must be .ttf or .otf");
        if lenient {
            warnings.push(msg);
        } else {
            errors.push(msg);
        }
        return;
    }
    let mut font_errs = Vec::new();
    check_asset_exists(book_dir, rel_path, context, &mut font_errs);
    if !font_errs.is_empty() {
        if lenient {
            warnings.extend(font_errs);
        } else {
            errors.extend(font_errs);
        }
    }
}

fn check_asset_exists(book_dir: &Path, rel_path: &str, context: &str, errors: &mut Vec<String>) {
    if !is_safe_relative_path(rel_path) {
        errors.push(format!("{context}: invalid relative path '{rel_path}'"));
        return;
    }
    let full = book_dir.join(rel_path);
    if !full.is_file() {
        errors.push(format!("{context}: missing asset '{rel_path}'"));
    }
}

pub fn validate_book(book_dir: &Path) -> ValidationReport {
    let mut report = ValidationReport::default();

    let manifest_path = book_dir.join("manifest.json");
    let manifest_raw = match fs::read_to_string(&manifest_path) {
        Ok(s) => s,
        Err(e) => {
            report
                .errors
                .push(format!("manifest.json: failed to read ({e})"));
            return report;
        }
    };

    let manifest: Manifest = match serde_json::from_str(&manifest_raw) {
        Ok(m) => m,
        Err(e) => {
            report
                .errors
                .push(format!("manifest.json: invalid JSON ({e})"));
            return report;
        }
    };

    if manifest.format_version != "0.1"
        && manifest.format_version != "0.2"
        && manifest.format_version != "0.3"
    {
        report.errors.push(format!(
            "manifest.json: unsupported format_version '{}' (expected '0.1', '0.2', or '0.3')",
            manifest.format_version
        ));
    }

    if let Some(assets) = &manifest.assets {
        for audio in &assets.audio {
            check_asset_exists(book_dir, audio, "manifest.assets.audio", &mut report.errors);
        }
        for map in &assets.maps {
            check_asset_exists(book_dir, map, "manifest.assets.maps", &mut report.errors);
        }
    }

    if let Some(theme_rel) = &manifest.theme_file {
        if !is_safe_relative_path(theme_rel) {
            report.errors.push(format!(
                "manifest.theme_file: invalid relative path '{theme_rel}'"
            ));
        } else {
            let theme_path = book_dir.join(theme_rel);
            match fs::read_to_string(&theme_path) {
                Err(e) => report
                    .errors
                    .push(format!("manifest.theme_file '{theme_rel}': failed to read ({e})")),
                Ok(raw) => match serde_json::from_str::<Theme>(&raw) {
                    Err(e) => report
                        .errors
                        .push(format!("{theme_rel}: invalid theme JSON ({e})")),
                    Ok(theme) => {
                        if let Some(ff) = &theme.font_file {
                            check_font_file(
                                book_dir,
                                ff,
                                &format!("{theme_rel} font_file"),
                                manifest.compat_lenient,
                                &mut report.errors,
                                &mut report.warnings,
                            );
                            report.theme_font_file = Some(ff.clone());
                        }
                        if let Some(tm) = &theme.tilemap {
                            check_asset_exists(
                                book_dir,
                                &tm.src,
                                &format!("{theme_rel} tilemap.src"),
                                &mut report.errors,
                            );
                            for (name, rect) in &tm.regions {
                                if rect.w == 0 || rect.h == 0 {
                                    report.errors.push(format!(
                                        "{theme_rel}: tilemap region '{name}' must have w > 0 and h > 0"
                                    ));
                                }
                            }
                            report.theme_tilemap_src = Some(tm.src.clone());
                        }
                    }
                },
            }
        }
    }

    if let Some(cover) = &manifest.cover {
        if let Some(img) = &cover.image {
            check_asset_exists(
                book_dir,
                img,
                "manifest.cover.image",
                &mut report.errors,
            );
        }
        if let Some(st) = &cover.style
            && !is_builtin_style(st)
            && !manifest.styles.contains_key(st)
            && !manifest.tilemaps.contains_key(st)
        {
            report.errors.push(format!(
                "manifest.cover.style: unknown style '{st}'"
            ));
        }
    }

    if let Some(theme) = &manifest.theme
        && let Some(ff) = &theme.font_file
    {
        check_font_file(
            book_dir,
            ff,
            "manifest.theme.font_file",
            manifest.compat_lenient,
            &mut report.errors,
            &mut report.warnings,
        );
    }

    for (style_id, style) in manifest.styles.iter().chain(manifest.tilemaps.iter()) {
        if let Some(ff) = &style.font_file {
            check_font_file(
                book_dir,
                ff,
                &format!("manifest.styles.{style_id}.font_file"),
                manifest.compat_lenient,
                &mut report.errors,
                &mut report.warnings,
            );
        }
        if let Some(tm_path) = &style.tilemap {
            check_asset_exists(
                book_dir,
                tm_path,
                &format!("manifest.styles.{style_id}.tilemap"),
                &mut report.errors,
            );
        }
        for (region_name, rect) in &style.regions {
            if rect.w == 0 || rect.h == 0 {
                report.errors.push(format!(
                    "manifest.styles.{style_id}.regions.{region_name}: must have w > 0 and h > 0"
                ));
            }
        }
    }

    if let Some(atlas) = &manifest.map_atlas {
        check_asset_exists(
            book_dir,
            &atlas.base_svg,
            "manifest.map_atlas.base_svg",
            &mut report.errors,
        );
        for (entity_id, entity) in &atlas.entities {
            for (state_id, svg_path) in &entity.states {
                check_asset_exists(
                    book_dir,
                    svg_path,
                    &format!("manifest.map_atlas.entities.{entity_id}.states.{state_id}"),
                    &mut report.errors,
                );
            }
        }
    }

    let mut scenes_by_id: HashMap<String, Scene> = HashMap::new();
    let mut ordered_scenes = Vec::new();

    for rel_scene in &manifest.scenes {
        if !is_safe_relative_path(rel_scene) {
            report.errors.push(format!(
                "manifest.scenes: invalid relative path '{rel_scene}'"
            ));
            continue;
        }
        let scene_path = book_dir.join(rel_scene);
        let raw = match fs::read_to_string(&scene_path) {
            Ok(s) => s,
            Err(e) => {
                report
                    .errors
                    .push(format!("{rel_scene}: failed to read ({e})"));
                continue;
            }
        };
        let scene: Scene = match serde_json::from_str(&raw) {
            Ok(s) => s,
            Err(e) => {
                report
                    .errors
                    .push(format!("{rel_scene}: invalid JSON ({e})"));
                continue;
            }
        };

        if scenes_by_id.contains_key(&scene.id) {
            report.errors.push(format!(
                "{rel_scene}: duplicate scene id '{}'",
                scene.id
            ));
            continue;
        }

        for block in &scene.blocks {
            match block {
                Block::Audio { src, .. } => {
                    check_asset_exists(
                        book_dir,
                        src,
                        &format!("scene '{}' audio block", scene.id),
                        &mut report.errors,
                    );
                }
                Block::MapUpdate {
                    entity_id,
                    asset_state,
                } => match &manifest.map_atlas {
                    None => {
                        report.warnings.push(format!(
                            "scene '{}': map_update for '{}' ignored (no manifest.map_atlas)",
                            scene.id, entity_id
                        ));
                    }
                    Some(atlas) => match atlas.entities.get(entity_id) {
                        None => {
                            report.errors.push(format!(
                                "scene '{}': map_update references unknown entity_id '{}'",
                                scene.id, entity_id
                            ));
                        }
                        Some(entity) => {
                            if !entity.states.contains_key(asset_state) {
                                report.errors.push(format!(
                                    "scene '{}': map_update references unknown asset_state '{}' on entity '{}'",
                                    scene.id, asset_state, entity_id
                                ));
                            }
                        }
                    },
                },
                Block::Text { text } => {
                    validate_inline_tags(
                        text,
                        &scene.id,
                        book_dir,
                        &manifest,
                        &mut report.errors,
                        &mut report.warnings,
                    );
                }
            }
        }

        scenes_by_id.insert(scene.id.clone(), scene.clone());
        ordered_scenes.push(scene);
    }

    if !scenes_by_id.contains_key(&manifest.entry_scene) {
        report.errors.push(format!(
            "manifest.entry_scene: scene '{}' not found",
            manifest.entry_scene
        ));
    }

    let mut granted_flags: HashSet<String> = HashSet::new();
    for scene in &ordered_scenes {
        let is_cover = scene.is_cover == Some(true) || scene.id == "cover";
        if is_cover && (!scene.branches.is_empty() || !scene.choices.is_empty()) {
            report.errors.push(format!(
                "cover scene '{}' cannot declare branches or choices",
                scene.id
            ));
        }
        for flag in &scene.set_flags {
            granted_flags.insert(flag.clone());
        }
        if let Some(next_id) = &scene.next
            && !scenes_by_id.contains_key(next_id)
        {
            report.errors.push(format!(
                "scene '{}': next targets missing scene '{}'",
                scene.id, next_id
            ));
        }
        for branch in &scene.branches {
            if !scenes_by_id.contains_key(&branch.target) {
                report.errors.push(format!(
                    "scene '{}': branch '{}' targets missing scene '{}'",
                    scene.id, branch.label, branch.target
                ));
            }
        }
        for choice in &scene.choices {
            if !scenes_by_id.contains_key(&choice.target) {
                report.errors.push(format!(
                    "scene '{}': choice '{}' targets missing scene '{}'",
                    scene.id, choice.label, choice.target
                ));
            }
        }
    }

    // Reachability check (warning only)
    if scenes_by_id.contains_key(&manifest.entry_scene) {
        let mut visited: HashSet<String> = HashSet::new();
        let mut queue: VecDeque<String> = VecDeque::new();
        visited.insert(manifest.entry_scene.clone());
        queue.push_back(manifest.entry_scene.clone());

        while let Some(id) = queue.pop_front() {
            if let Some(scene) = scenes_by_id.get(&id) {
                let targets = scene
                    .next
                    .iter()
                    .chain(scene.branches.iter().map(|b| &b.target))
                    .chain(scene.choices.iter().map(|c| &c.target));
                for target in targets {
                    if scenes_by_id.contains_key(target) && visited.insert(target.clone()) {
                        queue.push_back(target.clone());
                    }
                }
            }
        }

        for scene in &ordered_scenes {
            if !visited.contains(&scene.id) {
                report
                    .warnings
                    .push(format!("unreachable scene '{}'", scene.id));
            }
        }
    }

    // Ungranted require_flags check (warning only)
    let mut warned_flags: HashSet<String> = HashSet::new();
    for scene in &ordered_scenes {
        let reqs = scene
            .choices
            .iter()
            .flat_map(|c| c.require_flags.iter())
            .chain(scene.branches.iter().flat_map(|b| b.require_flags.iter()));
        for req in reqs {
            if !granted_flags.contains(req) && warned_flags.insert(req.clone()) {
                report.warnings.push(format!(
                    "require_flags '{req}' (e.g. in scene '{}') is never granted by any scene",
                    scene.id
                ));
            }
        }
    }

    report.manifest = Some(manifest);
    report.scenes = ordered_scenes;
    report
}

pub fn build_toc(manifest: &Manifest, scenes: &[Scene]) -> Toc {
    let by_id: HashMap<&str, &Scene> = scenes.iter().map(|s| (s.id.as_str(), s)).collect();
    let mut visited: HashSet<String> = HashSet::new();
    let mut entries: Vec<TocEntry> = Vec::new();

    let first_story_id: Option<String> = if let Some(entry) = by_id.get(manifest.entry_scene.as_str()) {
        if entry.is_cover == Some(true) || entry.id == "cover" {
            visited.insert(entry.id.clone());
            entry.next.clone()
        } else {
            Some(entry.id.clone())
        }
    } else {
        None
    };

    let mut current_order_nodes: Vec<String> = Vec::new();
    let mut cursor = first_story_id;
    while let Some(id) = cursor {
        if !visited.insert(id.clone()) {
            break;
        }
        if let Some(scene) = by_id.get(id.as_str()) {
            let is_term = scene.is_ending == Some(true)
                || (scene.next.is_none() && scene.branches.is_empty() && scene.choices.is_empty());
            entries.push(TocEntry {
                id: scene.id.clone(),
                title: scene.title.clone(),
                order: 0,
                kind: if is_term {
                    "terminal".to_string()
                } else {
                    "trunk".to_string()
                },
                return_target: None,
            });
            current_order_nodes.push(scene.id.clone());
            cursor = scene.next.clone();
        } else {
            break;
        }
    }

    let mut order = 1usize;
    while !current_order_nodes.is_empty() {
        let mut next_order_nodes: Vec<String> = Vec::new();
        for node_id in &current_order_nodes {
            let Some(scene) = by_id.get(node_id.as_str()) else {
                continue;
            };
            let branch_targets = scene
                .branches
                .iter()
                .map(|b| b.target.as_str())
                .chain(scene.choices.iter().map(|c| c.target.as_str()));
            for target in branch_targets {
                let mut b_cursor = Some(target.to_string());
                while let Some(bid) = b_cursor {
                    if !visited.insert(bid.clone()) {
                        break;
                    }
                    if let Some(b_scene) = by_id.get(bid.as_str()) {
                        let (kind, return_target) = if let Some(nxt) = &b_scene.next {
                            if visited.contains(nxt) {
                                ("convergent".to_string(), Some(nxt.clone()))
                            } else if b_scene.is_ending == Some(true) {
                                ("terminal".to_string(), None)
                            } else {
                                ("branch".to_string(), None)
                            }
                        } else if b_scene.is_ending == Some(true)
                            || (b_scene.branches.is_empty() && b_scene.choices.is_empty())
                        {
                            ("terminal".to_string(), None)
                        } else {
                            ("branch".to_string(), None)
                        };
                        entries.push(TocEntry {
                            id: b_scene.id.clone(),
                            title: b_scene.title.clone(),
                            order,
                            kind,
                            return_target,
                        });
                        next_order_nodes.push(b_scene.id.clone());
                        b_cursor = b_scene.next.clone();
                    } else {
                        break;
                    }
                }
            }
        }
        current_order_nodes = next_order_nodes;
        order += 1;
    }

    for scene in scenes {
        if !visited.contains(&scene.id) && scene.is_cover != Some(true) && scene.id != "cover" {
            entries.push(TocEntry {
                id: scene.id.clone(),
                title: scene.title.clone(),
                order,
                kind: "orphan".to_string(),
                return_target: None,
            });
        }
    }

    Toc { entries }
}

pub fn render_mermaid_graph(entry_scene: &str, scenes: &[Scene]) -> String {
    let dummy_manifest = Manifest {
        format_version: "0.3".to_string(),
        id: "graph".to_string(),
        title: "graph".to_string(),
        author: "graph".to_string(),
        entry_scene: entry_scene.to_string(),
        scenes: Vec::new(),
        assets: None,
        map_atlas: None,
        theme: None,
        theme_file: None,
        styles: Default::default(),
        tilemaps: Default::default(),
        compat_lenient: true,
        cover: None,
        companion_assets: None,
    };
    let toc = build_toc(&dummy_manifest, scenes);
    let toc_by_id: HashMap<&str, &TocEntry> =
        toc.entries.iter().map(|e| (e.id.as_str(), e)).collect();

    let mut out = String::from("graph TD\n");
    for s in scenes {
        let label = s.title.replace('"', "'");
        let node_def = if s.is_cover == Some(true) || s.id == "cover" {
            format!("  {}[\"{} (Capa)\"]\n", s.id, label)
        } else if let Some(entry) = toc_by_id.get(s.id.as_str()) {
            match entry.kind.as_str() {
                "terminal" => format!("  {}[[\"{}\"]]\n", s.id, label),
                "orphan" => format!("  {}{{{{\"{} (Isolado)\"}}}}\n", s.id, label),
                "trunk" => format!("  {}[\"{}\"]\n", s.id, label),
                _ => format!("  {}(\"{}\")\n", s.id, label),
            }
        } else {
            format!("  {}{{{{\"{} (Isolado)\"}}}}\n", s.id, label)
        };
        out.push_str(&node_def);
    }

    for s in scenes {
        if let Some(next_id) = &s.next {
            let is_convergent = toc_by_id
                .get(s.id.as_str())
                .is_some_and(|e| e.kind == "convergent");
            if is_convergent {
                out.push_str(&format!("  {} -. retorno .-> {}\n", s.id, next_id));
            } else {
                out.push_str(&format!("  {} --> {}\n", s.id, next_id));
            }
        }
        for b in &s.branches {
            let slot = match b.slot {
                Some(crate::scene::BranchSlot::Top) => "top",
                Some(crate::scene::BranchSlot::Bottom) => "bottom",
                Some(crate::scene::BranchSlot::Split) => "split",
                None => "branch",
            };
            out.push_str(&format!("  {} -. {slot} .-> {}\n", s.id, b.target));
        }
        for c in &s.choices {
            out.push_str(&format!("  {} -. choice .-> {}\n", s.id, c.target));
        }
    }

    out
}

fn is_builtin_style(id: &str) -> bool {
    matches!(id, "paper" | "night" | "high_contrast")
}

fn validate_style_ref(id: &str, scene_id: &str, manifest: &Manifest, errors: &mut Vec<String>) {
    if id.is_empty()
        || (!is_builtin_style(id)
            && !manifest.styles.contains_key(id)
            && !manifest.tilemaps.contains_key(id))
    {
        errors.push(format!(
            "scene '{scene_id}': style '{id}' references unknown style/tilemap"
        ));
    }
}

fn validate_map_ref(
    entity_id: &str,
    asset_state: &str,
    scene_id: &str,
    manifest: &Manifest,
    errors: &mut Vec<String>,
    warnings: &mut Vec<String>,
) {
    match &manifest.map_atlas {
        None => warnings.push(format!(
            "scene '{scene_id}': map update ({entity_id}, {asset_state}) ignored (no manifest.map_atlas)"
        )),
        Some(atlas) => match atlas.entities.get(entity_id) {
            None => errors.push(format!(
                "scene '{scene_id}': map update references unknown entity_id '{entity_id}'"
            )),
            Some(ent) => {
                if !ent.states.contains_key(asset_state) {
                    errors.push(format!(
                        "scene '{scene_id}': map update references unknown asset_state '{asset_state}' on entity '{entity_id}'"
                    ));
                }
            }
        },
    }
}

fn validate_audio_ref(
    src: &str,
    mode: &str,
    scene_id: &str,
    book_dir: &Path,
    errors: &mut Vec<String>,
) {
    if !matches!(mode, "ambient" | "voice" | "sfx") {
        errors.push(format!(
            "scene '{scene_id}': audio invalid mode '{mode}' (expected ambient|voice|sfx)"
        ));
    }
    check_asset_exists(
        book_dir,
        src,
        &format!("scene '{scene_id}' inline audio"),
        errors,
    );
}

fn validate_inline_tags(
    text: &str,
    scene_id: &str,
    book_dir: &Path,
    manifest: &Manifest,
    errors: &mut Vec<String>,
    warnings: &mut Vec<String>,
) {
    // 1. Prior @style(...), @map(...), @audio(...) syntax
    let mut rest = text;
    while let Some(pos) = rest.find('@') {
        let after_at = &rest[pos + 1..];
        let Some(open_paren) = after_at.find('(') else {
            break;
        };
        let tag_name = &after_at[..open_paren];
        if !matches!(tag_name, "style" | "map" | "audio") {
            rest = &after_at[open_paren + 1..];
            continue;
        }
        let args_start = &after_at[open_paren + 1..];
        let Some(close_paren) = args_start.find(')') else {
            errors.push(format!("scene '{scene_id}': unclosed @{tag_name}(...) tag"));
            break;
        };
        let args_raw = &args_start[..close_paren];
        let parts: Vec<&str> = args_raw.split(',').map(str::trim).collect();

        match tag_name {
            "style" => validate_style_ref(parts.first().copied().unwrap_or(""), scene_id, manifest, errors),
            "map" => {
                if parts.len() != 2 || parts[0].is_empty() || parts[1].is_empty() {
                    errors.push(format!(
                        "scene '{scene_id}': @map({args_raw}) requires (entity_id, asset_state)"
                    ));
                } else {
                    validate_map_ref(parts[0], parts[1], scene_id, manifest, errors, warnings);
                }
            }
            "audio" => {
                if parts.len() != 2 || parts[0].is_empty() || parts[1].is_empty() {
                    errors.push(format!(
                        "scene '{scene_id}': @audio({args_raw}) requires (src, mode)"
                    ));
                } else {
                    validate_audio_ref(parts[0], parts[1], scene_id, book_dir, errors);
                }
            }
            _ => {}
        }

        rest = &args_start[close_paren + 1..];
    }

    // 2. LaTeX-style \style{...}, \audio{...}{...}, \mapupdate{...}{...}
    let bytes = text.as_bytes();
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'\\' {
            if i + 1 < bytes.len() && matches!(bytes[i + 1], b'\\' | b'{' | b'}') {
                i += 2;
                continue;
            }
            let name_start = i + 1;
            let mut name_end = name_start;
            while name_end < bytes.len() && bytes[name_end].is_ascii_alphabetic() {
                name_end += 1;
            }
            if name_end == name_start {
                i += 1;
                continue;
            }
            let macro_name = &text[name_start..name_end];
            let mut cursor = name_end;
            let mut args: Vec<String> = Vec::new();
            while cursor < bytes.len() && bytes[cursor] == b'{' {
                let mut depth = 1usize;
                let arg_start = cursor + 1;
                cursor += 1;
                while cursor < bytes.len() && depth > 0 {
                    if bytes[cursor] == b'\\' && cursor + 1 < bytes.len() {
                        cursor += 2;
                        continue;
                    }
                    if bytes[cursor] == b'{' {
                        depth += 1;
                    } else if bytes[cursor] == b'}' {
                        depth -= 1;
                    }
                    cursor += 1;
                }
                if depth == 0 {
                    args.push(text[arg_start..cursor - 1].trim().to_string());
                } else {
                    errors.push(format!("scene '{scene_id}': unclosed \\{macro_name}{{...}}"));
                    break;
                }
            }

            match macro_name {
                "style" => {
                    let id = args.first().map(String::as_str).unwrap_or("");
                    validate_style_ref(id, scene_id, manifest, errors);
                }
                "mapupdate" => {
                    if args.len() != 2 || args[0].is_empty() || args[1].is_empty() {
                        errors.push(format!(
                            "scene '{scene_id}': \\mapupdate requires 2 arguments {{entity}}{{state}}"
                        ));
                    } else {
                        validate_map_ref(&args[0], &args[1], scene_id, manifest, errors, warnings);
                    }
                }
                "audio" => {
                    if args.len() != 2 || args[0].is_empty() || args[1].is_empty() {
                        errors.push(format!(
                            "scene '{scene_id}': \\audio requires 2 arguments {{src}}{{mode}}"
                        ));
                    } else {
                        validate_audio_ref(&args[0], &args[1], scene_id, book_dir, errors);
                    }
                }
                "img" | "spoilerimg" => {
                    let src = args.first().map(String::as_str).unwrap_or("");
                    if args.is_empty() || args.len() > 2 || src.is_empty() {
                        errors.push(format!(
                            "scene '{scene_id}': \\{macro_name} requires 1 or 2 arguments {{src}}[{{caption}}]"
                        ));
                    } else {
                        let mut img_errors = Vec::new();
                        check_asset_exists(
                            book_dir,
                            src,
                            &format!("scene '{scene_id}' \\{macro_name}"),
                            &mut img_errors,
                        );
                        if !img_errors.is_empty() {
                            if manifest.compat_lenient {
                                warnings.extend(img_errors);
                            } else {
                                errors.extend(img_errors);
                            }
                        }
                    }
                }
                other => {
                    let msg = format!("scene '{scene_id}': unknown macro '\\{other}'");
                    if manifest.compat_lenient {
                        warnings.push(msg);
                    } else {
                        errors.push(msg);
                    }
                }
            }
            i = cursor;
        } else {
            i += 1;
        }
    }
}

pub fn extract_inline_asset_paths(text: &str) -> Vec<String> {
    let mut out = Vec::new();
    let bytes = text.as_bytes();
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'\\' {
            if i + 1 < bytes.len() && matches!(bytes[i + 1], b'\\' | b'{' | b'}') {
                i += 2;
                continue;
            }
            let name_start = i + 1;
            let mut name_end = name_start;
            while name_end < bytes.len() && bytes[name_end].is_ascii_alphabetic() {
                name_end += 1;
            }
            if name_end == name_start {
                i += 1;
                continue;
            }
            let macro_name = &text[name_start..name_end];
            let mut cursor = name_end;
            let mut first_arg: Option<String> = None;
            while cursor < bytes.len() && bytes[cursor] == b'{' {
                let mut depth = 1usize;
                let arg_start = cursor + 1;
                cursor += 1;
                while cursor < bytes.len() && depth > 0 {
                    if bytes[cursor] == b'\\' && cursor + 1 < bytes.len() {
                        cursor += 2;
                        continue;
                    }
                    if bytes[cursor] == b'{' {
                        depth += 1;
                    } else if bytes[cursor] == b'}' {
                        depth -= 1;
                    }
                    cursor += 1;
                }
                if depth == 0 && first_arg.is_none() {
                    first_arg = Some(text[arg_start..cursor - 1].trim().to_string());
                }
            }
            if matches!(macro_name, "img" | "spoilerimg" | "audio")
                && let Some(path) = first_arg
                && !path.is_empty()
            {
                out.push(path);
            }
            i = cursor;
        } else {
            i += 1;
        }
    }
    out
}
