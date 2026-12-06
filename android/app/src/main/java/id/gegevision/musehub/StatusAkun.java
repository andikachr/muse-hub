package id.gegevision.musehub;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Berkas status bersama per slot: `filesDir/status/slot<N>.json`.
 *
 * Pola meniru heartbeat repo referensi (MEKANISME-STATISTIK.md A.3):
 * PROSES AKUN menulis laporan tentang dirinya sendiri (hasil probe dari
 * dalam sesinya), PROSES UTAMA hanya membaca untuk menggambar Beranda.
 * Semua proses satu aplikasi berbagi filesDir yang sama; suffix data
 * directory WebView hanya memisahkan profil WebView, bukan filesDir.
 *
 * Isi: {ts, muat, login(ya|tidak|takjelas), url, kuota{model|null}}.
 * `ts` diperbarui tiap probe selama proses akun hidup — kesegarannya
 * adalah bukti prosesnya masih hidup (aturan kejujuran A.5).
 */
public final class StatusAkun {

    public static final String LOGIN_YA = "ya";
    public static final String LOGIN_TIDAK = "tidak";
    public static final String LOGIN_TAKJELAS = "takjelas";

    /** Laporan dianggap segar (proses akun terbukti hidup) selama ini. */
    public static final long SEGAR_MS = 3 * 60 * 1000L;

    public static final class Laporan {
        public boolean ada = false;
        public long ts = 0;
        public boolean muat = false;
        public String login = LOGIN_TAKJELAS;
        public String url = "";
        public Kuota.Model kuota = null;
    }

    /** Vonis titik untuk satu kartu Beranda. */
    public static final class Vonis {
        public String kunci;   // ok / warn / bad / mati
        public int warna;      // warna titik (token Tema)
        public String teks;    // teks status jujur
    }

    private StatusAkun() {
    }

    private static File folder(Context ctx) {
        return new File(ctx.getFilesDir(), "status");
    }

    private static File berkas(Context ctx, int slot) {
        return new File(folder(ctx), "slot" + slot + ".json");
    }

    public static void tulis(Context ctx, int slot, boolean muat, String login,
                             String url, Kuota.Model kuota) {
        try {
            JSONObject o = new JSONObject();
            o.put("ts", System.currentTimeMillis());
            o.put("muat", muat);
            o.put("login", login == null ? LOGIN_TAKJELAS : login);
            o.put("url", url == null ? "" : url);
            if (kuota != null) o.put("kuota", kuota.keJson());
            File f = berkas(ctx, slot);
            tulisBerkas(f, o.toString());
        } catch (Throwable ignored) {
        }
    }

    public static Laporan baca(Context ctx, int slot) {
        Laporan l = new Laporan();
        try {
            String isi = bacaBerkas(berkas(ctx, slot));
            if (isi == null || isi.isEmpty()) return l;
            JSONObject o = new JSONObject(isi);
            l.ada = true;
            l.ts = o.optLong("ts", 0);
            l.muat = o.optBoolean("muat", false);
            l.login = o.optString("login", LOGIN_TAKJELAS);
            l.url = o.optString("url", "");
            JSONObject k = o.optJSONObject("kuota");
            if (k != null) l.kuota = Kuota.Model.dariJson(k);
        } catch (Throwable t) {
            // Berkas rusak -> tidak ada laporan; Beranda tampil jujur.
            return new Laporan();
        }
        return l;
    }

    public static void hapus(Context ctx, int slot) {
        try {
            berkas(ctx, slot).delete();
        } catch (Throwable ignored) {
        }
    }

    // ---------- hash aksi langganan (dibagi semua proses akun) ----------

    private static File berkasHash(Context ctx) {
        return new File(folder(ctx), "action-hash.txt");
    }

    /** Hash aksi yang terakhir terbukti menjawab, atau null. */
    public static String bacaHashAksi(Context ctx) {
        try {
            String isi = bacaBerkas(berkasHash(ctx));
            if (isi == null) return null;
            isi = isi.trim();
            return isi.matches("[0-9a-fA-F]{40}") ? isi : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void tulisHashAksi(Context ctx, String hash) {
        try {
            tulisBerkas(berkasHash(ctx), hash);
        } catch (Throwable ignored) {
        }
    }

    // ---------- vonis titik (gabungan semantik referensi + desktop) ----------

    /**
     * HIJAU  segar + login terbukti            -> "Sudah login"
     * MERAH  segar + halaman login terbukti    -> "Perlu login"
     * KUNING segar tapi login belum terbukti,
     *        ATAU data terakhir sudah basi     -> teks menyebut keadaannya
     * ABU    belum ada laporan / belum termuat -> "Belum dibuka" /
     *                                             "Belum termuat sesi ini"
     * Hijau TIDAK pernah keluar dari laporan basi: proses yang tidak
     * sedang melapor tidak boleh mengaku login (aturan A.5).
     */
    public static Vonis vonis(Laporan l, boolean pernahDibuka, long now) {
        Vonis v = new Vonis();
        if (l == null || !l.ada) {
            v.kunci = "mati";
            v.warna = Tema.MUT;
            v.teks = pernahDibuka
                    ? Bahasa.t("stBelumTermuat") : Bahasa.t("stBelumDibuka");
            return v;
        }
        boolean segar = now - l.ts <= SEGAR_MS;
        if (!l.muat) {
            v.kunci = "mati";
            v.warna = Tema.MUT;
            v.teks = Bahasa.t("stBelumTermuat");
            return v;
        }
        if (segar) {
            if (LOGIN_YA.equals(l.login)) {
                v.kunci = "ok";
                v.warna = Tema.GREEN;
                v.teks = Bahasa.t("stSudahLogin");
            } else if (LOGIN_TIDAK.equals(l.login)) {
                v.kunci = "bad";
                v.warna = Tema.DANGER;
                v.teks = Bahasa.t("stPerluLogin");
            } else {
                v.kunci = "warn";
                v.warna = Tema.WARN;
                v.teks = Bahasa.t("stMemeriksa");
            }
            return v;
        }
        // Laporan basi: proses akun tidak sedang melapor — jangan hijau.
        String akhiran = Bahasa.t("stDataTerakhir")
                .replace("{jam}", jamSingkat(l.ts));
        if (LOGIN_YA.equals(l.login)) {
            v.kunci = "warn";
            v.warna = Tema.WARN;
            v.teks = Bahasa.t("stSudahLogin") + akhiran;
        } else if (LOGIN_TIDAK.equals(l.login)) {
            v.kunci = "warn";
            v.warna = Tema.WARN;
            v.teks = Bahasa.t("stPerluLogin") + akhiran;
        } else {
            v.kunci = "mati";
            v.warna = Tema.MUT;
            v.teks = Bahasa.t("stBelumJelas") + akhiran;
        }
        return v;
    }

    /** "HH.mm" seperti label waktu desktop (locale ID memakai titik). */
    public static String jamSingkat(long ts) {
        return new SimpleDateFormat("HH:mm", Locale.US)
                .format(new Date(ts)).replace(':', '.');
    }

    // ---------- IO kecil ----------

    private static void tulisBerkas(File f, String isi) throws Exception {
        File dir = f.getParentFile();
        if (dir != null && !dir.isDirectory()) dir.mkdirs();
        FileOutputStream out = new FileOutputStream(f);
        out.write(isi.getBytes(StandardCharsets.UTF_8));
        out.close();
    }

    private static String bacaBerkas(File f) {
        try {
            if (!f.isFile()) return null;
            byte[] data = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int terbaca = 0;
            while (terbaca < data.length) {
                int n = in.read(data, terbaca, data.length - terbaca);
                if (n < 0) break;
                terbaca += n;
            }
            in.close();
            return new String(data, 0, terbaca, StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }
}
