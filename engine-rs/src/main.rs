mod manifest;
mod md_builder;
mod packer;
mod scene;
mod validator;

use std::env;
use std::path::Path;
use std::process;

use anyhow::{Result, bail};

use crate::md_builder::{build_from_markdown, init_book, parse_manuscript_full};
use crate::packer::{inspect_package, pack_book, pack_book_split_assets, pack_theme};
use crate::validator::{ValidationReport, render_mermaid_graph, validate_book};

fn print_report(report: &ValidationReport) {
    for w in &report.warnings {
        eprintln!("warning: {w}");
    }
    for e in &report.errors {
        eprintln!("error: {e}");
    }
    println!(
        "validation: {} error(s), {} warning(s)",
        report.errors.len(),
        report.warnings.len()
    );
}

fn run(args: &[String]) -> Result<()> {
    let Some(cmd) = args.get(1).map(String::as_str) else {
        bail!("usage: readen-cli <init|validate|pack|pack-theme|inspect|build-md|graph> ...");
    };

    match cmd {
        "init" => {
            let book_dir = args
                .get(2)
                .ok_or_else(|| anyhow::anyhow!("usage: readen-cli init <book_dir>"))?;
            init_book(Path::new(book_dir))?;
            println!("initialized READEN book in {book_dir}");
        }
        "validate" => {
            let book_dir = args
                .get(2)
                .ok_or_else(|| anyhow::anyhow!("usage: readen-cli validate <book_dir>"))?;
            let report = validate_book(Path::new(book_dir));
            print_report(&report);
            if !report.is_ok() {
                process::exit(1);
            }
        }
        "pack" => {
            let book_dir = args.get(2).ok_or_else(|| {
                anyhow::anyhow!("usage: readen-cli pack <book_dir> <out_file.readen> [--split-assets]")
            })?;
            let out_file = args.get(3).ok_or_else(|| {
                anyhow::anyhow!("usage: readen-cli pack <book_dir> <out_file.readen> [--split-assets]")
            })?;
            let split_assets = args.iter().skip(4).any(|a| a == "--split-assets");
            if split_assets {
                let (report, assets_out) =
                    pack_book_split_assets(Path::new(book_dir), Path::new(out_file))?;
                for w in &report.warnings {
                    eprintln!("warning: {w}");
                }
                println!("packed {out_file} + {}", assets_out.display());
            } else {
                let report = pack_book(Path::new(book_dir), Path::new(out_file))?;
                for w in &report.warnings {
                    eprintln!("warning: {w}");
                }
                println!("packed {out_file}");
            }
        }
        "pack-theme" => {
            let theme_dir = args.get(2).ok_or_else(|| {
                anyhow::anyhow!("usage: readen-cli pack-theme <dir> -o <name.readentheme>")
            })?;
            let out_file = if args.get(3).map(String::as_str) == Some("-o") {
                args.get(4).ok_or_else(|| {
                    anyhow::anyhow!("usage: readen-cli pack-theme <dir> -o <name.readentheme>")
                })?
            } else {
                args.get(3).ok_or_else(|| {
                    anyhow::anyhow!("usage: readen-cli pack-theme <dir> -o <name.readentheme>")
                })?
            };
            let theme = pack_theme(Path::new(theme_dir), Path::new(out_file))?;
            println!("packed theme '{}' -> {out_file}", theme.id);
        }
        "inspect" => {
            let pkg = args
                .get(2)
                .ok_or_else(|| anyhow::anyhow!("usage: readen-cli inspect <file.readen> --json"))?;
            let json_flag = args.get(3).map(String::as_str);
            if json_flag != Some("--json") {
                bail!("usage: readen-cli inspect <file.readen> --json");
            }
            let summary = inspect_package(Path::new(pkg))?;
            println!("{}", serde_json::to_string_pretty(&summary)?);
        }
        "build-md" => {
            let md_path = args.get(2).ok_or_else(|| {
                anyhow::anyhow!(
                    "usage: readen-cli build-md <manuscript.md> <book_dir> <out.readen>"
                )
            })?;
            let book_dir = args.get(3).ok_or_else(|| {
                anyhow::anyhow!(
                    "usage: readen-cli build-md <manuscript.md> <book_dir> <out.readen>"
                )
            })?;
            let out_file = args.get(4).ok_or_else(|| {
                anyhow::anyhow!(
                    "usage: readen-cli build-md <manuscript.md> <book_dir> <out.readen>"
                )
            })?;
            let report = build_from_markdown(
                Path::new(md_path),
                Path::new(book_dir),
                Path::new(out_file),
            )?;
            for w in &report.warnings {
                eprintln!("warning: {w}");
            }
            println!(
                "built {} scenes -> {out_file} (0 error(s), {} warning(s))",
                report.scenes.len(),
                report.warnings.len()
            );
        }
        "graph" => {
            let input = args.get(2).ok_or_else(|| {
                anyhow::anyhow!("usage: readen-cli graph <book_dir_or_manuscript.md>")
            })?;
            let path = Path::new(input);
            if path.is_file() {
                let md = std::fs::read_to_string(path)?;
                let parsed = parse_manuscript_full(&md)?;
                let entry = parsed
                    .scenes
                    .first()
                    .map(|s| s.id.as_str())
                    .unwrap_or("cover");
                print!("{}", render_mermaid_graph(entry, &parsed.scenes));
            } else {
                let report = validate_book(path);
                let entry = report
                    .manifest
                    .as_ref()
                    .map(|m| m.entry_scene.as_str())
                    .unwrap_or("cover");
                print!("{}", render_mermaid_graph(entry, &report.scenes));
            }
        }
        other => bail!("unknown subcommand '{other}'"),
    }

    Ok(())
}

fn main() {
    let args: Vec<String> = env::args().collect();
    if let Err(err) = run(&args) {
        eprintln!("error: {err}");
        process::exit(1);
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;
    use std::path::PathBuf;

    struct TempDir(PathBuf);

    impl TempDir {
        fn new(name: &str) -> Self {
            let dir = env::temp_dir().join(format!(
                "readen_test_{name}_{}",
                process::id()
            ));
            let _ = fs::remove_dir_all(&dir);
            fs::create_dir_all(&dir).expect("create temp dir");
            Self(dir)
        }

        fn path(&self) -> &Path {
            &self.0
        }
    }

    impl Drop for TempDir {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.0);
        }
    }

    fn write_sample_book(root: &Path, entry_scene: &str, choice_target: &str) {
        fs::create_dir_all(root.join("scenes")).unwrap();
        fs::create_dir_all(root.join("assets/audio")).unwrap();
        fs::write(root.join("assets/audio/rain.ogg"), b"OGG_DUMMY").unwrap();

        let manifest = format!(
            r#"{{
  "format_version": "0.1",
  "id": "test-book",
  "title": "Test Book",
  "author": "Tester",
  "entry_scene": "{entry_scene}",
  "scenes": ["scenes/start.json", "scenes/end.json"],
  "assets": {{
    "audio": ["assets/audio/rain.ogg"]
  }}
}}"#
        );
        fs::write(root.join("manifest.json"), manifest).unwrap();

        let start = format!(
            r#"{{
  "id": "start",
  "title": "Start",
  "blocks": [
    {{ "type": "text", "text": "Hello." }},
    {{ "type": "audio", "src": "assets/audio/rain.ogg", "mode": "ambient" }}
  ],
  "set_flags": ["started"],
  "choices": [
    {{ "label": "Go", "target": "{choice_target}" }}
  ]
}}"#
        );
        fs::write(root.join("scenes/start.json"), start).unwrap();

        let end = r#"{
  "id": "end",
  "title": "End",
  "blocks": [{ "type": "text", "text": "Fin." }],
  "choices": [],
  "is_ending": true
}"#;
        fs::write(root.join("scenes/end.json"), end).unwrap();
    }

    #[test]
    fn valid_book_validates_packs_and_inspects() {
        let tmp = TempDir::new("valid");
        let book_dir = tmp.path().join("book");
        let out_file = tmp.path().join("out/test.readen");
        write_sample_book(&book_dir, "start", "end");

        let report = validate_book(&book_dir);
        assert!(report.is_ok(), "expected no errors: {:?}", report.errors);
        assert!(report.warnings.is_empty());

        pack_book(&book_dir, &out_file).expect("pack should succeed");
        assert!(out_file.is_file());

        let summary = inspect_package(&out_file).expect("inspect should succeed");
        let json = serde_json::to_string(&summary).expect("serialize summary");
        let parsed: serde_json::Value = serde_json::from_str(&json).expect("valid json");
        assert_eq!(parsed["id"], "test-book");
        assert_eq!(parsed["title"], "Test Book");
        assert_eq!(parsed["scene_count"], 2);
        assert_eq!(parsed["asset_count"], 1);
    }

    #[test]
    fn missing_target_fails_validation() {
        let tmp = TempDir::new("missing_target");
        let book_dir = tmp.path().join("book");
        write_sample_book(&book_dir, "start", "nonexistent");

        let report = validate_book(&book_dir);
        assert!(!report.is_ok());
        assert!(
            report
                .errors
                .iter()
                .any(|e| e.contains("nonexistent")),
            "expected missing target error, got: {:?}",
            report.errors
        );
    }

    #[test]
    fn missing_entry_scene_fails_validation() {
        let tmp = TempDir::new("missing_entry");
        let book_dir = tmp.path().join("book");
        write_sample_book(&book_dir, "ghost_entry", "end");

        let report = validate_book(&book_dir);
        assert!(!report.is_ok());
        assert!(
            report
                .errors
                .iter()
                .any(|e| e.contains("ghost_entry")),
            "expected missing entry_scene error, got: {:?}",
            report.errors
        );
    }

    fn write_v02_book(root: &Path, entity_id: &str, asset_state: &str) {
        fs::create_dir_all(root.join("scenes")).unwrap();
        fs::create_dir_all(root.join("assets/maps")).unwrap();
        fs::write(root.join("assets/maps/atlas.svg"), b"<svg/>").unwrap();
        fs::write(root.join("assets/maps/intact.svg"), b"<svg/>").unwrap();
        fs::write(root.join("assets/maps/destroyed.svg"), b"<svg/>").unwrap();

        let manifest = r#"{
  "format_version": "0.2",
  "id": "v02-test",
  "title": "V0.2 Test",
  "author": "Tester",
  "entry_scene": "a",
  "scenes": ["scenes/a.json", "scenes/b.json"],
  "map_atlas": {
    "base_svg": "assets/maps/atlas.svg",
    "entities": {
      "tower_alquimist": {
        "x": 100,
        "y": 50,
        "states": {
          "intact": "assets/maps/intact.svg",
          "tower_alquimist_destroyed": "assets/maps/destroyed.svg"
        }
      }
    }
  }
}"#;
        fs::write(root.join("manifest.json"), manifest).unwrap();

        let scene_a = r#"{
  "id": "a",
  "title": "A",
  "blocks": [{ "type": "text", "text": "Start" }],
  "next": "b"
}"#;
        fs::write(root.join("scenes/a.json"), scene_a).unwrap();

        let scene_b = format!(
            r#"{{
  "id": "b",
  "title": "B",
  "blocks": [
    {{ "type": "text", "text": "Boom" }},
    {{ "type": "map_update", "entity_id": "{entity_id}", "asset_state": "{asset_state}" }}
  ],
  "is_ending": true
}}"#
        );
        fs::write(root.join("scenes/b.json"), scene_b).unwrap();
    }

    #[test]
    fn v02_map_update_valid_and_invalid() {
        let tmp_ok = TempDir::new("v02_ok");
        let book_ok = tmp_ok.path().join("book");
        write_v02_book(&book_ok, "tower_alquimist", "tower_alquimist_destroyed");
        let ok_report = validate_book(&book_ok);
        assert!(ok_report.is_ok(), "expected ok: {:?}", ok_report.errors);
        assert!(ok_report.warnings.is_empty(), "expected no warnings: {:?}", ok_report.warnings);

        let tmp_bad_entity = TempDir::new("v02_bad_entity");
        let book_bad_entity = tmp_bad_entity.path().join("book");
        write_v02_book(&book_bad_entity, "unknown_tower", "intact");
        let bad_e = validate_book(&book_bad_entity);
        assert!(!bad_e.is_ok());
        assert!(bad_e.errors.iter().any(|e| e.contains("unknown_tower")));

        let tmp_bad_state = TempDir::new("v02_bad_state");
        let book_bad_state = tmp_bad_state.path().join("book");
        write_v02_book(&book_bad_state, "tower_alquimist", "missing_state");
        let bad_s = validate_book(&book_bad_state);
        assert!(!bad_s.is_ok());
        assert!(bad_s.errors.iter().any(|e| e.contains("missing_state")));
    }

    #[test]
    fn two_file_theme_validates_and_catches_missing_tilemap() {
        let tmp = TempDir::new("two_file_theme");
        let book_dir = tmp.path().join("book");
        write_v02_book(&book_dir, "tower_alquimist", "tower_alquimist_destroyed");

        let manifest_with_theme = r#"{
  "format_version": "0.2",
  "id": "theme-unit-test",
  "title": "Theme Unit",
  "author": "Tester",
  "entry_scene": "a",
  "scenes": ["scenes/a.json", "scenes/b.json"],
  "theme_file": "theme.json",
  "map_atlas": {
    "base_svg": "assets/maps/atlas.svg",
    "entities": {
      "tower_alquimist": {
        "x": 100,
        "y": 50,
        "states": {
          "intact": "assets/maps/intact.svg",
          "tower_alquimist_destroyed": "assets/maps/destroyed.svg"
        }
      }
    }
  }
}"#;
        fs::write(book_dir.join("manifest.json"), manifest_with_theme).unwrap();

        let theme_json = r##"{
  "id": "parchment",
  "palette": { "background": "#F4EFE6", "text": "#231F1B", "accent": "#7A3E26" },
  "font_family": "serif",
  "fallback_style": "default",
  "tilemap": {
    "src": "assets/theme/tilemap.png",
    "regions": {
      "background": { "x": 0, "y": 0, "w": 64, "h": 64 }
    }
  }
}"##;
        fs::write(book_dir.join("theme.json"), theme_json).unwrap();

        let missing_report = validate_book(&book_dir);
        assert!(!missing_report.is_ok());
        assert!(
            missing_report.errors.iter().any(|e| e.contains("tilemap.png")),
            "expected missing tilemap error, got: {:?}",
            missing_report.errors
        );

        fs::create_dir_all(book_dir.join("assets/theme")).unwrap();
        fs::write(book_dir.join("assets/theme/tilemap.png"), b"PNG_DUMMY").unwrap();
        let ok_report = validate_book(&book_dir);
        assert!(ok_report.is_ok(), "expected ok: {:?}", ok_report.errors);
    }

    #[test]
    fn v03_inline_tags_validate_and_catch_unknown_style() {
        let tmp = TempDir::new("v03_tags");
        let book_dir = tmp.path().join("book");
        write_v02_book(&book_dir, "tower_alquimist", "tower_alquimist_destroyed");
        fs::create_dir_all(book_dir.join("assets/theme")).unwrap();
        fs::create_dir_all(book_dir.join("assets/audio")).unwrap();
        fs::write(book_dir.join("assets/theme/t1.png"), b"PNG_DUMMY").unwrap();
        fs::write(book_dir.join("assets/audio/sfx.wav"), b"WAV_DUMMY").unwrap();

        let manifest_v03 = r##"{
  "format_version": "0.3",
  "id": "v03-tags",
  "title": "V0.3 Tags",
  "author": "Tester",
  "entry_scene": "a",
  "scenes": ["scenes/a.json", "scenes/b.json"],
  "styles": {
    "tile_map_1": {
      "tilemap": "assets/theme/t1.png",
      "palette": { "background": "#FAF8F5", "text": "#1A1A1A" },
      "regions": {
        "bg": { "x": 0, "y": 0, "w": 64, "h": 64 },
        "branch_top": { "x": 64, "y": 0, "w": 64, "h": 24 }
      }
    }
  },
  "map_atlas": {
    "base_svg": "assets/maps/atlas.svg",
    "entities": {
      "tower_alquimist": {
        "x": 100,
        "y": 50,
        "states": {
          "intact": "assets/maps/intact.svg",
          "tower_alquimist_destroyed": "assets/maps/destroyed.svg"
        }
      }
    }
  }
}"##;
        fs::write(book_dir.join("manifest.json"), manifest_v03).unwrap();

        let scene_a_ok = r#"{
  "id": "a",
  "title": "A",
  "blocks": [{ "type": "text", "text": "@style(tile_map_1) @audio(assets/audio/sfx.wav, sfx) @map(tower_alquimist, intact) Start." }],
  "next": "b"
}"#;
        fs::write(book_dir.join("scenes/a.json"), scene_a_ok).unwrap();
        let ok = validate_book(&book_dir);
        assert!(ok.is_ok(), "expected v0.3 ok: {:?}", ok.errors);

        let scene_a_bad = r#"{
  "id": "a",
  "title": "A",
  "blocks": [{ "type": "text", "text": "@style(missing_style) Start." }],
  "next": "b"
}"#;
        fs::write(book_dir.join("scenes/a.json"), scene_a_bad).unwrap();
        let bad = validate_book(&book_dir);
        assert!(!bad.is_ok());
        assert!(bad.errors.iter().any(|e| e.contains("missing_style")));
    }

    #[test]
    fn latex_macros_validate_and_respect_compat_lenient() {
        let tmp = TempDir::new("latex_macros");
        let book_dir = tmp.path().join("book");
        write_v02_book(&book_dir, "tower_alquimist", "tower_alquimist_destroyed");
        fs::create_dir_all(book_dir.join("assets/theme")).unwrap();
        fs::create_dir_all(book_dir.join("assets/audio")).unwrap();
        fs::write(book_dir.join("assets/theme/t1.png"), b"PNG_DUMMY").unwrap();
        fs::write(book_dir.join("assets/audio/sfx.wav"), b"WAV_DUMMY").unwrap();

        let make_manifest = |lenient: bool| format!(
            r##"{{
  "format_version": "0.3",
  "id": "macro-test",
  "title": "Macro Test",
  "author": "Tester",
  "entry_scene": "a",
  "scenes": ["scenes/a.json", "scenes/b.json"],
  "compat_lenient": {lenient},
  "styles": {{
    "tile_map_1": {{
      "tilemap": "assets/theme/t1.png",
      "palette": {{ "background": "#FAF8F5" }},
      "regions": {{ "bg": {{ "x": 0, "y": 0, "w": 64, "h": 64 }} }}
    }}
  }},
  "map_atlas": {{
    "base_svg": "assets/maps/atlas.svg",
    "entities": {{
      "tower_alquimist": {{
        "x": 100,
        "y": 50,
        "states": {{
          "intact": "assets/maps/intact.svg",
          "tower_alquimist_destroyed": "assets/maps/destroyed.svg"
        }}
      }}
    }}
  }}
}}"##
        );

        let scene_a = r#"{
  "id": "a",
  "title": "A",
  "blocks": [{ "type": "text", "text": "\\style{tile_map_1} \\audio{assets/audio/sfx.wav}{sfx} \\mapupdate{tower_alquimist}{intact} \\futuremacro{x} Escaped \\\\{braces\\}." }],
  "next": "b"
}"#;
        fs::write(book_dir.join("scenes/a.json"), scene_a).unwrap();

        fs::write(book_dir.join("manifest.json"), make_manifest(false)).unwrap();
        let strict = validate_book(&book_dir);
        assert!(!strict.is_ok());
        assert!(strict.errors.iter().any(|e| e.contains("futuremacro")));

        fs::write(book_dir.join("manifest.json"), make_manifest(true)).unwrap();
        let lenient = validate_book(&book_dir);
        assert!(lenient.is_ok(), "expected lenient ok: {:?}", lenient.errors);
        assert!(lenient.warnings.iter().any(|w| w.contains("futuremacro")));
    }

    #[test]
    fn build_md_parses_auto_next_branches_and_validates() {
        let tmp = TempDir::new("build_md");
        let book_dir = tmp.path().join("book");
        fs::create_dir_all(book_dir.join("assets/maps")).unwrap();
        fs::write(book_dir.join("assets/maps/atlas.svg"), b"<svg/>").unwrap();
        fs::write(
            book_dir.join("manifest.json"),
            r#"{
  "format_version": "0.3",
  "id": "md-test",
  "title": "MD Test",
  "author": "Author",
  "entry_scene": "s1",
  "scenes": []
}"#,
        )
        .unwrap();

        let md_ok = r#"
## @scene s1
@title: First
@branch_top: Desvio -> s2

Primeira cena com prosa linear.

## @scene s2
@title: Detour

Segunda cena (auto-next para s3).

## @scene s3
@title: End
@ending: true

Final da história.
"#;
        let md_path = tmp.path().join("manuscript.md");
        fs::write(&md_path, md_ok).unwrap();
        let out_readen = tmp.path().join("out/test.readen");

        let report = build_from_markdown(&md_path, &book_dir, &out_readen)
            .expect("build-md should succeed");
        assert_eq!(report.scenes.len(), 3);
        assert_eq!(report.scenes[0].next.as_deref(), Some("s2"));
        assert_eq!(report.scenes[1].next.as_deref(), Some("s3"));
        assert_eq!(report.scenes[2].next, None);
        assert!(out_readen.is_file());

        let md_bad = r#"
## @scene s1
@branch_bottom: Quebrado -> missing_target

Texto.
"#;
        fs::write(&md_path, md_bad).unwrap();
        let err = build_from_markdown(&md_path, &book_dir, &out_readen).unwrap_err();
        assert!(err.to_string().contains("missing_target"));
    }

    #[test]
    fn img_and_spoilerimg_macros_validate_and_check_assets() {
        let tmp = TempDir::new("img_macros");
        let book_dir = tmp.path().join("book");
        write_v02_book(&book_dir, "tower_alquimist", "tower_alquimist_destroyed");
        fs::create_dir_all(book_dir.join("assets/images")).unwrap();
        fs::write(book_dir.join("assets/images/inline.png"), b"PNG_DUMMY").unwrap();
        fs::write(book_dir.join("assets/images/secret.png"), b"PNG_DUMMY").unwrap();

        let make_manifest = |lenient: bool| {
            format!(
                r#"{{
  "format_version": "0.3",
  "id": "img-test",
  "title": "Img Test",
  "author": "Tester",
  "entry_scene": "a",
  "compat_lenient": {lenient},
  "scenes": ["scenes/a.json", "scenes/b.json"],
  "map_atlas": {{
    "base_svg": "assets/maps/atlas.svg",
    "entities": {{
      "tower_alquimist": {{
        "x": 100,
        "y": 50,
        "states": {{
          "intact": "assets/maps/intact.svg",
          "tower_alquimist_destroyed": "assets/maps/destroyed.svg"
        }}
      }}
    }}
  }}
}}"#
            )
        };

        fs::write(book_dir.join("manifest.json"), make_manifest(false)).unwrap();
        fs::write(
            book_dir.join("scenes/a.json"),
            r#"{
  "id": "a",
  "title": "A",
  "blocks": [{ "type": "text", "text": "\\img{assets/images/inline.png}{Legenda} \\spoilerimg{assets/images/secret.png}{Abrir mapa}" }],
  "next": "b"
}"#,
        )
        .unwrap();
        let ok = validate_book(&book_dir);
        assert!(ok.is_ok(), "expected ok: {:?}", ok.errors);

        fs::write(
            book_dir.join("scenes/a.json"),
            r#"{
  "id": "a",
  "title": "A",
  "blocks": [{ "type": "text", "text": "\\img{assets/images/missing.png}" }],
  "next": "b"
}"#,
        )
        .unwrap();
        let strict_bad = validate_book(&book_dir);
        assert!(!strict_bad.is_ok());
        assert!(strict_bad.errors.iter().any(|e| e.contains("missing.png")));

        fs::write(book_dir.join("manifest.json"), make_manifest(true)).unwrap();
        let lenient_ok = validate_book(&book_dir);
        assert!(lenient_ok.is_ok(), "expected lenient ok: {:?}", lenient_ok.errors);
        assert!(lenient_ok.warnings.iter().any(|w| w.contains("missing.png")));
    }

    #[test]
    fn cover_forbids_branches_and_toc_computes_n_order_with_cycle_guard() {
        let tmp = TempDir::new("cover_toc");
        let book_dir = tmp.path().join("book");
        fs::create_dir_all(book_dir.join("assets/images")).unwrap();
        fs::write(book_dir.join("assets/images/cover.png"), b"PNG_DUMMY").unwrap();
        fs::write(
            book_dir.join("manifest.json"),
            r#"{
  "format_version": "0.3",
  "id": "toc-test",
  "title": "TOC Test",
  "author": "Author",
  "entry_scene": "c1",
  "scenes": []
}"#,
        )
        .unwrap();

        let md_ok = r#"
@cover_title: Livro Teste
@cover_subtitle: Subtítulo
@cover_author: Autor
@cover_image: assets/images/cover.png

## @scene c1
@title: Cap 1
@branch_top: Ramo 1 -> b1

Texto 1.

## @scene c2
@title: Cap 2
@ending: true

Fim principal.

## @scene b1
@title: Ramo Ordem 1
@next: c2
@branch_bottom: Ramo 2 -> b2

Texto ramo 1.

## @scene b2
@title: Ramo Ordem 2
@next: b1

Ciclo de volta para b1.
"#;
        let md_path = tmp.path().join("manuscript.md");
        fs::write(&md_path, md_ok).unwrap();
        let out_readen = tmp.path().join("out/toc.readen");

        let report = build_from_markdown(&md_path, &book_dir, &out_readen)
            .expect("cover + n-order toc should succeed");
        let manifest = report.manifest.as_ref().unwrap();
        assert_eq!(manifest.entry_scene, "cover");

        let toc = crate::validator::build_toc(manifest, &report.scenes);
        let order_of = |id: &str| toc.entries.iter().find(|e| e.id == id).map(|e| e.order);
        assert_eq!(order_of("cover"), None);
        assert_eq!(order_of("c1"), Some(0));
        assert_eq!(order_of("c2"), Some(0));
        assert_eq!(order_of("b1"), Some(1));
        assert_eq!(order_of("b2"), Some(2));
        assert_eq!(toc.entries.len(), 4);

        // Verify toc.json was emitted in .readen ZIP
        let file = std::fs::File::open(&out_readen).unwrap();
        let mut zip = zip::ZipArchive::new(file).unwrap();
        assert!(zip.by_name("toc.json").is_ok());

        // Verify cover with branch is rejected
        let md_bad_cover = r#"
## @scene cover
@title: Capa Inválida
@branch_top: Proibido -> c1

Texto.

## @scene c1
@ending: true

Fim.
"#;
        fs::write(&md_path, md_bad_cover).unwrap();
        let err = build_from_markdown(&md_path, &book_dir, &out_readen).unwrap_err();
        assert!(err.to_string().contains("cover scene"));
    }

    #[test]
    fn atlas_less_book_validates_with_warning_and_toc_kinds() {
        let tmp = TempDir::new("atlas_less");
        let book_dir = tmp.path().join("book");
        fs::create_dir_all(&book_dir).unwrap();
        fs::write(
            book_dir.join("manifest.json"),
            r#"{
  "format_version": "0.3",
  "id": "no-atlas",
  "title": "No Atlas",
  "author": "Author",
  "entry_scene": "c1",
  "scenes": []
}"#,
        )
        .unwrap();

        let md = r#"
@cover_title: Sem Atlas

## @scene c1
@title: Cap 1
@branch_top: Desvio -> b1
@branch_bottom: Fim Alternativo -> b2

\mapupdate{beacon}{on} Texto principal.

## @scene c2
@title: Cap 2
@ending: true

Final principal.

## @scene b1
@title: Desvio Convergente
@next: c2

Volta para c2.

## @scene b2
@title: Ramo Terminal
@ending: true

Final alternativo.
"#;
        let md_path = tmp.path().join("manuscript.md");
        fs::write(&md_path, md).unwrap();
        let out_readen = tmp.path().join("out/no_atlas.readen");

        let report = build_from_markdown(&md_path, &book_dir, &out_readen)
            .expect("atlas-less book should build");
        assert!(report.is_ok());
        assert!(report.warnings.iter().any(|w| w.contains("no manifest.map_atlas")));

        let toc = crate::validator::build_toc(report.manifest.as_ref().unwrap(), &report.scenes);
        let find = |id: &str| toc.entries.iter().find(|e| e.id == id).unwrap();
        assert_eq!(find("c1").kind, "trunk");
        assert_eq!(find("c2").kind, "terminal");
        assert_eq!(find("b1").kind, "convergent");
        assert_eq!(find("b1").return_target.as_deref(), Some("c2"));
        assert_eq!(find("b2").kind, "terminal");
    }

    #[test]
    fn init_scaffolds_valid_book_with_builtin_themes() {
        let tmp = TempDir::new("init_book");
        let book_dir = tmp.path().join("sample-book");
        init_book(&book_dir).expect("init should succeed");
        assert!(book_dir.join("manifest.json").is_file());
        assert!(book_dir.join("manuscript.md").is_file());

        let out_readen = tmp.path().join("out/sample.readen");
        let report = build_from_markdown(
            &book_dir.join("manuscript.md"),
            &book_dir,
            &out_readen,
        )
        .expect("build-md on init output should succeed");
        assert!(report.is_ok(), "errors: {:?}", report.errors);
        assert!(report.warnings.is_empty(), "warnings: {:?}", report.warnings);
        assert!(out_readen.is_file());
    }

    #[test]
    fn graph_outputs_mermaid_with_branches_and_convergence() {
        let md = r#"
@cover_title: Capa

## @scene c1
@title: Cap 1
@branch_top: Desvio -> b1

Texto 1.

## @scene c2
@title: Cap 2
@ending: true

Fim.

## @scene b1
@title: Desvio
@next: c2

Retorno.
"#;
        let parsed = parse_manuscript_full(md).unwrap();
        let mermaid = render_mermaid_graph("cover", &parsed.scenes);
        assert!(mermaid.starts_with("graph TD\n"));
        assert!(mermaid.contains("cover --> c1"));
        assert!(mermaid.contains("c1 -. top .-> b1"));
        assert!(mermaid.contains("b1 -. retorno .-> c2"));
        assert!(mermaid.contains("c2[[\"Cap 2\"]]"));
    }

    #[test]
    fn theme_font_file_validates_extension_and_existence() {
        let tmp = TempDir::new("font_file");
        let book_dir = tmp.path().join("book");
        fs::create_dir_all(book_dir.join("scenes")).unwrap();
        fs::create_dir_all(book_dir.join("assets/fonts")).unwrap();
        fs::write(book_dir.join("assets/fonts/Tinos-Regular.ttf"), b"TTF_DUMMY").unwrap();
        fs::write(
            book_dir.join("scenes/a.json"),
            r#"{ "id": "a", "title": "A", "blocks": [{ "type": "text", "text": "Hi" }], "is_ending": true }"#,
        )
        .unwrap();

        let make_manifest = |ff: &str, lenient: bool| {
            format!(
                r##"{{
  "format_version": "0.3",
  "id": "font-test",
  "title": "Font Test",
  "author": "Tester",
  "entry_scene": "a",
  "compat_lenient": {lenient},
  "scenes": ["scenes/a.json"],
  "theme": {{
    "id": "custom",
    "palette": {{ "background": "#FAF8F5" }},
    "font_file": "{ff}"
  }}
}}"##
            )
        };

        fs::write(
            book_dir.join("manifest.json"),
            make_manifest("assets/fonts/Tinos-Regular.ttf", false),
        )
        .unwrap();
        let ok = validate_book(&book_dir);
        assert!(ok.is_ok(), "expected valid font_file ok: {:?}", ok.errors);

        fs::write(
            book_dir.join("manifest.json"),
            make_manifest("assets/fonts/bad.woff2", false),
        )
        .unwrap();
        let bad_ext = validate_book(&book_dir);
        assert!(!bad_ext.is_ok());
        assert!(bad_ext.errors.iter().any(|e| e.contains("must be .ttf or .otf")));

        fs::write(
            book_dir.join("manifest.json"),
            make_manifest("assets/fonts/missing.otf", false),
        )
        .unwrap();
        let strict_missing = validate_book(&book_dir);
        assert!(!strict_missing.is_ok());

        fs::write(
            book_dir.join("manifest.json"),
            make_manifest("assets/fonts/missing.otf", true),
        )
        .unwrap();
        let lenient_missing = validate_book(&book_dir);
        assert!(lenient_missing.is_ok());
        assert!(lenient_missing.warnings.iter().any(|w| w.contains("missing.otf")));
    }

    #[test]
    fn pack_theme_validates_and_creates_readentheme_archive() {
        let tmp = TempDir::new("pack_theme");
        let theme_dir = tmp.path().join("my_theme");
        fs::create_dir_all(theme_dir.join("fonts")).unwrap();
        fs::write(theme_dir.join("tilemap.png"), b"PNG_DUMMY").unwrap();
        fs::write(theme_dir.join("fonts/Tinos.ttf"), b"TTF_DUMMY").unwrap();
        fs::write(
            theme_dir.join("theme.json"),
            r##"{
  "id": "emerald-custom",
  "palette": { "background": "#0F1D18", "text": "#E5F2EC", "accent": "#4ADE80" },
  "font_file": "fonts/Tinos.ttf",
  "tilemap": {
    "src": "tilemap.png",
    "regions": { "background": { "x": 0, "y": 0, "w": 64, "h": 64 } }
  }
}"##,
        )
        .unwrap();

        let out = tmp.path().join("emerald.readentheme");
        let theme = pack_theme(&theme_dir, &out).expect("pack_theme should succeed");
        assert_eq!(theme.id, "emerald-custom");
        assert!(out.is_file());

        let file = fs::File::open(&out).unwrap();
        let mut zip = zip::ZipArchive::new(file).unwrap();
        assert!(zip.by_name("theme.json").is_ok());
        assert!(zip.by_name("tilemap.png").is_ok());
        assert!(zip.by_name("fonts/Tinos.ttf").is_ok());

        fs::remove_file(theme_dir.join("tilemap.png")).unwrap();
        let err = pack_theme(&theme_dir, &out).unwrap_err();
        assert!(err.to_string().contains("tilemap.png"));
    }

    #[test]
    fn pack_split_assets_emits_companion_readenassets_and_manifest_hashes() {
        let tmp = TempDir::new("split_assets");
        let book_dir = tmp.path().join("book");
        fs::create_dir_all(book_dir.join("scenes")).unwrap();
        fs::create_dir_all(book_dir.join("assets/img")).unwrap();
        fs::write(book_dir.join("assets/img/hero.webp"), b"RIFFWEBPDATA").unwrap();
        fs::write(
            book_dir.join("manifest.json"),
            r#"{
  "format_version": "0.3",
  "id": "split-test",
  "title": "Split Test",
  "author": "Tester",
  "entry_scene": "s1",
  "scenes": ["scenes/s1.json"]
}"#,
        )
        .unwrap();
        fs::write(
            book_dir.join("scenes/s1.json"),
            r#"{
  "id": "s1",
  "title": "Start",
  "blocks": [{ "type": "text", "text": "\\img{assets/img/hero.webp} Hello." }],
  "is_ending": true
}"#,
        )
        .unwrap();

        let out_readen = tmp.path().join("split-test.readen");
        let (_report, out_assets) =
            pack_book_split_assets(&book_dir, &out_readen).expect("split pack should succeed");
        assert!(out_readen.is_file());
        assert!(out_assets.is_file());
        assert_eq!(out_assets.extension().and_then(|s| s.to_str()), Some("readenassets"));

        let mut light_zip = zip::ZipArchive::new(fs::File::open(&out_readen).unwrap()).unwrap();
        assert!(light_zip.by_name("scenes/s1.json").is_ok());
        assert!(light_zip.by_name("assets/img/hero.webp").is_err());

        let mut manifest_raw = String::new();
        std::io::Read::read_to_string(&mut light_zip.by_name("manifest.json").unwrap(), &mut manifest_raw).unwrap();
        let parsed: crate::manifest::Manifest = serde_json::from_str(&manifest_raw).unwrap();
        let comp = parsed.companion_assets.expect("companion_assets must be populated");
        assert_eq!(comp.file, "split-test.readenassets");
        assert_eq!(comp.sha256.len(), 64);
        assert_eq!(comp.size_bytes, fs::metadata(&out_assets).unwrap().len());

        let mut assets_zip = zip::ZipArchive::new(fs::File::open(&out_assets).unwrap()).unwrap();
        assert!(assets_zip.by_name("manifest.json").is_ok());
        assert!(assets_zip.by_name("assets/img/hero.webp").is_ok());
    }
}
