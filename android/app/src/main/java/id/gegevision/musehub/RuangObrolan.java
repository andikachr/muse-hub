package id.gegevision.musehub;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Ruang Obrolan LOKAL Muse Hub Android (v1.4.0, Fase 2) — hub-nya
 * perangkat ini sendiri, BUKAN server referensi: satu umpan bersama
 * disimpan sebagai JSONL di `filesDir/ruang/pesan.jsonl`, bisa dibaca
 * dan ditambahi SEMUA proses aplikasi (proses utama + 12 proses akun
 * berbagi filesDir yang sama — pola yang sama dengan berkas status
 * bersama StatusAkun v1.3.0).
 *
 * Model pesan + semantik relay meniru lib/room-chat.js DESKTOP
 * (v1.6.0/v1.6.1) — ditulis ulang di sini, bukan disalin:
 *  - Pesan pengguna (Owner) di desktop adalah ronde 0; di Android
 *    pengguna menulis SEBAGAI akun terpilih, tapi perlakuan rondenya
 *    sama: pesan segar = ronde 0, rantai baru = id pesan itu.
 *  - Hanya @mention yang memulai/melanjutkan relay; pengirim tidak
 *    pernah jadi target dirinya; @semua/@all/@everyone = semua akun.
 *  - Relay = ronde + 1, MAKS 3 ronde (RELAY_MAX_ROUNDS desktop). Balasan
 *    pada ronde 3 yang masih menyebut akun lain MENUTUP rantai, bukan
 *    meneruskan hop keempat.
 *  - Teks yang diantar ke akun target membawa kepala atribusi persis
 *    desktop: "[Ruang Obrolan Muse Hub] Pesan dari @<nama> untukmu:".
 *
 * Bel = berkas antrean per slot `ruang/bel-slot<N>.json`: dibuat ruang
 * untuk akun yang disebut, dikonsumsi jendela akun itu sendiri (pita
 * konteks). Dedupe per id pesan (idempoten, pola referensi).
 */
public final class RuangObrolan {

    /** Batas relay per rantai — RELAY_MAX_ROUNDS desktop. */
    public static final int MAKS_RONDE = 3;

    public static final String JENIS_PESAN = "pesan";
    public static final String JENIS_CATATAN = "catatan";

    /** Kata yang berarti "semua akun" sebagai mention (desktop ALL_WORDS). */
    private static final String[] KATA_SEMUA = {"semua", "all", "everyone"};

    public static final class Pesan {
        public String id = "";
        public long ts = 0;
        public String jenis = JENIS_PESAN;
        /** Slot pengirim (akun roster). Catatan sistem memakai 0. */
        public int dariSlot = 0;
        public String dariNama = "";
        public String teks = "";
        // Blok relay (hanya bermakna untuk pesan yang merupakan forward):
        public boolean adaRelay = false;
        public int ronde = 0;
        public String rantai = null;
        public String balasKe = null;
        public String relayDariNama = "";
        /** Rantai pesan ini ditutup karena batas ronde tercapai. */
        public boolean rantaiDitutup = false;
    }

    public static final class Bel {
        public String id = "";
        public String pesanId = "";
        public long ts = 0;
        public int dariSlot = 0;
        public String dariNama = "";
        public String teks = "";
        /** Ronde forward bel ini (1..MAKS_RONDE). */
        public int ronde = 0;
        public String rantai = null;
        /** Sudah pernah ditampilkan pitanya di jendela akun target. */
        public boolean terlihat = false;
    }

    /** Hasil rencana relay sesudah sebuah pesan/balasan ditulis. */
    public static final class Rencana {
        public static final int TIDAK_ADA = 0;
        public static final int RELAY = 1;
        public static final int DITUTUP = 2;
        public int aksi = TIDAK_ADA;
        public List<Roster.Entri> target = new ArrayList<>();
        public int ronde = 0;
        public String rantai = null;
    }

    private RuangObrolan() {
    }

    // ================= logika murni (port semantik room-chat.js) =================

    /**
     * Port parseMentions desktop: nama lengkap sesudah '@', tidak peka
     * huruf, nama terpanjang dicocokkan dulu, mention hanya sah bila
     * nama diikuti karakter bukan nama atau akhir teks. '@semua' /
     * '@all' / '@everyone' menyebut semua akun. Hasil: urutan roster,
     * tiap akun paling banyak sekali.
     */
    public static List<Roster.Entri> uraiMention(String teks, List<Roster.Entri> akun) {
        List<Roster.Entri> hasil = new ArrayList<>();
        if (teks == null || akun == null) return hasil;
        String lower = teks.toLowerCase();
        boolean[] kena = new boolean[akun.size()];

        for (String w : KATA_SEMUA) {
            String pola = "@" + w;
            int at = lower.indexOf(pola);
            while (at >= 0) {
                int sesudah = at + pola.length();
                char c = sesudah < lower.length() ? lower.charAt(sesudah) : '\0';
                if (c == '\0' || !(c >= 'a' && c <= 'z' || c >= '0' && c <= '9')) {
                    for (int i = 0; i < akun.size(); i++) kena[i] = true;
                    break;
                }
                at = lower.indexOf(pola, at + 1);
            }
        }

        // Indeks akun diurutkan nama terpanjang dulu (salinan indeks —
        // daftar roster sendiri tidak diubah urutannya).
        List<Integer> urut = new ArrayList<>();
        for (int i = 0; i < akun.size(); i++) urut.add(i);
        urut.sort((a, b) -> Integer.compare(
                akun.get(b).nama.length(), akun.get(a).nama.length()));
        for (int idx : urut) {
            String nama = akun.get(idx).nama.toLowerCase();
            if (nama.isEmpty()) continue;
            String pola = "@" + nama;
            int at = lower.indexOf(pola);
            while (at >= 0) {
                int sesudah = at + pola.length();
                char c = sesudah < teks.length() ? teks.charAt(sesudah) : '\0';
                if (c == '\0' || !Character.isLetterOrDigit(c)) {
                    kena[idx] = true;
                    break;
                }
                at = lower.indexOf(pola, at + 1);
            }
        }

        for (int i = 0; i < akun.size(); i++) {
            if (kena[i]) hasil.add(akun.get(i));
        }
        return hasil;
    }

    /**
     * Port planRelay desktop. `rondeKonteks` = ronde pengiriman yang
     * memicu pesan ini (pesan segar dari pengguna = 0; balasan atas bel
     * ronde R = R). Pengirim dibuang dari targetnya sendiri. Ronde
     * konteks >= MAKS_RONDE + masih ada mention -> DITUTUP.
     */
    public static Rencana rencana(String teks, List<Roster.Entri> akun,
                                  int slotPengirim, int rondeKonteks,
                                  String rantaiKonteks, String idPesanIni) {
        Rencana r = new Rencana();
        List<Roster.Entri> disebut = uraiMention(teks, akun);
        for (Roster.Entri e : disebut) {
            if (e.slot != slotPengirim) r.target.add(e);
        }
        if (r.target.isEmpty()) {
            r.aksi = Rencana.TIDAK_ADA;
            return r;
        }
        r.rantai = rantaiKonteks != null ? rantaiKonteks : idPesanIni;
        if (rondeKonteks >= MAKS_RONDE) {
            r.aksi = Rencana.DITUTUP;
            r.ronde = rondeKonteks;
            return r;
        }
        r.aksi = Rencana.RELAY;
        r.ronde = rondeKonteks + 1;
        return r;
    }

    /** Kepala atribusi teks antar — persis relaySendText desktop. */
    public static String teksAntar(Bel b) {
        return "[Ruang Obrolan Muse Hub] Pesan dari @" + b.dariNama
                + " untukmu:\n\n" + b.teks;
    }

    /** Teks catatan penutup rantai — persis i18n desktop (roomChainDone). */
    public static final String TEKS_RANTAI_DITUTUP =
            "Rantai relay ditutup — batas 3 ronde tercapai.";

    public static String idBaru(String awalan) {
        return awalan + System.currentTimeMillis() + "-"
                + (int) (Math.random() * 9000 + 1000);
    }

    // ================= penyimpanan bersama =================

    private static File folder(Context ctx) {
        return new File(ctx.getFilesDir(), "ruang");
    }

    private static File berkasPesan(Context ctx) {
        return new File(folder(ctx), "pesan.jsonl");
    }

    private static File berkasBel(Context ctx, int slot) {
        return new File(folder(ctx), "bel-slot" + slot + ".json");
    }

    /** Tambah satu pesan/catatan ke ujung umpan (satu baris JSON). */
    public static void tulisPesan(Context ctx, Pesan p) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", p.id);
            o.put("ts", p.ts);
            o.put("jenis", p.jenis);
            o.put("dariSlot", p.dariSlot);
            o.put("dariNama", p.dariNama);
            o.put("teks", p.teks);
            if (p.adaRelay) {
                JSONObject r = new JSONObject();
                r.put("ronde", p.ronde);
                r.put("rantai", p.rantai);
                r.put("balasKe", p.balasKe);
                r.put("dariNama", p.relayDariNama);
                o.put("relay", r);
            }
            if (p.rantaiDitutup) o.put("rantaiDitutup", true);
            File f = berkasPesan(ctx);
            File dir = f.getParentFile();
            if (dir != null && !dir.isDirectory()) dir.mkdirs();
            FileOutputStream out = new FileOutputStream(f, true);
            out.write((o.toString() + "\n").getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    /** Baca seluruh umpan; baris rusak dilewati (toleran tulis bersamaan). */
    public static List<Pesan> bacaSemua(Context ctx) {
        List<Pesan> hasil = new ArrayList<>();
        String isi = bacaBerkas(berkasPesan(ctx));
        if (isi == null) return hasil;
        for (String baris : isi.split("\n")) {
            baris = baris.trim();
            if (baris.isEmpty()) continue;
            try {
                JSONObject o = new JSONObject(baris);
                Pesan p = new Pesan();
                p.id = o.optString("id", "");
                p.ts = o.optLong("ts", 0);
                p.jenis = o.optString("jenis", JENIS_PESAN);
                p.dariSlot = o.optInt("dariSlot", 0);
                p.dariNama = o.optString("dariNama", "");
                p.teks = o.optString("teks", "");
                JSONObject r = o.optJSONObject("relay");
                if (r != null) {
                    p.adaRelay = true;
                    p.ronde = r.optInt("ronde", 0);
                    p.rantai = r.isNull("rantai") ? null : r.optString("rantai", null);
                    p.balasKe = r.isNull("balasKe") ? null : r.optString("balasKe", null);
                    p.relayDariNama = r.optString("dariNama", "");
                }
                p.rantaiDitutup = o.optBoolean("rantaiDitutup", false);
                hasil.add(p);
            } catch (Throwable ignored) {
                // Baris terpotong karena tulis bersamaan — lewati.
            }
        }
        return hasil;
    }

    /** Sidik berkas umpan untuk deteksi perubahan murah (mtime+panjang). */
    public static String sidikUmpan(Context ctx) {
        File f = berkasPesan(ctx);
        try {
            return f.isFile() ? (f.lastModified() + ":" + f.length()) : "0:0";
        } catch (Throwable t) {
            return "0:0";
        }
    }

    // ================= bel per slot =================

    /** Tambah bel ke antrean slot target; id pesan yang sama tidak dobel. */
    public static void tambahBel(Context ctx, int slotTarget, Bel b) {
        List<Bel> antrean = belTertunda(ctx, slotTarget);
        for (Bel lama : antrean) {
            if (lama.pesanId.equals(b.pesanId)) return; // idempoten
        }
        antrean.add(b);
        simpanBel(ctx, slotTarget, antrean);
    }

    public static List<Bel> belTertunda(Context ctx, int slot) {
        List<Bel> hasil = new ArrayList<>();
        String isi = bacaBerkas(berkasBel(ctx, slot));
        if (isi == null || isi.isEmpty()) return hasil;
        try {
            JSONArray arr = new JSONArray(isi);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Bel b = new Bel();
                b.id = o.optString("id", "");
                b.pesanId = o.optString("pesanId", "");
                b.ts = o.optLong("ts", 0);
                b.dariSlot = o.optInt("dariSlot", 0);
                b.dariNama = o.optString("dariNama", "");
                b.teks = o.optString("teks", "");
                b.ronde = o.optInt("ronde", 0);
                b.rantai = o.isNull("rantai") ? null : o.optString("rantai", null);
                b.terlihat = o.optBoolean("terlihat", false);
                hasil.add(b);
            }
        } catch (Throwable ignored) {
            return new ArrayList<>();
        }
        return hasil;
    }

    /** Konsumsi (hapus) satu bel dari antrean slot. */
    public static void konsumsiBel(Context ctx, int slot, String belId) {
        List<Bel> antrean = belTertunda(ctx, slot);
        boolean berubah = antrean.removeIf(b -> b.id.equals(belId));
        if (berubah) simpanBel(ctx, slot, antrean);
    }

    /**
     * Tandai bel sudah ditampilkan pitanya. Mengembalikan true HANYA
     * pada transisi pertama (untuk catatan umpan satu kali).
     */
    public static boolean tandaiTerlihat(Context ctx, int slot, String belId) {
        List<Bel> antrean = belTertunda(ctx, slot);
        for (Bel b : antrean) {
            if (b.id.equals(belId) && !b.terlihat) {
                b.terlihat = true;
                simpanBel(ctx, slot, antrean);
                return true;
            }
        }
        return false;
    }

    /** Jumlah bel tertunda semua slot (untuk lencana di Beranda). */
    public static int totalBelTertunda(Context ctx, List<Roster.Entri> akun) {
        int total = 0;
        if (akun != null) {
            for (Roster.Entri e : akun) {
                total += belTertunda(ctx, e.slot).size();
            }
        }
        return total;
    }

    private static void simpanBel(Context ctx, int slot, List<Bel> antrean) {
        try {
            JSONArray arr = new JSONArray();
            for (Bel b : antrean) {
                JSONObject o = new JSONObject();
                o.put("id", b.id);
                o.put("pesanId", b.pesanId);
                o.put("ts", b.ts);
                o.put("dariSlot", b.dariSlot);
                o.put("dariNama", b.dariNama);
                o.put("teks", b.teks);
                o.put("ronde", b.ronde);
                o.put("rantai", b.rantai);
                o.put("terlihat", b.terlihat);
                arr.put(o);
            }
            File f = berkasBel(ctx, slot);
            File dir = f.getParentFile();
            if (dir != null && !dir.isDirectory()) dir.mkdirs();
            FileOutputStream out = new FileOutputStream(f);
            out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    /** Hapus semua data ruang milik satu slot (dipakai hapus akun). */
    public static void hapusDataSlot(Context ctx, int slot) {
        try {
            berkasBel(ctx, slot).delete();
        } catch (Throwable ignored) {
        }
    }

    // ---------- IO kecil (pola StatusAkun) ----------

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
