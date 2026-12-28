//! Inti Kodename VIP dalam Rust: keterangan isi aset, panduan edit,
//! indeks pratinjau, dan normalisasi pencarian. UI Android hanya
//! menampilkan hasil; logika berat tidak ditulis ulang di Java.

/// Keterangan kira-kira isi aset dari jenis + nama hasil ekstrak.
pub fn describe(jenis: &str, nama: &str) -> String {
    let n = nama.to_lowercase();
    let has = |s: &str| n.contains(s);
    match jenis {
        "Resource Audio" => "Berkas stream .resource: sampel audio FSB5 sebenarnya, pasangan AudioClip-nya hanya metadata",
        "Resource Video" => "Berkas stream .resource: data video sebenarnya, pasangan VideoClip-nya hanya metadata",
        "Audio" | "AudioClip" => {
            if has("lobby") { "Musik latar lobby" }
            else if n.starts_with("bgm") || has("music") { "Musik latar permainan" }
            else if has("gacha") { "Musik layar gacha" }
            else if has("voice") || has("vo_") { "Suara karakter" }
            else if has("ui") || has("click") || has("button") { "Suara antarmuka" }
            else if has("weapon") || has("gun") || has("shoot") || has("fire") { "Suara senjata" }
            else if has("foot") || has("step") { "Suara langkah" }
            else if has("pet") { "Suara pet" }
            else { "Klip suara permainan" }
        }
        "Tekstur" | "Texture2D" | "Sprite" => {
            if has("minimap") { "Gambar minimap area permainan" }
            else if has("lightmap") { "Peta cahaya terrain/map" }
            else if n.ends_with("_n") || has("_normal") { "Tekstur normal (relief permukaan)" }
            else if n.ends_with("_s") || n.ends_with("_m") || n.ends_with("_sa") {
                "Tekstur pendukung material (kilap/logam)"
            }
            else if has("ui") || has("_bg") { "Gambar latar antarmuka" }
            else if has("head") || has("face") || has("hair") { "Tekstur kepala/wajah karakter" }
            else if has("backpack") { "Tekstur tas/ransel" }
            else if has("vehicle") || has("suv") || has("car") || has("bus") { "Tekstur kendaraan" }
            else if has("weapon") || has("gun") { "Tekstur senjata" }
            else if has("road") || has("asphalt") { "Tekstur jalan/aspal" }
            else if has("tree") || has("leaf") || has("grass") { "Tekstur alam (pohon/daun/rumput)" }
            else if has("house") || has("building") || has("wall") { "Tekstur bangunan" }
            else { "Gambar tekstur permukaan model" }
        }
        "Mesh 3D" | "Mesh" => {
            if has("lod") { "Model 3D dengan tingkat detail (LOD)" }
            else if has("house") || has("building") || has("town") { "Model 3D bangunan map" }
            else if has("vehicle") || has("car") || has("bus") || has("moto") { "Model 3D kendaraan" }
            else if has("weapon") || has("gun") { "Model 3D senjata" }
            else if has("tree") || has("rock") { "Model 3D alam map" }
            else if has("body") || has("head") { "Model 3D bagian karakter/kendaraan" }
            else { "Model 3D (mesh) aset permainan" }
        }
        "GameObject" => {
            if has("passenger") { "Objek penumpang/NPC" }
            else if has("driver") { "Objek pengemudi" }
            else if has("bus") || has("vehicle") { "Objek kendaraan di scene" }
            else if has("house") || has("building") { "Objek bangunan di scene" }
            else { "Objek scene (prefab) permainan" }
        }
        "Collision" => {
            if has("capsulehuman") { "Collision badan pemain (kapsul kena peluru & tabrakan gerak)" }
            else if has("icewall") || has("gloo") || has("fakebunker") { "Collision gloo wall (menghalangi gerak & peluru)" }
            else if has("vehicle") || has("motobike") || has("tutu") || has("roadster") { "Collision kendaraan (badan & roda)" }
            else if has("door") { "Collision pintu hancur" }
            else if has("zone") { "Collision zona trigger (deteksi area, bukan dinding)" }
            else if has("zeppelin") || has("airdrop") || has("plane") { "Collision pesawat/airdrop" }
            else if has("avatar") { "Collision avatar lobby" }
            else if has("house") || has("building") || has("wharf") || has("platform") { "Collision bangunan/objek map" }
            else { "Collision prefab (kotak tabrakan; info pakai & latar di detail)" }
        }
        "Material" => "Material: warna, kilap, dan pantulan permukaan",
        "PhysicMaterial" => "Material fisika: gesekan dan pantulan tabrakan",
        "MonoScript" => "Skrip logika permainan (kelas kode)",
        "MonoBehaviour" => "Data komponen logika pada objek",
        "AnimationClip" => "Animasi gerakan model/karakter",
        other => return format!("Aset {} permainan", other.to_lowercase()),
    }
    .to_string()
}

/// Panduan edit per jenis aset.
pub fn edit_hint(jenis: &str) -> &'static str {
    match jenis {
        "Tekstur" | "Texture2D" | "Sprite" | "Cubemap" =>
            "Edit: ganti gambar ukuran & format sama persis, jangan ubah dimensi",
        "Mesh 3D" | "Mesh" =>
            "Edit: ekspor OBJ, ubah bentuk, impor lagi jumlah vertex dan muka segitiganya sama",
        "Audio" | "AudioClip" =>
            "Edit: ganti bunyi durasi & ukuran berkas sama persis",
        "Resource Audio" =>
            "Edit PERCOBAAN: ganti bank FSB5 di .resource durasi/Hz/kanal sama, nama berkas tetap, cadangan dulu",
        "Resource Video" =>
            "Edit PERCOBAAN: ganti stream video di .resource format & durasi sama, nama berkas tetap, cadangan dulu",
        "Material" =>
            "Edit: ubah warna/kilap/pantulan, teksturnya jangan diganti nama",
        "GameObject" =>
            "Edit: jangan hapus/renama, ubah lewat tekstur/material/mesh anaknya",
        "MonoScript" | "MonoBehaviour" =>
            "Jangan diedit dari aset: ini logika, ubah lewat server/kode",
        "AnimationClip" | "AnimatorController" | "Avatar" =>
            "Edit berisiko: struktur tulang/klip harus sama persis",
        "Collision" =>
            "Edit PERCOBAAN: ubah ukuran/posisi collider seukuran berkas, cadangan dulu; collision map utama ada di berkas level tanpa kodename",
        "PhysicMaterial" =>
            "Edit: angka gesekan/pantulan saja, kecil-kecil dulu",
        "Prefab Bus" =>
            "Edit: kecepatan di prefab ini, cadangan .bak dulu",
        _ => "Edit: cadangan dulu, ukuran & struktur berkas dipertahankan",
    }
}

const PRATINJAU: [&str; 13] = [
    "6b486fde189898a44a21af96f6feb0dc", "1b736daafc0032b479be8b842197948c",
    "65450c899c5b051459e4f581f5940a70", "0444c72f9e10cab46a7e5f2beb345410",
    "15c561ecff652bf4da6f798b02c85827", "5e339f923d8a33d46ac15500b23e4477",
    "b8b5eb458e2f2e240adb05576259e4d4", "ef05c60c0311d7e43aac3a0e5a69a0a4",
    "dfd505783b7cea345a96910e8b443136", "c2dcec6d388ebb243b5725bd9ff16cfa",
    "puddles", "asphalt_repair_cracks", "Asphalt_Refl_Norm",
];

/// Indeks thumbnail di atlas pratinjau, -1 bila tidak ada.
pub fn preview_index(kodename: &str) -> i32 {
    PRATINJAU.iter().position(|k| *k == kodename).map(|i| i as i32).unwrap_or(-1)
}

/// Normalisasi kata pencarian: huruf kecil; garis bawah, titik, dan spasi
/// setara (ff coin texture = ff_coin_texture, <hash>.resource =
/// <hash> resource), pemisah berulang dirapatkan,
/// tanda liar SQL dibuang. Dipakai untuk query dan teks indeks SQLite.
pub fn normalize_query(q: &str) -> String {
    q.to_lowercase()
        .chars()
        .filter(|c| *c != '%' && *c != '\\')
        .map(|c| if c == '_' || c == '.' { ' ' } else { c })
        .collect::<String>()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

// ---------- Jembatan JNI ke Java ----------
use jni::objects::{JClass, JString};
use jni::sys::{jint, jstring};
use jni::JNIEnv;

fn to_java(env: &mut JNIEnv, s: &str) -> jstring {
    env.new_string(s).map(|v| v.into_raw()).unwrap_or(std::ptr::null_mut())
}
fn from_java(env: &mut JNIEnv, s: &JString) -> String {
    env.get_string(s).map(|v| v.into()).unwrap_or_default()
}

#[no_mangle]
pub extern "system" fn Java_id_hozinking_kodenamevip_RustCore_describeNative(
    mut env: JNIEnv, _c: JClass, jenis: JString, nama: JString,
) -> jstring {
    let (j, n) = (from_java(&mut env, &jenis), from_java(&mut env, &nama));
    to_java(&mut env, &describe(&j, &n))
}

#[no_mangle]
pub extern "system" fn Java_id_hozinking_kodenamevip_RustCore_editHintNative(
    mut env: JNIEnv, _c: JClass, jenis: JString,
) -> jstring {
    let j = from_java(&mut env, &jenis);
    to_java(&mut env, edit_hint(&j))
}

#[no_mangle]
pub extern "system" fn Java_id_hozinking_kodenamevip_RustCore_previewIndexNative(
    mut env: JNIEnv, _c: JClass, kodename: JString,
) -> jint {
    let k = from_java(&mut env, &kodename);
    preview_index(&k)
}

#[no_mangle]
pub extern "system" fn Java_id_hozinking_kodenamevip_RustCore_normalizeQueryNative(
    mut env: JNIEnv, _c: JClass, q: JString,
) -> jstring {
    let s = from_java(&mut env, &q);
    to_java(&mut env, &normalize_query(&s))
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn keterangan_dan_panduan() {
        assert_eq!(describe("Audio", "OB32_Hurricane_Mx_Lobby"), "Musik latar lobby");
        assert_eq!(describe("Tekstur", "minimap_AlphaIsland"), "Gambar minimap area permainan");
        assert_eq!(describe("Mesh 3D", "Town_House009_LOD0"), "Model 3D dengan tingkat detail (LOD)");
        assert!(edit_hint("Texture2D").contains("ukuran & format sama"));
        assert!(edit_hint("MonoScript").starts_with("Jangan diedit"));
        assert!(describe("Collision", "CapsuleHuman").contains("badan pemain"));
        assert!(describe("Collision", "IceWall_Bunker_A").contains("gloo"));
        assert!(edit_hint("Collision").contains("PERCOBAAN"));
        assert!(describe("Resource Audio", "BGM_Ingame_Jump_Rank").contains(".resource"));
        assert!(edit_hint("Resource Audio").contains("FSB5"));
    }
    #[test]
    fn pratinjau_dan_query() {
        assert_eq!(preview_index("b8b5eb458e2f2e240adb05576259e4d4"), 6);
        assert_eq!(preview_index("tidak-ada"), -1);
        assert_eq!(normalize_query("  AK47 %_ "), "ak47");
        assert_eq!(normalize_query("ff coin texture"), "ff coin texture");
        assert_eq!(normalize_query("ff_coin_texture"), "ff coin texture");
        assert_eq!(normalize_query("FF__coin  texture"), "ff coin texture");
        assert_eq!(normalize_query("ff _ coin"), "ff coin");
        assert_eq!(normalize_query("048c884f.resource"), "048c884f resource");
        assert_eq!(normalize_query("048c884f resource"), "048c884f resource");
    }
}
