# Kodename VIP — notes push

Kas 26 Des 2026 22:40 WIB: aplikasi sendiri multi game, nama Kodename VIP.
22:40-22:41: full Rust bila bisa, tampilan juga Rust bila bisa; push GitHub,
build hanya GitHub Actions, auto rilis, keystore di Secrets.

## Penilaian Rust (jujur)
- Inti logika Rust native (`rust/`, cdylib arm64): keterangan isi aset,
  panduan edit, indeks pratinjau, normalisasi pencarian. Diuji
  `cargo test --release` 2/2 lulus lokal.
- Tampilan: UI Android asli (RecyclerView + SQLite) dipertahankan.
  UI full Rust (egui/wgpu/Slint) menambah belasan MB, risiko lag dan
  aksesibilitas buruk di HP Kas; tidak sebanding untuk katalog daftar.
  Jadi Rust semaksimal yang masuk akal: semua logika di Rust, Java hanya
  kulit tampilan tipis + cadangan bila .so gagal dimuat.
- SQLite tetap SQLite Android (terindeks, berpaging 60), pencarian SQL
  ber-LIMIT, debounce 220 ms, utas latar.

## Isi
- FF22LAN 7.802 aset, BUSSID 10.257 objek (TSV dari HozinNotes).
- Tab game, chip filter jenis dari data, cari hash/nama/jenis,
  ketuk baris/ikon = salin kodename, tekan lama = salin nama.
- Pratinjau atlas WebP 13 thumbnail, keterangan isi + panduan edit
  dari Rust, glassmorphism gelap, aksen ungu.
- Paket `id.hozinking.kodenamevip`, versi 1.0.0 code 1, arm64 saja.

## Push (parent/browser)
Repo publik baru `hozin-king/kodename-vip`. Unggah seluruh staging
kecuali `rust/target/`, `app/build/`, jniLibs hasil build.
Secrets wajib sebelum tag: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
`KEY_ALIAS`, `KEY_PASSWORD` (workflow gagal tertutup bila kosong).
Tag `v1.0.0` memicu `.github/workflows/build-release.yml`:
cargo test, cargo-ndk arm64, Gradle assembleRelease, rilis otomatis
`KodenameVIP-v1.0.0.apk`. Jangan unggah APK lokal.
Belum uji perangkat: buka aplikasi, impor pertama, cari, salin,
pratinjau, gulir daftar, tidak lag.

## v1.0.1 (27 Des 2026)
Kas: toast bawaan rawan menumpuk; preview di mana; scrollbar jelas bisa
digeser cepat. Perbaikan: toast sendiri satu-satunya (teks diganti, timer
diulang), preview di setiap baris (atlas asli bila ada, selain itu penanda
jenis — diberi label jujur di detail), ketuk gambar = detail besar +
salin kodename/nama, ketuk baris tetap salin kodename. Scrollbar kanan
jelas, seret = gelembung posisi "n / total", lepas = lompat langsung ke
halaman tujuan (query offset, bukan muat berurutan). Versi 1.0.1 code 2.
Secrets sudah terisi; rilis lewat browser parent, tag/workflow v1.0.1.

## Keyboard search (27 Des 2026)
Kas: keyboard muncul sendiri saat buka/pindah app, mengganggu; hanya
muncul saat kolom search diklik. Perbaikan masuk rilis berikutnya:
`windowSoftInputMode=stateAlwaysHidden|adjustResize` + fokus awal ke
root, bukan EditText. Ketuk kolom search tetap memunculkan keyboard.

## Collision FF22LAN + info pakai/latar (27 Des 2026)
Kas: collision diberi info penggunaan dan background/latarnya, masuk app.
1.724 baris Collision dari collision-scan digabung ke ff22lan.tsv
(total FF22LAN 9.526); kolom info tiap baris: komposisi collider+layer,
"Pakai: ..." (kategori: UI 1.057, entitas 120, objek statis 94, gloo 94,
avatar lobby 70, bangunan 65, senjata 64, kendaraan 49, api 22, zona
trigger 21, pesawat/airdrop 17, lain 17, zona 13, dinamis 9, alam 6,
badan pemain 2, pintu 2, tembus peluru 2), bentuk collider, trigger,
"Latar: ..." prefab asal + sumber OBB 1.70.0. Detail (ketuk gambar)
menampilkan info lengkap; baris daftar hanya komposisi singkat.
Rust describe/edit_hint Collision (edit = PERCOBAAN), label penanda COL,
pencarian ikut kolom info, DB versi 3 agar data baru terimpor.
Versi 1.0.2 code 3, rilis berikutnya sesudah v1.0.1 lewat browser parent.
Berkas berubah: assets/ff22lan.tsv, MainActivity.java, rust/src/lib.rs,
app/build.gradle, README.md. Belum uji perangkat.

## Ikon + ketuk baris = preview (27 Des 2026)
Kas: ikon masih bawaan Android (manifest tanpa android:icon);
ketuk baris harus membuka preview/gambar/petunjuk, bukan hanya menyalin.
Ikon asli: mahkota emas (VIP) + K putih + kurung kode ungu di latar
gradien ungu gelap sesuai tema app. Adaptive icon v26+
(drawable/ic_launcher_background.xml gradien +
drawable/ic_launcher_foreground.xml vektor, zona aman) +
mipmap-anydpi-v26/ic_launcher{,_round}.xml + PNG legacy
mdpi..xxxhdpi (48..192) ic_launcher{,_round}.png.
Manifest: android:icon + android:roundIcon.
Ketuk baris sekarang showDetail (gambar preview, nama, kodename,
jenis/info, keterangan, petunjuk edit, tombol Salin kodename/nama);
salin cepat tetap tombol kanan baris, tekan lama = salin nama.
Kartu detail bisa digulir agar info collision panjang terbaca.
Versi 1.0.3 code 4. Rilis lewat browser parent (login penuh),
workflow Actions tag v1.0.3; jangan unggah ikon-preview.png.
Belum uji perangkat.

## Scrollbar real-time + baris collision terbaca (27 Des 2026)
Kas: scrollbar harus real-time saat digeser; teks baris collision
terpotong parah. Sebelumnya seretan hanya menggerakkan thumb+gelembung,
lompat baru saat jari dilepas; kolom meta kanan memuat komposisi
collision panjang sehingga nama/kode/deskripsi satu baris terpotong.
Sekarang: DOWN/MOVE langsung requestDragJump — dalam jendela termuat
gulir seketika, luar jendela muat halaman tujuan (LIMIT 60) saat itu
juga, target terbaru menang (pendingJump, halaman perantara dibuang),
muat antar-halaman dibatasi 40 ms + flush target terakhir, posisi
persis dituju sesudah halaman tiba (jumpScrollTo; sebelumnya hanya
awal halaman), executor DB tunggal berurutan, paging bawah tidak
melawan seretan. Lepas jari = lompat persis terakhir.
Baris: nama maks 2 baris membungkus, kodename maks 2 baris,
keterangan maks 2 baris, infoLine maks 4 baris (collision: komposisi
+ layer + trigger + kalimat Pakai; teruji 1.724 baris, ringkas maks
190 char, tanpa bocor Bentuk/Latar), meta kanan chip jenis pendek
maks 86dp. Petunjuk edit + bentuk + latar lengkap tetap di detail.
Masuk v1.0.3 yang sama. javac lulus (android.jar+recyclerview+core),
aapt2 compile+link ikon lulus, badging icon=mipmap-anydpi-v26.
Belum uji perangkat.

## Pencarian garis bawah = spasi (27 Des 2026)
Kas: nama ff_coin_texture harus ketemu saat dicari "ff coin texture"
tanpa mengetik garis bawah. Normalisasi Rust + cadangan Java kini
memetakan garis bawah ke spasi dan merapatkan pemisah berulang;
SQLite DB versi 4 menambah kolom cari ternormalisasi
(nama/kodename/jenis/info, batas \u0001 antar kolom) yang diimpor
ulang, pencarian satu LIKE pada kolom itu. Berlaku dua arah.
Staging terpisah di ~/workspace/kodename-vip-v1.0.4/ agar tidak
mengganggu unggahan v1.0.3 dari ~/workspace/kodename-vip/;
parent mengunggah berkas berubah dari staging v1.0.4 sesudah
v1.0.3 terbit, tag/workflow v1.0.4. Versi 1.0.4 code 5.
Belum uji perangkat.

## v1.0.5 preview semua aset + scrollbar + detail (27 Des 2026)
Kas: preview gambar asli semua aset FF+BUSSID (sebelumnya hanya 13);
scrollbar geser cepat daftar kosong terlalu lama; kodename = nama
file aset Unity, perbaiki BUSSID assetpack/default + (Instance);
salin kodename hash bukan nama; detail rapi, teks bisa dipilih/
disalin, popup tidak hilang saat pencet sembarang, info selengkap
mungkin (logika game + hasil edit, dipetakan); penjelasan jangan
sama semua, khusus tiap aset.
Hasil: atlas FF 96 sheet 9,46MB (9.525 tile unik/9.526 baris),
BUSSID 73 sheet 9,56MB (7.251 tile unik/10.257 baris), tile 96
grid 10x10 di assets/pratinjau/{ff,bussid}-NNN.webp, decode latar
+ cache LRU. TSV 7 kolom (+tile, label preview, penjelasan unik
per baris 19.783/19.783). BUSSID kodename=nama berkas bundle/
sharedassets/level/hash, nama (Instance) 0 tersisa. DB v5.
Scrollbar: fetchWindow 240 baris, daftar lama tidak dikosongkan
selagi query, COUNT hanya reload, indeks (game,jenis,nama).
Detail: selectable, tutup hanya Tutup/back, seksi Isi/Penjelasan
aset ini/Logika game/Cara edit/Hasil edit per jenis.
Salin: hanya kodename (tombol kanan, tekan lama, tombol detail).
javac lulus. Belum uji perangkat. APK membesar ~19MB atlas +
TSV terkompresi (sebelumnya 911KB) — harga preview semua aset.
Rilis lewat browser parent: unggah MainActivity.java,
app/build.gradle, README.md, assets/ff22lan.tsv, assets/bussid.tsv,
seluruh assets/pratinjau/ (169 webp), HAPUS assets/pratinjau.webp
lama, lalu workflow Actions tag v1.0.5.
Generator: ~/workspace/kodename-vip-preview-work/{ff,bussid}/ +
penjelasan.py.

## v1.0.7 atlas keluar APK, preview unduh U3 (27 Des 2026)
Atlas pratinjau 169 sheet WebP (~19 MB: ff-000..095, bussid-000..072)
dihapus dari APK/repo. Preview diunduh per sheet dari alamat yang
tidak diumumkan (path publik lama sudah ditutup, jangan ditulis ulang), cache disk
(cacheDir/pratinjau, LRU maks 48 MB, validasi decode sebelum simpan,
file .tmp lalu rename) + cache memori LRU sheet/tile seperti semula.
Kunci per sheet agar tidak unduh ganda; gagal/offline = placeholder
penanda jenis tetap tampil, coba lagi sesudah jeda 30 detik per sheet.
Izin INTERNET ditambah di manifest (satu-satunya izin). Fitur lain
tidak berubah. Versi 1.0.7 code 8. DB/TSV tidak berubah.
Rilis lewat browser parent: unggah kodename-v1.0.7.zip (README.md,
app/build.gradle, app/src/main/AndroidManifest.xml,
MainActivity.java), HAPUS 169 file di daftar-hapus-repo-v1.0.7.txt,
lalu workflow Actions tag v1.0.7. Prasyarat: 169 sheet sudah terunggah
ke penyimpanan preview dan Worker menyajikannya di alamat yang tidak diumumkan. Belum uji perangkat;
endpoint belum terverifikasi dari VM saat staging dibuat.

## v1.0.8 penjelasan khusus tiap aset + istilah segitiga (27 Des 2026)
Kas: penjelasan masih sama semuanya; contoh Hoodedkiller_Blade disebut
778 segitiga padahal modelnya bilah, bukan segitiga. Verifikasi OBB:
mesh topology Triangles, indexCount 2334, vertexCount 872, OBJ 778
face segitiga — angka muka permukaan benar, kata-katanya menyesatkan.
Perbaikan di atas v1.0.7: generator
~/workspace/kodename-vip-penjelasan-work/perbaiki_penjelasan.py
menambah pembuka khusus per aset (peran info, proporsi bounds,
dimensi/format, durasi/Hz, komposisi collider, komponen/anak/posisi,
sumber/path_id), meluruskan semua frasa titik/segitiga menjadi vertex
dan muka segitiga kecil pembentuk permukaan, membuang boilerplate
berulang, mengikat kalimat per-jenis ke nama/kodename aset ini.
Detail UI: seksi generik Isi aset/Logika game/Cara edit/Hasil edit
per jenis dihapus; detail = identitas + penjelasan khusus aset ini.
DB versi 7, versi 1.0.8 code 9. Rilis lewat browser parent sesudah
v1.0.7: unggah app/build.gradle, README.md, MainActivity.java,
assets/ff22lan.tsv, assets/bussid.tsv, rust/src/lib.rs, lalu workflow
Actions tag v1.0.8. Belum uji perangkat.

## v1.0.9 petakan logika game asli semua aset (27 Des 2026)
Kas: semua bentuk, informasi, cara edit, dan guna dipetakan
berdasarkan logika game aslinya; sama hanya bila logika game memang
sama. Di atas v1.0.8: generator
~/workspace/kodename-vip-penjelasan-work/petakan_logika.py menulis
ulang penjelasan 19.783 baris menjadi Bentuk/Guna di game/Informasi/
Cara edit/Hasil edit dari data baris itu sendiri + taksonomi logika
per kelompok. Salah label kendaraan Pickup pada 230 varian PickUp
loot FF22LAN dikoreksi di info+penjelasan. DB versi 8, versi 1.0.9
code 10. Rilis lewat browser parent sesudah v1.0.8: unggah zip delta
lalu workflow Actions tag v1.0.9. Belum uji perangkat.

## Audit 6 agent + koreksi diterapkan (27 Des 2026)
- FF non-collision: minimap bukan senjata MINI, AirMachine bukan MAC, kanal _sa = lembar alpha pasangan _rgb (284), _M mask dibedakan dari S kilap (98), rasio bounds epsilon dibaca lembaran datar, audio volume tidak diklaim tetap, berkas hash bersama (1.165 baris) dinyatakan editnya menyentuh semua aset di berkas itu.
- FF collision: 15 UI kendaraan = area sentuh HUD layer 5, VFX_PreviewHit = kotak preview kena, GroupAnim = collider animasi grup (bukan senjata Pan), LevelEnergyShield/LevelShield dibedakan dari DamageZone.
- BUSSID: rect 0 = sizeDelta stretch, titik kota WMPoint = area ketuk bukan tabrakan, Repairs belum terbukti, material label = salinan per label, cubemap skybox vs probe, Font Texture kosong runtime, Avatar = sisa impor prop, mesh collider = tabrakan tak terlihat, PhysicMaterial per collider pemilik.
- Verifikasi lokal: FF 9.526 baris/9.525 unik (1 duplikat sah same-hash), BUSSID 10.257/10.257 unik, semua 5 bagian, kolom 1-3 & 5-6 identik v1.0.8 (indeks preview tak geser). Zip delta diperbarui.

## v1.0.10 semua .resource masuk katalog (27 Des 2026)
Kas: di Kodename VIP tidak ada yang .resource (contoh
048c884fda725f54297cf73bb8c617e2.resource BGM_Ingame_Jump_Rank),
tambahkan semuanya. Di atas v1.0.9: FF22LAN +1.265 baris (1.264
Resource Audio pasangan AudioClip, tile waveform pasangannya, sheet
U3 lama tidak berubah; 1 Resource Video Video_Room.mp4
0e78e638d68f4ca43aae0c278a0f418f.resource tile -1 placeholder) total
10.791. BUSSID +382 baris Resource Audio (380 klip hash + sharedassets4
stream 2 klip + sharedassets7 stream 18 klip, semua header FSB5
terverifikasi, decode vgmstream 382/382) total 10.639; tile baru
7251..7632, sheet bussid-072 (sel kosong diisi, tile lama utuh) +
bussid-073..076 baru di
~/workspace/kodename-vip-resource-work/u3-upload-resource/ untuk
diunggah ke U3 pratinjau/ sebelum rilis, preview tidak masuk APK.
Normalisasi pencarian: titik = spasi di Rust + cadangan Java.
DB versi 9, versi 1.0.10 code 11. Generator:
~/workspace/kodename-vip-resource-work/{buat_waveform_bussid.py,
buat_baris_resource.py}. Rilis lewat browser parent sesudah v1.0.9:
unggah zip delta + sheet U3, lalu workflow Actions tag v1.0.10.
Belum uji perangkat.

## v1.0.11 tandai semua skin default (27 Des 2026)
Kas: yang default-default ditandai, "oh ini skin default". Di atas
v1.0.10. Audit dulu: label lama "default polos TERBUKTI/DUGAAN" sudah
ada di info+penjelasan 795 baris non-Collision, tetapi 58 Collision
cocok belum ditandai, 26 outfit 001 salah TERBUKTI (sebenarnya
DUGAAN), 18 tanpa tag bukti terlanjur TERBUKTI. Generator
~/workspace/kodename-vip-default-work/tandai_default.py: match wajib
pasangan (nama+kodename) dari tiga TSV skin-default (866 entri ->
853 baris unik) + kembaran .resource SFX_Crack_Icewall = 854 baris
bertanda kolom 8 TSV: 750 SKIN DEFAULT, 58 DEFAULT BAWAAN (item
loadout/deadloot/airdrop/battle flag biasa), 29 BENTUK DASAR PET
(bukan pet default pemain), 17 BUKAN SKIN DEFAULT (ikon emote 4, UI
profil/clan 3, prefab avatar 6, battle flag Pirate 4). Bukti:
TERBUKTI 707, DUGAAN 83, campuran 17, tanpa tag 30 dinyatakan apa
adanya. Label lama diganti tanda baru di info+penjelasan; Collision
ditambah labelnya. UI: badge ungu di baris daftar (kepala tanda +
bukti), chip filter "Default" (bisa digabung chip jenis, reset saat
pindah tab), baris "Status default:" di detail (semua teks tetap bisa
dipilih/disalin), tanda ikut indeks pencarian. DB versi 10, versi
1.0.11 code 12. BUSSID sengaja tidak ditandai: audit membuktikan
defaultLivery ada di game tetapi 6 tekstur bawaannya tidak ada di
katalog dan kodename "default" (1.965 baris) adalah nama bundle
dunia, bukan skin default. Rilis lewat browser parent sesudah
v1.0.10: unggah zip delta lalu workflow Actions tag v1.0.11.
Belum uji perangkat.

## v1.0.12 auto-update manifest thumbnail existing (28 Des 2026)
Kas: aplikasi bikin auto update untuk file yang sudah ada
thumbnail-nya; jangan tunggu 19.028 per-gambar selesai upload.
Di atas v1.0.11 (per-gambar + revalidasi ETag per gambar):
- Aplikasi membaca manifest.tsv di prefix preview yang sama:
  refresh saat buka/resume + berkala 60 detik, conditional
  ETag/Last-Modified, cache manifest disk (instan saat buka,
  offline tetap tahu daftar terakhir), batas 8 MB, path divalidasi
  pola <game>/<jenis>/...webp tanpa traversal.
- Hanya thumbnail terdaftar di manifest yang diunduh. Belum
  terdaftar = placeholder jujur "belum ada" (baris + detail),
  tanpa request 404 per baris dan tanpa retry loop; manifest
  berubah -> daftar/detail yang tampil digambar ulang, thumbnail
  baru muncul sendiri tanpa buka ulang aplikasi.
- Hash sha256 di manifest beda dari hash cache = thumbnail
  diganti di U3 -> unduh segar (bukan conditional), cache
  disk+memori diganti. Cache lokal tetap tampil walau manifest
  belum terbaca/offline.
- Manifest 404 tanpa cache = belum di-upload, dianggap kosong,
  dicoba lagi berkala; 404 dengan cache = cache dipertahankan.
- tools/buat_manifest_thumbnail.py: manifest dibuat HANYA dari
  berkas .webp yang benar-benar ada/ter-upload (path, byte,
  sha256), upload gambar dulu (sebagian boleh), manifest terakhir.
  Dilarang manifest dari daftar rencana 19.028 sebelum upload.
Versi 1.0.12 code 13. Rilis lewat browser parent login penuh:
unggah berkas berubah (MainActivity.java, app/build.gradle,
README.md, tools/buat_manifest_thumbnail.py), tag v1.0.12,
workflow Actions build+rilis. Secrets keystore nama saja:
KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD.
Belum uji perangkat; endpoint manifest belum terverifikasi live
(manifest.tsv perlu di-upload ke prefix preview sesudah gambar
pertama yang dipilih ter-upload).

## v1.0.13 preview keluar APK total (28 Des 2026)
Kas protes APK v1.0.12 20,4 MB, preview pasti masih di assets.
Benar: tree lokal v1.0.12 bersih (assets hanya 2 TSV katalog), tetapi
repo main masih menyimpan 169 sheet atlas pratinjau ~19 MB dari
v1.0.6 karena overlay zip v1.0.7-v1.0.12 tidak menghapus file yang
tidak ada di zip. Daftar hapus sejak v1.0.7 tidak pernah dieksekusi.
v1.0.13: daftar-hapus-v1.0.13.txt (169 path wajib hapus dari repo),
gerbang CI workflow (build gagal bila assets/pratinjau atau gambar
apa pun di assets; rilis gagal bila APK > 5 MiB atau ada WebP di
APK), .gitignore assets/pratinjau/, versi 1.0.13 code 14.
MainActivity byte-identik v1.0.12, auto-update manifest U3 tidak
berubah. Bukti lokal: APK rakit manual aapt2+d8 tanpa minify
2.856.844 byte, 0 WebP; rilis Actions dengan minify seharusnya
lebih kecil. Belum dirilis/uji perangkat.
