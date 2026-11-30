//! Shared helpers for the Homa core integration tests.
//!
//! These tests drive the crate through its public API only — the same surface
//! the UniFFI-generated Kotlin and Swift bindings call — so they cover the
//! contracts the apps actually depend on.

#![allow(dead_code)]

use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{SystemTime, UNIX_EPOCH};

static NEXT_ID: AtomicU64 = AtomicU64::new(0);

/// A unique rules-file path that is removed when dropped.
///
/// The file is not created until a test writes to it, so the same helper covers
/// the "config still missing" path.
pub struct TempRulesFile {
    path: PathBuf,
}

impl TempRulesFile {
    pub fn new(tag: &str) -> Self {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let id = NEXT_ID.fetch_add(1, Ordering::Relaxed);
        let path = std::env::temp_dir().join(format!(
            "homa_core_it_{tag}_{}_{nanos}_{id}.json",
            std::process::id()
        ));
        Self { path }
    }

    /// The path in the `String` form the exported API expects.
    pub fn string(&self) -> String {
        self.path.to_string_lossy().into_owned()
    }

    pub fn path(&self) -> &Path {
        &self.path
    }
}

impl Drop for TempRulesFile {
    fn drop(&mut self) {
        let _ = std::fs::remove_file(&self.path);
    }
}
