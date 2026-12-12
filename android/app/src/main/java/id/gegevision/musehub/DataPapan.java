package id.gegevision.musehub;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Lapisan data Papan Kerja (v1.6.0) — portir kontrak
 * docs/FORMAT-PAPAN.md ke Android. Aplikasi membaca SATU berkas
 * `hub-data.json` (payload v2, bentuk persis desktop) dari
 * penyimpanan lokal aplikasi (filesDir). Berkas itu sampai ke
 * perangkat lewat IMPOR manual dari Pengaturan → Sumber Data Papan:
 * VM kantor tidak bisa dijangkau perangkat dan snapshot ini berisi
 * judul yang belum tayang + antrean Pinkle, jadi TIDAK ada jalur
 * unduh publik dan TIDAK ada sinkron otomatis yang dikarang.
 *
 * Keputusan yang diklik pengguna ditambahkan (append) ke
 * `hub-decisions-out.jsonl` di filesDir — format baris PERSIS
 * desktop (lib/hub-data.js buildDecisionRow): {decision_id,
 * board_id, item_id, decision, at} + video_id khusus papan Stok
 * Konten. Dari sana berkasnya bisa diekspor balik (share sheet)
 * untuk diteruskan ke PC/VM. Aturan penolakan desktop ditegakkan
 * di sini juga: item terkunci menolak SEMUA keputusan, dan aksi
 * harus termasuk yang dikonfigurasi papannya.
 *
 * Payload warisan v1 (tanpa `boards`) disusun menjadi papan Stok
 * Konten mengikuti boardsFromLegacy desktop, supaya panel tetap
 * tampil seperti yang dirender v1.6.4 desktop.
 */
public final class DataPapan {

    public static final String NAMA_DATA = "hub-data.json";
    public static final String NAMA_KEPUTUSAN = "hub-decisions-out.jsonl";

    // ---------- model ----------

    public static final class ChipRingkasan {
        public String kunci = "";
        public String labelId = "", labelEn = "";
        public long nilai;
        public String tone = "";
        public String label() { return Bahasa.inggris() && !labelEn.isEmpty() ? labelEn : labelId; }
    }

    public static final class Aksi {
        public String id = "";
        public String labelId = "", labelEn = "";
        public String label() { return Bahasa.inggris() && !labelEn.isEmpty() ? labelEn : labelId; }
    }

    public static final class Tag {
        public String teks = "", teksEn = "", tone = "";
        public String label() { return Bahasa.inggris() && !teksEn.isEmpty() ? teksEn : teks; }
    }

    public static final class Chip {
        public String labelId = "", labelEn = "", tone = "";
        public String label() { return Bahasa.inggris() && !labelEn.isEmpty() ? labelEn : labelId; }
    }

    public static final class Item {
        public String id = "";
        public String judul = "", judulEn = "";
        public String detailId = "", detailEn = "";
        public final List<Tag> tags = new ArrayList<>();
        public final List<Chip> chips = new ArrayList<>();
        public String statusKey = "";
        public boolean menunggu;
        public boolean terkunci;
        public String kunciId = "", kunciEn = "";
        public Long videoId;
        public String direncanakan = "";
        public String judul() { return Bahasa.inggris() && !judulEn.isEmpty() ? judulEn : judul; }
        public String detail() { return Bahasa.inggris() && !detailEn.isEmpty() ? detailEn : detailId; }
        public String catatanKunci() { return Bahasa.inggris() && !kunciEn.isEmpty() ? kunciEn : kunciId; }
    }

    public static final class Kelompok {
        public String id = "";
        public String judulId = "", judulEn = "";
        public String subId = "", subEn = "";
        public String layout = "rows";
        public final List<Item> items = new ArrayList<>();
        public String judul() { return Bahasa.inggris() && !judulEn.isEmpty() ? judulEn : judulId; }
        public String sub() { return Bahasa.inggris() && !subEn.isEmpty() ? subEn : subId; }
    }

    public static final class Papan {
        public String id = "";
        public String namaId = "", namaEn = "";
        public String ikon = "grid";
        public String subId = "", subEn = "";
        public final List<ChipRingkasan> ringkasan = new ArrayList<>();
        public final List<Aksi> keputusan = new ArrayList<>();
        public String menungguJudulId = "", menungguJudulEn = "";
        public String menungguKosongId = "", menungguKosongEn = "";
        public String kelompokJudulId = "", kelompokJudulEn = "";
        public String kelompokSubId = "", kelompokSubEn = "";
        public String kakiId = "", kakiEn = "";
        public final List<Item> menunggu = new ArrayList<>();
        public final List<Kelompok> kelompok = new ArrayList<>();
        public String nama() { return Bahasa.inggris() && !namaEn.isEmpty() ? namaEn : namaId; }
        public String sub() { return Bahasa.inggris() && !subEn.isEmpty() ? subEn : subId; }
        public String menungguJudul() { return Bahasa.inggris() && !menungguJudulEn.isEmpty() ? menungguJudulEn : menungguJudulId; }
        public String menungguKosong() { return Bahasa.inggris() && !menungguKosongEn.isEmpty() ? menungguKosongEn : menungguKosongId; }
        public String kelompokJudul() { return Bahasa.inggris() && !kelompokJudulEn.isEmpty() ? kelompokJudulEn : kelompokJudulId; }
        public String kelompokSub() { return Bahasa.inggris() && !kelompokSubEn.isEmpty() ? kelompokSubEn : kelompokSubId; }
        public String kaki() { return Bahasa.inggris() && !kakiEn.isEmpty() ? kakiEn : kakiId; }
    }

    public static final class GrupSkill {
        public String id = "";
        public String namaId = "", namaEn = "";
        public String deskId = "", deskEn = "";
        public int jumlah;
        public final List<String> nama = new ArrayList<>();
        public String nama() { return Bahasa.inggris() && !namaEn.isEmpty() ? namaEn : namaId; }
        public String desk() { return Bahasa.inggris() && !deskEn.isEmpty() ? deskEn : deskId; }
    }

    public static final class PanelSkill {
        public int total;
        public final List<GrupSkill> grup = new ArrayList<>();
    }

    public String dieksporPada = "";
    public final List<Papan> papan = new ArrayList<>();
    public PanelSkill skill;

    private DataPapan() {
    }

    // ---------- berkas ----------

    public static File berkasData(Context ctx) {
        return new File(ctx.getFilesDir(), NAMA_DATA);
    }

    public static File berkasKeputusan(Context ctx) {
        return new File(ctx.getFilesDir(), NAMA_KEPUTUSAN);
    }

    private static String bacaTeks(File f) throws Exception {
        byte[] data = new byte[(int) f.length()];
        FileInputStream in = new FileInputStream(f);
        int terbaca = 0;
        while (terbaca < data.length) {
            int n = in.read(data, terbaca, data.length - terbaca);
            if (n < 0) break;
            terbaca += n;
        }
        in.close();
        return new String(data, 0, terbaca, "UTF-8");
    }

    /** Muat + urai berkas data lokal; null bila belum ada / rusak. */
    public static DataPapan muat(Context ctx) {
        try {
            File f = berkasData(ctx);
            if (!f.isFile() || f.length() == 0) return null;
            return urai(new JSONObject(bacaTeks(f)));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Urai satu payload; null bila bentuknya bukan data papan. */
    public static DataPapan urai(JSONObject root) {
        if (root == null) return null;
        DataPapan d = new DataPapan();
        d.dieksporPada = root.optString("exported_at", "");
        JSONArray boards = root.optJSONArray("boards");
        // boards: [] eksplisit = pengirim sengaja mengosongkan papan
        // (paritas desktop v1.8.1) — jangan bangkitkan papan warisan.
        boolean papanEksplisit = boards != null;
        if (boards != null && boards.length() > 0) {
            for (int i = 0; i < boards.length(); i++) {
                JSONObject b = boards.optJSONObject(i);
                Papan p = uraiPapan(b);
                if (p != null) d.papan.add(p);
            }
        }
        if (!papanEksplisit && d.papan.isEmpty()) {
            Papan warisan = papanDariWarisan(root);
            if (warisan != null) d.papan.add(warisan);
        }
        JSONObject sk = root.optJSONObject("skills");
        if (sk != null) {
            PanelSkill panel = new PanelSkill();
            panel.total = sk.optInt("total", 0);
            JSONArray grup = sk.optJSONArray("groups");
            if (grup != null) {
                for (int i = 0; i < grup.length(); i++) {
                    JSONObject g = grup.optJSONObject(i);
                    if (g == null) continue;
                    GrupSkill gs = new GrupSkill();
                    gs.id = g.optString("id", "");
                    gs.namaId = g.optString("name_id", "");
                    gs.namaEn = g.optString("name_en", "");
                    gs.deskId = g.optString("desc_id", "");
                    gs.deskEn = g.optString("desc_en", "");
                    gs.jumlah = g.optInt("count", 0);
                    JSONArray nama = g.optJSONArray("names");
                    if (nama != null) {
                        for (int j = 0; j < nama.length(); j++) {
                            String n = nama.optString(j, "");
                            if (!n.isEmpty()) gs.nama.add(n);
                        }
                    }
                    panel.grup.add(gs);
                }
            }
            if (panel.total > 0 || !panel.grup.isEmpty()) d.skill = panel;
        }
        if (d.papan.isEmpty() && d.skill == null && !papanEksplisit) return null;
        return d;
    }

    private static Papan uraiPapan(JSONObject b) {
        if (b == null) return null;
        Papan p = new Papan();
        p.id = b.optString("id", "");
        if (p.id.isEmpty()) return null;
        p.namaId = b.optString("name_id", "");
        p.namaEn = b.optString("name_en", "");
        p.ikon = b.optString("icon", "grid");
        p.subId = b.optString("sub_id", "");
        p.subEn = b.optString("sub_en", "");
        JSONArray ringkasan = b.optJSONArray("summary");
        if (ringkasan != null) {
            for (int i = 0; i < ringkasan.length(); i++) {
                JSONObject c = ringkasan.optJSONObject(i);
                if (c == null) continue;
                ChipRingkasan cr = new ChipRingkasan();
                cr.kunci = c.optString("key", "");
                cr.labelId = c.optString("label_id", "");
                cr.labelEn = c.optString("label_en", "");
                cr.nilai = c.optLong("value", 0);
                cr.tone = c.optString("tone", "");
                p.ringkasan.add(cr);
            }
        }
        JSONArray keputusan = b.optJSONArray("decisions");
        if (keputusan != null) {
            for (int i = 0; i < keputusan.length(); i++) {
                JSONObject a = keputusan.optJSONObject(i);
                if (a == null) continue;
                Aksi ak = new Aksi();
                ak.id = a.optString("id", "");
                ak.labelId = a.optString("label_id", "");
                ak.labelEn = a.optString("label_en", "");
                if (!ak.id.isEmpty()) p.keputusan.add(ak);
            }
        }
        p.menungguJudulId = b.optString("awaiting_title_id", "");
        p.menungguJudulEn = b.optString("awaiting_title_en", "");
        p.menungguKosongId = b.optString("awaiting_empty_id", "");
        p.menungguKosongEn = b.optString("awaiting_empty_en", "");
        p.kelompokJudulId = b.optString("groups_title_id", "");
        p.kelompokJudulEn = b.optString("groups_title_en", "");
        p.kelompokSubId = b.optString("groups_sub_id", "");
        p.kelompokSubEn = b.optString("groups_sub_en", "");
        p.kakiId = b.optString("foot_id", "");
        p.kakiEn = b.optString("foot_en", "");
        JSONArray menunggu = b.optJSONArray("awaiting");
        if (menunggu != null) {
            for (int i = 0; i < menunggu.length(); i++) {
                Item it = uraiItem(menunggu.optJSONObject(i));
                if (it != null) p.menunggu.add(it);
            }
        }
        JSONArray kelompok = b.optJSONArray("groups");
        if (kelompok != null) {
            for (int i = 0; i < kelompok.length(); i++) {
                JSONObject g = kelompok.optJSONObject(i);
                if (g == null) continue;
                Kelompok k = new Kelompok();
                k.id = g.optString("id", "");
                k.judulId = g.optString("title_id", "");
                k.judulEn = g.optString("title_en", "");
                k.subId = g.optString("sub_id", "");
                k.subEn = g.optString("sub_en", "");
                k.layout = g.optString("layout", "rows");
                JSONArray items = g.optJSONArray("items");
                if (items != null) {
                    for (int j = 0; j < items.length(); j++) {
                        Item it = uraiItem(items.optJSONObject(j));
                        if (it != null) k.items.add(it);
                    }
                }
                p.kelompok.add(k);
            }
        }
        return p;
    }

    private static Item uraiItem(JSONObject o) {
        if (o == null) return null;
        Item it = new Item();
        it.id = o.optString("id", "");
        if (it.id.isEmpty()) return null;
        it.judul = o.optString("title", "");
        it.judulEn = o.optString("title_en", "");
        it.detailId = o.optString("detail_id", "");
        it.detailEn = o.optString("detail_en", "");
        JSONArray tags = o.optJSONArray("tags");
        if (tags != null) {
            for (int i = 0; i < tags.length(); i++) {
                JSONObject t = tags.optJSONObject(i);
                if (t == null) continue;
                Tag tg = new Tag();
                tg.teks = t.optString("text", "");
                tg.teksEn = t.optString("text_en", "");
                tg.tone = t.optString("tone", "");
                it.tags.add(tg);
            }
        }
        JSONArray chips = o.optJSONArray("chips");
        if (chips != null) {
            for (int i = 0; i < chips.length(); i++) {
                JSONObject c = chips.optJSONObject(i);
                if (c == null) continue;
                Chip ch = new Chip();
                ch.labelId = c.optString("label_id", "");
                ch.labelEn = c.optString("label_en", "");
                ch.tone = c.optString("tone", "");
                it.chips.add(ch);
            }
        }
        it.statusKey = o.optString("status_key", "");
        it.menunggu = o.optBoolean("awaiting", false);
        it.terkunci = o.optBoolean("locked", false);
        it.kunciId = o.optString("lock_note_id", "");
        it.kunciEn = o.optString("lock_note_en", "");
        if (!o.isNull("video_id")) {
            long v = o.optLong("video_id", -1);
            if (v >= 0) it.videoId = v;
        }
        it.direncanakan = o.optString("planned_at", "");
        return it;
    }

    // ---------- payload warisan v1 -> papan Stok Konten ----------

    /**
     * Susun papan Stok Konten dari bidang warisan (summary/awaiting/
     * channels), mengikuti boardsFromLegacy di lib/hub-data.js
     * desktop kata per kata semampunya.
     */
    private static Papan papanDariWarisan(JSONObject root) {
        JSONObject summary = root.optJSONObject("summary");
        JSONArray awaiting = root.optJSONArray("awaiting");
        JSONArray channels = root.optJSONArray("channels");
        if (summary == null && awaiting == null && channels == null) return null;
        Papan p = new Papan();
        p.id = "stok-konten";
        p.namaId = "Stok Konten";
        p.namaEn = "Content Stock";
        p.ikon = "film";
        p.subId = "Isi Bank Konten kantor, tampil di sini";
        p.subEn = "The office Content Bank, shown here";
        if (summary != null) {
            tambahChip(p, "ready", "siap tayang", "ready to air",
                    summary.optLong("ready", 0), "blue");
            tambahChip(p, "scheduled", "sudah terjadwal", "scheduled",
                    summary.optLong("scheduled", 0), "green");
            tambahChip(p, "awaiting", "menunggu ACC", "awaiting approval",
                    summary.optLong("awaiting", 0), "amber");
            tambahChip(p, "on_hold", "ditahan — stok busur", "held — arc stock",
                    summary.optLong("on_hold", 0), "red");
        }
        tambahAksi(p, "acc", "ACC", "Approve");
        tambahAksi(p, "revisi", "Revisi", "Revise");
        tambahAksi(p, "tunda", "Tunda", "Postpone");
        p.menungguJudulId = "MENUNGGU ACC";
        p.menungguJudulEn = "AWAITING APPROVAL";
        p.menungguKosongId = "Belum ada yang menunggu keputusan. Semua stok sudah jelas statusnya.";
        p.menungguKosongEn = "Nothing is waiting on a decision. Every stock item has a clear status.";
        p.kelompokJudulId = "STOK PER CHANNEL";
        p.kelompokJudulEn = "STOCK BY CHANNEL";
        p.kelompokSubId = "slot tayang JST";
        p.kelompokSubEn = "air slots in JST";
        p.kakiId = "Angka dan status mengikuti Bank Konten — panel ini cuma jendela lain ke data yang sama, bukan salinan terpisah. Keputusan di kartu tercatat di PC ini, lalu diterapkan ke Bank Konten pada sinkron berikutnya.";
        p.kakiEn = "Counts and statuses follow the Content Bank — this panel is another window onto the same data, not a separate copy. A decision recorded on a card is applied to the Content Bank at the next sync.";
        if (awaiting != null) {
            for (int i = 0; i < awaiting.length(); i++) {
                JSONObject v = awaiting.optJSONObject(i);
                if (v == null || !v.has("id")) continue;
                Item it = new Item();
                long vid = v.optLong("id", -1);
                it.id = "v" + vid;
                it.judul = v.optString("title", "");
                String detail = "";
                String arc = v.optString("arc_name", "");
                if (!arc.isEmpty()) {
                    detail += arc;
                    long part = v.optLong("arc_part", 0);
                    if (part > 0) detail += " · Part " + part;
                    detail += " · ";
                }
                String planned = v.optString("planned_at", "");
                detail += !planned.isEmpty()
                        ? "slot " + planned.substring(0, Math.min(10, planned.length()))
                        : "slot belum diatur";
                it.detailId = detail;
                it.detailEn = detail;
                Tag t1 = new Tag();
                t1.teks = v.optString("channel_name", "");
                it.tags.add(t1);
                Tag t2 = new Tag();
                t2.teks = "shorts".equals(v.optString("format", ""))
                        ? "SHORTS" : "VIDEO PANJANG";
                it.tags.add(t2);
                boolean hold = v.optBoolean("on_hold", false);
                if (hold) {
                    Tag t3 = new Tag();
                    t3.teks = "DITAHAN — STOK BUSUR";
                    t3.teksEn = "HELD — ARC STOCK";
                    t3.tone = "red";
                    it.tags.add(t3);
                }
                it.statusKey = hold ? "on_hold" : "awaiting";
                it.menunggu = true;
                it.terkunci = hold;
                if (hold) {
                    it.kunciId = "Jangan tayang duluan.";
                    it.kunciEn = "Do not air this ahead of its turn.";
                }
                if (vid >= 0) it.videoId = vid;
                it.direncanakan = planned;
                p.menunggu.add(it);
            }
        }
        if (channels != null) {
            for (int i = 0; i < channels.length(); i++) {
                JSONObject ch = channels.optJSONObject(i);
                if (ch == null) continue;
                Kelompok k = new Kelompok();
                k.id = "ch" + ch.optLong("id", i);
                k.judulId = ch.optString("name", "");
                k.judulEn = k.judulId;
                k.layout = "chips";
                JSONArray pipeline = ch.optJSONArray("pipeline");
                List<String> jam = new ArrayList<>();
                if (pipeline != null) {
                    for (int j = 0; j < pipeline.length(); j++) {
                        JSONObject v = pipeline.optJSONObject(j);
                        if (v == null || !v.has("id")) continue;
                        String[] slot = labelRencana(v.optString("planned_at", ""));
                        if (slot != null && !jam.contains(slot[1])) jam.add(slot[1]);
                        Item it = new Item();
                        long vid = v.optLong("id", -1);
                        it.id = "v" + vid;
                        it.judul = v.optString("title", "");
                        if (slot != null) {
                            Chip c = new Chip();
                            if ("today".equals(slot[0])) {
                                c.labelId = slot[1];
                                c.labelEn = slot[1];
                            } else if ("tomorrow".equals(slot[0])) {
                                c.labelId = "besok " + slot[1];
                                c.labelEn = "tomorrow " + slot[1];
                            } else {
                                c.labelId = slot[2];
                                c.labelEn = slot[2];
                            }
                            c.tone = "slot";
                            it.chips.add(c);
                        }
                        Chip pil = pilWarisan(v);
                        it.chips.add(pil);
                        it.statusKey = v.optString("status", "");
                        if (vid >= 0) it.videoId = vid;
                        it.direncanakan = v.optString("planned_at", "");
                        k.items.add(it);
                    }
                }
                if (!jam.isEmpty()) {
                    java.util.Collections.sort(jam);
                    StringBuilder sb = new StringBuilder();
                    for (String j : jam) {
                        if (sb.length() > 0) sb.append(" · ");
                        sb.append(j);
                    }
                    k.subId = sb.toString();
                    k.subEn = k.subId;
                } else if (ch.optLong("daily_target", 0) > 0) {
                    k.subId = ch.optLong("daily_target") + " video / hari";
                    k.subEn = k.subId;
                }
                p.kelompok.add(k);
            }
        }
        return p;
    }

    private static void tambahChip(Papan p, String kunci, String id, String en,
                                   long nilai, String tone) {
        ChipRingkasan c = new ChipRingkasan();
        c.kunci = kunci;
        c.labelId = id;
        c.labelEn = en;
        c.nilai = nilai;
        c.tone = tone;
        p.ringkasan.add(c);
    }

    private static void tambahAksi(Papan p, String id, String labelId, String labelEn) {
        Aksi a = new Aksi();
        a.id = id;
        a.labelId = labelId;
        a.labelEn = labelEn;
        p.keputusan.add(a);
    }

    private static Chip pilWarisan(JSONObject v) {
        Chip c = new Chip();
        String status = v.optString("status", "");
        if (v.optBoolean("on_hold", false)) {
            c.tone = "tahan"; c.labelId = "Ditahan"; c.labelEn = "Held";
        } else if ("awaiting_verdict".equals(status)) {
            c.tone = "jadwal"; c.labelId = "Menunggu ACC"; c.labelEn = "Awaiting approval";
        } else if (v.optBoolean("scheduled", false)) {
            c.tone = "jadwal"; c.labelId = "Terjadwal"; c.labelEn = "Scheduled";
        } else if ("in_production".equals(status)) {
            c.tone = "produksi"; c.labelId = "Diproduksi"; c.labelEn = "In production";
        } else if ("script".equals(status)) {
            c.tone = "produksi"; c.labelId = "Naskah"; c.labelEn = "Script";
        } else if ("queued".equals(status)) {
            c.tone = "siap"; c.labelId = "Antre"; c.labelEn = "Queued";
        } else {
            c.tone = "siap"; c.labelId = "Siap"; c.labelEn = "Ready";
        }
        return c;
    }

    // ---------- label waktu (port planLabel desktop) ----------

    /**
     * Port planLabel lib/hub-data.js: kembalikan {kind, "HH.mm",
     * "d/m HH.mm"} dalam JST, atau null bila tak terbaca.
     */
    public static String[] labelRencana(String iso) {
        if (iso == null || iso.isEmpty()) return null;
        try {
            long ms = -1;
            String[] pola = {
                    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                    "yyyy-MM-dd'T'HH:mm:ssXXX",
                    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                    "yyyy-MM-dd'T'HH:mm:ss'Z'",
            };
            for (String p : pola) {
                try {
                    SimpleDateFormat f0 = new SimpleDateFormat(p, Locale.US);
                    if (p.endsWith("'Z'")) f0.setTimeZone(TimeZone.getTimeZone("UTC"));
                    ms = f0.parse(iso).getTime();
                    break;
                } catch (Exception ignored) {
                }
            }
            if (ms < 0) return null;
            TimeZone jst = TimeZone.getTimeZone("Asia/Tokyo");
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            f.setTimeZone(jst);
            String[] bagian = f.format(new Date(ms)).split(" ");
            String[] tgl = bagian[0].split("-");
            int y = Integer.parseInt(tgl[0]);
            int m = Integer.parseInt(tgl[1]);
            int dd = Integer.parseInt(tgl[2]);
            String jam = bagian[1].replace(':', '.');
            String[] kini = f.format(new Date()).split(" ")[0].split("-");
            long selisih = Math.round(
                    (utcHari(y, m, dd) - utcHari(Integer.parseInt(kini[0]),
                            Integer.parseInt(kini[1]), Integer.parseInt(kini[2])))
                            / 86400000.0);
            if (selisih == 0) return new String[]{"today", jam, dd + "/" + m + " " + jam};
            if (selisih == 1) return new String[]{"tomorrow", jam, dd + "/" + m + " " + jam};
            return new String[]{"date", jam, dd + "/" + m + " " + jam};
        } catch (Throwable t) {
            return null;
        }
    }

    private static long utcHari(int y, int m, int d) {
        java.util.Calendar c = java.util.Calendar.getInstance(
                TimeZone.getTimeZone("UTC"), Locale.US);
        c.set(y, m - 1, d, 0, 0, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** "diperbarui hari ini 13.09 JST" mengikuti hubWhenLabel desktop. */
    public static String labelDiperbarui(String iso) {
        String[] p = labelRencana(iso);
        if (p == null) return "";
        String when;
        if ("today".equals(p[0])) {
            when = Bahasa.t("waktuHariIni") + " " + p[1] + " JST";
        } else if ("tomorrow".equals(p[0])) {
            when = Bahasa.t("waktuBesok") + " " + p[1] + " JST";
        } else {
            when = p[2] + " JST";
        }
        return Bahasa.t("papanDiperbarui").replace("{when}", when);
    }

    // ---------- keputusan ----------

    /** Kunci "papan:item" yang sudah tercatat di berkas keluar. */
    public static Set<String> tercatat(Context ctx) {
        Set<String> hasil = new HashSet<>();
        try {
            File f = berkasKeputusan(ctx);
            if (!f.isFile()) return hasil;
            String teks = bacaTeks(f);
            for (String baris : teks.split("\n")) {
                baris = baris.trim();
                if (baris.isEmpty()) continue;
                try {
                    JSONObject o = new JSONObject(baris);
                    hasil.add(o.optString("board_id", "") + ":"
                            + o.optString("item_id", ""));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return hasil;
    }

    public static int jumlahKeputusan(Context ctx) {
        try {
            File f = berkasKeputusan(ctx);
            if (!f.isFile()) return 0;
            String teks = bacaTeks(f);
            int n = 0;
            for (String baris : teks.split("\n")) {
                if (!baris.trim().isEmpty()) n++;
            }
            return n;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Jumlah item menunggu yang BELUM diputus — untuk lencana Beranda. */
    public static int menungguBelumDiputus(Papan p, Set<String> tercatat) {
        int n = 0;
        for (Item it : p.menunggu) {
            if (!tercatat.contains(p.id + ":" + it.id)) n++;
        }
        return n;
    }

    /**
     * Catat satu keputusan ke berkas keluar. Menolak (false) persis
     * seperti proses utama desktop: item terkunci, atau aksi tidak
     * dikonfigurasi papannya.
     */
    public static boolean catat(Context ctx, Papan p, Item it, String aksiId) {
        if (p == null || it == null || aksiId == null) return false;
        if (it.terkunci) return false;
        boolean sah = false;
        for (Aksi a : p.keputusan) {
            if (a.id.equals(aksiId)) { sah = true; break; }
        }
        if (!sah) return false;
        try {
            long now = System.currentTimeMillis();
            SimpleDateFormat f = new SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            String at = f.format(new Date(now));
            JSONObject o = new JSONObject();
            o.put("decision_id", "hd-" + Long.toString(now, 36) + "-"
                    + jumlahKeputusan(ctx));
            o.put("board_id", p.id);
            o.put("item_id", it.id);
            o.put("decision", aksiId);
            o.put("at", at);
            if (it.videoId != null) o.put("video_id", it.videoId.longValue());
            File berkas = berkasKeputusan(ctx);
            FileOutputStream out = new FileOutputStream(berkas, true);
            out.write((o.toString() + "\n").getBytes("UTF-8"));
            out.close();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------- impor / hapus ----------

    /**
     * Salin berkas pilihan pengguna (Uri SAF) menjadi hub-data.json
     * lokal. Berkas divalidasi dulu sebagai payload papan; berkas
     * lama hanya diganti sesudah salinan baru lolos urai. Mengembalikan
     * DataPapan hasil impor, atau null bila gagal.
     */
    public static DataPapan impor(Context ctx, Uri uri) {
        File sementara = new File(ctx.getFilesDir(), NAMA_DATA + ".tmp");
        try {
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            FileOutputStream out = new FileOutputStream(sementara);
            byte[] buf = new byte[16384];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                total += n;
                if (total > 16L * 1024 * 1024) {
                    out.close();
                    in.close();
                    sementara.delete();
                    return null;
                }
            }
            out.close();
            in.close();
            DataPapan d = urai(new JSONObject(bacaTeks(sementara)));
            if (d == null) {
                sementara.delete();
                return null;
            }
            File tujuan = berkasData(ctx);
            if (tujuan.exists()) tujuan.delete();
            if (!sementara.renameTo(tujuan)) {
                // rename lintas volume tidak terjadi di filesDir, tapi
                // jaga-jaga: salin manual.
                FileInputStream in2 = new FileInputStream(sementara);
                FileOutputStream out2 = new FileOutputStream(tujuan);
                while ((n = in2.read(buf)) > 0) out2.write(buf, 0, n);
                in2.close();
                out2.close();
                sementara.delete();
            }
            return d;
        } catch (Throwable t) {
            try { sementara.delete(); } catch (Throwable ignored) {
            }
            return null;
        }
    }

    /** Kosongkan data papan + berkas keputusan (dipakai uji/bersih-bersih). */
    public static void hapusSemua(Context ctx) {
        try { berkasData(ctx).delete(); } catch (Throwable ignored) {
        }
        try { berkasKeputusan(ctx).delete(); } catch (Throwable ignored) {
        }
    }
}
