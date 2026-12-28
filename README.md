# Kodename VIP

Katalog kodename aset multi game: FF22LAN (10.791 aset, termasuk
1.724 collision berkodename dan 1.265 berkas .resource) dan BUSSID
(10.639 objek, termasuk 382 berkas .resource). Cari codename
hash atau nama aset, salin kodename, pratinjau gambar contoh,
keterangan isi, dan panduan edit per jenis. Baris Collision FF22LAN
memuat info penggunaan tiap collider (badan pemain, gloo, kendaraan,
pintu, zona trigger, UI, dll) dan latarnya (prefab asal, bentuk
collider, layer); ketuk gambar baris untuk detail lengkapnya.
Collision map utama FF22LAN ada di berkas level tanpa kodename,
jadi tidak masuk katalog.

Inti logika (keterangan, panduan edit, indeks pratinjau, normalisasi
pencarian) ditulis Rust di `rust/`, UI Android ringan RecyclerView +
SQLite terindeks berpaging, tema glassmorphism.

Build dan rilis hanya lewat GitHub Actions; keystore hanya di Secrets
(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).

v1.0.1: toast sendiri tidak menumpuk, preview langsung di setiap baris
(ketuk gambar untuk detail besar), scrollbar kanan jelas yang bisa
diseret untuk geser cepat ke posisi mana pun.

v1.0.3: ikon aplikasi asli (mahkota emas + huruf K di latar ungu
glassmorphism, adaptive icon + PNG semua kepadatan) menggantikan ikon
bawaan Android. Ketuk baris membuka preview gambar, keterangan, dan
petunjuk edit; menyalin kodename lewat tombol kanan baris atau tombol
di detail, tekan lama baris menyalin nama aset. Scrollbar real-time:
daftar bergerak mengikuti jari saat digeser, bukan menunggu dilepas.
Baris collision terbaca: nama membungkus 2 baris, info komposisi +
layer + kegunaan membungkus di bawahnya, jenis jadi chip pendek;
bentuk dan latar lengkap tetap di detail.

v1.0.4: pencarian menganggap garis bawah dan spasi setara, jadi
"ff coin texture" menemukan ff_coin_texture dan sebaliknya;
pemisah berulang juga dirapatkan.

v1.0.5: preview gambar asli SEMUA aset (bukan lagi 13 contoh):
FF22LAN 9.526 baris (tekstur asli, render mesh, waveform audio,
diagram collision) dan BUSSID 10.257 baris (tekstur/sprite asli,
render mesh/GameObject, nilai PhysicMaterial, kartu MonoScript,
diagram komponen, dll), atlas WebP tile 96x96 di dalam APK.
Kodename BUSSID diperbaiki jadi nama file aset Unity (bundle
default/d_jateng/dst, sharedassets/level, hash); nama "(Instance)"
diganti nama objek/perujuk aslinya. Yang disalin selalu kodename,
bukan nama aset. Scrollbar digeser cepat tidak lagi mengosongkan
daftar: baris lama tetap tampil sampai jendela tujuan siap.
Detail rapi: semua teks bisa dipilih/disalin, popup hanya tutup
lewat tombol Tutup/back, info lengkap (isi, penjelasan khusus aset
itu, logika game, cara edit, hasil edit). Penjelasan tiap aset
khusus (nama, kodename, data terukur), tidak sama semua.

v1.0.6: info dan penjelasan SEMUA 19.783 baris (FF22LAN 9.526 +
BUSSID 10.257) ditulis ulang sesuai pemetaan aset, bukan template
mirip. Collision FF22LAN dari data collider asli: solid vs trigger
per collider (trigger = zona deteksi, bukan dinding), layer resmi,
ukuran/radius, Rigidbody, fungsi khusus (UI sentuh, gloo, kendaraan,
billboard Waiting Island, NPC pesta, CapsuleHuman solid vs
CapsuleHumanSniperCollider trigger deteksi sniper). Non-Collision
FF22LAN: jalur/kategori Assets, peran 1P/3P/ST/PickUp/BackWP, kanal
tekstur D/N/S, status default polos vs skin, relasi file saudara.
BUSSID: per objek dari dump (komponen, nilai terukur, bundle/sumber).
Tiap baris memuat cara pakai/edit dan hasil edit menurut logika game,
berlabel PERCOBAAN sampai terbukti di perangkat. Database versi 6
agar info baru terimpor saat upgrade; penjelasan ikut terindeks
pencarian.

v1.0.7: pratinjau dihapus dari APK, jadi APK jauh lebih kecil.
Preview diunduh saat pertama dibutuhkan dari alamat yang tidak
diumumkan, lalu di-cache di disk + memori; gambar yang sudah
terunduh tetap tampil offline. Bila offline dan gambar belum pernah
terunduh, yang tampil placeholder penanda jenis, dan unduhan dicoba
lagi sesudah jeda singkat. Aplikasi kini memakai izin INTERNET
khusus untuk unduhan preview ini. Fitur lain tidak berubah.

v1.0.8: penjelasan tiap aset ditulis ulang khusus aset itu (peran,
proporsi bounds/dimensi/durasi/komposisi collider/komponen dari data
barisnya sendiri) dan seksi generik per jenis di detail (Isi aset,
Logika game, Cara edit, Hasil edit yang sama untuk semua aset sejenis)
dihapus. Istilah mesh diluruskan: angka segitiga adalah jumlah muka
segitiga kecil pembentuk permukaan model (mis. bilah Hoodedkiller_Blade
872 vertex, 778 muka segitiga), bukan bentuk modelnya yang segitiga.
Database versi 7 agar penjelasan baru terimpor saat upgrade.

v1.0.9: semua bentuk, informasi, cara edit, dan guna tiap aset
dipetakan berdasarkan logika game aslinya dalam lima bagian
(Bentuk, Guna di game, Informasi, Cara edit, Hasil edit) yang
diturunkan dari data baris itu sendiri: proporsi bounds/dimensi/
durasi/komposisi collider/komponen, peran logika (1P/3P/ST/PickUp/
BackWP/default/skin/kanal D-N-S-M, collision solid/trigger/UI/gloo/
kendaraan, BUSSID UI/simpul rute/chunk MeshSplit/material fisika/
skrip), sumber/path_id/file saudara/status skin, serta cara edit dan
hasilnya dengan parameter aset ini. Kalimat hanya sama bila kelompok
logika gamenya memang sama. Salah label kendaraan Pickup pada varian
PickUp loot FF22LAN dikoreksi. Database versi 8.

v1.0.10: semua berkas .resource masuk katalog. FF22LAN 1.265 berkas
assets/bin/Data/<hash>.resource (1.264 stream audio FSB5 pasangan
AudioClip, termasuk BGM_Ingame_Jump_Rank
048c884fda725f54297cf73bb8c617e2.resource, plus 1 stream video
Video_Room.mp4) dan BUSSID 382 berkas .resource (380 klip audio hash
plus sharedassets4.resource dan sharedassets7.resource stream bersama
2 dan 18 klip). Jenis baru Resource Audio/Resource Video dengan chip
filter sendiri; yang disalin kodename penuh termasuk .resource;
pencarian menganggap titik dan spasi setara, jadi "<hash>.resource",
"<hash> resource", dan ".resource" semua ketemu. Preview FF22LAN
memakai waveform klip Audio pasangannya; preview BUSSID waveform
asli sampelnya sendiri, tidak masuk APK. Tiap baris
memuat bentuk, guna, informasi, cara edit, dan hasil edit menurut
logika game. Database versi 9 agar baris baru terimpor saat upgrade.

v1.0.11: skin/default bawaan FF22LAN ditandai. 837 baris ber-badge
di daftar (750 SKIN DEFAULT, 58 DEFAULT BAWAAN, 29 BENTUK DASAR PET)
dengan tingkat bukti TERBUKTI/DUGAAN/campuran apa adanya dari peta
skin default, chip filter "Default", status default di detail, dan
bisa dicari dengan kata "skin default". 17 baris yang eksplisit bukan
skin default (ikon emote, UI profil/clan, prefab avatar, battle flag
Pirate) ditandai sebagai bukan di detail. BUSSID tidak ditandai:
livery bawaan (defaultLivery) terbukti ada di game tetapi teksturnya
tidak ada di katalog, jadi tidak dikarang. Database versi 10.

v1.0.12: auto-update manifest thumbnail existing. Aplikasi membaca
manifest.tsv dari alamat preview yang sama (refresh berkala sekali
per menit, conditional ETag/Last-Modified, cache manifest di disk)
dan hanya mengunduh thumbnail yang terdaftar di manifest — yaitu
yang benar-benar sudah ter-upload ke U3. Thumbnail yang belum
terdaftar tampil placeholder jujur "belum ada" tanpa menembak 404
per baris, lalu muncul sendiri begitu manifest berikutnya
mendaftarkannya; thumbnail yang diganti di U3 terdeteksi dari hash
sha256 di manifest dan diunduh ulang. Rilis/upload thumbnail bisa
bertahap, tidak menunggu semua thumbnail selesai. Manifest dibuat
dari berkas yang sudah ter-upload dengan
tools/buat_manifest_thumbnail.py dan di-upload terakhir sesudah
gambarnya.

v1.0.13: preview keluar APK total. 169 sheet atlas lama
(assets/pratinjau/, ~19 MB) yang tertinggal di repo sejak v1.0.6
dihapus, jadi APK tidak lagi 20,4 MB seperti v1.0.12. Semua gambar
preview hanya diunduh dari U3 lewat auto-update manifest seperti
v1.0.12 (tidak berubah). Workflow build kini punya gerbang ukuran:
build gagal bila ada gambar preview di assets, rilis gagal bila
APK lebih dari 5 MiB atau ada WebP di dalam APK.
