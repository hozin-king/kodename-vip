# Kodename VIP

Katalog kodename aset multi game: FF22LAN (7.802 aset) dan BUSSID
(10.257 objek). Cari codename hash atau nama aset, salin kodename,
pratinjau gambar contoh, keterangan isi, dan panduan edit per jenis.

Inti logika (keterangan, panduan edit, indeks pratinjau, normalisasi
pencarian) ditulis Rust di `rust/`, UI Android ringan RecyclerView +
SQLite terindeks berpaging, tema glassmorphism.

Build dan rilis hanya lewat GitHub Actions; keystore hanya di Secrets
(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).

v1.0.1: toast sendiri tidak menumpuk, preview langsung di setiap baris
(ketuk gambar untuk detail besar), scrollbar kanan jelas yang bisa
diseret untuk geser cepat ke posisi mana pun.
