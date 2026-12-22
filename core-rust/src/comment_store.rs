use std::collections::{HashMap, HashSet};
use std::sync::{Mutex, MutexGuard, OnceLock};

#[derive(Clone, Debug)]
pub struct CommentRecord {
    pub post_hash: u64,
    pub likes: i64,
    pub replies_count: i64,
    pub verified: bool,
    pub timestamp_ms: i64,
}

#[derive(Default)]
struct StoreInner {
    records: HashMap<u64, CommentRecord>,
    post_comments: HashMap<u64, Vec<u64>>,
    liked: HashSet<u64>,
}

pub struct CommentStore {
    inner: Mutex<StoreInner>,
}

impl CommentStore {
    fn new() -> Self {
        Self {
            inner: Mutex::new(StoreInner::default()),
        }
    }

    fn lock(&self) -> MutexGuard<'_, StoreInner> {
        self.inner
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner())
    }

    pub fn upsert(
        &self,
        post_id: &str,
        comment_id: &str,
        likes: i64,
        replies_count: i64,
        verified: bool,
        timestamp_ms: i64,
    ) {
        let p_hash = fnv1a64(post_id);
        let c_hash = fnv1a64(comment_id);
        let mut guard = self.lock();
        guard.records.insert(
            c_hash,
            CommentRecord {
                post_hash: p_hash,
                likes: likes.max(0),
                replies_count: replies_count.max(0),
                verified,
                timestamp_ms,
            },
        );
        let list = guard.post_comments.entry(p_hash).or_default();
        if !list.contains(&c_hash) {
            list.push(c_hash);
        }
    }

    pub fn toggle_like(&self, target_id: &str) -> (bool, i64) {
        let key = fnv1a64(target_id);
        let mut guard = self.lock();
        let now_liked = if guard.liked.contains(&key) {
            guard.liked.remove(&key);
            false
        } else {
            guard.liked.insert(key);
            true
        };
        let count = if let Some(rec) = guard.records.get_mut(&key) {
            if now_liked {
                rec.likes = rec.likes.saturating_add(1);
            } else {
                rec.likes = rec.likes.saturating_sub(1).max(0);
            }
            rec.likes
        } else if now_liked {
            1
        } else {
            0
        };
        (now_liked, count)
    }

    pub fn rank_indices(&self, candidate_ids: &[String], now_ms: i64) -> Vec<usize> {
        let guard = self.lock();
        let mut scored: Vec<(usize, f64)> = candidate_ids
            .iter()
            .enumerate()
            .map(|(idx, cid)| {
                let key = fnv1a64(cid.as_str());
                let score = match guard.records.get(&key) {
                    Some(rec) => {
                        let base = (rec.likes as f64) * 1.5 + (rec.replies_count as f64) * 2.8 + 1.0;
                        let verified_mult = if rec.verified { 1.18 } else { 1.0 };
                        let age_mins = ((now_ms - rec.timestamp_ms).max(0) as f64) / 60_000.0;
                        let decay = 1.0 / (1.0 + age_mins / 45.0).powf(0.85);
                        base * verified_mult * decay
                    }
                    None => 1.0,
                };
                (idx, score)
            })
            .collect();

        scored.sort_by(|a, b| b.1.total_cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
        scored.into_iter().map(|(idx, _)| idx).collect()
    }

    pub fn count_for_post(&self, post_id: &str) -> i32 {
        let p_hash = fnv1a64(post_id);
        let guard = self.lock();
        guard
            .post_comments
            .get(&p_hash)
            .map(|v| v.len() as i32)
            .unwrap_or(0)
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

static COMMENT_STORE: OnceLock<CommentStore> = OnceLock::new();

pub fn store() -> &'static CommentStore {
    COMMENT_STORE.get_or_init(CommentStore::new)
}
