package id.gegevision.musehub;

/**
 * Tabel glif piksel 7x9 untuk avatar — DIHASILKAN dari lib/pixel-avatar.js
 * Muse Hub desktop (FONT9), jangan disunting tangan. Urutan huruf:
 * A-Z lalu a-z; tiap glif 9 baris dipisah '/', antar glif dipisah '|'.
 */
final class Font9 {

    static final String HURUF = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    private static final String DATA = ".XXXXX./XX...XX/XX...XX/XX...XX/XXXXXXX/XX...XX/XX...XX/XX...XX/XX...XX|XXXXXX./XX...XX/XX...XX/XX...XX/XXXXX../XX...XX/XX...XX/XX...XX/XXXXXX.|.XXXXX./XX...XX/XX...../XX...../XX...../XX...../XX...../XX...XX/.XXXXX.|XXXXXX./XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XXXXXX.|XXXXXXX/XX...../XX...../XX...../XXXXXX./XX...../XX...../XX...../XXXXXXX|XXXXXXX/XX...../XX...../XX...../XXXXXX./XX...../XX...../XX...../XX.....|.XXXXX./XX...XX/XX...../XX...../XX..XXX/XX...XX/XX...XX/XX...XX/.XXXXX.|XX...XX/XX...XX/XX...XX/XX...XX/XXXXXXX/XX...XX/XX...XX/XX...XX/XX...XX|XXXXXXX/...XX../...XX../...XX../...XX../...XX../...XX../...XX../XXXXXXX|.XXXXX./....XX./....XX./....XX./....XX./....XX./....XX./XX..XX./.XXXX..|XX...XX/XX..XX./XX.XX../XXXXX../XX.XX../XX..XX./XX...XX/XX...XX/XX...XX|XX...../XX...../XX...../XX...../XX...../XX...../XX...../XX...../XXXXXXX|X.....X/XX...XX/X.X.X.X/X.X.X.X/X..X..X/X.....X/X.....X/X.....X/X.....X|XX...XX/XXX..XX/XX.X.XX/XX.X.XX/XX..XXX/XX..XXX/XX...XX/XX...XX/XX...XX|.XXXXX./XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/.XXXXX.|XXXXXX./XX...XX/XX...XX/XX...XX/XXXXXX./XX...../XX...../XX...../XX.....|.XXXXX./XX...XX/XX...XX/XX...XX/XX...XX/XX.X.XX/XX..XXX/.XXXXX./....XXX|XXXXXX./XX...XX/XX...XX/XX...XX/XXXXXX./XX.XX../XX..XX./XX...XX/XX...XX|.XXXXXX/XX...../XX...../XX...../.XXXXX./.....XX/.....XX/.....XX/XXXXXX.|XXXXXXX/...XX../...XX../...XX../...XX../...XX../...XX../...XX../...XX..|XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/.XXXXX.|XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/XX...XX/.XX.XX./.XX.XX./..XXX..|X.....X/X.....X/X.....X/X..X..X/X..X..X/X.X.X.X/X.X.X.X/XX...XX/XX...XX|XX...XX/.XX.XX./.XX.XX./..XXX../..XXX../.XX.XX./.XX.XX./XX...XX/XX...XX|XX...XX/XX...XX/.XX.XX./.XX.XX./..XXX../...XX../...XX../...XX../...XX..|XXXXXXX/.....XX/....XX./...XX../...XX../..XX.../..XX.../.XX..../XXXXXXX|......./......./......./.XXXXX./.....XX/.XXXXXX/XX...XX/XX...XX/.XXXXXX|XX...../XX...../XX...../XX...../XXXXXX./XX...XX/XX...XX/XX...XX/XXXXXX.|......./......./......./.XXXXX./XX...XX/XX...../XX...../XX...XX/.XXXXX.|.....XX/.....XX/.....XX/.....XX/.XXXXXX/XX...XX/XX...XX/XX...XX/.XXXXXX|......./......./......./.XXXXX./XX...XX/XXXXXXX/XX...../XX...XX/.XXXXX.|...XXXX/...XX../...XX../.XXXXX./...XX../...XX../...XX../...XX../...XX..|......./......./......./.XXXXXX/XX...XX/XX...XX/.XXXXXX/.....XX/.XXXXX.|XX...../XX...../XX...../XX...../XXXXXX./XX...XX/XX...XX/XX...XX/XX...XX|......./..XX.../..XX.../......./..XX.../..XX.../..XX.../..XX.../..XX...|......./...XX../...XX../......./...XX../...XX../...XX../XX.XX../.XXXX..|XX...../XX...../XX...../XX...../XX..XX./XX.XX../XXXX.../XX.XX../XX..XX.|..XX.../..XX.../..XX.../..XX.../..XX.../..XX.../..XX.../..XX.../..XXXX.|......./......./......./XXX.XXX/XX.X.XX/XX.X.XX/XX.X.XX/XX.X.XX/XX.X.XX|......./......./......./XXXXXX./XX...XX/XX...XX/XX...XX/XX...XX/XX...XX|......./......./......./.XXXXX./XX...XX/XX...XX/XX...XX/XX...XX/.XXXXX.|......./......./......./XXXXXX./XX...XX/XX...XX/XXXXXX./XX...../XX.....|......./......./......./.XXXXXX/XX...XX/XX...XX/.XXXXXX/.....XX/.....XX|......./......./......./XX.XXX./XX.XX../XX...../XX...../XX...../XX.....|......./......./......./.XXXXXX/XX...../.XXXXX./.....XX/.....XX/XXXXXX.|......./...XX../...XX../.XXXXX./...XX../...XX../...XX../...XX../....XX.|......./......./......./X.....X/X.....X/X.....X/X.....X/XX...XX/.XXXXXX|......./......./......./XX...XX/XX...XX/XX...XX/XX...XX/.XX.XX./..XXX..|......./......./......./X.....X/X.....X/X..X..X/X..X..X/X.X.X.X/XX...XX|......./......./......./XX...XX/.XX.XX./..XXX../..XXX../.XX.XX./XX...XX|......./......./......./XX...XX/XX...XX/.XX.XX./..XXX../...XX../..XX...|......./......./......./XXXXXXX/....XX./...XX../..XX.../.XX..../XXXXXXX";

    private static final String[][] TABEL = new String[HURUF.length()][];

    static String[] glif(char c) {
        int i = HURUF.indexOf(c);
        if (i < 0) return null;
        if (TABEL[i] == null) TABEL[i] = DATA.split("\\|", -1)[i].split("/", -1);
        return TABEL[i];
    }

    private Font9() {
    }
}
