#!/usr/bin/env python3
"""Buat manifest.tsv thumbnail Kodename VIP dari berkas yang BENAR-BENAR ada.

Manifest adalah daftar thumbnail existing di U3. Aplikasi (v1.0.12+)
hanya mengunduh thumbnail yang terdaftar di manifest; yang belum
terdaftar tampil placeholder jujur "belum ada" dan muncul sendiri
begitu manifest berikutnya mendaftarkannya. Jadi rilis dan upload
thumbnail bisa bertahap — tidak menunggu semua thumbnail selesai.

Urutan upload yang benar:
  1. Upload berkas .webp (sebagian pun boleh) ke prefix preview U3,
     tertata <game>/<jenis>/<nama>--<kodename>--p<indeks>.webp
  2. Jalankan alat ini atas folder berkas yang SUDAH ter-upload itu
  3. Upload manifest.tsv hasil alat ini TERAKHIR ke prefix yang sama

Jangan membuat manifest dari daftar rencana (mis. manifest generator
19.028 baris) sebelum berkasnya ter-upload — itu mengarang
ketersediaan dan aplikasi akan menembak 404.

Pemakaian:
  python3 tools/buat_manifest_thumbnail.py <folder-thumbnail> [keluaran.tsv]

Keluaran default: <folder-thumbnail>/manifest.tsv
Format: path<TAB>byte<TAB>sha256, terurut path, header di baris pertama.
"""
import hashlib
import pathlib
import re
import sys

POLA = re.compile(r"^(ff22lan|bussid)/[a-z0-9-]+/[a-z0-9._-]+\.webp$")


def buat(folder: pathlib.Path) -> list[str]:
    baris = []
    for f in sorted(folder.rglob("*.webp")):
        rel = f.relative_to(folder).as_posix()
        if not POLA.match(rel):
            print(f"lewati (pola path tidak cocok): {rel}", file=sys.stderr)
            continue
        data = f.read_bytes()
        if not data:
            print(f"lewati (kosong): {rel}", file=sys.stderr)
            continue
        baris.append(f"{rel}\t{len(data)}\t{hashlib.sha256(data).hexdigest()}")
    return baris


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    folder = pathlib.Path(sys.argv[1])
    if not folder.is_dir():
        print(f"folder tidak ada: {folder}", file=sys.stderr)
        return 2
    keluar = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else folder / "manifest.tsv"
    baris = buat(folder)
    keluar.write_text("path\tbyte\tsha256\n" + "\n".join(baris) + ("\n" if baris else ""),
                      encoding="utf-8")
    print(f"{keluar}: {len(baris)} thumbnail terdaftar")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
