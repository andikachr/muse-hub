package id.gegevision.musehub;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Preferensi tampilan aplikasi: mode gelap + bahasa. Disimpan sebagai
 * JSON kecil di filesDir (`preferensi.json`) — pola berkas bersama yang
 * sama dengan StatusAkun/RuangObrolan, karena filesDir dipakai semua
 * proses aplikasi (proses utama menulis dari Pengaturan; proses akun
 * hanya membaca saat jendelanya dibangun). Bawaan mengikuti desktop:
 * tema terang + Bahasa Indonesia (main.js: "no prefs yet: light theme
 * + Bahasa Indonesia are the defaults").
 */
public final class Preferensi {

    public static final String BAHASA_ID = "id";
    public static final String BAHASA_EN = "en";

    /**
     * Tema tampilan (Task 18, ATM Musenatix): "terang" | "gelap" |
     * "sistem" (mengikuti tema sistem perangkat). Bawaan "terang"
     * (paritas desktop). Kunci "gelap" lama tetap ditulis sebagai
     * cermin (tema == "gelap") supaya pembaca lama tidak buta.
     */
    public static final String TEMA_TERANG = "terang";
    public static final String TEMA_GELAP = "gelap";
    public static final String TEMA_SISTEM = "sistem";

    /**
     * Wallpaper Beranda (Task 18): 0 = bawaan (token --bg), 1-5 =
     * gradasi orisinal `wp_gradasi_1..5.xml`. Di luar rentang =
     * bawaan (normalisasiWallpaper).
     */
    public static final int WALLPAPER_BAWAAN = 0;
    public static final int WALLPAPER_MAKS = 5;

    /**
     * Tampilan kartu akun Beranda (Task 18): "list" (bawaan,
     * perilaku lama: kartu menumpuk vertikal) | "grid" (2 kolom).
     */
    public static final String TAMPILAN_LIST = "list";
    public static final String TAMPILAN_GRID = "grid";

    public static boolean gelap = false;
    public static String bahasa = BAHASA_ID;
    public static String tema = TEMA_TERANG;
    public static int wallpaper = WALLPAPER_BAWAAN;
    public static String tampilan = TAMPILAN_LIST;

    /**
     * Bangunkan Semua (Task 6, ATM Musenatix): kapan terakhir minimal
     * satu notifikasi bangunkan terkirim, ms epoch; 0 = belum pernah.
     * Disimpan di preferensi.json dengan kunci "wakeLastAt" (brief).
     * Hanya ditulis bila minimal satu notifikasi terkirim — paritas
     * desktop Task 5 (main.js bangunkanSemua): tekan yang hasilnya 0
     * terkirim TIDAK mengonsumsi cooldown.
     */
    public static final long WAKE_COOLDOWN_MS = 300000L; // 5 menit
    public static long wakeLastAt = 0;

    /**
     * Notifikasi pesan akun (Task 12, ATM Musenatix): bila hidup,
     * balasan yang selesai di akun yang jendelanya sedang tidak dibuka
     * memunculkan notifikasi sistem + bunyi chime. Default MATI
     * (sama seperti Musenatix). Disimpan di preferensi.json dengan
     * kunci "notifikasiPesan" (brief). Ditulis HANYA dari
     * PengaturanActivity (proses utama); proses akun hanya membaca
     * lewat {@link #muat(Context)}.
     */
    public static boolean notifikasiPesan = false;

    /** Cooldown notifikasi pesan baru per slot: 5 menit. */
    public static final long PESAN_COOLDOWN_MS = 300000L;

    private static final String NAMA_BERKAS = "preferensi.json";

    private Preferensi() {
    }

    public static void muat(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), NAMA_BERKAS);
            if (!f.isFile()) return;
            byte[] data = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int terbaca = 0;
            while (terbaca < data.length) {
                int n = in.read(data, terbaca, data.length - terbaca);
                if (n < 0) break;
                terbaca += n;
            }
            in.close();
            JSONObject o = new JSONObject(
                    new String(data, 0, terbaca, StandardCharsets.UTF_8));
            gelap = o.optBoolean("gelap", false);
            String b = o.optString("bahasa", BAHASA_ID);
            bahasa = BAHASA_EN.equals(b) ? BAHASA_EN : BAHASA_ID;
            // Tema baru (Task 18): kunci "tema" menang; bila belum ada
            // (preferensi lama), turunkan dari kunci "gelap" lama.
            if (o.has("tema")) {
                tema = normalisasiTema(o.optString("tema", TEMA_TERANG));
            } else {
                tema = gelap ? TEMA_GELAP : TEMA_TERANG;
            }
            // Cermin legacy: gelap == (tema == "gelap"). Untuk tema
            // "sistem", nilai teresolusi (terang/gelap sistem) baru
            // ditulis Tema.muat() — di sini tetap false.
            gelap = TEMA_GELAP.equals(tema);
            wallpaper = normalisasiWallpaper(o.optInt("wallpaper", WALLPAPER_BAWAAN));
            tampilan = normalisasiTampilan(o.optString("tampilan", TAMPILAN_LIST));
            wakeLastAt = o.optLong("wakeLastAt", 0);
            notifikasiPesan = o.optBoolean("notifikasiPesan", false);
        } catch (Throwable ignored) {
            // Berkas rusak -> bawaan terang + ID; jangan bunuh aplikasi.
        }
    }

    public static void simpan(Context ctx) {
        try {
            JSONObject o = new JSONObject();
            o.put("gelap", TEMA_GELAP.equals(tema));
            o.put("tema", tema);
            o.put("wallpaper", wallpaper);
            o.put("tampilan", tampilan);
            o.put("bahasa", bahasa);
            o.put("wakeLastAt", wakeLastAt);
            o.put("notifikasiPesan", notifikasiPesan);
            File f = new File(ctx.getFilesDir(), NAMA_BERKAS);
            FileOutputStream out = new FileOutputStream(f);
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    public static void aturGelap(Context ctx, boolean nilai) {
        gelap = nilai;
        tema = nilai ? TEMA_GELAP : TEMA_TERANG;
        simpan(ctx);
    }

    /** Atur tema tampilan (Task 18): nilai dinormalisasi dulu. */
    public static void aturTema(Context ctx, String nilai) {
        tema = normalisasiTema(nilai);
        gelap = TEMA_GELAP.equals(tema);
        simpan(ctx);
    }

    /** Atur wallpaper Beranda (Task 18): di luar 1-5 = bawaan. */
    public static void aturWallpaper(Context ctx, int nilai) {
        wallpaper = normalisasiWallpaper(nilai);
        simpan(ctx);
    }

    /** Atur tampilan kartu Beranda (Task 18): grid | list. */
    public static void aturTampilan(Context ctx, String nilai) {
        tampilan = normalisasiTampilan(nilai);
        simpan(ctx);
    }

    /**
     * Logika murni normalisasi tema (Task 18) — tidak menyentuh
     * Android apa pun, jadi bisa diuji JVM (`PolishTest`).
     * Huruf besar/kecil tidak masalah; kosong/asing = terang.
     */
    public static String normalisasiTema(String nilai) {
        if (nilai == null) return TEMA_TERANG;
        String s = nilai.trim().toLowerCase(java.util.Locale.ROOT);
        if (TEMA_GELAP.equals(s) || TEMA_SISTEM.equals(s)) return s;
        return TEMA_TERANG;
    }

    /** Logika murni normalisasi wallpaper (Task 18): 0-5, selain itu 0. */
    public static int normalisasiWallpaper(int nilai) {
        if (nilai < WALLPAPER_BAWAAN || nilai > WALLPAPER_MAKS) {
            return WALLPAPER_BAWAAN;
        }
        return nilai;
    }

    /** Logika murni normalisasi tampilan (Task 18): grid | list. */
    public static String normalisasiTampilan(String nilai) {
        if (nilai == null) return TAMPILAN_LIST;
        String s = nilai.trim().toLowerCase(java.util.Locale.ROOT);
        if (TAMPILAN_GRID.equals(s)) return TAMPILAN_GRID;
        return TAMPILAN_LIST;
    }

    public static void aturBahasa(Context ctx, String kode) {
        bahasa = BAHASA_EN.equals(kode) ? BAHASA_EN : BAHASA_ID;
        simpan(ctx);
    }

    /** Nyalakan/matikan notifikasi pesan akun (Task 12). */
    public static void aturNotifikasiPesan(Context ctx, boolean nilai) {
        notifikasiPesan = nilai;
        simpan(ctx);
    }

    /**
     * Logika murni cooldown Bangunkan Semua (Task 6) — cermin
     * `bolehBangunkan` desktop Task 5 (`lib/wake-all.js`). Jam disuntik
     * (lastAt, nowMs) supaya tesnya deterministik; tidak menyentuh
     * Android apa pun, jadi bisa diuji JVM (`BangunkanTest`).
     * lastAt 0 = belum pernah → selalu boleh.
     */
    public static boolean bolehBangunkan(long lastAt, long nowMs) {
        return sisaBangunkanMs(lastAt, nowMs) <= 0;
    }

    /** Sisa cooldown dalam ms; 0 bila sudah boleh membangunkan. */
    public static long sisaBangunkanMs(long lastAt, long nowMs) {
        if (lastAt <= 0) return 0;
        long sisa = lastAt + WAKE_COOLDOWN_MS - nowMs;
        return sisa > 0 ? sisa : 0;
    }

    /**
     * Logika murni cooldown notifikasi pesan baru per slot (Task 12)
     * — cermin {@link #bolehBangunkan(long, long)}: jam disuntik
     * (lastAt, nowMs) supaya tesnya deterministik; tidak menyentuh
     * Android apa pun, jadi bisa diuji JVM (`PengawasPesanTest`).
     * lastAt 0 = belum pernah -> selalu boleh. Waktu terakhir
     * notifikasi per slot TIDAK tinggal di preferensi.json (berkas
     * itu ditulis proses utama; proses akun yang mengirim notifikasi
     * hanya membaca) — melainkan di berkas keadaan pengawas per slot
     * (`status/pengawas-slot<N>.json`, ditulis AccountRuntime).
     */
    public static boolean bolehPesan(long lastAt, long nowMs) {
        return sisaPesanMs(lastAt, nowMs) <= 0;
    }

    /** Sisa cooldown pesan baru dalam ms; 0 bila sudah boleh. */
    public static long sisaPesanMs(long lastAt, long nowMs) {
        if (lastAt <= 0) return 0;
        long sisa = lastAt + PESAN_COOLDOWN_MS - nowMs;
        return sisa > 0 ? sisa : 0;
    }
}
