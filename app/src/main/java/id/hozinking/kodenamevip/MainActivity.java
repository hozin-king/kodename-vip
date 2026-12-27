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
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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

    private Bitmap atlas;
    private final HashMap<String, Bitmap> previewCache = new HashMap<>();
    private Bitmap atlasThumb(String kodename) {
        int idx = RustCore.previewIndex(kodename);
        if (idx < 0) return null;
        try {
            if (atlas == null) atlas = BitmapFactory.decodeStream(getAssets().open("pratinjau.webp"));
            if (atlas == null) return null;
            return Bitmap.createBitmap(atlas, (idx % 5) * 96, (idx / 5) * 96, 96, 96);
        } catch (Exception e) { return null; }
    }
    private boolean hasRealPreview(Row r) {
        return RustCore.previewIndex(r.kodename) >= 0 || RustCore.previewIndex(r.nama) >= 0;
    }
    /** Preview langsung: gambar asli dari atlas bila ada; selain itu penanda
     *  jenis berwarna deterministik dari kodename (bukan gambar aset palsu). */
    private Bitmap preview(Row r) {
        Bitmap real = atlasThumb(r.kodename);
        if (real == null) real = atlasThumb(r.nama);
        if (real != null) return real;
        Bitmap cached = previewCache.get(r.jenis);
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
                : r.jenis.startsWith("Audio") ? "AUD" : r.jenis.startsWith("Material") ? "MAT"
                : r.jenis.startsWith("Collision") ? "COL" : r.jenis.startsWith("GameObject") ? "OBJ" : r.jenis.length() > 3 ? r.jenis.substring(0, 3).toUpperCase(Locale.US) : r.jenis.toUpperCase(Locale.US);
        c.drawText(label, 48, 56, paint);
        previewCache.put(r.jenis, bm);
        return bm;
    }
    private AsetDb db;
    private final Handler main = new Handler(Looper.getMainLooper());
    private int game = 0;
    private String jenis = null; // null = semua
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
        final String jenis, nama, kodename, info;
        Row(String j, String n, String k, String i) { jenis = j; nama = n; kodename = k; info = i; }
    }

    /** SQLite kecil: satu tabel, indeks (game, nama) dan (game, kodename). */
    static final class AsetDb extends SQLiteOpenHelper {
        AsetDb(Context c) { super(c, "daftar-aset.db", null, 4); }
        @Override public void onCreate(SQLiteDatabase d) {
            d.execSQL("CREATE TABLE aset(game TEXT, jenis TEXT, nama TEXT, kodename TEXT, info TEXT, cari TEXT)");
            d.execSQL("CREATE INDEX idx_aset_nama ON aset(game, nama)");
            d.execSQL("CREATE INDEX idx_aset_kode ON aset(game, kodename)");
            d.execSQL("CREATE INDEX idx_aset_jenis ON aset(game, jenis)");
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
        setContentView(buildUi());
        info.setText("Menyiapkan daftar aset…");
        dbExec.execute(() -> {
            ensureImported();
            main.post(() -> { refreshTabs(); buildChips(); reload(); });
        });
    }

    // ---------- data ----------

    private void ensureImported() {
        SQLiteDatabase d = db.getWritableDatabase();
        try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM aset", null)) {
            if (c.moveToFirst() && c.getInt(0) > 0) return;
        }
        d.beginTransaction();
        try {
            for (String g : GAMES) {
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
                        // Indeks pencarian ternormalisasi: garis bawah dan
                        // spasi setara di kedua sisi, jadi "ff coin texture"
                        // menemukan ff_coin_texture dan sebaliknya. Batas
                        // \u0001 mencegah frasa cocok melintasi kolom.
                        v.put("cari", RustCore.normalizeQuery(p[1].trim())
                                + " \u0001 " + RustCore.normalizeQuery(p[2].trim())
                                + " \u0001 " + RustCore.normalizeQuery(p[0].trim())
                                + " \u0001 " + RustCore.normalizeQuery(p.length > 3 ? p[3].trim() : ""));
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
        adapter.rows.clear();
        adapter.notifyDataSetChanged();
        loadPage(true);
    }

    private void loadPage(boolean first) {
        if (loading || endReached) return;
        loading = true;
        final int offset = rowsBase + adapter.rows.size();
        final String q = query, j = jenis;
        final int g = game;
        Executors.newSingleThreadExecutor().execute(() -> {
            List<Row> page = new ArrayList<>();
            int total = 0;
            try {
                SQLiteDatabase d = db.getReadableDatabase();
                List<String> args = new ArrayList<>();
                String where = whereSql(args);
                try (Cursor c = d.rawQuery("SELECT COUNT(*) FROM aset WHERE " + where,
                        args.toArray(new String[0]))) {
                    if (c.moveToFirst()) total = c.getInt(0);
                }
                List<String> args2 = new ArrayList<>(args);
                args2.add(String.valueOf(PAGE));
                args2.add(String.valueOf(offset));
                try (Cursor c = d.rawQuery(
                        "SELECT jenis,nama,kodename,info FROM aset WHERE " + where
                                + " ORDER BY nama LIMIT ? OFFSET ?",
                        args2.toArray(new String[0]))) {
                    while (c.moveToNext()) {
                        page.add(new Row(c.getString(0), c.getString(1),
                                c.getString(2), c.getString(3)));
                    }
                }
            } catch (Exception ignored) { }
            final int totalF = total;
            main.post(() -> {
                loading = false;
                if (g != game || !q.equals(query) || (j == null ? jenis != null : !j.equals(jenis))) return;
                // Seretan sudah pindah jauh selagi halaman ini dimuat:
                // buang halaman perantara, langsung muat tujuan terbaru.
                if (pendingJump >= 0 && (pendingJump < rowsBase
                        || pendingJump >= rowsBase + page.size())) {
                    int target = pendingJump;
                    pendingJump = -1;
                    totalRows = totalF;
                    rowsBase = (target / PAGE) * PAGE;
                    jumpScrollTo = target;
                    endReached = false;
                    adapter.rows.clear();
                    adapter.notifyDataSetChanged();
                    loadPage(true);
                    return;
                }
                int start = adapter.rows.size();
                adapter.rows.addAll(page);
                adapter.notifyItemRangeInserted(start, page.size());
                endReached = page.size() < PAGE;
                totalRows = totalF;
                if (jumpScrollTo >= rowsBase && jumpScrollTo < rowsBase + adapter.rows.size()) {
                    lm.scrollToPositionWithOffset(jumpScrollTo - rowsBase, 0);
                }
                jumpScrollTo = -1;
                if (pendingJump >= 0) {
                    int target = pendingJump;
                    pendingJump = -1;
                    jumpTo(target);
                }
                if (!scrollDragging) updateScrollbar();
                info.setText(String.format(Locale.US, "%s · %,d aset%s · ketuk baris = preview + petunjuk · tombol kanan = salin · seret scrollbar = geser cepat",
                        GAME_LABELS[game], totalF,
                        jenis != null ? " · " + jenis : ""));
                empty.setVisibility(totalF == 0 ? View.VISIBLE : View.GONE);
                if (totalF == 0) {
                    empty.setText(query.isEmpty()
                            ? "Belum ada data aset."
                            : "Tidak ada aset cocok dengan \"" + query + "\". Coba kata lain atau ganti tab.");
                }
            });
        });
    }

    /** Lompat scrollbar real-time: daftar mengikuti jari saat digeser,
     *  bukan menunggu jari dilepas. Di dalam jendela termuat = gulir
     *  seketika; di luar = muat halaman tujuan langsung (query LIMIT),
     *  target terbaru menang bila jari terus bergerak (pendingJump). */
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
        rowsBase = (target / PAGE) * PAGE;
        jumpScrollTo = target;
        endReached = false;
        adapter.rows.clear();
        adapter.notifyDataSetChanged();
        loadPage(true);
    }

    /** Permintaan lompat dari seretan: seketika, kecuali muat halaman
     *  baru dibatasi 40 ms sekali agar seretan sangat cepat tidak
     *  membanjiri SQLite; target terakhir tetap dieksekusi (flush). */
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
        detailOverlay.setOnClickListener(v -> detailOverlay.setVisibility(View.GONE));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(glass(0xF21E1B4B, 20));
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setOnClickListener(v -> { });
        detailThumb = new ImageView(this);
        detailThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        detailThumb.setBackground(glass(0x33FFFFFF, 14));
        card.addView(detailThumb, new LinearLayout.LayoutParams(-1, dp(220)));
        detailNote = new TextView(this);
        detailNote.setTextColor(inkSoft); detailNote.setTextSize(12);
        detailNote.setPadding(0, dp(8), 0, 0);
        card.addView(detailNote);
        detailNama = new TextView(this);
        detailNama.setTextColor(ink); detailNama.setTextSize(19);
        detailNama.setTypeface(Typeface.DEFAULT_BOLD);
        detailNama.setPadding(0, dp(10), 0, 0);
        card.addView(detailNama);
        detailKode = new TextView(this);
        detailKode.setTextColor(inkSoft); detailKode.setTextSize(13);
        detailKode.setTypeface(Typeface.MONOSPACE);
        card.addView(detailKode);
        detailDesc = new TextView(this);
        detailDesc.setTextColor(inkSoft); detailDesc.setTextSize(13.5f);
        detailDesc.setPadding(0, dp(8), 0, dp(16));
        card.addView(detailDesc);
        LinearLayout buttons = new LinearLayout(this);
        buttons.addView(detailButton("Salin kodename", true, v -> { if (detailRow != null) copy("Kodename", detailRow.kodename); }),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView copyName = detailButton("Salin nama", false, v -> { if (detailRow != null) copy("Nama aset", detailRow.nama); });
        LinearLayout.LayoutParams cnLp = new LinearLayout.LayoutParams(0, -2, 1);
        cnLp.leftMargin = dp(10);
        buttons.addView(copyName, cnLp);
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
        detailThumb.setImageBitmap(preview(r));
        detailNote.setText(hasRealPreview(r) ? "Preview gambar asli aset ini"
                : "Preview penanda jenis — gambar asli aset ini belum ada di paket");
        detailNama.setText(r.nama.isEmpty() ? "(tanpa nama)" : r.nama);
        detailKode.setText(r.kodename);
        detailDesc.setText(r.jenis + (r.info.isEmpty() ? "" : " · " + r.info) + "\n"
                + RustCore.describe(r.jenis, r.nama) + "\n" + RustCore.editHint(r.jenis));
        detailOverlay.setVisibility(View.VISIBLE);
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
            final TextView nama, kode, meta, desc, infoLine;
            final ImageView thumb;
            final ImageButton copyBtn;
            Holder(View v, TextView n, TextView k, TextView m, TextView d, TextView i, ImageButton b, ImageView t) {
                super(v); nama = n; kode = k; meta = m; desc = d; infoLine = i; copyBtn = b; thumb = t;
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
            return new Holder(wrap, nama, kode, meta, desc, infoLine, copyBtn, thumb);
        }

        @Override
        public void onBindViewHolder(Holder h, int pos) {
            Row r = rows.get(pos);
            h.nama.setText(r.nama.isEmpty() ? "(tanpa nama)" : r.nama);
            h.kode.setText(r.kodename);
            h.desc.setText(RustCore.describe(r.jenis, r.nama));
            h.meta.setText(r.jenis);
            String ringkas = ringkasInfo(r);
            h.infoLine.setText(ringkas);
            h.infoLine.setVisibility(ringkas.isEmpty() ? View.GONE : View.VISIBLE);
            h.thumb.setImageBitmap(preview(r));
            h.thumb.setVisibility(View.VISIBLE);
            h.thumb.setContentDescription("Preview " + r.nama);
            h.thumb.setOnClickListener(v -> showDetail(r));
            h.itemView.setOnClickListener(v -> showDetail(r));
            h.itemView.setOnLongClickListener(v -> { copy("Nama aset", r.nama); return true; });
            h.copyBtn.setOnClickListener(v -> copy("Kodename", r.kodename));
        }

        @Override public int getItemCount() { return rows.size(); }
    }
}
