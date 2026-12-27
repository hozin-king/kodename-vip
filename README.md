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
