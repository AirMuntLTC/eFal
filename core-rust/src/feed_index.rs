#![allow(dead_code)]

use std::collections::{HashMap, HashSet};
use std::sync::{Mutex, MutexGuard, OnceLock};

#[derive(Clone, Copy, Debug)]
pub struct FeedRecord {
    pub author_hash: u64,
    pub timestamp_ms: i64,
    pub likes: i64,
    pub comments: i64,
    pub shares: i64,
}

#[derive(Default)]
struct Inner {
    slots: HashMap<u64, u32>,
    records: Vec<FeedRecord>,
    seen: HashSet<u64>,
}

pub struct FeedIndex {
    inner: Mutex<Inner>,
}

impl FeedIndex {
    fn new() -> Self {
        Self {
            inner: Mutex::new(Inner::default()),
        }
    }

    fn lock(&self) -> MutexGuard<'_, Inner> {
        self.inner
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner())
    }

    /// Inserts or replaces one post's metadata. Post ids are deduplicated.
    pub fn upsert(
        &self,
        post_id: &str,
        author: &str,
        timestamp_ms: i64,
        likes: i64,
        comments: i64,
        shares: i64,
    ) {
        let key = fnv1a64(post_id);
        let record = FeedRecord {
            author_hash: fnv1a64(author),
            timestamp_ms,
            likes,
            comments,
            shares,
        };
        let mut guard = self.lock();
        let existing = guard.slots.get(&key).copied();
        match existing {
            Some(slot) => guard.records[slot as usize] = record,
            None => {
                let slot = guard.records.len() as u32;
                guard.records.push(record);
                guard.slots.insert(key, slot);
            }
        }
    }

    pub fn mark_seen(&self, post_id: &str) {
        self.lock().seen.insert(fnv1a64(post_id));
    }

    /// Returns the indices of candidates that are not in the seen set.
    pub fn filter_unseen(&self, candidates: &[String]) -> Vec<usize> {
        let guard = self.lock();
        candidates
            .iter()
            .enumerate()
            .filter(|(_, id)| !guard.seen.contains(&fnv1a64(id.as_str())))
            .map(|(index, _)| index)
            .collect()
    }
}

fn fnv1a64(text: &str) -> u64 {
    let mut hash: u64 = 0xcbf2_9ce4_8422_2325;
    for byte in text.as_bytes() {
        hash ^= u64::from(*byte);
        hash = hash.wrapping_mul(0x0000_0100_0000_01b3);
    }
    hash
}

static FEED_INDEX: OnceLock<FeedIndex> = OnceLock::new();

pub fn index() -> &'static FeedIndex {
    FEED_INDEX.get_or_init(FeedIndex::new)
}
