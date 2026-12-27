# Kodename VIP

Katalog kodename aset multi game: FF22LAN (9.526 aset, termasuk
1.724 collision berkodename) dan BUSSID (10.257 objek). Cari codename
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
diagram komponen, dll), atlas WebP tile 96x96 di assets/pratinjau/.
Kodename BUSSID diperbaiki jadi nama file aset Unity (bundle
default/d_jateng/dst, sharedassets/level, hash); nama "(Instance)"
diganti nama objek/perujuk aslinya. Yang disalin selalu kodename,
bukan nama aset. Scrollbar digeser cepat tidak lagi mengosongkan
daftar: baris lama tetap tampil sampai jendela tujuan siap.
Detail rapi: semua teks bisa dipilih/disalin, popup hanya tutup
lewat tombol Tutup/back, info lengkap (isi, penjelasan khusus aset
itu, logika game, cara edit, hasil edit). Penjelasan tiap aset
khusus (nama, kodename, data terukur), tidak sama semua.
