package id.gegevision.musehub;

/**
 * Registri slot akun generik. Aplikasi memasang MAKS proses slot saat build
 * (proses Android tidak bisa ditambah saat runtime); akun yang ditambah user
 * menempati slot bebas, bukan proses baru. Tidak ada nama akun apa pun di
 * sini — nama tampilan adalah data user yang disimpan Roster.
 */
public final class Slot {

    public static final int MAKS = 12;

    /**
     * Palet warna avatar = PALETTE Muse Hub desktop (main.js): pasangan
     * c1 (ubin) / c2 (gradasi terang), dipilih berurutan per slot —
     * sama seperti desktop memilih PALETTE[i % 8] per akun.
     */
    private static final int[] PALET_C1 = {
            0xFF2F6FED, 0xFF9B5DE5, 0xFF2F9E6E, 0xFFE07B39,
            0xFFE5538A, 0xFF2A9D8F, 0xFFD64550, 0xFFC9A227,
    };
    private static final int[] PALET_C2 = {
            0xFF7AA5FF, 0xFFC77DFF, 0xFF5EC98F, 0xFFF2A65E,
            0xFFF28BB4, 0xFF57C4B8, 0xFFEF7D85, 0xFFE5C65B,
    };

    /** Kunci warna palet (account-meta desktop COLOR_ACCENTS), sejajar C1/C2. */
    private static final String[] PALET_KUNCI = {
            "blue", "purple", "green", "orange", "pink", "teal", "red", "gold",
    };

    public static int warnaUntuk(int slot) {
        return PALET_C1[Math.floorMod(slot - 1, PALET_C1.length)];
    }

    /** Warna terang pasangan (c2) untuk gradasi huruf avatar piksel. */
    public static int warnaTerangUntuk(int slot) {
        return PALET_C2[Math.floorMod(slot - 1, PALET_C2.length)];
    }

    /** Jumlah warna di palet (untuk pemilih warna aksen). */
    public static int jumlahWarna() {
        return PALET_C1.length;
    }

    /** Warna c1 ke-i di palet (0-based). */
    public static int warnaPalet(int i) {
        return PALET_C1[Math.floorMod(i, PALET_C1.length)];
    }

    /** Indeks palet dari sebuah warna c1, atau -1 bila bukan warna palet. */
    public static int indeksWarna(int c1) {
        for (int i = 0; i < PALET_C1.length; i++) {
            if (PALET_C1[i] == c1) return i;
        }
        return -1;
    }

    /** Pasangan c2 untuk warna c1 mana pun dari palet (gradasi avatar). */
    public static int warnaTerangUntukWarna(int c1) {
        int i = indeksWarna(c1);
        return i >= 0 ? PALET_C2[i] : c1;
    }

    /** Kunci kamus nama warna ("warna_blue", dst.) untuk warna c1. */
    public static String kunciNamaWarna(int c1) {
        int i = indeksWarna(c1);
        return "warna_" + (i >= 0 ? PALET_KUNCI[i] : "blue");
    }

    public static Class<? extends AccountActivity> kelasUntuk(int slot) {
        switch (slot) {
            case 1: return Slot1Account.class;
            case 2: return Slot2Account.class;
            case 3: return Slot3Account.class;
            case 4: return Slot4Account.class;
            case 5: return Slot5Account.class;
            case 6: return Slot6Account.class;
            case 7: return Slot7Account.class;
            case 8: return Slot8Account.class;
            case 9: return Slot9Account.class;
            case 10: return Slot10Account.class;
            case 11: return Slot11Account.class;
            case 12: return Slot12Account.class;
            default: return null;
        }
    }

    private Slot() {
    }
}
