mod manifest;
mod packer;
mod scene;
mod validator;

use std::env;
use std::path::Path;
use std::process;

use anyhow::{Result, bail};

use crate::packer::{inspect_package, pack_book};
use crate::validator::{ValidationReport, validate_book};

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
        bail!("usage: readen-cli <validate|pack|inspect> ...");
    };

    match cmd {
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
                anyhow::anyhow!("usage: readen-cli pack <book_dir> <out_file.readen>")
            })?;
            let out_file = args.get(3).ok_or_else(|| {
                anyhow::anyhow!("usage: readen-cli pack <book_dir> <out_file.readen>")
            })?;
            let report = pack_book(Path::new(book_dir), Path::new(out_file))?;
            for w in &report.warnings {
                eprintln!("warning: {w}");
            }
            println!("packed {out_file}");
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
}
