package id.hozinking.kodenamevip;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.res.Configuration;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import android.app.Activity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;


import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Daftar Aset: catatan kodename aset FF22LAN & BUSSID di dalam Hozin Notes.
 *
 * Kinerja: data TSV (18.059 baris) diimpor sekali ke SQLite terindeks,
 * pencarian memakai query SQL ber-LIMIT dan daftar RecyclerView berpaging
 * (60 baris per halaman) — tidak ada pemuatan semua baris ke memori,
 * tidak ada pustaka tambahan, ukuran APK hanya bertambah data TSV-nya.
 *
 * UI mengikuti identitas kaca Hozin Notes yang sudah ada: latar gradien
 * tema aplikasi, kaca dipakai seperlunya (kepala, pencarian, tab segmen),
 * baris daftar datar dengan garis pemisah agar hierarkinya jelas.
 */
public class MainActivity extends Activity {

    private static final int PAGE = 60;
    private static final String[] GAMES = {"ff22lan", "bussid"};
    private static final String[] GAME_LABELS = {"FF22LAN", "BUSSID"};

    // Preview gambar asli semua aset: TIDAK di dalam APK dan TIDAK
    // digabung jadi sheet/atlas. Satu gambar = satu berkas = satu URL,
    // tertata per folder menurut preview itu untuk apa:
    //   <game>/<jenis>/<nama>--<kodename>--p<indeks>.webp
    // mis. ff22lan/mesh-3d/... , bussid/gameobject/... (di bawah alamat
    // yang tidak diumumkan). Gambar diunduh saat dibutuhkan, lalu
    // di-cache di disk (cacheDir/pratinjau/<game>/<jenis>/...) +
    // memori LRU.
    //
    // Auto update preview: gambar yang sudah ter-cache tetap langsung
    // ditampilkan (daftar tidak menunggu jaringan), lalu di latar
    // direvalidasi paling sering sekali per menit per gambar memakai
    // ETag/Last-Modified tersimpan (304 = belum berubah, nyaris tanpa
    // data). Begitu gambar baru di-upload — termasuk menimpa nama
    // berkas yang sama — unduhan berikutnya mengambil versi baru,
    // mengganti cache disk+memori, dan baris yang sedang tampil
    // digambar ulang. Gambar yang belum pernah ter-cache diunduh dulu
    // baru ditampilkan; selama menunggu/gagal, penanda jenis tampil
    // sebagai placeholder dan unduhan dicoba lagi otomatis beberapa
    // kali. v1.0.12: daftar thumbnail yang BENAR-BENAR sudah ada di
    // U3 dibaca dari manifest.tsv di alamat yang sama (auto update
    // berkala + cache manifest di disk). Hanya thumbnail terdaftar
    // di manifest yang diunduh; yang belum terdaftar tampil
    // placeholder jujur "belum ada" tanpa menembak 404 per baris,
    // dan muncul sendiri begitu manifest berikutnya mendaftarkannya
    // — rilis tidak menunggu semua thumbnail selesai di-upload.
    // kali, jadi preview yang baru di-upload muncul sendiri tanpa
    // harus scroll/membuka ulang.
    // Segmen alamat disimpan ter-encode agar tidak tampil sebagai
    // teks polos yang mudah dicari/ditebak.
    private static final int[] PRATINJAU_SEGMENT_ENCODED = {
            18, 13, 45, 18, 48, 13, 119, 20, 23, 24, 8, 49, 11, 17, 63, 60, 9, 20, 35, 56, 110, 53, 24, 52, 17, 54, 108, 29, 12, 59, 18, 63
    };

    private static String pratinjauBase() {
        StringBuilder segment = new StringBuilder(PRATINJAU_SEGMENT_ENCODED.length);
        for (int value : PRATINJAU_SEGMENT_ENCODED) segment.append((char) (value ^ 0x5A));
        return "https://u3.hozinking.my.id/" + segment + "/";
    }

    private static final String PRATINJAU_BASE = pratinjauBase();
    private static final long GAMBAR_FAIL_COOLDOWN_MS = 10_000;
    private static final long GAMBAR_REVALIDATE_MS = 60_000;
    private static final int PREVIEW_RETRY_MAX = 5;
    private static final long PREVIEW_RETRY_DELAY_MS = 11_000;
    private static final long DISK_CACHE_MAX_BYTES = 48L * 1024 * 1024;
    private final ExecutorService previewExec = Executors.newFixedThreadPool(4);
    private final LinkedHashMap<String, Bitmap> gambarCache =
            new LinkedHashMap<String, Bitmap>(160, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) {
                    return size() > 160;
                }
            };
    private final HashMap<String, Bitmap> placeholderCache = new HashMap<>();
    private final ConcurrentHashMap<String, Object> gambarLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> gambarFailAt = new ConcurrentHashMap<>();
    private final Set<String> gambarRevalidating = ConcurrentHashMap.newKeySet();
    // Waktu cek kesegaran terakhir per gambar di memori, supaya bind
    // baris tidak membaca berkas .meta di thread utama tiap gambar.
    private final ConcurrentHashMap<String, Long> gambarCheckedAt =
            new ConcurrentHashMap<>();

    // ---- Manifest thumbnail existing (v1.0.12) ----
    // manifest.tsv: satu baris per thumbnail yang sudah ter-upload,
    // kolom path + sha256 (format dibuat tools/buat_manifest_thumbnail.py
    // dari berkas yang benar-benar ada, di-upload TERAKHIR sesudah
    // gambarnya). Aplikasi tidak mengarang ketersediaan: path yang
    // tidak terdaftar = belum ada.
    private static final String MANIFEST_NAME = "manifest.tsv";
    private static final long MANIFEST_REFRESH_MS = 60_000;
    private static final int MANIFEST_MAX_BYTES = 8 * 1024 * 1024;
    private volatile Map<String, String> manifestThumb = null; // null = belum terbaca
    private volatile long manifestCheckedAt = 0;
    private final java.util.concurrent.atomic.AtomicBoolean manifestLoading =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private final ExecutorService manifestExec = Executors.newSingleThreadExecutor();

    private File manifestCacheFile() {
        return new File(getCacheDir(), "pratinjau-manifest.tsv");
    }

    private boolean thumbTerdaftar(String path) {
        Map<String, String> m = manifestThumb;
        return m != null && m.containsKey(path);
    }

    private String manifestSha(String path) {
        Map<String, String> m = manifestThumb;
        return m == null ? null : m.get(path);
    }

    /** Parse manifest TSV. Baris tidak valid dibuang; path wajib
     *  pola thumbnail per gambar, tanpa traversal. */
    private static Map<String, String> parseManifest(byte[] data) {
        Map<String, String> out = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new ByteArrayInputStream(data), StandardCharsets.UTF_8))) {
            String line;
            int shaIdx = -1;
            boolean first = true;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) continue;
                String[] cols = line.split("\t", -1);
                if (first) {
                    first = false;
                    if (cols[0].trim().equals("path")) {
                        for (int i = 0; i < cols.length; i++) {
                            if (cols[i].trim().equals("sha256")) shaIdx = i;
                        }
                        continue;
                    }
                }
                String path = cols[0].trim();
                if (!path.matches("(ff22lan|bussid)/[a-z0-9-]+/[a-z0-9._-]+\\.webp")) continue;
                String sha = "";
                if (shaIdx >= 0 && shaIdx < cols.length) sha = cols[shaIdx].trim();
                if (!sha.matches("[0-9a-fA-F]{64}")) sha = "";
                out.put(path, sha.toLowerCase(Locale.US));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private void loadManifestCache() {
        File f = manifestCacheFile();
        if (!f.isFile() || f.length() == 0 || f.length() > MANIFEST_MAX_BYTES) return;
        try {
            byte[] data = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) {
                int off = 0, n;
                while (off < data.length && (n = in.read(data, off, data.length - off)) != -1) off += n;
            }
            manifestThumb = parseManifest(data);
        } catch (Exception ignored) { }
    }

    /** Refresh manifest di latar: conditional (ETag/Last-Modified),
     *  paling sering sekali per menit. Manifest berubah -> baris
     *  yang tampil digambar ulang, thumbnail yang baru terdaftar
     *  muncul sendiri tanpa buka ulang aplikasi. 404 tanpa cache =
     *  manifest belum di-upload: anggap kosong (placeholder jujur),
     *  dicoba lagi berkala; 404 dengan cache = cache dipertahankan. */
    private void refreshManifest() {
        long now = System.currentTimeMillis();
        if (now - manifestCheckedAt < MANIFEST_REFRESH_MS) return;
        if (!manifestLoading.compareAndSet(false, true)) return;
        manifestExec.execute(() -> {
            HttpURLConnection conn = null;
            try {
                if (manifestThumb == null) loadManifestCache();
                File metaFile = new File(getCacheDir(), "pratinjau-manifest.meta");
                Properties meta = new Properties();
                if (metaFile.isFile()) {
                    try (FileInputStream in = new FileInputStream(metaFile)) { meta.load(in); }
                    catch (Exception ignored) { }
                }
                conn = (HttpURLConnection) new URL(PRATINJAU_BASE + MANIFEST_NAME).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(15000);
                conn.setUseCaches(false);
                conn.setRequestProperty("User-Agent", "KodenameVIP/1.0.12");
                if (meta.getProperty("etag") != null) {
                    conn.setRequestProperty("If-None-Match", meta.getProperty("etag"));
                }
                if (meta.getProperty("lastModified") != null) {
                    conn.setRequestProperty("If-Modified-Since", meta.getProperty("lastModified"));
                }
                int code = conn.getResponseCode();
                manifestCheckedAt = System.currentTimeMillis();
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return;
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    if (manifestThumb == null) {
                        manifestThumb = new HashMap<>();
                        main.post(this::refreshVisiblePreviews);
                    }
                    return;
                }
                if (code != HttpURLConnection.HTTP_OK) return;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                try (InputStream in = conn.getInputStream()) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        bos.write(buf, 0, n);
                        if (bos.size() > MANIFEST_MAX_BYTES) return;
                    }
                }
                byte[] data = bos.toByteArray();
                Map<String, String> baru = parseManifest(data);
                Properties newMeta = new Properties();
                if (conn.getHeaderField("ETag") != null) {
                    newMeta.setProperty("etag", conn.getHeaderField("ETag"));
                }
                if (conn.getHeaderField("Last-Modified") != null) {
                    newMeta.setProperty("lastModified", conn.getHeaderField("Last-Modified"));
                }
                try (FileOutputStream out = new FileOutputStream(metaFile)) {
                    newMeta.store(out, null);
                } catch (Exception ignored) { }
                File tmp = new File(getCacheDir(), "pratinjau-manifest.tsv.tmp");
                try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(data); }
                if (!tmp.renameTo(manifestCacheFile())) tmp.delete();
                boolean berubah = !baru.equals(manifestThumb);
                manifestThumb = baru;
                if (berubah) main.post(this::refreshVisiblePreviews);
            } catch (Exception ignored) {
                manifestCheckedAt = System.currentTimeMillis();
            } finally {
                if (conn != null) conn.disconnect();
                manifestLoading.set(false);
            }
        });
    }

    private final Runnable manifestTicker = new Runnable() {
        @Override public void run() {
            refreshManifest();
            main.postDelayed(this, MANIFEST_REFRESH_MS);
        }
    };

    /** Slug nama folder/berkas preview: huruf kecil ASCII + angka,
     *  sisanya jadi '-', '-' beruntun diringkas, ujung dipotong.
     *  WAJIB identik dengan slug() di buat_preview_per_gambar.py,
     *  generator berkas yang di-upload ke U3. */
    private static String slugPreview(String s, int cap) {
        StringBuilder out = new StringBuilder(s.length());
        boolean lastDash = true; // sekaligus membuang '-' di awal
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') c = (char) (c + 32);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                out.append(c);
                lastDash = false;
            } else if (!lastDash) {
                out.append('-');
                lastDash = true;
            }
        }
        String r = out.toString();
        if (r.endsWith("-")) r = r.substring(0, r.length() - 1);
        if (r.length() > cap) {
            r = r.substring(0, cap);
            while (r.endsWith("-")) r = r.substring(0, r.length() - 1);
        }
        return r.isEmpty() ? "tanpa" : r;
    }

    /** Path satu berkas preview baris ini, tertata per folder:
     *  <game>/<jenis>/<nama>--<kodename>--p<indeks>.webp */
    private String previewPath(Row r) {
        return GAMES[r.game] + "/" + slugPreview(r.jenis, 40) + "/"
                + slugPreview(r.nama, 60) + "--" + slugPreview(r.kodename, 48)
                + "--p" + r.pratinjau + ".webp";
    }

    /** Gambar preview dari cache memori, lalu cache disk, terakhir
     *  unduh U3. Cache yang ada langsung dipakai; kesegarannya dicek
     *  di latar (maybeRevalidateGambar) supaya gambar yang baru
     *  di-upload ke U3 menggantikan yang lama tanpa menunggu
     *  aplikasi dibuka ulang. Kunci per berkas: baris-baris dengan
     *  gambar yang sama yang tampil bersamaan tidak mengunduh
     *  berkas yang sama berkali-kali. */
    private Bitmap gambarBitmap(Row r) {
        if (r.pratinjau < 0) return null;
        String path = previewPath(r);
        synchronized (gambarCache) {
            Bitmap hit = gambarCache.get(path);
            if (hit != null) { maybeRevalidateGambar(path); return hit; }
        }
        Object lock = gambarLocks.computeIfAbsent(path, k -> new Object());
        synchronized (lock) {
            synchronized (gambarCache) {
                Bitmap hit = gambarCache.get(path);
                if (hit != null) { maybeRevalidateGambar(path); return hit; }
            }
            Bitmap bm = gambarFromDisk(path);
            if (bm != null) {
                synchronized (gambarCache) { gambarCache.put(path, bm); }
                maybeRevalidateGambar(path);
                return bm;
            }
            // Belum ter-cache dan tidak terdaftar di manifest =
            // thumbnail-nya memang belum ada di U3. Jangan tembak
            // jaringan per baris; placeholder jujur saja, manifest
            // berkala yang akan mendaftarkannya nanti.
            if (!thumbTerdaftar(path)) { refreshManifest(); return null; }
            // Terdaftar: unduh dulu, baru tampilkan.
            FetchResult hasil = fetchGambar(path, false);
            if (hasil != null && hasil.bm != null) {
                synchronized (gambarCache) { gambarCache.put(path, hasil.bm); }
                return hasil.bm;
            }
            return null;
        }
    }

    private File gambarFile(String path) {
        File dir = new File(getCacheDir(), "pratinjau");
        File f = new File(dir, path);
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        return f;
    }

    private File gambarMetaFile(String path) {
        File f = gambarFile(path);
        return new File(f.getParentFile(), f.getName() + ".meta");
    }

    private Bitmap gambarFromDisk(String path) {
        File f = gambarFile(path);
        if (!f.isFile() || f.length() == 0) return null;
        Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath());
        if (bm == null) { // cache rusak: buang, unduh ulang
            f.delete(); gambarMetaFile(path).delete(); return null;
        }
        f.setLastModified(System.currentTimeMillis()); // urutan LRU disk
        return bm;
    }

    /** Metadata revalidasi per gambar: ETag/Last-Modified dari
     *  respons U3 terakhir + waktu cek terakhir, disimpan di
     *  samping cache. */
    private Properties readGambarMeta(String path) {
        Properties meta = new Properties();
        File f = gambarMetaFile(path);
        if (f.isFile()) {
            try (FileInputStream in = new FileInputStream(f)) {
                meta.load(in);
            } catch (Exception ignored) { }
        }
        return meta;
    }

    private void writeGambarMeta(String path, String etag,
                                 String lastModified, long checkedAt) {
        writeGambarMeta(path, etag, lastModified, checkedAt, manifestSha(path));
    }

    private void writeGambarMeta(String path, String etag,
                                 String lastModified, long checkedAt, String sha) {
        Properties meta = new Properties();
        if (etag != null && !etag.isEmpty()) meta.setProperty("etag", etag);
        if (lastModified != null && !lastModified.isEmpty()) {
            meta.setProperty("lastModified", lastModified);
        }
        if (sha != null && !sha.isEmpty()) meta.setProperty("sha256", sha);
        meta.setProperty("checkedAt", Long.toString(checkedAt));
        gambarCheckedAt.put(path, checkedAt);
        try (FileOutputStream out = new FileOutputStream(gambarMetaFile(path))) {
            meta.store(out, null);
        } catch (Exception ignored) { }
    }

    private static final class FetchResult {
        final Bitmap bm; final boolean changed;
        FetchResult(Bitmap bm, boolean changed) {
            this.bm = bm; this.changed = changed;
        }
    }

    /** Unduh satu berkas gambar preview dari U3. Bila conditional
     *  dan ETag/Last-Modified tersimpan ada, kirim
     *  If-None-Match/If-Modified-Since: 304 berarti gambar di U3
     *  belum berubah (cache tetap dipakai, hanya waktu cek
     *  diperbarui); 200 berarti ada versi baru — file cache diganti
     *  sesudah gambarnya terbukti valid. Cache lama tanpa metadata
     *  (dari versi aplikasi sebelumnya) direvalidasi dengan
     *  Cache-Control: no-cache supaya tidak dilayani salinan basi. */
    private FetchResult fetchGambar(String path, boolean conditional) {
        Long failAt = gambarFailAt.get(path);
        if (failAt != null
                && System.currentTimeMillis() - failAt < GAMBAR_FAIL_COOLDOWN_MS) {
            return null; // baru gagal (mis. offline): placeholder dulu
        }
        Properties meta = conditional ? readGambarMeta(path) : new Properties();
        String etag = meta.getProperty("etag");
        String lastModified = meta.getProperty("lastModified");
        File tmp = null;
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(PRATINJAU_BASE + path).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            conn.setUseCaches(false);
            conn.setRequestProperty("User-Agent", "KodenameVIP/1.0.12");
            if (conditional) {
                if (etag != null) conn.setRequestProperty("If-None-Match", etag);
                if (lastModified != null) {
                    conn.setRequestProperty("If-Modified-Since", lastModified);
                }
                if (etag == null && lastModified == null) {
                    conn.setRequestProperty("Cache-Control", "no-cache");
                }
            }
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                writeGambarMeta(path, etag, lastModified,
                        System.currentTimeMillis());
                gambarFailAt.remove(path);
                return new FetchResult(null, false); // belum berubah
            }
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code);
            }
            File dest = gambarFile(path);
            tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            }
            // Validasi dulu sebelum masuk cache disk: respons bukan
            // gambar (halaman error dsb) tidak boleh tersimpan.
            Bitmap bm = BitmapFactory.decodeFile(tmp.getAbsolutePath());
            if (bm == null) throw new IOException("bukan gambar valid");
            String newEtag = conn.getHeaderField("ETag");
            String newLastModified = conn.getHeaderField("Last-Modified");
            boolean sameAsCached = conditional && etag != null
                    && etag.equals(newEtag);
            if (!tmp.renameTo(dest)) {
                tmp.delete(); // rename gagal: tampilkan hasil decode saja
                return new FetchResult(bm, !sameAsCached);
            }
            writeGambarMeta(path, newEtag, newLastModified,
                    System.currentTimeMillis());
            gambarFailAt.remove(path);
            pruneDiskCache(dest);
            return new FetchResult(bm, !sameAsCached);
        } catch (Exception e) {
            if (tmp != null) tmp.delete();
            gambarFailAt.put(path, System.currentTimeMillis());
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Jadwalkan cek kesegaran gambar di latar, paling sering sekali
     *  per GAMBAR_REVALIDATE_MS per gambar dan tidak dobel
     *  bersamaan. Bila U3 punya versi baru: cache memori diganti,
     *  lalu daftar/detail yang sedang tampil digambar ulang
     *  sehingga gambar baru langsung terlihat. */
    private void maybeRevalidateGambar(String path) {
        if (!thumbTerdaftar(path)) return; // belum terdaftar: cache lokal saja
        Long memCheckedAt = gambarCheckedAt.get(path);
        if (memCheckedAt != null
                && System.currentTimeMillis() - memCheckedAt < GAMBAR_REVALIDATE_MS) {
            return;
        }
        if (!gambarRevalidating.add(path)) return;
        previewExec.execute(() -> {
            try {
                long checkedAt = 0;
                try {
                    checkedAt = Long.parseLong(
                            readGambarMeta(path).getProperty("checkedAt", "0"));
                } catch (Exception ignored) { }
                gambarCheckedAt.put(path, checkedAt);
                String shaM = manifestSha(path);
                boolean shaBedaAwal = shaM != null && !shaM.isEmpty()
                        && !shaM.equals(readGambarMeta(path).getProperty("sha256", ""));
                if (!shaBedaAwal
                        && System.currentTimeMillis() - checkedAt < GAMBAR_REVALIDATE_MS) {
                    return;
                }
                Object lock = gambarLocks.computeIfAbsent(path, k -> new Object());
                // Hash di manifest beda dari hash cache = thumbnail
                // diganti di U3: ambil segar, jangan conditional.
                String shaManifest = manifestSha(path);
                String shaCache = readGambarMeta(path).getProperty("sha256", "");
                boolean shaBeda = shaManifest != null && !shaManifest.isEmpty()
                        && !shaManifest.equals(shaCache);
                if (shaBeda) gambarCheckedAt.put(path, 0L);
                FetchResult hasil;
                synchronized (lock) { hasil = fetchGambar(path, !shaBeda); }
                gambarCheckedAt.put(path, System.currentTimeMillis());
                if (hasil == null || !hasil.changed || hasil.bm == null) return;
                synchronized (gambarCache) { gambarCache.put(path, hasil.bm); }
                main.post(this::refreshVisiblePreviews);
            } finally {
                gambarRevalidating.remove(path);
            }
        });
    }

    /** Gambar ulang preview yang sedang tampil sesudah gambar baru
     *  terunduh: baris daftar yang terlihat + popup detail bila terbuka. */
    private void refreshVisiblePreviews() {
        if (adapter != null) adapter.notifyDataSetChanged();
        if (detailOverlay != null
                && detailOverlay.getVisibility() == View.VISIBLE
                && detailRow != null && detailThumb != null) {
            loadPreview(detailThumb, detailRow);
        }
    }

    /** Jaga cache disk di bawah batas: hapus gambar tertua lebih
     *  dulu (lastModified diperbarui tiap cache hit), menelusuri
     *  folder game/jenis di bawah cacheDir/pratinjau. */
    private void pruneDiskCache(File keep) {
        try {
            File root = new File(getCacheDir(), "pratinjau");
            // Sheet atlas struktur lama di root cache sudah tidak
            // dipakai (preview sekarang per gambar di subfolder).
            File[] rootEntries = root.listFiles();
            if (rootEntries != null) {
                for (File e : rootEntries) {
                    if (e.isFile() && (e.getName().endsWith(".webp")
                            || e.getName().endsWith(".webp.meta"))) e.delete();
                }
            }
            List<File> files = new ArrayList<>();
            collectWebp(root, files);
            long total = 0;
            for (File f : files) total += f.length();
            if (total <= DISK_CACHE_MAX_BYTES) return;
            files.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (File f : files) {
                if (total <= DISK_CACHE_MAX_BYTES) break;
                if (f.equals(keep)) continue;
                long len = f.length();
                if (f.delete()) {
                    total -= len;
                    new File(f.getParentFile(), f.getName() + ".meta").delete();
                }
            }
        } catch (Exception ignored) { }
    }

    private void collectWebp(File dir, List<File> out) {
        File[] entries = dir.listFiles();
        if (entries == null) return;
        for (File e : entries) {
            if (e.isDirectory()) collectWebp(e, out);
            else if (e.getName().endsWith(".webp")) out.add(e);
        }
    }

    /** Pasang preview asli ke ImageView; selama gambar diambil dari
     *  cache/unduhan tampil penanda jenis, lalu diganti gambar asli.
     *  Gambar dari cache langsung tampil sambil direvalidasi di
     *  latar. Belum ter-cache: diunduh dulu baru ditampilkan; gagal
     *  (offline/gambar belum di-upload): placeholder tetap tampil
     *  dan unduhan dicoba lagi otomatis beberapa kali selama baris
     *  ini masih tampil, jadi begitu gambarnya di-upload ke U3
     *  preview-nya muncul sendiri. Token mencegah gambar basi
     *  menimpa baris yang sudah di-recycle. */
    private void loadPreview(ImageView view, Row r) {
        loadPreview(view, r, 0);
    }

    private void loadPreview(ImageView view, Row r, int attempt) {
        final String token = r.game + ":" + r.pratinjau + ":" + r.kodename;
        view.setTag(token);
        if (r.pratinjau < 0) { view.setImageBitmap(placeholder(r, true)); return; }
        String path = previewPath(r);
        synchronized (gambarCache) {
            Bitmap hit = gambarCache.get(path);
            if (hit != null) {
                view.setImageBitmap(hit);
                maybeRevalidateGambar(path);
                return;
            }
        }
        boolean belumAda = manifestThumb != null && !thumbTerdaftar(path);
        view.setImageBitmap(placeholder(r, belumAda));
        if (belumAda) { refreshManifest(); return; }
        previewExec.execute(() -> {
            if (!token.equals(view.getTag())) return; // baris sudah di-recycle
            Bitmap gambar = gambarBitmap(r);
            if (gambar != null) {
                main.post(() -> {
                    if (token.equals(view.getTag())) view.setImageBitmap(gambar);
                });
            } else if (manifestThumb != null && !thumbTerdaftar(path)) {
                // Manifest baru terbaca dan thumbnail ini belum
                // terdaftar: placeholder jujur, tanpa retry.
                main.post(() -> {
                    if (token.equals(view.getTag())) {
                        view.setImageBitmap(placeholder(r, true));
                    }
                });
            } else if (attempt < PREVIEW_RETRY_MAX) {
                main.postDelayed(() -> {
                    if (token.equals(view.getTag())) {
                        loadPreview(view, r, attempt + 1);
                    }
                }, PREVIEW_RETRY_DELAY_MS);
            }
        });
    }

    private Bitmap placeholder(Row r, boolean belumAda) {
        String kunci = r.jenis + (belumAda ? "|belum" : "|muat");
        Bitmap cached = placeholderCache.get(kunci);
        if (cached != null) return cached;
        Bitmap bm = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int h = Math.abs(r.jenis.hashCode());
        paint.setColor(0xFF2A2350 + (h % 5) * 0x00080410);
        c.drawRect(0, 0, 96, 96, paint);
        paint.setColor(0x55FFFFFF);
        for (int i = 0; i < 4; i++) c.drawCircle(18 + (h >> i * 3) % 60, 16 + (h >> i * 2) % 64, 10 + i * 4, paint);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(22);
        String label = r.jenis.startsWith("Mesh") ? "3D" : r.jenis.startsWith("Tekstur") || r.jenis.startsWith("Texture") || r.jenis.startsWith("Sprite") ? "IMG"
                : r.jenis.startsWith("Resource") ? "RES" : r.jenis.startsWith("Audio") ? "AUD" : r.jenis.startsWith("Material") ? "MAT"
                : r.jenis.startsWith("Collision") ? "COL" : r.jenis.startsWith("GameObject") ? "OBJ" : r.jenis.length() > 3 ? r.jenis.substring(0, 3).toUpperCase(Locale.US) : r.jenis.toUpperCase(Locale.US);
        c.drawText(label, belumAda ? 48 : 48, belumAda ? 46 : 56, paint);
        if (belumAda) {
            paint.setTextSize(13);
            paint.setTypeface(Typeface.DEFAULT);
            c.drawText("belum ada", 48, 72, paint);
        }
        placeholderCache.put(kunci, bm);
        return bm;
    }
    private AsetDb db;
    private final Handler main = new Handler(Looper.getMainLooper());
    private int game = 0;
    private String jenis = null; // null = semua
    private boolean hanyaDefault = false; // chip Default: skin/default bawaan saja
    private String query = "";
    private boolean loading = false;
    private boolean endReached = false;
    private int totalRows = 0;
    private int rowsBase = 0;
    private FrameLayout rootFrame;
    private TextView toastView;
    private Runnable toastHide;
    private FrameLayout detailOverlay;
    private ImageView detailThumb;
    private TextView detailNama, detailKode, detailDesc, detailNote;
    private Row detailRow;
    private RecyclerView rv;
    private LinearLayoutManager lm;
    private FrameLayout scrollTrack;
    private View scrollThumb;
    private TextView scrollBubble;
    private boolean scrollDragging = false;
    // Scrollbar real-time: target seretan terbaru yang belum dimuat,
    // posisi persis yang harus dituju sesudah halaman lompatan tiba,
    // dan throttle muat halaman antar-halaman saat jari bergerak cepat.
    private int pendingJump = -1;
    private int jumpScrollTo = -1;
    private long lastDragJumpMs = 0;
    private boolean dragFlushScheduled = false;
    private final ExecutorService dbExec = Executors.newSingleThreadExecutor();

    private TextView info;
    private TextView empty;
    private LinearLayout chipRow;
    private TextView[] tabViews;
    private AsetAdapter adapter;
    private int ink, inkSoft, accent;

    static final class Row {
        final String jenis, nama, kodename, info, label, penjelasan, tanda;
        final int pratinjau, game;
        Row(String j, String n, String k, String i, int p, String l, int g, String pj, String td) {
            jenis = j; nama = n; kodename = k; info = i; pratinjau = p; label = l; game = g; penjelasan = pj;
            tanda = td == null ? "" : td;
        }
        /** Kepala tanda default untuk badge baris; kosong bila bukan
         *  default (termasuk tanda BUKAN SKIN DEFAULT, itu detail saja). */
        String badgeDefault() {
            if (tanda.isEmpty() || tanda.startsWith("BUKAN")) return "";
            int titik = tanda.indexOf(" • ");
            int titik2 = titik < 0 ? -1 : tanda.indexOf(" • ", titik + 3);
            return titik2 < 0 ? tanda : tanda.substring(0, titik2);
        }
    }

    /** SQLite kecil: satu tabel, indeks (game, nama) dan (game, kodename). */
    static final class AsetDb extends SQLiteOpenHelper {
        AsetDb(Context c) { super(c, "daftar-aset.db", null, 10); }
        @Override public void onCreate(SQLiteDatabase d) {
            d.execSQL("CREATE TABLE aset(game TEXT, jenis TEXT, nama TEXT, kodename TEXT, info TEXT, cari TEXT, pratinjau INTEGER, label TEXT, penjelasan TEXT, tanda TEXT)");
            d.execSQL("CREATE INDEX idx_aset_nama ON aset(game, nama)");
            d.execSQL("CREATE INDEX idx_aset_kode ON aset(game, kodename)");
            d.execSQL("CREATE INDEX idx_aset_jenis ON aset(game, jenis, nama)");
        }
        @Override public void onUpgrade(SQLiteDatabase d, int o, int n) { d.execSQL("DROP TABLE IF EXISTS aset"); onCreate(d); }
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        boolean night = true || (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        ink = night ? 0xFFF1F4FB : 0xFF151A2B;
        inkSoft = night ? 0xFF98A1B5 : 0xFF5B6478;
        accent = 0xFF8B5CF6;
        db = new AsetDb(this);
        // Manifest thumbnail existing: cache dulu (instan), lalu
        // refresh berkala di latar selama aplikasi terbuka.
        manifestExec.execute(this::loadManifestCache);
        refreshManifest();
        main.postDelayed(manifestTicker, MANIFEST_REFRESH_MS);
        setContentView(buildUi());
        info.setText("Menyiapkan daftar aset…");
        dbExec.execute(() -> {
            ensureImported();
            main.post(() -> { refreshTabs(); buildChips(); reload(); });
        });
    }

    @Override protected void onResume() {
        super.onResume();
        refreshManifest();
    }

    // ---------- data ----------

    private void ensureImported() {
        SQLiteDatabase d = db.getWritableDatabase();
        try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM aset", null)) {
            if (c.moveToFirst() && c.getInt(0) > 0) return;
        }
        d.beginTransaction();
        try {
            for (int gi = 0; gi < GAMES.length; gi++) {
                String g = GAMES[gi];
                try (BufferedReader r = new BufferedReader(new InputStreamReader(
                        getAssets().open(g + ".tsv"), StandardCharsets.UTF_8))) {
                    String line;
                    ContentValues v = new ContentValues();
                    while ((line = r.readLine()) != null) {
                        String[] p = line.split("\t", -1);
                        if (p.length < 3) continue;
                        v.clear();
                        v.put("game", g);
                        v.put("jenis", p[0].trim());
                        v.put("nama", p[1].trim());
                        v.put("kodename", p[2].trim());
                        v.put("info", p.length > 3 ? p[3].trim() : "");
                        int pv = -1;
                        if (p.length > 4) { try { pv = Integer.parseInt(p[4].trim()); } catch (Exception ignored2) { } }
                        v.put("pratinjau", pv);
                        v.put("label", p.length > 5 ? p[5].trim() : "");
                        v.put("penjelasan", p.length > 6 ? p[6].trim() : "");
                        // Kolom 8: tanda skin/default bawaan (kosong
                        // bila bukan; BUSSID belum punya tanda jujur).
                        v.put("tanda", p.length > 7 ? p[7].trim() : "");
                        // Indeks pencarian ternormalisasi: garis bawah dan
                        // spasi setara di kedua sisi, jadi "ff coin texture"
                        // menemukan ff_coin_texture dan sebaliknya. Batas
                        // \u0001 mencegah frasa cocok melintasi kolom.
                        v.put("cari", RustCore.normalizeQuery(p[1].trim())
                                + " \u0001 " + RustCore.normalizeQuery(p[2].trim())
                                + " \u0001 " + RustCore.normalizeQuery(p[0].trim())
                                + " \u0001 " + RustCore.normalizeQuery(p.length > 3 ? p[3].trim() : "")
                                + " \u0001 " + RustCore.normalizeQuery(p.length > 6 ? p[6].trim() : "")
                                + " \u0001 " + RustCore.normalizeQuery(p.length > 7 ? p[7].trim() : ""));
                        d.insert("aset", null, v);
                    }
                }
            }
            d.setTransactionSuccessful();
        } catch (Exception ignored) {
        } finally {
            d.endTransaction();
        }
    }

    private String whereSql(List<String> args) {
        StringBuilder w = new StringBuilder("game=?");
        args.add(GAMES[game]);
        if (jenis != null) { w.append(" AND jenis=?"); args.add(jenis); }
        if (hanyaDefault) w.append(" AND tanda<>'' AND tanda NOT LIKE 'BUKAN%'");
        if (!query.isEmpty()) {
            // query dan kolom cari sama-sama ternormalisasi (garis bawah
            // = spasi), cukup satu LIKE pada indeks pencarian.
            w.append(" AND cari LIKE ?");
            args.add("%" + query + "%");
        }
        return w.toString();
    }

    private void reload() {
        endReached = false;
        pendingJump = -1;
        jumpScrollTo = -1;
        rowsBase = 0;
        totalRows = 0;
        adapter.rows.clear();
        adapter.notifyDataSetChanged();
        fetchWindow(0, WINDOW, 0, true, true);
    }

    // Jendela baris termuat: lompat scrollbar memuat WINDOW baris
    // sekaligus (target di seperempat awal) agar seretan lanjutan
    // tetap di dalam jendela dan tidak query berulang-ulang.
    private static final int WINDOW = 240;

    /** Muat jendela baris [offset, offset+limit). Daftar lama TIDAK
     *  dikosongkan selagi query jalan: baris yang sedang tampil tetap
     *  terlihat sampai halaman tujuan siap, lalu ditukar sekaligus.
     *  Ini yang mencegah daftar kosong lama saat scrollbar digeser
     *  cepat (sebelumnya adapter dikosongkan di awal setiap lompatan
     *  dan halaman perantara dibuang, jadi kosong selama jari gerak).
     *  COUNT hanya saat reload/filter berubah, bukan tiap lompatan. */
    private void fetchWindow(final int offset, final int limit,
                             final int scrollTarget, final boolean replace,
                             final boolean countTotal) {
        if (loading) { if (replace) pendingJump = scrollTarget; return; }
        loading = true;
        final String q = query, j = jenis;
        final boolean hd = hanyaDefault;
        final int g = game;
        dbExec.execute(() -> {
            List<Row> page = new ArrayList<>();
            int total = -1;
            try {
                SQLiteDatabase d = db.getReadableDatabase();
                List<String> args = new ArrayList<>();
                String where = whereSql(args);
                if (countTotal) {
                    try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM aset WHERE " + where,
                            args.toArray(new String[0]))) {
                        if (c.moveToFirst()) total = c.getInt(0);
                    }
                }
                List<String> args2 = new ArrayList<>(args);
                args2.add(String.valueOf(limit));
                args2.add(String.valueOf(offset));
                try (Cursor c = d.rawQuery(
                        "SELECT jenis,nama,kodename,info,pratinjau,label,penjelasan,tanda FROM aset WHERE " + where
                                + " ORDER BY nama LIMIT ? OFFSET ?",
                        args2.toArray(new String[0]))) {
                    while (c.moveToNext()) {
                        page.add(new Row(c.getString(0), c.getString(1),
                                c.getString(2), c.getString(3), c.getInt(4),
                                c.getString(5) == null ? "" : c.getString(5), g,
                                c.getString(6) == null ? "" : c.getString(6),
                                c.getString(7) == null ? "" : c.getString(7)));
                    }
                }
            } catch (Exception ignored) { }
            final int totalF = total;
            main.post(() -> {
                loading = false;
                if (g != game || hd != hanyaDefault || !q.equals(query) || (j == null ? jenis != null : !j.equals(jenis))) return;
                if (totalF >= 0) totalRows = totalF;
                // Jari sudah pindah keluar jendela yang baru tiba:
                // jangan tampilkan halaman perantara, langsung muat
                // tujuan terbaru. Baris lama tetap tampil (tidak kosong).
                if (replace && pendingJump >= 0
                        && (pendingJump < offset || pendingJump >= offset + page.size())) {
                    int target = pendingJump;
                    pendingJump = -1;
                    fetchWindow(windowStart(target), WINDOW, target, true, false);
                    return;
                }
                if (replace) {
                    rowsBase = offset;
                    adapter.rows.clear();
                    adapter.rows.addAll(page);
                    adapter.notifyDataSetChanged();
                    endReached = offset + page.size() >= totalRows;
                    if (scrollTarget >= rowsBase && scrollTarget < rowsBase + adapter.rows.size()) {
                        lm.scrollToPositionWithOffset(scrollTarget - rowsBase, 0);
                    }
                } else {
                    int startAt = adapter.rows.size();
                    adapter.rows.addAll(page);
                    adapter.notifyItemRangeInserted(startAt, page.size());
                    endReached = page.size() < limit
                            || rowsBase + adapter.rows.size() >= totalRows;
                }
                jumpScrollTo = -1;
                if (pendingJump >= 0) {
                    int target = pendingJump;
                    pendingJump = -1;
                    jumpTo(target);
                }
                if (!scrollDragging) updateScrollbar();
                info.setText(String.format(Locale.US, "%s · %,d aset%s · ketuk baris = preview + petunjuk · tombol kanan = salin · seret scrollbar = geser cepat",
                        GAME_LABELS[game], totalRows,
                        (jenis != null ? " · " + jenis : "") + (hanyaDefault ? " · Default" : "")));
                empty.setVisibility(totalRows == 0 ? View.VISIBLE : View.GONE);
                if (totalRows == 0) {
                    empty.setText(query.isEmpty()
                            ? "Belum ada data aset."
                            : "Tidak ada aset cocok dengan \"" + query + "\". Coba kata lain atau ganti tab.");
                }
            });
        });
    }

    private int windowStart(int target) {
        int start = Math.max(0, target - WINDOW / 4);
        if (totalRows > 0) start = Math.min(start, Math.max(0, totalRows - WINDOW));
        return start;
    }

    private void loadPage(boolean first) {
        if (loading || endReached) return;
        fetchWindow(rowsBase + adapter.rows.size(), PAGE, -1, false, false);
    }

    /** Lompat scrollbar real-time: di dalam jendela termuat = gulir
     *  seketika; di luar = muat jendela tujuan langsung tanpa
     *  mengosongkan daftar, target terbaru menang (pendingJump). */
    private void jumpTo(int position) {
        if (totalRows <= 0) return;
        int target = Math.max(0, Math.min(position, totalRows - 1));
        if (target >= rowsBase && target < rowsBase + adapter.rows.size()) {
            pendingJump = -1;
            jumpScrollTo = -1;
            lm.scrollToPositionWithOffset(target - rowsBase, 0);
            if (!scrollDragging) updateScrollbar();
            return;
        }
        if (loading) { pendingJump = target; return; }
        lastDragJumpMs = System.currentTimeMillis();
        jumpScrollTo = target;
        fetchWindow(windowStart(target), WINDOW, target, true, false);
    }

    /** Permintaan lompat dari seretan: seketika, kecuali muat jendela
     *  baru dibatasi 40 ms sekali agar seretan sangat cepat tidak
     *  membanjiri SQLite; target terakhir tetap dieksekusi (flush).
     *  Selama menunggu, baris lama tetap tampil. */
    private void requestDragJump(int target) {
        boolean inWindow = target >= rowsBase && target < rowsBase + adapter.rows.size();
        long now = System.currentTimeMillis();
        if (inWindow || loading || now - lastDragJumpMs >= 40) {
            jumpTo(target);
            return;
        }
        pendingJump = target;
        if (!dragFlushScheduled) {
            dragFlushScheduled = true;
            main.postDelayed(() -> {
                dragFlushScheduled = false;
                if (pendingJump >= 0 && !loading) {
                    int t = pendingJump;
                    pendingJump = -1;
                    jumpTo(t);
                }
            }, 40);
        }
    }

    private List<String> jenisList() {
        List<String> out = new ArrayList<>();
        try (Cursor c = db.getReadableDatabase().rawQuery(
                "SELECT jenis, COUNT(*) n FROM aset WHERE game=? GROUP BY jenis ORDER BY n DESC",
                new String[]{GAMES[game]})) {
            while (c.moveToNext()) out.add(c.getString(0));
        } catch (Exception ignored) { }
        return out;
    }

    private int countGame(int g) {
        try (Cursor c = db.getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM aset WHERE game=?", new String[]{GAMES[g]})) {
            if (c.moveToFirst()) return c.getInt(0);
        } catch (Exception ignored) { }
        return 0;
    }

    // ---------- UI ----------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable glass(int fill, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), 0x66FFFFFF);
        return g;
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(10));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF14102E, 0xFF1E1B4B, 0xFF0F172A});
        root.setBackground(bg);

        // Kepala: tombol kembali + judul + keterangan singkat.
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton back = new ImageButton(this);
        back.setImageResource(android.R.drawable.star_big_on);
        back.setBackgroundResource(android.R.drawable.list_selector_background);
        back.setContentDescription("Kembali");
        back.setColorFilter(ink);
        back.setPadding(dp(8), dp(8), dp(8), dp(8));
        back.setOnClickListener(v -> finish());
        head.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Kodename VIP");
        title.setTextColor(ink);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(title);
        TextView sub = new TextView(this);
        sub.setText("Kodename aset multi game. Cari hash/nama, ketuk baris untuk preview dan petunjuk.");
        sub.setTextColor(inkSoft);
        sub.setTextSize(13);
        titles.addView(sub);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
        tp.leftMargin = dp(6);
        head.addView(titles, tp);
        root.addView(head);
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        root.requestFocus();

        // Tab segmen kaca: FF22LAN | BUSSID, dengan jumlah aset nyata.
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(glass(0x2EFFFFFF, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabViews = new TextView[2];
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(15);
            t.setPadding(0, dp(10), 0, dp(10));
            t.setOnClickListener(v -> {
                if (game == idx) return;
                game = idx;
                jenis = null;
                hanyaDefault = false;
                refreshTabs();
                buildChips();
                reload();
            });
            tabViews[i] = t;
            seg.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(-1, -2);
        segLp.topMargin = dp(16);
        root.addView(seg, segLp);
        refreshTabs();

        // Pencarian kaca.
        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setBackground(glass(0x40FFFFFF, 16));
        searchBox.setPadding(dp(14), 0, dp(14), 0);
        TextView mag = new TextView(this);
        mag.setText("⌕");
        mag.setTextColor(inkSoft);
        mag.setTextSize(20);
        searchBox.addView(mag);
        EditText cari = new EditText(this);
        cari.setHint("Cari nama aset, kodename, atau jenis…");
        cari.setTextColor(ink);
        cari.setHintTextColor(inkSoft);
        cari.setTextSize(15);
        cari.setBackground(null);
        cari.setSingleLine(true);
        cari.setPadding(dp(10), dp(13), 0, dp(13));
        cari.addTextChangedListener(new TextWatcher() {
            private Runnable pending;
            @Override public void afterTextChanged(Editable e) {
                if (pending != null) main.removeCallbacks(pending);
                pending = () -> {
                    query = RustCore.normalizeQuery(e.toString());
                    reload();
                };
                main.postDelayed(pending, 220); // debounce: query SQL tidak tiap huruf
            }
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
        });
        searchBox.addView(cari, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, -2);
        sbLp.topMargin = dp(12);
        root.addView(searchBox, sbLp);

        // Chip jenis (dari data nyata per game).
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        chipRow = new LinearLayout(this);
        chipRow.setPadding(0, dp(12), 0, dp(2));
        hsv.addView(chipRow);
        root.addView(hsv);

        info = new TextView(this);
        info.setTextColor(inkSoft);
        info.setTextSize(12.5f);
        info.setPadding(dp(2), dp(10), dp(2), dp(8));
        root.addView(info);

        // Daftar: satu wadah kaca, baris datar berpemisah.
        FrameLayout listBox = new FrameLayout(this);
        listBox.setBackground(glass(0x2EFFFFFF, 20));
        rv = new RecyclerView(this);
        lm = new LinearLayoutManager(this);
        rv.setLayoutManager(lm);
        rv.setHasFixedSize(true);
        adapter = new AsetAdapter();
        rv.setAdapter(adapter);
        rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView r, int dx, int dy) {
                if (!scrollDragging && dy > 0 && lm.findLastVisibleItemPosition() >= adapter.rows.size() - 12) {
                    loadPage(false);
                }
                if (!scrollDragging) updateScrollbar();
            }
        });
        listBox.addView(rv, new FrameLayout.LayoutParams(-1, -1));
        empty = new TextView(this);
        empty.setTextColor(inkSoft);
        empty.setTextSize(14);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(24), dp(24), dp(24), dp(24));
        empty.setVisibility(View.GONE);
        listBox.addView(empty, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        // Scrollbar jelas di kanan: bisa diseret untuk geser cepat.
        scrollTrack = new FrameLayout(this);
        View trackLine = new View(this);
        trackLine.setBackground(glass(0x40FFFFFF, 999));
        FrameLayout.LayoutParams lineLp = new FrameLayout.LayoutParams(dp(4), -1, Gravity.CENTER_HORIZONTAL);
        lineLp.topMargin = dp(8); lineLp.bottomMargin = dp(8);
        scrollTrack.addView(trackLine, lineLp);
        scrollThumb = new View(this);
        scrollThumb.setBackground(glass(accent, 999));
        scrollTrack.addView(scrollThumb, new FrameLayout.LayoutParams(dp(10), dp(56), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        scrollTrack.setContentDescription("Scrollbar, seret untuk geser cepat");
        scrollTrack.setOnTouchListener((v, e) -> {
            if (totalRows <= 1 || v.getHeight() <= 0) return false;
            float ratio = Math.max(0f, Math.min(1f, e.getY() / v.getHeight()));
            int target = Math.round(ratio * (totalRows - 1));
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                scrollDragging = true;
                moveScrollThumb(ratio);
                scrollBubble.setText(String.format(Locale.US, "%,d / %,d", target + 1, totalRows));
                scrollBubble.setVisibility(View.VISIBLE);
                FrameLayout.LayoutParams blp = (FrameLayout.LayoutParams) scrollBubble.getLayoutParams();
                blp.topMargin = Math.max(dp(4), Math.min(listBox.getHeight() - dp(44), Math.round(e.getY()) - dp(18)));
                scrollBubble.setLayoutParams(blp);
                // Real-time: daftar bergerak mengikuti jari sekarang juga.
                requestDragJump(target);
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                scrollDragging = false;
                scrollBubble.setVisibility(View.GONE);
                pendingJump = -1;
                jumpTo(target);
                return true;
            }
            return false;
        });
        FrameLayout.LayoutParams trackLp = new FrameLayout.LayoutParams(dp(32), -1, Gravity.END);
        trackLp.topMargin = dp(4); trackLp.bottomMargin = dp(4);
        listBox.addView(scrollTrack, trackLp);
        scrollBubble = new TextView(this);
        scrollBubble.setTextColor(Color.WHITE);
        scrollBubble.setTextSize(13);
        scrollBubble.setTypeface(Typeface.DEFAULT_BOLD);
        scrollBubble.setBackground(glass(accent, 12));
        scrollBubble.setPadding(dp(12), dp(8), dp(12), dp(8));
        scrollBubble.setVisibility(View.GONE);
        FrameLayout.LayoutParams bubbleLp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.TOP);
        bubbleLp.rightMargin = dp(40);
        listBox.addView(scrollBubble, bubbleLp);
        listBox.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> updateScrollbar());
        root.addView(listBox, new LinearLayout.LayoutParams(-1, 0, 1));

        // Toast sendiri: satu-satunya, teks diganti, tidak pernah menumpuk.
        rootFrame = new FrameLayout(this);
        rootFrame.addView(root, new FrameLayout.LayoutParams(-1, -1));
        buildDetailOverlay();
        toastView = new TextView(this);
        toastView.setTextColor(Color.WHITE);
        toastView.setTextSize(13.5f);
        toastView.setGravity(Gravity.CENTER);
        toastView.setBackground(glass(0xE61E1B4B, 14));
        toastView.setPadding(dp(16), dp(11), dp(16), dp(11));
        toastView.setVisibility(View.GONE);
        FrameLayout.LayoutParams toastLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        toastLp.bottomMargin = dp(28); toastLp.leftMargin = dp(24); toastLp.rightMargin = dp(24);
        rootFrame.addView(toastView, toastLp);
        return rootFrame;
    }

    private void refreshTabs() {
        for (int i = 0; i < 2; i++) {
            boolean active = i == game;
            int n = countGame(i);
            tabViews[i].setText(n > 0
                    ? String.format(Locale.US, "%s · %,d", GAME_LABELS[i], n)
                    : GAME_LABELS[i]);
            tabViews[i].setTextColor(active ? Color.WHITE : inkSoft);
            tabViews[i].setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            tabViews[i].setBackground(active ? glass(accent, 12) : null);
        }
    }

    private void buildChips() {
        chipRow.removeAllViews();
        // Chip Default: hanya skin/default bawaan/bentuk dasar yang
        // ditandai di katalog (FF22LAN; BUSSID belum ada tanda jujur).
        TextView chipDefault = new TextView(this);
        chipDefault.setText("Default");
        chipDefault.setTextSize(13);
        chipDefault.setTextColor(hanyaDefault ? Color.WHITE : ink);
        chipDefault.setTypeface(hanyaDefault ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        chipDefault.setBackground(glass(hanyaDefault ? accent : 0x33FFFFFF, 999));
        chipDefault.setPadding(dp(14), dp(7), dp(14), dp(7));
        chipDefault.setOnClickListener(v -> {
            hanyaDefault = !hanyaDefault;
            buildChips();
            reload();
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.rightMargin = dp(8);
        chipRow.addView(chipDefault, dlp);
        List<String> all = new ArrayList<>();
        all.add(null);
        all.addAll(jenisList());
        for (String j : all) {
            boolean active = (j == null && jenis == null) || (j != null && j.equals(jenis));
            TextView chip = new TextView(this);
            chip.setText(j == null ? "Semua" : j);
            chip.setTextSize(13);
            chip.setTextColor(active ? Color.WHITE : ink);
            chip.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            chip.setBackground(glass(active ? accent : 0x33FFFFFF, 999));
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            chip.setOnClickListener(v -> {
                jenis = j;
                buildChips();
                reload();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(8);
            chipRow.addView(chip, lp);
        }
    }

    private void copy(String label, String value) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, value));
        showToast(label + " disalin: " + value);
    }

    /** Satu toast sendiri: panggilan berikutnya mengganti teks dan
     *  mengulang timer, jadi tidak ada antrean toast menumpuk. */
    private void showToast(String text) {
        if (toastHide != null) main.removeCallbacks(toastHide);
        toastView.setText(text);
        toastView.setVisibility(View.VISIBLE);
        toastView.setAlpha(1f);
        toastHide = () -> toastView.animate().alpha(0f).setDuration(180)
                .withEndAction(() -> toastView.setVisibility(View.GONE)).start();
        main.postDelayed(toastHide, 1600);
    }

    private void moveScrollThumb(float ratio) {
        if (scrollTrack == null || scrollTrack.getHeight() <= 0) return;
        int thumbH = Math.max(dp(48), Math.min(dp(120),
                Math.round(scrollTrack.getHeight() * Math.min(1f, (float) PAGE / Math.max(1, totalRows)))));
        int travel = Math.max(0, scrollTrack.getHeight() - thumbH - dp(8));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) scrollThumb.getLayoutParams();
        lp.height = thumbH;
        lp.topMargin = dp(4) + Math.round(ratio * travel);
        scrollThumb.setLayoutParams(lp);
    }

    private void updateScrollbar() {
        if (scrollTrack == null) return;
        scrollTrack.setVisibility(totalRows > PAGE ? View.VISIBLE : View.GONE);
        if (totalRows <= 1 || lm == null) return;
        int first = rowsBase + Math.max(0, lm.findFirstVisibleItemPosition());
        moveScrollThumb((float) first / Math.max(1, totalRows - 1));
    }

    private TextView detailButton(String text, boolean primary, View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(primary ? Color.WHITE : ink);
        b.setBackground(glass(primary ? accent : 0x33FFFFFF, 12));
        b.setPadding(dp(14), dp(12), dp(14), dp(12));
        b.setOnClickListener(click);
        return b;
    }

    private void buildDetailOverlay() {
        detailOverlay = new FrameLayout(this);
        detailOverlay.setBackgroundColor(0xB3000000);
        detailOverlay.setVisibility(View.GONE);
        // Pencet sembarang di luar kartu TIDAK menutup popup; hanya
        // tombol Tutup atau tombol back yang menutupnya.
        detailOverlay.setOnClickListener(v -> { });
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(glass(0xF21E1B4B, 20));
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setOnClickListener(v -> { });
        detailThumb = new ImageView(this);
        detailThumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
        detailThumb.setBackground(glass(0x33FFFFFF, 14));
        card.addView(detailThumb, new LinearLayout.LayoutParams(-1, dp(220)));
        detailNote = new TextView(this);
        detailNote.setTextIsSelectable(true);
        detailNote.setTextColor(inkSoft); detailNote.setTextSize(12);
        detailNote.setPadding(0, dp(8), 0, 0);
        card.addView(detailNote);
        detailNama = new TextView(this);
        detailNama.setTextIsSelectable(true);
        detailNama.setTextColor(ink); detailNama.setTextSize(19);
        detailNama.setTypeface(Typeface.DEFAULT_BOLD);
        detailNama.setPadding(0, dp(10), 0, 0);
        card.addView(detailNama);
        detailKode = new TextView(this);
        detailKode.setTextIsSelectable(true);
        detailKode.setTextColor(inkSoft); detailKode.setTextSize(13);
        detailKode.setTypeface(Typeface.MONOSPACE);
        card.addView(detailKode);
        detailDesc = new TextView(this);
        detailDesc.setTextIsSelectable(true);
        detailDesc.setTextColor(inkSoft); detailDesc.setTextSize(13.5f);
        detailDesc.setPadding(0, dp(8), 0, dp(16));
        card.addView(detailDesc);
        LinearLayout buttons = new LinearLayout(this);
        buttons.addView(detailButton("Salin kodename", true, v -> { if (detailRow != null) copy("Kodename", detailRow.kodename); }),
                new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(buttons);
        TextView close = detailButton("Tutup", false, v -> detailOverlay.setVisibility(View.GONE));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(-1, -2);
        closeLp.topMargin = dp(10);
        card.addView(close, closeLp);
        android.widget.ScrollView detailScroll = new android.widget.ScrollView(this);
        detailScroll.setFillViewport(false);
        detailScroll.addView(card, new android.widget.ScrollView.LayoutParams(-1, -2));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        cardLp.leftMargin = dp(20); cardLp.rightMargin = dp(20);
        cardLp.topMargin = dp(24); cardLp.bottomMargin = dp(24);
        detailOverlay.addView(detailScroll, cardLp);
        rootFrame.addView(detailOverlay, new FrameLayout.LayoutParams(-1, -1));
    }

    private void showDetail(Row r) {
        detailRow = r;
        loadPreview(detailThumb, r);
        String statusThumb;
        if (r.pratinjau < 0) {
            statusThumb = "Preview penanda jenis — gambar asli aset ini belum ada";
        } else if (thumbTerdaftar(previewPath(r))) {
            statusThumb = (r.label.isEmpty() ? "Preview gambar asli aset ini" : r.label)
                    + " · thumbnail terdaftar di manifest, diunduh otomatis dan auto update";
        } else if (manifestThumb != null) {
            statusThumb = "Thumbnail aset ini belum ada di server — placeholder jujur,"
                    + " muncul sendiri begitu terdaftar di manifest";
        } else {
            statusThumb = "Daftar thumbnail (manifest) belum terbaca —"
                    + " placeholder tampil, dicoba lagi otomatis";
        }
        detailNote.setText(statusThumb);
        detailNama.setText(r.nama.isEmpty() ? "(tanpa nama)" : r.nama);
        detailKode.setText(r.kodename);
        detailDesc.setText(detailInfo(r));
        detailOverlay.setVisibility(View.VISIBLE);
    }


    /** Detail hanya menampilkan penjelasan khusus aset ini dari
     *  kolom penjelasan TSV (peran, data terukur, logika game, cara
     *  edit, hasil edit untuk aset itu sendiri). Seksi generik per
     *  jenis tidak ditambah lagi: itu yang membuat semua aset sejenis
     *  terlihat sama. Semua teks bisa dipilih dan disalin. */
    private String detailInfo(Row r) {
        StringBuilder b = new StringBuilder();
        b.append("Game: ").append(GAME_LABELS[r.game]).append("\n");
        b.append("Jenis: ").append(r.jenis).append("\n");
        b.append("Nama aset: ").append(r.nama.isEmpty() ? "(tanpa nama)" : r.nama).append("\n");
        b.append("Kodename (nama file aset Unity): ").append(r.kodename).append("\n");
        if (!r.tanda.isEmpty())
            b.append("Status default: ").append(r.tanda).append("\n");
        if (!r.info.isEmpty()) b.append("Info aset: ").append(r.info).append("\n");
        if (!r.label.isEmpty()) b.append("Preview: ").append(r.label).append("\n");
        if (!r.penjelasan.isEmpty())
            b.append("\nPenjelasan khusus aset ini:\n").append(r.penjelasan);
        return b.toString();
    }

    @Override
    public void onBackPressed() {
        if (detailOverlay != null && detailOverlay.getVisibility() == View.VISIBLE) {
            detailOverlay.setVisibility(View.GONE);
        } else super.onBackPressed();
    }

    /** Ringkasan info untuk baris daftar: collision = komposisi collider
     *  + layer + kegunaan (kalimat Pakai pertama); bentuk/latar lengkap
     *  tetap di detail. Jenis lain = info apa adanya. */
    private String ringkasInfo(Row r) {
        if (r.info == null || r.info.isEmpty()) return "";
        if (!r.jenis.equals("Collision")) return r.info;
        int pakai = r.info.indexOf("Pakai:");
        if (pakai < 0) return r.info;
        String kepala = r.info.substring(0, pakai).replace(" • ", " · ").trim();
        if (kepala.endsWith("·")) kepala = kepala.substring(0, kepala.length() - 1).trim();
        String guna = r.info.substring(pakai);
        int bentuk = guna.indexOf(". Bentuk:");
        int latar = guna.indexOf(" • Latar:");
        int akhir = bentuk >= 0 ? bentuk + 1 : (latar >= 0 ? latar : guna.length());
        return kepala + " · " + guna.substring(0, akhir).trim();
    }

    private final class AsetAdapter extends RecyclerView.Adapter<AsetAdapter.Holder> {
        final List<Row> rows = new ArrayList<>();

        final class Holder extends RecyclerView.ViewHolder {
            final TextView nama, kode, meta, desc, infoLine, badge;
            final ImageView thumb;
            final ImageButton copyBtn;
            Holder(View v, TextView n, TextView k, TextView m, TextView d, TextView i, ImageButton b, ImageView t, TextView bd) {
                super(v); nama = n; kode = k; meta = m; desc = d; infoLine = i; copyBtn = b; thumb = t; badge = bd;
            }
        }

        @Override
        public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setGravity(Gravity.TOP);
            row.setPadding(dp(14), dp(11), dp(6), dp(11));
            row.setBackgroundResource(android.R.drawable.list_selector_background);

            ImageView thumb = new ImageView(parent.getContext());
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(glass(0x33FFFFFF, 10));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(48), dp(48));
            tlp.rightMargin = dp(12);
            row.addView(thumb, tlp);
            LinearLayout texts = new LinearLayout(parent.getContext());
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView nama = new TextView(parent.getContext());
            nama.setTextColor(ink);
            nama.setTextSize(15);
            nama.setTypeface(Typeface.DEFAULT_BOLD);
            nama.setMaxLines(2);
            nama.setEllipsize(TextUtils.TruncateAt.END);
            nama.setLineSpacing(0, 1.05f);
            texts.addView(nama);
            TextView kode = new TextView(parent.getContext());
            kode.setTextColor(inkSoft);
            kode.setTextSize(12.5f);
            kode.setTypeface(Typeface.MONOSPACE);
            kode.setMaxLines(2);
            kode.setEllipsize(TextUtils.TruncateAt.END);
            kode.setPadding(0, dp(2), 0, 0);
            texts.addView(kode);
            // Badge skin/default bawaan, hanya tampil bila ditandai.
            TextView badge = new TextView(parent.getContext());
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(11);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setBackground(glass(accent, 999));
            badge.setPadding(dp(8), dp(3), dp(8), dp(3));
            badge.setVisibility(View.GONE);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            blp.topMargin = dp(4);
            texts.addView(badge, blp);
            TextView desc = new TextView(parent.getContext());
            desc.setTextColor(inkSoft);
            desc.setTextSize(12);
            desc.setMaxLines(2);
            desc.setEllipsize(TextUtils.TruncateAt.END);
            desc.setLineSpacing(0, 1.1f);
            desc.setPadding(0, dp(3), 0, 0);
            texts.addView(desc);
            // Info aset (collision: komposisi + layer + kegunaan) membungkus
            // beberapa baris di kolom teks, bukan menekan nama dari kanan.
            TextView infoLine = new TextView(parent.getContext());
            infoLine.setTextColor(inkSoft);
            infoLine.setTextSize(12);
            infoLine.setMaxLines(4);
            infoLine.setEllipsize(TextUtils.TruncateAt.END);
            infoLine.setLineSpacing(0, 1.1f);
            infoLine.setPadding(0, dp(3), 0, 0);
            texts.addView(infoLine);
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

            TextView meta = new TextView(parent.getContext());
            meta.setTextColor(ink);
            meta.setTextSize(11);
            meta.setTypeface(Typeface.DEFAULT_BOLD);
            meta.setGravity(Gravity.CENTER);
            meta.setSingleLine(true);
            meta.setEllipsize(TextUtils.TruncateAt.END);
            meta.setMaxWidth(dp(86));
            meta.setBackground(glass(0x33FFFFFF, 999));
            meta.setPadding(dp(8), dp(4), dp(8), dp(4));
            LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(-2, -2);
            metaLp.leftMargin = dp(8);
            metaLp.topMargin = dp(2);
            row.addView(meta, metaLp);

            ImageButton copyBtn = new ImageButton(parent.getContext());
            copyBtn.setImageResource(android.R.drawable.ic_menu_share);
            copyBtn.setBackgroundResource(android.R.drawable.list_selector_background);
            copyBtn.setContentDescription("Salin kodename");
            copyBtn.setColorFilter(inkSoft);
            copyBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
            row.addView(copyBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

            // Garis pemisah tipis di bawah baris.
            LinearLayout wrap = new LinearLayout(parent.getContext());
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.addView(row);
            View divider = new View(parent.getContext());
            divider.setBackgroundColor(0x26FFFFFF);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(1));
            dlp.leftMargin = dp(16);
            wrap.addView(divider, dlp);
            wrap.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new Holder(wrap, nama, kode, meta, desc, infoLine, copyBtn, thumb, badge);
        }

        @Override
        public void onBindViewHolder(Holder h, int pos) {
            Row r = rows.get(pos);
            h.nama.setText(r.nama.isEmpty() ? "(tanpa nama)" : r.nama);
            h.kode.setText(r.kodename);
            String badge = r.badgeDefault();
            h.badge.setText(badge);
            h.badge.setVisibility(badge.isEmpty() ? View.GONE : View.VISIBLE);
            String pj = r.penjelasan;
            int titik = pj.indexOf(". ");
            h.desc.setText(pj.isEmpty() ? RustCore.describe(r.jenis, r.nama)
                    : (titik > 0 ? pj.substring(0, titik + 1) : pj));
            h.meta.setText(r.jenis);
            String ringkas = ringkasInfo(r);
            h.infoLine.setText(ringkas);
            h.infoLine.setVisibility(ringkas.isEmpty() ? View.GONE : View.VISIBLE);
            loadPreview(h.thumb, r);
            h.thumb.setVisibility(View.VISIBLE);
            h.thumb.setContentDescription("Preview " + r.nama);
            h.thumb.setOnClickListener(v -> showDetail(r));
            h.itemView.setOnClickListener(v -> showDetail(r));
            h.itemView.setOnLongClickListener(v -> { copy("Kodename", r.kodename); return true; });
            h.copyBtn.setOnClickListener(v -> copy("Kodename", r.kodename));
        }

        @Override public int getItemCount() { return rows.size(); }
    }
}
