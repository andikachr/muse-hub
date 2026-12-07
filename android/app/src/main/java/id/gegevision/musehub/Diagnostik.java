package id.gegevision.musehub;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Diagnostik probe kuota per slot (Task 10 ATM Musenatix).
 *
 * Tangkapan probe yang dikirim skrip pengamat (Kuota.SKRIP_PENGAMAT)
 * lewat `HubBridge.onKuota` — teks mentah respons RSC (sumber 'aksi')
 * atau teks panel Usage dari DOM (sumber 'dom') — ditulis ke berkas
 * `diagnostik/slot<N>.json`:
 * `{slot, ts, sumber: 'aksi'|'dom', teks}`.
 *
 * Kelas murni (hanya org.json + java.io, tanpa import Android) supaya
 * logikanya bisa diuji JVM lewat DiagnostikTest: cap teks 24000
 * karakter, tulis atomik (tmp + rename — berkas lama utuh bila tulis
 * gagal), baca memvalidasi (slot cocok, sumber sah, ts > 0).
 *
 * Berkas ditulis proses akun (:akun_slotN) lewat AccountRuntime dan
 * dibaca proses utama lewat DiagnosticsActivity — keduanya memakai
 * filesDir aplikasi yang sama (pola StatusAkun).
 */
public final class Diagnostik {

    /** Cap panjang teks tangkapan (aturan Task 9 / brief Task 10). */
    public static final int CAP_TEKST = 24000;

    /** Subfolder di filesDir tempat berkas tangkapan tinggal. */
    public static final String DIR = "diagnostik";

    /** Satu tangkapan probe yang sudah tervalidasi. */
    public static final class Tangkapan {
        public int slot;
        public long ts;
        public String sumber; // 'aksi' | 'dom'
        public String teks;
    }

    private Diagnostik() {
    }

    public static String namaBerkas(int slot) {
        return "slot" + slot + ".json";
    }

    public static boolean slotSah(int slot) {
        return slot >= 1 && slot <= 12;
    }

    public static boolean sumberSah(String sumber) {
        return "aksi".equals(sumber) || "dom".equals(sumber);
    }

    /** Potong teks ke cap; null menjadi string kosong. */
    public static String potong(String teks) {
        if (teks == null) return "";
        return teks.length() <= CAP_TEKST ? teks : teks.substring(0, CAP_TEKST);
    }

    /**
     * Tulis tangkapan secara atomik. Menolak (false, berkas lama utuh)
     * bila slot/sumber tidak sah atau teks null. Teks dipotong ke cap
     * sebelum ditulis.
     */
    public static boolean tulis(File filesDir, int slot, String sumber,
                                String teks, long ts) {
        if (filesDir == null || !slotSah(slot) || !sumberSah(sumber)
                || teks == null) {
            return false;
        }
        try {
            File dir = new File(filesDir, DIR);
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            JSONObject o = new JSONObject();
            o.put("slot", slot);
            o.put("ts", ts);
            o.put("sumber", sumber);
            o.put("teks", potong(teks));
            File tmp = new File(dir, namaBerkas(slot) + ".tmp");
            File tujuan = new File(dir, namaBerkas(slot));
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
            if (tujuan.isFile() && !tujuan.delete()) {
                tmp.delete();
                return false;
            }
            if (!tmp.renameTo(tujuan)) {
                tmp.delete();
                return false;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Baca tangkapan slot. Null bila berkas tidak ada, korup, atau
     * isinya tidak valid (slot tidak cocok, sumber tidak sah, ts <= 0)
     * — pemanggil menampilkan teks jujur "belum ada tangkapan", bukan
     * menebak.
     */
    public static Tangkapan baca(File filesDir, int slot) {
        if (filesDir == null || !slotSah(slot)) return null;
        try {
            File f = new File(new File(filesDir, DIR), namaBerkas(slot));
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
            JSONObject o = new JSONObject(
                    new String(data, 0, terbaca, StandardCharsets.UTF_8));
            Tangkapan t = new Tangkapan();
            t.slot = o.optInt("slot", 0);
            t.ts = o.optLong("ts", 0);
            t.sumber = o.optString("sumber", "");
            t.teks = o.optString("teks", "");
            if (t.slot != slot || !sumberSah(t.sumber) || t.ts <= 0) return null;
            return t;
        } catch (Throwable t) {
            return null;
        }
    }
}
