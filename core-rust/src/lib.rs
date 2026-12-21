mod cursor;
mod ranking;
mod rate_limiter;

use jni::objects::{JBooleanArray, JClass, JDoubleArray, JLongArray, JString};
use jni::sys::{jboolean, jdouble, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use sha2::{Digest, Sha256};
use std::panic::{catch_unwind, AssertUnwindSafe};

fn to_jstring(env: &JNIEnv, value: &str) -> jstring {
    match env.new_string(value) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn read_jstring(env: &mut JNIEnv, s: &JString) -> String {
    env.get_string(s).map(String::from).unwrap_or_default()
}

fn compact(value: f64, suffix: &str) -> String {
    let raw = format!("{:.1}", value);
    let trimmed = raw.strip_suffix(".0").unwrap_or(raw.as_str());
    format!("{}{}", trimmed, suffix)
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_encodePaginationCursor(
    mut env: JNIEnv,
    _class: JClass,
    timestamp: jlong,
    post_id: JString,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let id_str = read_jstring(&mut env, &post_id);
        let token = cursor::encode_pagination_cursor(timestamp, &id_str);
        to_jstring(&env, &token)
    }));
    result.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_verifyPaginationCursor(
    mut env: JNIEnv,
    _class: JClass,
    cursor_token: JString,
) -> jboolean {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let raw = read_jstring(&mut env, &cursor_token);
        if cursor::decode_and_verify_cursor(&raw).is_some() {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    }));
    result.unwrap_or(JNI_FALSE)
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_decodeCursorPostId(
    mut env: JNIEnv,
    _class: JClass,
    cursor_token: JString,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let raw = read_jstring(&mut env, &cursor_token);
        match cursor::decode_and_verify_cursor(&raw) {
            Some((_ts, post_id)) => to_jstring(&env, &post_id),
            None => to_jstring(&env, ""),
        }
    }));
    result.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_computeRustRankScore(
    _env: JNIEnv,
    _class: JClass,
    likes: jlong,
    comments: jlong,
    shares: jlong,
    watch_ratio: jdouble,
    is_verified: jboolean,
    age_seconds: jlong,
    affinity_weight: jdouble,
) -> jdouble {
    let result = catch_unwind(|| {
        ranking::compute_post_rank_score(
            likes,
            comments,
            shares,
            watch_ratio,
            is_verified == JNI_TRUE,
            age_seconds,
            affinity_weight,
        )
    });
    result.unwrap_or(0.0)
}

/// Scores a whole feed page in one JNI crossing.
/// All input arrays must be at least as long as `out`; otherwise nothing is written.
#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_computeRustRankScoresBatch(
    mut env: JNIEnv,
    _class: JClass,
    likes: JLongArray,
    comments: JLongArray,
    shares: JLongArray,
    watch_ratio: JDoubleArray,
    verified: JBooleanArray,
    age_seconds: JLongArray,
    affinity: JDoubleArray,
    out: JDoubleArray,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let n = match env.get_array_length(&out) {
            Ok(v) => v.max(0) as usize,
            Err(_) => return,
        };
        if n == 0 {
            return;
        }

        let mut l = vec![0i64; n];
        let mut c = vec![0i64; n];
        let mut s = vec![0i64; n];
        let mut w = vec![0f64; n];
        let mut v = vec![0u8; n];
        let mut a = vec![0i64; n];
        let mut f = vec![0f64; n];

        if env.get_long_array_region(&likes, 0, &mut l).is_err() { return; }
        if env.get_long_array_region(&comments, 0, &mut c).is_err() { return; }
        if env.get_long_array_region(&shares, 0, &mut s).is_err() { return; }
        if env.get_double_array_region(&watch_ratio, 0, &mut w).is_err() { return; }
        if env.get_boolean_array_region(&verified, 0, &mut v).is_err() { return; }
        if env.get_long_array_region(&age_seconds, 0, &mut a).is_err() { return; }
        if env.get_double_array_region(&affinity, 0, &mut f).is_err() { return; }

        let mut result = vec![0f64; n];
        for i in 0..n {
            result[i] = ranking::compute_post_rank_score(
                l[i],
                c[i],
                s[i],
                w[i],
                v[i] != 0,
                a[i],
                f[i],
            );
        }
        let _ = env.set_double_array_region(&out, 0, &result);
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_computeContentFingerprint(
    mut env: JNIEnv,
    _class: JClass,
    payload: JString,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let text = read_jstring(&mut env, &payload);
        let digest = Sha256::digest(text.as_bytes());
        let hex: String = digest.iter().map(|b| format!("{:02x}", b)).collect();
        to_jstring(&env, &hex)
    }));
    result.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_validateActionBurst(
    _env: JNIEnv,
    _class: JClass,
    last_action_ms: jlong,
    now_ms: jlong,
    min_interval_ms: jlong,
) -> jboolean {
    let result = catch_unwind(|| {
        if rate_limiter::validate_action_burst(last_action_ms, now_ms, min_interval_ms) {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    });
    result.unwrap_or(JNI_FALSE)
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_checkRateLimit(
    _env: JNIEnv,
    _class: JClass,
    action_type: jint,
    now_ms: jlong,
) -> jboolean {
    let result = catch_unwind(|| {
        if rate_limiter::check_rate_limit(action_type, now_ms) {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    });
    result.unwrap_or(JNI_FALSE)
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_getRustEngineVersion(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        to_jstring(&env, "eFal Rust Core 3.1 (HMAC cursors, batch ranking)")
    }));
    result.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_sanitizeProfileHandle(
    mut env: JNIEnv,
    _class: JClass,
    raw_handle: JString,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let input = read_jstring(&mut env, &raw_handle);
        let cleaned: String = input
            .trim()
            .trim_start_matches('@')
            .chars()
            .filter(|c| c.is_ascii_alphanumeric() || *c == '_' || *c == '.')
            .take(30)
            .collect::<String>()
            .to_lowercase();
        let final_handle = if cleaned.is_empty() {
            String::from("@efal_user")
        } else {
            format!("@{}", cleaned)
        };
        to_jstring(&env, &final_handle)
    }));
    result.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_formatCompactCountNative(
    env: JNIEnv,
    _class: JClass,
    count: jlong,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let safe = count.max(0);
        let formatted = if safe >= 1_000_000 {
            compact(safe as f64 / 1_000_000.0, "M")
        } else if safe >= 1_000 {
            compact(safe as f64 / 1_000.0, "K")
        } else {
            safe.to_string()
        };
        to_jstring(&env, &formatted)
    }));
    result.unwrap_or(std::ptr::null_mut())
}
