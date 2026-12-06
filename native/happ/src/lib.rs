use jni::{JNIEnv, objects::{JObject, JString, JByteArray}, sys::{jstring, jbyteArray}};
use std::{panic::{catch_unwind, AssertUnwindSafe}, ptr};

fn text(env: &mut JNIEnv, value: JString) -> Result<String, String> {
    env.get_string(&value).map(|s| s.into()).map_err(|_| "Invalid JNI string".into())
}

fn failure(env: &mut JNIEnv, message: &str) {
    let _ = env.throw_new("java/lang/IllegalArgumentException", message);
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_clustix_aurora_crypto_HappNative_resolve(mut env: JNIEnv, _: JObject, input: JString) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let raw = text(&mut env, input)?;
        hpwnr::resolve_and_decrypt(&raw).map(|v| v.unwrap_or_else(|| hpwnr::unwrap_link(&raw))).map_err(|_| "Happ link decryption failed".to_string())
    }));
    match result {
        Ok(Ok(value)) => env.new_string(value).map(|v| v.into_raw()).unwrap_or(ptr::null_mut()),
        _ => { failure(&mut env, "Happ link decryption failed"); ptr::null_mut() }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_clustix_aurora_crypto_HappNative_decodeBody(mut env: JNIEnv, _: JObject, url: JString, body: JByteArray, tag: JString) -> jbyteArray {
    let result = catch_unwind(AssertUnwindSafe(|| -> Result<Vec<u8>, String> {
        let url = text(&mut env, url)?;
        let tag = text(&mut env, tag)?;
        let bytes = env.convert_byte_array(&body).map_err(|_| "Invalid body")?;
        let decoded = hpwnr::decrypt_response_body(&url, bytes.clone(), Some(&tag));
        if !tag.is_empty() && decoded == bytes { return Err("Encrypted response could not be authenticated".into()); }
        Ok(decoded)
    }));
    match result {
        Ok(Ok(value)) => env.byte_array_from_slice(&value).map(|v| v.into_raw()).unwrap_or(ptr::null_mut()),
        _ => { failure(&mut env, "Encrypted response decryption failed"); ptr::null_mut() }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_clustix_aurora_crypto_HappNative_convert(mut env: JNIEnv, _: JObject, input: JString) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| -> Result<String, String> {
        Ok(hpwnr::convert(&text(&mut env, input)?, hpwnr::ConvertOps::SINGBOX | hpwnr::ConvertOps::BASE64))
    }));
    match result {
        Ok(Ok(value)) => env.new_string(value).map(|v| v.into_raw()).unwrap_or(ptr::null_mut()),
        _ => { failure(&mut env, "Subscription conversion failed"); ptr::null_mut() }
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn crypt5_formats_roundtrip() {
        let url = "https://example.org/subscription?token=test";
        let current = hpwnr::encrypt_happ(hpwnr::HappMode::Crypt5, url).unwrap();
        let legacy = hpwnr::encrypt_crypt5_legacy(url).unwrap();
        assert_eq!(hpwnr::decrypt(&current).unwrap(), url);
        assert_eq!(hpwnr::decrypt(&legacy).unwrap(), url);
        assert!(hpwnr::decrypt("happ://crypt5/invalid").is_err());
    }
}
