mod cursor;
mod ranking;
mod rate_limiter;

use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jdouble, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::collections::hash_map::DefaultHasher;
use std::hash::{Hash, Hasher};
use std::panic::{catch_unwind, AssertUnwindSafe};

fn to_jstring(env: &JNIEnv, value: &str) -> jstring {
    match env.new_string(value) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_encodePaginationCursor(
    mut env: JNIEnv,
    _class: JClass,
    timestamp: jlong,
    post_id: JString,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let id_str: String = env
            .get_string(&post_id)
            .map(|s| s.into())
            .unwrap_or_else(|_| String::from("0"));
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
        let raw: String = match env.get_string(&cursor_token) {
            Ok(s) => s.into(),
            Err(_) => return JNI_FALSE,
        };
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
        let raw: String = match env.get_string(&cursor_token) {
            Ok(s) => s.into(),
            Err(_) => return to_jstring(&env, ""),
        };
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

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_computeContentFingerprint(
    mut env: JNIEnv,
    _class: JClass,
    payload: JString,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let text: String = env
            .get_string(&payload)
            .map(|s| s.into())
            .unwrap_or_default();
        let mut h1 = DefaultHasher::new();
        text.hash(&mut h1);
        let mut h2 = DefaultHasher::new();
        0x9e3779b97f4a7c15u64.hash(&mut h2);
        text.hash(&mut h2);
        let fp = format!("{:016x}{:016x}", h1.finish(), h2.finish());
        to_jstring(&env, &fp)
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
        to_jstring(&env, "eFal Rust Panic-Safe Ranker, Cursor & RateLimiter 3.0")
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
        let input: String = env
            .get_string(&raw_handle)
            .map(|s| s.into())
            .unwrap_or_default();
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
            format!("{:.1}M", (safe as f64) / 1_000_000.0)
        } else if safe >= 10_000 {
            format!("{:.1}K", (safe as f64) / 1_000.0)
        } else if safe >= 1_000 {
            format!("{:.1}K", (safe as f64) / 1_000.0)
        } else {
            safe.to_string()
        };
        to_jstring(&env, &formatted)
    }));
    result.unwrap_or(std::ptr::null_mut())
}
