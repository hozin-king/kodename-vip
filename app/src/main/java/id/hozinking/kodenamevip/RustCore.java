package id.hozinking.kodenamevip;

/** Jembatan ke inti Rust (libkodename_vip_core.so). Bila pustaka native
 *  gagal dimuat, cadangan Java sederhana dipakai agar aplikasi tetap jalan. */
public final class RustCore {
    private static final boolean NATIVE;
    static {
        boolean ok = false;
        try { System.loadLibrary("kodename_vip_core"); ok = true; }
        catch (Throwable ignored) { }
        NATIVE = ok;
    }
    private RustCore() { }

    private static native String describeNative(String jenis, String nama);
    private static native String editHintNative(String jenis);
    private static native int previewIndexNative(String kodename);
    private static native String normalizeQueryNative(String q);

    public static String describe(String jenis, String nama) {
        if (NATIVE) { try { return describeNative(jenis, nama); } catch (Throwable ignored) { } }
        return "Aset " + jenis.toLowerCase() + " permainan";
    }
    public static String editHint(String jenis) {
        if (NATIVE) { try { return editHintNative(jenis); } catch (Throwable ignored) { } }
        return "Edit: cadangan dulu, ukuran & struktur berkas dipertahankan";
    }
    public static int previewIndex(String kodename) {
        if (NATIVE) { try { return previewIndexNative(kodename); } catch (Throwable ignored) { } }
        return -1;
    }
    public static String normalizeQuery(String q) {
        if (NATIVE) { try { return normalizeQueryNative(q); } catch (Throwable ignored) { } }
        // Cadangan Java harus sama persis dengan Rust: garis bawah dan
        // spasi setara, pemisah berulang dirapatkan, % dan \ dibuang.
        return q.toLowerCase(java.util.Locale.ROOT)
                .replace("%", "").replace("\\", "")
                .replaceAll("[_.\\s]+", " ").trim();
    }
}
