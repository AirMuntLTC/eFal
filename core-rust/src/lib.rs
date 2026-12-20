use jni::objects::{JClass, JString};
use jni::sys::{jlong, jstring};
use jni::JNIEnv;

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

    let cursor = format!("v1:{}:{}", timestamp, id_str);
    env.new_string(cursor)
        .expect("Failed to create JNI string")
        .into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_efal_core_bridge_EfalNativeBridge_getRustEngineVersion(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    env.new_string("eFal Rust JNI Core 1.0")
        .expect("Failed to create JNI string")
        .into_raw()
}
