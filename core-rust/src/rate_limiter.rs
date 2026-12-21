use std::sync::atomic::{AtomicI64, AtomicU32, Ordering};

const BUCKET_SLOTS: usize = 8;
const MAX_TOKENS: u32 = 12;
const REFILL_INTERVAL_MS: i64 = 500;

static LAST_REFILL_MS: [AtomicI64; BUCKET_SLOTS] = [
    AtomicI64::new(0), AtomicI64::new(0), AtomicI64::new(0), AtomicI64::new(0),
    AtomicI64::new(0), AtomicI64::new(0), AtomicI64::new(0), AtomicI64::new(0),
];

static TOKENS: [AtomicU32; BUCKET_SLOTS] = [
    AtomicU32::new(MAX_TOKENS), AtomicU32::new(MAX_TOKENS),
    AtomicU32::new(MAX_TOKENS), AtomicU32::new(MAX_TOKENS),
    AtomicU32::new(MAX_TOKENS), AtomicU32::new(MAX_TOKENS),
    AtomicU32::new(MAX_TOKENS), AtomicU32::new(MAX_TOKENS),
];

pub fn validate_action_burst(last_action_ms: i64, now_ms: i64, min_interval_ms: i64) -> bool {
    if now_ms < last_action_ms {
        return false;
    }
    (now_ms - last_action_ms) >= min_interval_ms
}

pub fn check_rate_limit(action_type: i32, now_ms: i64) -> bool {
    let slot = (action_type.unsigned_abs() as usize) % BUCKET_SLOTS;
    let prev_ms = LAST_REFILL_MS[slot].load(Ordering::Acquire);

    if now_ms > prev_ms {
        let elapsed = now_ms - prev_ms;
        let refill = (elapsed / REFILL_INTERVAL_MS) as u32;
        if refill > 0
            && LAST_REFILL_MS[slot]
                .compare_exchange(prev_ms, now_ms, Ordering::AcqRel, Ordering::Relaxed)
                .is_ok()
        {
            let current = TOKENS[slot].load(Ordering::Acquire);
            let next = (current + refill).min(MAX_TOKENS);
            TOKENS[slot].store(next, Ordering::Release);
        }
    }

    let mut current = TOKENS[slot].load(Ordering::Acquire);
    while current > 0 {
        match TOKENS[slot].compare_exchange_weak(
            current,
            current - 1,
            Ordering::AcqRel,
            Ordering::Relaxed,
        ) {
            Ok(_) => return true,
            Err(observed) => current = observed,
        }
    }
    false
}
