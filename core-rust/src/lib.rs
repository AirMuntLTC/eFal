mod comment_store;
mod cursor;
mod feed_index;
mod ranking;
mod rate_limiter;

use jni::objects::{JBooleanArray, JClass, JDoubleArray, JLongArray, JObject, JObjectArray, JString};
use jni::sys::{jboolean, jdouble, jint, jlong, jobjectArray, jsize, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use sha2::{Digest, Sha256};
use std::panic::{catch_unwind, AssertUnwindSafe};

/// Caps one JNI batch so local references stay under the JVM's per-call limit.
const FEED_BATCH_LIMIT: usize = 200;

fn to_jstring(env: &JNIEnv, value: &str) -> jstring {
    match env.new_string(value) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn read_jstring(env: &mut JNIEnv, s: &JString) -> String {
    env.get_string(s).map(String::from).unwrap_or_default()
}

fn read_string_array(env: &mut JNIEnv, arr: &JObjectArray, n: usize) -> Option<Vec<String>> {
    let mut out = Vec::with_capacity(n);
    for i in 0..n {
        let obj = env.get_object_array_element(arr, i as jsize).ok()?;
        let js = JString::from(obj);
        out.push(env.get_string(&js).map(String::from).ok()?);
    }
    Some(out)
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
/// Every input array must be at least as long as `out`; otherwise nothing is written.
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

/// Upserts feed metadata for a batch of posts (at most FEED_BATCH_LIMIT per call).
#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeUpsertFeedMetadata(
    mut env: JNIEnv,
    _class: JClass,
    ids: JObjectArray,
    authors: JObjectArray,
    timestamps: JLongArray,
    likes: JLongArray,
    comments: JLongArray,
    shares: JLongArray,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let n = match env.get_array_length(&ids) {
            Ok(v) => v.max(0) as usize,
            Err(_) => return,
        };
        if n == 0 || n > FEED_BATCH_LIMIT {
            return;
        }
        let Some(id_list) = read_string_array(&mut env, &ids, n) else { return };
        let Some(author_list) = read_string_array(&mut env, &authors, n) else { return };

        let mut ts = vec![0i64; n];
        let mut lk = vec![0i64; n];
        let mut cm = vec![0i64; n];
        let mut sh = vec![0i64; n];
        if env.get_long_array_region(&timestamps, 0, &mut ts).is_err() { return; }
        if env.get_long_array_region(&likes, 0, &mut lk).is_err() { return; }
        if env.get_long_array_region(&comments, 0, &mut cm).is_err() { return; }
        if env.get_long_array_region(&shares, 0, &mut sh).is_err() { return; }

        let index = feed_index::index();
        for i in 0..n {
            index.upsert(&id_list[i], &author_list[i], ts[i], lk[i], cm[i], sh[i]);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeMarkFeedSeen(
    mut env: JNIEnv,
    _class: JClass,
    post_id: JString,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let id = read_jstring(&mut env, &post_id);
        feed_index::index().mark_seen(&id);
    }));
}

/// Returns the subset of `candidateIds` that the seen set does not contain.
/// Inputs longer than FEED_BATCH_LIMIT return an empty array.
#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeFilterUnseenIds(
    mut env: JNIEnv,
    _class: JClass,
    candidates: JObjectArray,
) -> jobjectArray {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let n = match env.get_array_length(&candidates) {
            Ok(v) => v.max(0) as usize,
            Err(_) => return std::ptr::null_mut(),
        };
        if n > FEED_BATCH_LIMIT {
            return std::ptr::null_mut();
        }
        let Some(ids) = read_string_array(&mut env, &candidates, n) else {
            return std::ptr::null_mut();
        };
        let unseen = feed_index::index().filter_unseen(&ids);

        let out = match env.new_object_array(unseen.len() as jsize, "java/lang/String", JObject::null()) {
            Ok(arr) => arr,
            Err(_) => return std::ptr::null_mut(),
        };
        for (slot, idx) in unseen.iter().enumerate() {
            let js = match env.new_string(&ids[*idx]) {
                Ok(s) => s,
                Err(_) => return std::ptr::null_mut(),
            };
            if env.set_object_array_element(&out, slot as jsize, &js).is_err() {
                return std::ptr::null_mut();
            }
        }
        out.into_raw()
    }));
    result.unwrap_or(std::ptr::null_mut())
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
        to_jstring(&env, "eFal Rust Core 3.2 (HMAC cursors, batch ranking, feed index)")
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

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeUpsertComment(
    mut env: JNIEnv,
    _class: JClass,
    post_id: JString,
    comment_id: JString,
    likes: jlong,
    replies_count: jlong,
    is_verified: jboolean,
    has_gif: jboolean,
    timestamp_ms: jlong,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let pid = read_jstring(&mut env, &post_id);
        let cid = read_jstring(&mut env, &comment_id);
        if !pid.is_empty() && !cid.is_empty() {
            comment_store::store().upsert(
                &pid,
                &cid,
                likes,
                replies_count,
                is_verified == JNI_TRUE,
                has_gif == JNI_TRUE,
                timestamp_ms,
            );
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeRegisterCachedGif(
    mut env: JNIEnv,
    _class: JClass,
    gif_id: JString,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let gid = read_jstring(&mut env, &gif_id);
        if !gid.is_empty() {
            comment_store::store().register_cached_gif(&gid);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeIsGifCached(
    mut env: JNIEnv,
    _class: JClass,
    gif_id: JString,
) -> jboolean {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let gid = read_jstring(&mut env, &gif_id);
        if !gid.is_empty() && comment_store::store().is_gif_cached(&gid) {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    }));
    res.unwrap_or(JNI_FALSE)
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeComputeCacheKeyHex(
    mut env: JNIEnv,
    _class: JClass,
    raw_key: JString,
) -> jstring {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let key = read_jstring(&mut env, &raw_key);
        let hash = comment_store::fnv1a64(&key);
        to_jstring(&env, &format!("{:016x}", hash))
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeToggleCommentLike(
    mut env: JNIEnv,
    _class: JClass,
    target_id: JString,
) -> jlong {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let tid = read_jstring(&mut env, &target_id);
        if tid.is_empty() {
            return 0i64;
        }
        let (liked, count) = comment_store::store().toggle_like(&tid);
        let flag = if liked { 1i64 << 62 } else { 0i64 };
        flag | (count.max(0) & 0x3FFF_FFFF_FFFF_FFFF)
    }));
    result.unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeRankCommentIds(
    mut env: JNIEnv,
    _class: JClass,
    candidate_ids: JObjectArray,
    now_ms: jlong,
) -> jobjectArray {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let n = match env.get_array_length(&candidate_ids) {
            Ok(v) => v.max(0) as usize,
            Err(_) => return std::ptr::null_mut(),
        };
        if n == 0 || n > FEED_BATCH_LIMIT {
            return std::ptr::null_mut();
        }
        let Some(ids) = read_string_array(&mut env, &candidate_ids, n) else {
            return std::ptr::null_mut();
        };
        let order = comment_store::store().rank_indices(&ids, now_ms);
        let out = match env.new_object_array(order.len() as jsize, "java/lang/String", JObject::null()) {
            Ok(arr) => arr,
            Err(_) => return std::ptr::null_mut(),
        };
        for (slot, idx) in order.iter().enumerate() {
            let js = match env.new_string(&ids[*idx]) {
                Ok(s) => s,
                Err(_) => return std::ptr::null_mut(),
            };
            if env.set_object_array_element(&out, slot as jsize, &js).is_err() {
                return std::ptr::null_mut();
            }
        }
        out.into_raw()
    }));
    result.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_nativeGetPostCommentCount(
    mut env: JNIEnv,
    _class: JClass,
    post_id: JString,
) -> jint {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let pid = read_jstring(&mut env, &post_id);
        comment_store::store().count_for_post(&pid)
    }));
    result.unwrap_or(0)
}
