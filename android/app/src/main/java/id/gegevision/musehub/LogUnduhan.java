package id.gegevision.musehub;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Log unduhan (Task 14 ATM Musenatix) — murni JSONL + cap, tanpa Android.
 *
 * Berkas: `unduhan/log.jsonl` di bawah filesDir aplikasi (dibagi semua
 * proses: proses akun menulis lewat AccountRuntime, proses utama membaca
 * lewat LogUnduhanActivity). Satu baris = satu entri JSON:
 * `{id, slot, nama, url, state, sebab, ts}`.
 *
 * - `id`: id DownloadManager (long, positif). Entri yang gagal dimulai
 *   (enqueue melempar sebelum ada id) memakai id sintetis negatif
 *   `-System.currentTimeMillis()` dari AccountRuntime — tidak pernah
 *   bertabrakan dengan id DownloadManager, dan tidak pernah diperbarui
 *   (sudah terminal `gagal`).
 * - `state`: `mengunduh` (awal, saat DownloadListener terpanggil) lalu
 *   diperbarui ke `selesai` / `gagal` lewat `perbarui()` sesudah
 *   `DownloadManager.Query`. Hanya entri `mengunduh` yang bisa
 *   diperbarui — entri terminal tidak pernah ditimpa.
 * - `sebab`: null bila tidak ada (mengunduh / selesai). Bila
 *   `perbarui` ke `gagal` tanpa sebab, disimpan `tidak diketahui` —
 *   bukan karangan. `sebabDariKode` memetakan kode ERROR_* platform
 *   ke namanya sendiri; kode tak dikenal -> `tidak diketahui`.
 * - Cap 200 entri: yang terlama dibuang saat tambah melewati cap.
 *
 * Tulis atomik (berkas .tmp + ganti nama) supaya pembaca lintas proses
 * tidak pernah melihat JSONL setengah tertulis. Baris korup / entri
 * cacat dilewati diam-diam saat baca — satu baris rusak tidak membunuh
 * seluruh log.
 *
 * Blob: TIDAK ada jembatan blob di sini. `WebViewClient.
 * shouldInterceptRequest` tidak bisa membaca isi blob, dan jembatan
 * `HubBridge.onBlobChunk` butuh hook `fetch` global yang terlalu
 * invasif (diputuskan di plan + ledger: tidak diimplementasi,
 * DownloadManager saja). Bila DownloadListener menerima URL `blob:`,
 * AccountRuntime mencatatnya `gagal` dengan sebab jujur — isi blob
 * tidak diunduh.
 */
public final class LogUnduhan {

    /** Jumlah entri maksimum yang disimpan; yang terlama dibuang. */
    public static final int MAKS_ENTRI = 200;

    /** State entri: awal, lalu terminal sesudah query DownloadManager. */
    public static final String STATE_MENGUNDUH = "mengunduh";
    public static final String STATE_SELESAI = "selesai";
    public static final String STATE_GAGAL = "gagal";

    /** Sebab yang ditulis bila query tidak memberi sebab apa pun. */
    public static final String SEBAB_TIDAK_DIKETAHUI = "tidak diketahui";

    /** Sebab untuk URL blob: — DownloadManager hanya menerima http/https. */
    public static final String SEBAB_BLOB_TIDAK_DIDUKUNG =
            "skema blob: tidak didukung DownloadManager";

    private LogUnduhan() {
    }

    /** Satu entri log unduhan. Imutabel; perbarui membuat entri baru. */
    public static final class Entri {
        public final long id;
        public final int slot;
        public final String nama;
        public final String url;
        public final String state;
        /** Null bila tidak ada sebab (mengunduh / selesai). */
        public final String sebab;
        public final long ts;

        public Entri(long id, int slot, String nama, String url,
                     String state, String sebab, long ts) {
            this.id = id;
            this.slot = slot;
            this.nama = nama;
            this.url = url;
            this.state = state;
            this.sebab = sebab;
            this.ts = ts;
        }

        public JSONObject keJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("slot", slot);
                o.put("nama", nama);
                o.put("url", url);
                o.put("state", state);
                if (sebab != null) o.put("sebab", sebab);
                o.put("ts", ts);
            } catch (Throwable ignored) {
            }
            return o;
        }

        /** Null bila JSON cacat (bidang wajib hilang / state tak dikenal /
         *  slot di luar 1..12 / ts tidak positif). */
        public static Entri dariJson(JSONObject o) {
            if (o == null) return null;
            try {
                long id = o.getLong("id");
                int slot = o.getInt("slot");
                String nama = o.optString("nama", null);
                String url = o.optString("url", null);
                String state = o.optString("state", null);
                String sebab = o.has("sebab") && !o.isNull("sebab")
                        ? o.optString("sebab", null) : null;
                long ts = o.getLong("ts");
                if (!slotSah(slot) || nama == null || nama.isEmpty()
                        || url == null || url.isEmpty()
                        || !stateSah(state) || ts <= 0) {
                    return null;
                }
                return new Entri(id, slot, nama, url, state, sebab, ts);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    /** Slot akun yang sah: 1..12 (sama seperti Diagnostik). */
    public static boolean slotSah(int slot) {
        return slot >= 1 && slot <= 12;
    }

    /** State yang sah di log. */
    public static boolean stateSah(String state) {
        return STATE_MENGUNDUH.equals(state)
                || STATE_SELESAI.equals(state)
                || STATE_GAGAL.equals(state);
    }

    /** Berkas log: `unduhan/log.jsonl` di bawah filesDir. */
    public static File berkas(File filesDir) {
        return new File(new File(filesDir, "unduhan"), "log.jsonl");
    }

    /**
     * Baca seluruh entri (terlama dulu). Berkas belum ada -> daftar
     * kosong, bukan null. Baris korup / entri cacat dilewati.
     */
    public static List<Entri> baca(File filesDir) {
        List<Entri> hasil = new ArrayList<>();
        if (filesDir == null) return hasil;
        File f = berkas(filesDir);
        if (!f.isFile()) return hasil;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(
                    new FileInputStream(f), StandardCharsets.UTF_8));
            String baris;
            while ((baris = r.readLine()) != null) {
                baris = baris.trim();
                if (baris.isEmpty()) continue;
                try {
                    Entri e = Entri.dariJson(new JSONObject(baris));
                    if (e != null) hasil.add(e);
                } catch (Throwable ignored) {
                    // Satu baris rusak dilewati; baris sesudahnya tetap dibaca.
                }
            }
        } catch (Throwable ignored) {
            // Berkas rusak di tengah jalan: kembalikan yang sempat terbaca.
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
     * Tambah satu entri; bila jumlah melewati cap, yang terlama dibuang.
     * False bila entri tidak valid (slot/state/nama/url/ts) atau tulis
     * gagal — berkas tidak diubah dalam kasus itu.
     */
    public static boolean tambah(File filesDir, Entri e) {
        if (filesDir == null || e == null || !slotSah(e.slot)
                || e.nama == null || e.nama.isEmpty()
                || e.url == null || e.url.isEmpty()
                || !stateSah(e.state) || e.ts <= 0) {
            return false;
        }
        List<Entri> semua = baca(filesDir);
        semua.add(e);
        while (semua.size() > MAKS_ENTRI) semua.remove(0);
        return tulisSemua(filesDir, semua);
    }

    /**
     * Perbarui state satu entri `mengunduh` menjadi `selesai` / `gagal`
     * (diidentifikasi id DownloadManager). Bila tujuan `gagal` dan sebab
     * null/kosong, sebab disimpan `tidak diketahui`. Entri terminal
     * tidak pernah ditimpa; id tak dikenal / state tujuan tak dikenal
     * -> false.
     */
    public static boolean perbarui(File filesDir, long id,
                                   String state, String sebab) {
        if (filesDir == null || !stateSah(state)
                || STATE_MENGUNDUH.equals(state)) {
            return false;
        }
        List<Entri> semua = baca(filesDir);
        boolean kena = false;
        for (int i = 0; i < semua.size(); i++) {
            Entri lama = semua.get(i);
            if (lama.id == id && STATE_MENGUNDUH.equals(lama.state)) {
                String sebabBaru = sebab;
                if (STATE_GAGAL.equals(state)
                        && (sebabBaru == null || sebabBaru.isEmpty())) {
                    sebabBaru = SEBAB_TIDAK_DIKETAHUI;
                }
                if (STATE_SELESAI.equals(state)) sebabBaru = null;
                semua.set(i, new Entri(lama.id, lama.slot, lama.nama,
                        lama.url, state, sebabBaru, lama.ts));
                kena = true;
                break;
            }
        }
        if (!kena) return false;
        return tulisSemua(filesDir, semua);
    }

    /**
     * Petakan kode alasan DownloadManager (`COLUMN_REASON` saat
     * `STATUS_FAILED`) ke nama konstanta ERROR_* platform itu sendiri.
     * Nilai literal dicantumkan supaya kelas ini tetap murni tanpa
     * impor Android: 1000 ERROR_UNKNOWN, 1001 ERROR_FILE_ERROR, 1002
     * ERROR_UNHANDLED_HTTP_CODE, 1004 ERROR_HTTP_DATA_ERROR, 1005
     * ERROR_TOO_MANY_REDIRECTS, 1006 ERROR_INSUFFICIENT_SPACE, 1007
     * ERROR_DEVICE_NOT_FOUND, 1008 ERROR_CANNOT_RESUME, 1009
     * ERROR_FILE_ALREADY_EXISTS. Kode tak dikenal (termasuk -1 bila kolom tak ada)
     * -> `tidak diketahui`, bukan karangan.
     */
    public static String sebabDariKode(int kode) {
        switch (kode) {
            case 1000: return "ERROR_UNKNOWN";
            case 1001: return "ERROR_FILE_ERROR";
            case 1002: return "ERROR_UNHANDLED_HTTP_CODE";
            case 1004: return "ERROR_HTTP_DATA_ERROR";
            case 1005: return "ERROR_TOO_MANY_REDIRECTS";
            case 1006: return "ERROR_INSUFFICIENT_SPACE";
            case 1007: return "ERROR_DEVICE_NOT_FOUND";
            case 1008: return "ERROR_CANNOT_RESUME";
            case 1009: return "ERROR_FILE_ALREADY_EXISTS";
            default: return SEBAB_TIDAK_DIKETAHUI;
        }
    }

    /** Tulis seluruh daftar ke berkas secara atomik (tmp + ganti nama). */
    private static boolean tulisSemua(File filesDir, List<Entri> semua) {
        File f = berkas(filesDir);
        File dir = f.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return false;
        File tmp = new File(dir, "log.jsonl.tmp");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            for (Entri e : semua) {
                out.write(e.keJson().toString().getBytes(StandardCharsets.UTF_8));
                out.write('\n');
            }
            out.close();
            out = null;
            // renameTo sendiri mengganti tujuan secara atomik (satu
            // filesystem, tmp di dir yang sama) — jangan delete() dulu:
            // crash di antara delete dan rename akan menghilangkan
            // seluruh log. (Fix M-2 review Task 14.)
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
