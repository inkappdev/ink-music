// Run as an integration test in a disposable Mornye Rust checkout. No external provider or network.
use mornye_mobile::ExtensionManager;
use serde_json::{Value, json};
use std::fs::File;
use std::io::Write;
use std::path::Path;

#[test]
fn ink_offline_download() {
    let tmp = tempfile::tempdir().unwrap();
    let dir = tmp.path();
    let package = dir.join("probe.sflx");
    let mut zip = zip::ZipWriter::new(File::create(&package).unwrap());
    let manifest = json!({
        "name":"ink.probe", "displayName":"Ink probe", "version":"1.0.0",
        "description":"Generated silence for a local compatibility test",
        "type":["download_provider"], "permissions":{"file":true}
    });
    // One second of 8 kHz mono silence, generated with libFLAC.
    let script = r#"registerExtension({
      download(id, quality, path) {
        if (id !== "silence" || quality !== "FLAC") return {success:false};
        file.writeBytes(path, "ZkxhQwAAACIQABAAAAALAAANAfQA8AAAH0Ae4Bk2cWCcfWPP6JuSCtMThAAAKCAAAAByZWZlcmVuY2UgbGliRkxBQyAxLjUuMCAyMDI1MDIxMQAAAAD/+MQIAAQAAAD4VP/4dAgBDz+AAAAASPM=");
        return {success:true, file_path:path, actual_extension:".flac"};
      }
    });"#;
    for (name, text) in [
        ("manifest.json", manifest.to_string()),
        ("index.js", script.to_owned()),
    ] {
        zip.start_file(name, zip::write::SimpleFileOptions::default())
            .unwrap();
        zip.write_all(text.as_bytes()).unwrap();
    }
    zip.finish().unwrap();
    let path = |p: &Path| p.to_str().unwrap().to_owned();
    let manager = ExtensionManager::new(
        path(&dir.join("source")),
        path(&dir.join("data")),
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=".into(), // disposable test profile only
        "1.0.0".into(),
        5000,
    )
    .unwrap();
    let out = dir.join("music");
    std::fs::create_dir(&out).unwrap();
    manager
        .environment()
        .set_allowed_download_directories(vec![path(&out)])
        .unwrap();
    manager.install(path(&package)).unwrap();
    let dest = out.join("silence.flac");
    let request =
        json!({"track_id":"silence","quality":"FLAC","output_path":path(&dest),"item_id":"test"})
            .to_string();
    let reply = manager
        .download("ink.probe".into(), request.clone(), 5000)
        .unwrap();
    let result: Value = serde_json::from_str(&reply).unwrap();
    assert_eq!(result["success"], true, "{reply}");
    let data = std::fs::read(&dest).unwrap();
    assert_eq!(data.len(), 110);
    assert!(data.starts_with(b"fLaC"));
    assert!(
        std::process::Command::new("flac")
            .arg("-st")
            .arg(&dest)
            .status()
            .unwrap()
            .success()
    );
    manager.set_enabled("ink.probe".into(), false).unwrap();
    assert!(manager.download("ink.probe".into(), request, 5000).is_err());
    manager.shutdown();
}
