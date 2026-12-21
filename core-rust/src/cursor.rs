use hmac::{Hmac, Mac};
use sha2::Sha256;

type HmacSha256 = Hmac<Sha256>;

// Replace this with your own long random string, then rebuild.
// Anything shipped inside an APK can be extracted, so treat this as
// integrity protection, not a secret vault.
const CURSOR_KEY: &[u8] = b"CHANGE-ME-to-a-long-random-efal-cursor-secret-2026";
const B64_ALPHABET: &[u8; 64] =
    b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";

fn new_mac(timestamp_ms: i64, post_id: &str) -> Option<HmacSha256> {
    let mut mac = HmacSha256::new_from_slice(CURSOR_KEY).ok()?;
    mac.update(timestamp_ms.to_string().as_bytes());
    mac.update(b"|");
    mac.update(post_id.as_bytes());
    Some(mac)
}

fn hex_encode(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{:02x}", b)).collect()
}

fn hex_decode(s: &str) -> Option<Vec<u8>> {
    s.as_bytes()
        .chunks(2)
        .map(|pair| {
            if pair.len() != 2 {
                return None;
            }
            let text = std::str::from_utf8(pair).ok()?;
            u8::from_str_radix(text, 16).ok()
        })
        .collect()
}

fn base64url_encode(input: &[u8]) -> String {
    let mut out = String::with_capacity((input.len() + 2) / 3 * 4);
    for chunk in input.chunks(3) {
        let b0 = chunk[0] as u32;
        let b1 = if chunk.len() > 1 { chunk[1] as u32 } else { 0 };
        let b2 = if chunk.len() > 2 { chunk[2] as u32 } else { 0 };
        let triple = (b0 << 16) | (b1 << 8) | b2;

        out.push(B64_ALPHABET[((triple >> 18) & 0x3F) as usize] as char);
        out.push(B64_ALPHABET[((triple >> 12) & 0x3F) as usize] as char);
        if chunk.len() > 1 {
            out.push(B64_ALPHABET[((triple >> 6) & 0x3F) as usize] as char);
        }
        if chunk.len() > 2 {
            out.push(B64_ALPHABET[(triple & 0x3F) as usize] as char);
        }
    }
    out
}

fn base64url_decode(input: &str) -> Option<Vec<u8>> {
    let mut buf = Vec::with_capacity(input.len() * 3 / 4);
    let mut acc: u32 = 0;
    let mut bits: u8 = 0;

    for b in input.bytes() {
        let val = match b {
            b'A'..=b'Z' => b - b'A',
            b'a'..=b'z' => b - b'a' + 26,
            b'0'..=b'9' => b - b'0' + 52,
            b'-' => 62,
            b'_' => 63,
            b'=' => break,
            _ => return None,
        } as u32;

        acc = ((acc << 6) | val) & 0x00FF_FFFF;
        bits += 6;
        if bits >= 8 {
            bits -= 8;
            buf.push(((acc >> bits) & 0xFF) as u8);
        }
    }
    Some(buf)
}

pub fn encode_pagination_cursor(timestamp_ms: i64, post_id: &str) -> String {
    let sanitized_id: String = post_id.chars().filter(|&c| c != '|').take(96).collect();
    let Some(mac) = new_mac(timestamp_ms, &sanitized_id) else {
        return String::new();
    };
    let tag = hex_encode(&mac.finalize().into_bytes());
    let raw = format!("v2|{}|{}|{}", timestamp_ms, sanitized_id, tag);
    base64url_encode(raw.as_bytes())
}

pub fn decode_and_verify_cursor(cursor_token: &str) -> Option<(i64, String)> {
    let decoded = base64url_decode(cursor_token)?;
    let text = String::from_utf8(decoded).ok()?;
    let parts: Vec<&str> = text.split('|').collect();
    if parts.len() != 4 || parts[0] != "v2" {
        return None;
    }
    let ts: i64 = parts[1].parse().ok()?;
    let post_id = parts[2];
    let expected_tag = hex_decode(parts[3])?;
    let mac = new_mac(ts, post_id)?;
    mac.verify_slice(&expected_tag).ok()?;
    Some((ts, post_id.to_string()))
}
