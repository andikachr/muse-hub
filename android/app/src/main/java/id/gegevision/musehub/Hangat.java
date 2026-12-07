package id.gegevision.musehub;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Hangat — registri slot yang WebView-nya sedang hangat di RAM
 * (Task 8 ATM Musenatix).
 *
 * Murni JSON (org.json), tanpa import Android — self-test JVM di
 * HangatTest. Satu berkas bersama `hangat.json` di filesDir:
 * `{"warm":[{"slot":1,"warmedAt":...},...]}`. `warmedAt` = saat
 * `AccountRuntime.obtain()` terakhir mengambil/membuat WebView slot
 * itu (MRU, paritas `lastActivityAt` desktop Task 7).
 *
 * Warm-cap = 3 (sama seperti desktop `WARM_CAP = 3` dan Musenatix):
 * `pilihKorban` menjawab slot mana yang boleh didinginkan, terlama
 * dulu, KECUALI slot di `kecuali` (yang sedang dibuka, punya bel
 * ruang tertunda, atau sedang dikirim Broadcast — review focus 3).
 * Bila pengecualian membuat hangat tetap di atas cap, biarkan di atas
 * cap — pemanggil mencatatnya, bukan menghancurkan kirim yang sedang
 * berjalan (paritas desktop Task 7).
 *
 * Tulis atomik (`.tmp` lalu rename, pola BroadcastJob) supaya pembaca
 * tidak pernah melihat berkas setengah tertulis.
 */
public final class Hangat {

    /** Batas WebView hangat — sama di kedua platform. */
    public static final int CAP = 3;

    /** Nama berkas registri di filesDir. */
    public static final String BERKAS = "hangat.json";

    /** Satu slot hangat: nomor slot + kapan WebView-nya terakhir diambil. */
    public static final class Entri {
        public final int slot;
        public final long warmedAt;

        public Entri(int slot, long warmedAt) {
            this.slot = slot;
            this.warmedAt = warmedAt;
        }
    }

    private Hangat() {
    }

    /**
     * Korban prune: kelebihan di atas cap, terlama dulu (`warmedAt`
     * menaik; 0 = paling lama). Slot di `kecuali` tidak pernah jadi
     * korban. Urutan korban = urutan dinginnya (terlama dulu).
     */
    public static List<Integer> pilihKorban(List<Entri> daftar, int cap,
                                            Set<Integer> kecuali) {
        List<Integer> korban = new ArrayList<>();
        if (daftar == null || daftar.isEmpty()) return korban;
        int batas = cap < 0 ? CAP : cap;
        int kelebihan = daftar.size() - batas;
        if (kelebihan <= 0) return korban;
        List<Entri> urut = new ArrayList<>(daftar);
        Collections.sort(urut, new Comparator<Entri>() {
            @Override
            public int compare(Entri a, Entri b) {
                long ta = a == null ? 0 : a.warmedAt;
                long tb = b == null ? 0 : b.warmedAt;
                return Long.compare(ta, tb);
            }
        });
        for (Entri e : urut) {
            if (korban.size() >= kelebihan) break;
            if (e == null || e.slot <= 0) continue;
            if (korban.contains(e.slot)) continue;
            if (kecuali != null && kecuali.contains(e.slot)) continue;
            korban.add(e.slot);
        }
        return korban;
    }

    // ---------- berkas ----------

    public static File berkas(File dir) {
        return new File(dir, BERKAS);
    }

    /** Baca registri; berkas tidak ada / rusak -> daftar kosong, bukan crash. */
    public static List<Entri> baca(File dir) {
        List<Entri> hasil = new ArrayList<>();
        try {
            File f = berkas(dir);
            if (!f.isFile()) return hasil;
            String isi = bacaBerkas(f);
            if (isi == null || isi.isEmpty()) return hasil;
            JSONObject o = new JSONObject(isi);
            JSONArray w = o.optJSONArray("warm");
            if (w == null) return hasil;
            for (int i = 0; i < w.length(); i++) {
                JSONObject e = w.optJSONObject(i);
                if (e == null) continue;
                int slot = e.optInt("slot", 0);
                if (slot <= 0) continue;
                hasil.add(new Entri(slot, e.optLong("warmedAt", 0)));
            }
        } catch (Throwable ignored) {
        }
        return hasil;
    }

    /** Tulis registri (atomik: .tmp lalu rename). */
    public static void tulis(File dir, List<Entri> daftar) {
        try {
            JSONObject o = new JSONObject();
            JSONArray w = new JSONArray();
            if (daftar != null) {
                for (Entri e : daftar) {
                    if (e == null || e.slot <= 0) continue;
                    JSONObject j = new JSONObject();
                    j.put("slot", e.slot);
                    j.put("warmedAt", e.warmedAt);
                    w.put(j);
                }
            }
            o.put("warm", w);
            File f = berkas(dir);
            File d = f.getParentFile();
            if (d != null && !d.isDirectory()) d.mkdirs();
            File tmp = new File(f.getPath() + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
            if (!tmp.renameTo(f)) {
                // Rename gagal (mis. lintas volume) — salin manual.
                FileInputStream in = new FileInputStream(tmp);
                FileOutputStream o2 = new FileOutputStream(f);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) o2.write(buf, 0, n);
                in.close();
                o2.close();
                tmp.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Tandai slot hangat pada `now` (dipanggil `obtain()`): entri lama
     * slot yang sama diganti (tetap satu entri per slot), lalu ditulis.
     */
    public static void tandai(File dir, int slot, long now) {
        if (dir == null || slot <= 0) return;
        List<Entri> daftar = baca(dir);
        for (int i = daftar.size() - 1; i >= 0; i--) {
            if (daftar.get(i).slot == slot) daftar.remove(i);
        }
        daftar.add(new Entri(slot, now));
        tulis(dir, daftar);
    }

    /** Hapus entri hangat satu slot (dipanggil `cool()`); no-op bila tidak ada. */
    public static void hapus(File dir, int slot) {
        if (dir == null || slot <= 0) return;
        List<Entri> daftar = baca(dir);
        boolean berubah = false;
        for (int i = daftar.size() - 1; i >= 0; i--) {
            if (daftar.get(i).slot == slot) {
                daftar.remove(i);
                berubah = true;
            }
        }
        if (berubah) tulis(dir, daftar);
    }

    // ---------- durasi ----------

    /**
     * Durasi warm yang nyata dari `warmedAt` sampai `now`: "45 dtk",
     * "3 mnt", "1 jam 5 mnt", "2 jam" (EN: "45 s", "3 min", "1 h 5 min",
     * "2 h"). Jam yang tidak pernah hangat / jam masa depan -> "0 dtk".
     * Dipakai seksi Sesi — angka di UI selalu berasal dari sini, bukan
     * karangan.
     */
    public static String formatDurasi(long warmedAt, long now, boolean inggris) {
        long detik = (now - warmedAt) / 1000L;
        if (detik < 0) detik = 0;
        if (detik < 60) return detik + (inggris ? " s" : " dtk");
        long menit = detik / 60;
        if (menit < 60) return menit + (inggris ? " min" : " mnt");
        long jam = menit / 60;
        long sisaMenit = menit % 60;
        if (sisaMenit == 0) return jam + (inggris ? " h" : " jam");
        return jam + (inggris ? " h " : " jam ") + sisaMenit
                + (inggris ? " min" : " mnt");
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
