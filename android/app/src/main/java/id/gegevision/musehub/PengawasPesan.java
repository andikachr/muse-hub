package id.gegevision.musehub;

import org.json.JSONObject;

/**
 * Pengawas pesan baru (Task 12, ATM Musenatix) — logika MURNI,
 * tanpa Android apa pun kecuali org.json untuk persistensi.
 *
 * Satu langkah: {@link #amati(Baseline, Cuplikan)} membandingkan
 * cuplikan feed terbaru dengan baseline yang tersimpan, memutakhirkan
 * baseline itu, dan mengembalikan {@link Event} (atau null).
 *
 * Mesin keadaan, cermin `lib/reply-detector.js` desktop:
 *   idle --(tombol Stop hadir)--> menjawab
 *   idle --(teks tumbuh >= TUMBUH_MIN pada TUMBUH_BERUNTUN sampel
 *          beruntun)--> menjawab
 *   menjawab --(tombol Stop baru saja hilang)--> selesai (jalur cepat)
 *   menjawab --(teks tidak berubah pada STABIL_BERUNTUN sampel
 *          beruntun, sesudah tumbuh minimal sekali)--> selesai
 *
 * Adaptasi ke kadensi probe Android (45 detik, bukan 1,5 detik
 * desktop): di `idle`, satu lompatan >= TUMBUH_MIN menandai
 * `pernahTumbuh`, dan 3 sampel stabil sesudahnya JUGA menghasilkan
 * event — balasan pendek yang selesai di antara dua probe tidak boleh
 * lolos diam-diam (di desktop, streaming selalu terlihat sebagai 3
 * lompatan beruntun; di Android 45 detik, satu lompatan besar adalah
 * bentuk normal balasan yang selesai). Batasannya: prompt yang
 * mendarat di feed dari perangkat lain / Broadcast lalu tidak dijawab
 * Muse dalam ~2 menit juga akan event sekali (cuplikannya ekor
 * prompt itu); cooldown 5 menit per slot di Preferensi membatasi
 * ulangnya.
 *
 * Perlindungan lain (sama seperti desktop):
 * - Sampel tanpa feed (panjang -1) diabaikan: baseline tidak rusak,
 *   streak tidak bergerak — halaman yang belum termuat / tanpa feed
 *   bukan pesan baru.
 * - Baseline kosong mengadopsi sampel pertama diam-diam: feed yang
 *   sudah panjang saat pertama dilihat bukan pertumbuhan.
 * - Teks menyusut (ganti chat / navigasi) me-reset episode dan
 *   mengadopsi baseline baru, bukan event.
 * - Stabil saat Stop hadir tanpa tumbuh lebih dulu bukan event:
 *   itu jeda latensi agen sebelum token pertama, bukan balasan selesai.
 *
 * `amati` mengembalikan event tepat sekali per balasan selesai;
 * pemanggil (AccountRuntime) yang memutuskan apakah event itu
 * menjadi notifikasi (jendela akun tidak tampil + toggle aktif +
 * cooldown lewat).
 */
public final class PengawasPesan {

    /** Feed tidak ditemukan di halaman (snapshot textLength -1). */
    public static final int TANPA_FEED = -1;

    /** Pertumbuhan minimum per sampel yang dihitung sebagai "tumbuh". */
    public static final int TUMBUH_MIN = 20;

    /** Lompatan tumbuh beruntun yang menandakan streaming. */
    public static final int TUMBUH_BERUNTUN = 3;

    /** Sampel stabil beruntun yang menandakan balasan selesai. */
    public static final int STABIL_BERUNTUN = 3;

    /** Keadaan mesin. */
    public static final String IDLE = "idle";
    public static final String MENJAWAB = "menjawab";

    /** Satu cuplikan feed: panjang + ekor teks + tombol Stop ada? */
    public static final class Cuplikan {
        /** Panjang teks feed; -1 = feed tidak ada di halaman. */
        public final int panjang;
        /** Ekor teks (sudah dipangkas JS, maks. 140 karakter). */
        public final String ekor;
        /** Tombol Stop komposer ada (= Muse sedang menjawab). */
        public final boolean stopAda;

        public Cuplikan(int panjang, String ekor, boolean stopAda) {
            this.panjang = panjang;
            this.ekor = ekor == null ? "" : ekor;
            this.stopAda = stopAda;
        }

        /** Cuplikan untuk halaman tanpa feed. */
        public static Cuplikan tanpaFeed() {
            return new Cuplikan(TANPA_FEED, "", false);
        }
    }

    /**
     * Baseline yang tersimpan: titik acuan terakhir + keadaan mesin.
     * Disimpan pemanggil di berkas status per slot (JSON lewat
     * {@link #keJson()} / {@link #dariJson(JSONObject)}) supaya
     * keadaan mesin selamat dari matinya proses akun.
     */
    public static final class Baseline {
        /** True bila baseline sudah pernah diisi satu sampel valid. */
        public boolean ada = false;
        /** Panjang teks feed sampel terakhir yang valid. */
        public int panjang = 0;
        /** Ekor teks feed sampel terakhir yang valid. */
        public String ekor = "";
        /** Keadaan mesin: "idle" atau "menjawab". */
        public String keadaan = IDLE;
        /** Lompatan tumbuh beruntun saat ini (idle). */
        public int tumbuhBeruntun = 0;
        /** Sampel stabil beruntun saat ini. */
        public int stabilBeruntun = 0;
        /** Teks pernah tumbuh minimal sekali dalam episode ini. */
        public boolean pernahTumbuh = false;
        /** Tombol Stop ada pada sampel terakhir yang valid. */
        public boolean stopTerakhir = false;

        public JSONObject keJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("ada", ada);
                o.put("panjang", panjang);
                o.put("ekor", ekor);
                o.put("keadaan", keadaan);
                o.put("tumbuhBeruntun", tumbuhBeruntun);
                o.put("stabilBeruntun", stabilBeruntun);
                o.put("pernahTumbuh", pernahTumbuh);
                o.put("stopTerakhir", stopTerakhir);
            } catch (Throwable ignored) {
            }
            return o;
        }

        public static Baseline dariJson(JSONObject o) {
            Baseline b = new Baseline();
            if (o == null) return b;
            b.ada = o.optBoolean("ada", false);
            b.panjang = Math.max(0, o.optInt("panjang", 0));
            b.ekor = o.optString("ekor", "");
            String k = o.optString("keadaan", IDLE);
            b.keadaan = MENJAWAB.equals(k) ? MENJAWAB : IDLE;
            b.tumbuhBeruntun = Math.max(0, o.optInt("tumbuhBeruntun", 0));
            b.stabilBeruntun = Math.max(0, o.optInt("stabilBeruntun", 0));
            b.pernahTumbuh = o.optBoolean("pernahTumbuh", false);
            b.stopTerakhir = o.optBoolean("stopTerakhir", false);
            return b;
        }
    }

    /** Satu event pesan baru: cuplikan ekor feed saat balasan selesai. */
    public static final class Event {
        public final String snippet;

        public Event(String snippet) {
            this.snippet = snippet == null ? "" : snippet;
        }
    }

    private PengawasPesan() {
    }

    private static void resetEpisode(Baseline b) {
        b.tumbuhBeruntun = 0;
        b.stabilBeruntun = 0;
        b.pernahTumbuh = false;
    }

    /**
     * Satu langkah mesin: bandingkan sampel dengan baseline,
     * mutakhirkan baseline, kembalikan event bila satu balasan selesai,
     * null bila belum.
     *
     * Sampel tanpa feed (panjang -1) mengembalikan null TANPA menyentuh
     * baseline — pemanggil tetap boleh menyimpan baseline sesudahnya,
     * isinya tidak berubah.
     */
    public static Event amati(Baseline b, Cuplikan s) {
        if (b == null || s == null) return null;
        if (s.panjang == TANPA_FEED) return null;
        int len = Math.max(0, s.panjang);
        boolean stop = s.stopAda;

        // Baseline kosong: adopsi sampel pertama diam-diam.
        if (!b.ada) {
            b.ada = true;
            b.panjang = len;
            b.ekor = s.ekor;
            b.keadaan = IDLE;
            resetEpisode(b);
            b.stopTerakhir = stop;
            return null;
        }

        int dulu = b.panjang;
        Event event = null;

        if (MENJAWAB.equals(b.keadaan)) {
            if (b.stopTerakhir && !stop) {
                event = new Event(s.ekor); // jalur cepat: Stop hilang
            } else if (len != dulu) {
                if (len > dulu) {
                    b.pernahTumbuh = true;
                } else {
                    // Menyusut saat menjawab: ganti chat / navigasi.
                    b.keadaan = IDLE;
                    resetEpisode(b);
                }
                b.stabilBeruntun = 0;
            } else if (b.pernahTumbuh) {
                b.stabilBeruntun++;
                if (b.stabilBeruntun >= STABIL_BERUNTUN) {
                    event = new Event(s.ekor);
                }
            }
            if (event != null) {
                b.keadaan = IDLE;
                resetEpisode(b);
            }
        } else { // idle
            if (stop) {
                b.keadaan = MENJAWAB;
                resetEpisode(b);
            } else if (len - dulu >= TUMBUH_MIN) {
                b.pernahTumbuh = true;
                b.tumbuhBeruntun++;
                b.stabilBeruntun = 0;
                if (b.tumbuhBeruntun >= TUMBUH_BERUNTUN) {
                    // Lompatan yang menahan 3x adalah streaming nyata.
                    b.keadaan = MENJAWAB;
                    resetEpisode(b);
                    b.pernahTumbuh = true;
                }
            } else if (len == dulu) {
                b.tumbuhBeruntun = 0;
                if (b.pernahTumbuh) {
                    // Adaptasi kadensi 45 detik: satu lompatan besar
                    // lalu stabil 3x juga event (lihat javadoc kelas).
                    b.stabilBeruntun++;
                    if (b.stabilBeruntun >= STABIL_BERUNTUN) {
                        event = new Event(s.ekor);
                    }
                }
            } else if (len < dulu) {
                // Menyusut: ganti chat / navigasi — reset + adopsi baru.
                b.keadaan = IDLE;
                resetEpisode(b);
            } else {
                // Tumbuh kecil (< 20): jitter, bukan streaming —
                // jangan persenjatai, tapi batalkan hitungan stabil.
                b.tumbuhBeruntun = 0;
                b.stabilBeruntun = 0;
            }
            if (event != null) {
                b.keadaan = IDLE;
                resetEpisode(b);
            }
        }

        b.panjang = len;
        b.ekor = s.ekor;
        b.stopTerakhir = stop;
        return event;
    }
}
