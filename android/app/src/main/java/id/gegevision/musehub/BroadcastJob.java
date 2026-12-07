package id.gegevision.musehub;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * BroadcastJob — berkas job Broadcast (Task 4 ATM Musenatix).
 *
 * Murni JSON (org.json), tanpa import Android — self-test JVM di
 * BroadcastJobTest. Satu job = satu pengiriman Broadcast ke beberapa
 * slot, disimpan sebagai `broadcast/job-<id>.json`:
 * `{id, ts, text, targets:[slot], results:{slot:{status, reason, via}},
 *  cancelled}`.
 *
 * Status per slot: `menunggu` -> `mengirim` -> `ok` | `gagal`
 * (reason: login | no-composer | busy | not-sent); `dibatalkan` bila
 * job dibatalkan sebelum slot itu selesai. Tulis atomik: tulis ke
 * `.tmp` lalu rename — pembaca tidak pernah melihat berkas setengah
 * tertulis, dan aplikasi mati di tengah tidak menghilangkan jejak
 * (buka ulang BroadcastActivity menawarkan Lanjutkan).
 *
 * Job ini TIDAK menyentuh room chat: Broadcast membuka chat baru di
 * tiap akun, bukan thread room (lihat BroadcastActivity).
 */
public final class BroadcastJob {

    /** Batas panjang teks Broadcast — sama dengan desktop (lib/broadcast.js). */
    public static final int MAX_TEXT = 2000;

    public static final String STATUS_MENUNGGU = "menunggu";
    public static final String STATUS_MENGIRIM = "mengirim";
    public static final String STATUS_OK = "ok";
    public static final String STATUS_GAGAL = "gagal";
    public static final String STATUS_DIBATALKAN = "dibatalkan";

    /** Satu hasil per slot. */
    public static final class Hasil {
        public String status = STATUS_MENUNGGU;
        /** Alasan gagal: login | no-composer | busy | not-sent (null bila ok). */
        public String reason = null;
        /** Jalur kirim bila ok: button | enter (null bila gagal). */
        public String via = null;
    }

    /** Ringkasan hitung job. */
    public static final class Ringkasan {
        public int total = 0;
        public int ok = 0;
        public int gagal = 0;
        /** Selesai = semua target sudah terminal (ok/gagal/dibatalkan). */
        public int selesai = 0;
    }

    public String id = "";
    public long ts = 0;
    public String text = "";
    public List<Integer> targets = new ArrayList<>();
    /** Urutan disisipkan = urutan target (LinkedHashMap). */
    public Map<Integer, Hasil> results = new LinkedHashMap<>();
    public boolean cancelled = false;

    private BroadcastJob() {
    }

    /** Job baru: tiap target berstatus menunggu. Teks dipotong ke MAX_TEXT. */
    public static BroadcastJob baru(String id, String teks, List<Integer> target) {
        BroadcastJob j = new BroadcastJob();
        j.id = id == null ? "" : id;
        j.ts = System.currentTimeMillis();
        String t = teks == null ? "" : teks;
        j.text = t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
        if (target != null) {
            for (Integer s : target) {
                if (s == null || s <= 0) continue;
                if (j.targets.contains(s)) continue;
                j.targets.add(s);
                Hasil h = new Hasil();
                h.status = STATUS_MENUNGGU;
                j.results.put(s, h);
            }
        }
        return j;
    }

    public static String idBaru() {
        return "job-" + System.currentTimeMillis() + "-"
                + (int) (Math.random() * 9000 + 1000);
    }

    // ---------- status per slot ----------

    public String statusSlot(int slot) {
        Hasil h = results.get(slot);
        return h == null ? "" : h.status;
    }

    public String alasanSlot(int slot) {
        Hasil h = results.get(slot);
        return h == null || h.reason == null ? "" : h.reason;
    }

    public String viaSlot(int slot) {
        Hasil h = results.get(slot);
        return h == null || h.via == null ? "" : h.via;
    }

    /** Terminal = tidak akan berubah lagi tanpa batal (ok/gagal/dibatalkan). */
    public static boolean terminal(String status) {
        return STATUS_OK.equals(status) || STATUS_GAGAL.equals(status)
                || STATUS_DIBATALKAN.equals(status);
    }

    /** Tandai slot sedang dikirim (hanya dari menunggu). */
    public void tandaiMengirim(int slot) {
        Hasil h = results.get(slot);
        if (h != null && STATUS_MENUNGGU.equals(h.status)) {
            h.status = STATUS_MENGIRIM;
        }
    }

    /**
     * Tulis hasil kirim satu slot. Hasil untuk slot di luar target
     * ditolak tanpa perubahan. Hasil yang sudah terminal tidak
     * ditimpa (penulis lambat sesudah batal tidak menghidupkan lagi
     * slot yang sudah dibatalkan).
     */
    public void tulisHasil(int slot, boolean ok, String via, String reason) {
        Hasil h = results.get(slot);
        if (h == null) return;
        if (terminal(h.status)) return;
        if (ok) {
            h.status = STATUS_OK;
            h.via = via == null ? "" : via;
            h.reason = null;
        } else {
            h.status = STATUS_GAGAL;
            h.reason = reason == null ? "not-sent" : reason;
            h.via = null;
        }
    }

    /**
     * Batalkan job: semua slot yang masih menunggu/mengirim ditandai
     * `dibatalkan`; yang sudah ok/gagal tidak berubah.
     */
    public void batal() {
        cancelled = true;
        for (Hasil h : results.values()) {
            if (!terminal(h.status)) h.status = STATUS_DIBATALKAN;
        }
    }

    /** Selesai = semua target sudah terminal. */
    public boolean selesai() {
        if (targets.isEmpty()) return true;
        for (Integer s : targets) {
            if (!terminal(statusSlot(s))) return false;
        }
        return true;
    }

    public Ringkasan ringkasan() {
        Ringkasan r = new Ringkasan();
        r.total = targets.size();
        for (Integer s : targets) {
            String st = statusSlot(s);
            if (STATUS_OK.equals(st)) r.ok++;
            else if (STATUS_GAGAL.equals(st) || STATUS_DIBATALKAN.equals(st)) r.gagal++;
            if (terminal(st)) r.selesai++;
        }
        return r;
    }

    // ---------- JSON ----------

    public JSONObject keJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("ts", ts);
            o.put("text", text);
            JSONArray t = new JSONArray();
            for (Integer s : targets) t.put(s);
            o.put("targets", t);
            JSONObject res = new JSONObject();
            for (Map.Entry<Integer, Hasil> e : results.entrySet()) {
                JSONObject h = new JSONObject();
                h.put("status", e.getValue().status);
                if (e.getValue().reason != null) h.put("reason", e.getValue().reason);
                if (e.getValue().via != null) h.put("via", e.getValue().via);
                res.put(String.valueOf(e.getKey()), h);
            }
            o.put("results", res);
            o.put("cancelled", cancelled);
        } catch (Throwable ignored) {
        }
        return o;
    }

    public static BroadcastJob dariJson(JSONObject o) {
        if (o == null) return null;
        BroadcastJob j = new BroadcastJob();
        j.id = o.optString("id", "");
        j.ts = o.optLong("ts", 0);
        j.text = o.optString("text", "");
        JSONArray t = o.optJSONArray("targets");
        if (t != null) {
            for (int i = 0; i < t.length(); i++) {
                int s = t.optInt(i, 0);
                if (s <= 0 || j.targets.contains(s)) continue;
                j.targets.add(s);
                Hasil h = new Hasil();
                h.status = STATUS_MENUNGGU;
                j.results.put(s, h);
            }
        }
        JSONObject res = o.optJSONObject("results");
        if (res != null) {
            for (Integer s : j.targets) {
                JSONObject h = res.optJSONObject(String.valueOf(s));
                if (h == null) continue;
                Hasil r = j.results.get(s);
                r.status = h.optString("status", STATUS_MENUNGGU);
                r.reason = h.isNull("reason") ? null : h.optString("reason", null);
                r.via = h.isNull("via") ? null : h.optString("via", null);
            }
        }
        j.cancelled = o.optBoolean("cancelled", false);
        return j;
    }

    // ---------- berkas (tulis atomik .tmp -> rename) ----------

    public static File folder(File dir) {
        return new File(dir, "broadcast");
    }

    public static File berkas(File dir, String jobId) {
        return new File(folder(dir), jobId + ".json");
    }

    /** Simpan (tulis ke .tmp lalu rename). */
    public void simpan(File dir) {
        try {
            File f = berkas(dir, id);
            File d = f.getParentFile();
            if (d != null && !d.isDirectory()) d.mkdirs();
            File tmp = new File(f.getPath() + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(keJson().toString().getBytes(StandardCharsets.UTF_8));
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

    /** Baca satu job, atau null bila berkas tidak ada / rusak. */
    public static BroadcastJob baca(File dir, String jobId) {
        try {
            File f = berkas(dir, jobId);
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
            return dariJson(new JSONObject(
                    new String(data, 0, terbaca, StandardCharsets.UTF_8)));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Semua job yang belum selesai, terbaru dulu (untuk Lanjutkan). */
    public static List<BroadcastJob> belumSelesai(File dir) {
        List<BroadcastJob> hasil = new ArrayList<>();
        try {
            File d = folder(dir);
            File[] daftar = d.listFiles();
            if (daftar == null) return hasil;
            for (File f : daftar) {
                if (!f.isFile() || !f.getName().endsWith(".json")) continue;
                String jobId = f.getName().substring(0, f.getName().length() - 5);
                BroadcastJob j = baca(dir, jobId);
                if (j != null && !j.selesai()) hasil.add(j);
            }
            hasil.sort((a, b) -> Long.compare(b.ts, a.ts));
        } catch (Throwable ignored) {
        }
        return hasil;
    }
}
