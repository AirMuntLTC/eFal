use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

const FNV_OFFSET_BASIS: u64 = 0xcbf29ce484222325;
const FNV_PRIME: u64 = 0x100000001b3;
const CURSOR_PEPPER: &[u8] = b"eFal_Polyglot_Engine_v1_2026";

fn fnv1a_64(data: &[u8]) -> u64 {
    let mut hash = FNV_OFFSET_BASIS;
    for &byte in data {
        hash ^= byte as u64;
        hash = hash.wrapping_mul(FNV_PRIME);
    }
    hash
}

fn compute_cursor_mac(timestamp: i64, post_id: &str) -> String {
    let mut payload = Vec::with_capacity(CURSOR_PEPPER.len() + 16 + post_id.len());
    payload.extend_from_slice(CURSOR_PEPPER);
    payload.extend_from_slice(&timestamp.to_le_bytes());
    payload.extend_from_slice(post_id.as_bytes());
    format!("{:016x}", fnv1a_64(&payload))
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_encodePaginationCursor(
    mut env: JNIEnv,
    _class: JClass,
    timestamp: jlong,
    post_id: JString,
) -> jstring {
    let id_str: String = env
        .get_string(&post_id)
        .map(|s| s.into())
        .unwrap_or_else(|_| String::from("0"));

    let mac = compute_cursor_mac(timestamp, &id_str);
    let cursor = format!("v1:{}:{}:{}", timestamp, id_str, mac);
    env.new_string(cursor)
        .expect("JNI string allocation failed")
        .into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_verifyPaginationCursor(
    mut env: JNIEnv,
    _class: JClass,
    cursor: JString,
) -> jboolean {
    let raw: String = match env.get_string(&cursor) {
        Ok(s) => s.into(),
        Err(_) => return JNI_FALSE,
    };

    let parts: Vec<&str> = raw.split(':').collect();
    if parts.len() != 4 || parts[0] != "v1" {
        return JNI_FALSE;
    }

    let ts: i64 = match parts[1].parse() {
        Ok(v) => v,
        Err(_) => return JNI_FALSE,
    };

    let expected_mac = compute_cursor_mac(ts, parts[2]);
    if expected_mac == parts[3] {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_computeContentFingerprint(
    mut env: JNIEnv,
    _class: JClass,
    payload: JString,
) -> jstring {
    let text: String = env
        .get_string(&payload)
        .map(|s| s.into())
        .unwrap_or_default();

    let h1 = fnv1a_64(text.as_bytes());
    let mut salted = text.into_bytes();
    salted.extend_from_slice(CURSOR_PEPPER);
    let h2 = fnv1a_64(&salted);

    let fingerprint = format!("{:016x}{:016x}", h1, h2);
    env.new_string(fingerprint)
        .expect("JNI string allocation failed")
        .into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_validateActionBurst(
    _env: JNIEnv,
    _class: JClass,
    last_action_ms: jlong,
    now_ms: jlong,
    min_interval_ms: jlong,
) -> jboolean {
    if now_ms < last_action_ms {
        return JNI_FALSE;
    }
    if (now_ms - last_action_ms) >= min_interval_ms {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_getRustEngineVersion(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    env.new_string("eFal Rust JNI Security & Codec Core 2.0")
        .expect("JNI string allocation failed")
        .into_raw()
}
