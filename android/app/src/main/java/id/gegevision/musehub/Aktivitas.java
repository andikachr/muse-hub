package id.gegevision.musehub;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aktivitas 7 hari (Task 16 ATM Musenatix) — riwayat SESI DIBUKA per
 * hari, murni tanpa import Android (self-test JVM di AktivitasTest).
 *
 * Arti grafik Android SENGAJA BERBEDA dari desktop (Task 15):
 * grafik ini menghitung SESI DIBUKA per hari — titik hitungnya
 * `MainActivity.bukaAkun()` — BUKAN balasan. Balasan sudah dihitung
 * Task 12, jangan ganda; jangan samakan dengan grafik desktop
 * (balasan per hari, `lib/activity-history.js`).
 *
 * Berkas: `activity.json` di filesDir, bentuk `{YYYY-MM-DD: n}`.
 * Tulis atomik (`.tmp` lalu rename, pola LogUnduhan/Hangat) supaya
 * pembaca lintas proses tidak pernah melihat JSON setengah tertulis.
 * Riwayat dipotong ke 30 hari terakhir saat mencatat — grafik hanya
 * butuh 7 hari, 30 hari memberi ruang tanpa berkas membengkak.
 *
 * Tanggal selalu 'YYYY-MM-DD' lokal pemanggil (paritas desktop yang
 * memakai tanggal lokal). Label hari singkat berbahasa Indonesia
 * (Sen/Sel/Rab/Kam/Jum/Sab/Min); paritas EN adalah tindak lanjut
 * (`Bahasa.java` di luar daftar file Step 5 brief ini).
 */
public final class Aktivitas {

    /** Jumlah batang yang digambar grafik. */
    public static final int JUMLAH_BATANG = 7;

    /** Riwayat yang disimpan: 30 hari terakhir (termasuk hari ini). */
    public static final int MAKS_HARI = 30;

    /** Nama berkas riwayat di filesDir. */
    public static final String BERKAS = "activity.json";

    /** Label hari singkat Indonesia, Senin dulu (DayOfWeek 1..7). */
    private static final String[] LABEL_HARI = {
            "Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min",
    };

    private Aktivitas() {
    }

    /** Satu batang grafik: tanggal, label hari singkat, nilai. */
    public static final class Batang {
        public final String tanggal;
        public final String label;
        public final int nilai;

        public Batang(String tanggal, String label, int nilai) {
            this.tanggal = tanggal;
            this.label = label;
            this.nilai = nilai;
        }
    }

    /** Hari ini sebagai 'YYYY-MM-DD' (tanggal lokal perangkat). */
    public static String hariIni() {
        return LocalDate.now().toString();
    }

    /** 'YYYY-MM-DD' -> LocalDate, atau null bila tidak valid. */
    static LocalDate parseHari(String tanggal) {
        if (tanggal == null) return null;
        try {
            return LocalDate.parse(tanggal);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Label hari singkat Indonesia untuk tanggal itu; "" bila tak valid. */
    public static String labelHari(String tanggal) {
        LocalDate d = parseHari(tanggal);
        if (d == null) return "";
        DayOfWeek dow = d.getDayOfWeek();
        return LABEL_HARI[dow.getValue() - 1];
    }

    /**
     * Salinan baru peta dengan hitungan hari itu +1. Peta asal tidak
     * diubah; peta null = peta kosong; tanggal tak valid = salinan
     * tanpa perubahan.
     */
    public static Map<String, Integer> tambahHari(
            Map<String, Integer> peta, String tanggal) {
        Map<String, Integer> next = new LinkedHashMap<>();
        if (peta != null) next.putAll(peta);
        if (parseHari(tanggal) == null) return next;
        Integer lama = next.get(tanggal);
        next.put(tanggal, (lama == null ? 0 : lama) + 1);
        return next;
    }

    /**
     * Salinan baru peta yang hanya menyimpan 30 hari terakhir (tidak
     * lebih tua dari hari ini minus 29 hari). Entri bertanggal sesudah
     * hari ini dipertahankan (jam perangkat bisa mundur). Peta asal
     * tidak diubah; hari ini tak valid = salinan tanpa perubahan.
     */
    public static Map<String, Integer> potong(
            Map<String, Integer> peta, String hariIni) {
        Map<String, Integer> next = new LinkedHashMap<>();
        if (peta != null) next.putAll(peta);
        LocalDate hari = parseHari(hariIni);
        if (hari == null) return next;
        LocalDate awal = hari.minusDays(MAKS_HARI - 1);
        Iterator<Map.Entry<String, Integer>> it = next.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Integer> e = it.next();
            LocalDate d = parseHari(e.getKey());
            // Hanya yang lebih tua dari 30 hari yang dibuang; entri
            // bertanggal sesudah hari ini (jam perangkat mundur)
            // dipertahankan — bukan riwayat basi.
            if (d == null || d.isBefore(awal)) it.remove();
        }
        return next;
    }

    /**
     * 7 batang berakhir hari ini, paling lama dulu. Hari tanpa sesi
     * dibuka bernilai 0 — bukan hilang dari grafik. Hari di luar
     * jendela tidak muncul. Hari ini tak valid -> daftar kosong;
     * peta null -> 7 batang semua 0.
     */
    public static List<Batang> tujuhBatang(
            Map<String, Integer> peta, String hariIni) {
        List<Batang> batang = new ArrayList<>();
        LocalDate hari = parseHari(hariIni);
        if (hari == null) return batang;
        for (int i = JUMLAH_BATANG - 1; i >= 0; i--) {
            LocalDate d = hari.minusDays(i);
            String tanggal = d.toString();
            int nilai = 0;
            if (peta != null) {
                Integer v = peta.get(tanggal);
                if (v != null && v >= 0) nilai = v;
            }
            batang.add(new Batang(tanggal, labelHari(tanggal), nilai));
        }
        return batang;
    }

    /** Berkas riwayat: `activity.json` di bawah filesDir. */
    public static File berkas(File filesDir) {
        return new File(filesDir, BERKAS);
    }

    /**
     * Baca seluruh riwayat (tanggal -> jumlah sesi dibuka). Berkas
     * belum ada / korup -> peta kosong, bukan null. Entri cacat
     * (kunci bukan tanggal / nilai bukan bilangan >= 0) dilewati.
     */
    public static Map<String, Integer> baca(File filesDir) {
        Map<String, Integer> hasil = new LinkedHashMap<>();
        if (filesDir == null) return hasil;
        File f = berkas(filesDir);
        if (!f.isFile()) return hasil;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(
                    new FileInputStream(f), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String baris;
            while ((baris = r.readLine()) != null) sb.append(baris);
            JSONObject o = new JSONObject(sb.toString());
            Iterator<String> kunci = o.keys();
            while (kunci.hasNext()) {
                String k = kunci.next();
                if (parseHari(k) == null) continue;
                int v;
                try {
                    v = o.getInt(k);
                } catch (Throwable ignored) {
                    continue;
                }
                if (v < 0) continue;
                hasil.put(k, v);
            }
        } catch (Throwable ignored) {
            // Berkas korup: kembalikan yang sempat terbaca (biasanya kosong).
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return hasil;
    }

    /**
     * Catat satu sesi dibuka pada hari itu: baca, tambah, potong ke
     * 30 hari, tulis atomik. False bila filesDir null, tanggal tak
     * valid, atau tulis gagal — berkas tidak diubah dalam kasus itu.
     */
    public static boolean catatBuka(File filesDir, String hariIni) {
        if (filesDir == null || parseHari(hariIni) == null) return false;
        Map<String, Integer> peta = potong(tambahHari(baca(filesDir), hariIni),
                hariIni);
        return tulis(filesDir, peta);
    }

    /** Catat satu sesi dibuka hari ini (tanggal lokal perangkat). */
    public static boolean catatBuka(File filesDir) {
        return catatBuka(filesDir, hariIni());
    }

    /** Tulis seluruh peta ke berkas secara atomik (tmp + ganti nama). */
    private static boolean tulis(File filesDir, Map<String, Integer> peta) {
        File f = berkas(filesDir);
        File tmp = new File(filesDir, BERKAS + ".tmp");
        FileOutputStream out = null;
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, Integer> e : peta.entrySet()) {
                o.put(e.getKey(), e.getValue());
            }
            out = new FileOutputStream(tmp);
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
            out = null;
            // renameTo sendiri mengganti tujuan secara atomik (satu
            // filesystem, tmp di dir yang sama) — jangan delete() dulu:
            // crash di antara delete dan rename akan menghilangkan
            // seluruh riwayat. (Pola LogUnduhan, fix review Task 14.)
            if (!tmp.renameTo(f)) return false;
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
            tmp.delete();
        }
    }
}
