package id.gegevision.musehub;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.TextView;

/**
 * Token desain Muse Hub DESKTOP — nilai persis dari index.html `:root`
 * (terang) dan `body.dark` (gelap); lihat DESAIN-DESKTOP.md untuk daftar
 * lengkap + berkas sumbernya. Sejak v1.5.0 token di sini TIDAK lagi
 * konstanta: nilainya mengikuti mode aktif (Preferensi.gelap) yang
 * dimuat lewat muat() di awal tiap Activity — semua pemakai membaca
 * field ini saat menggambar, jadi pergantian tema berlaku penuh saat
 * layar dibangun ulang. ACCENT/GREEN/DANGER/WARN sama di dua tema
 * (sesuai desktop); GREEN_BG gelap adalah komposit padat dari
 * rgba(34,197,94,.14) di atas --panel gelap.
 */
public final class Tema {

    // Variabel kerangka index.html — nilai AKTIF (bawaan: terang).
    public static int BG = 0xFFF2F3F5;      // --bg
    public static int PANEL = 0xFFFFFFFF;   // --panel
    public static int PANEL2 = 0xFFF7F8FA;  // --panel2
    public static int SIDE = 0xFFFAFBFC;    // --side
    public static int LINE = 0xFFE7E9EC;    // --line
    public static int TXT = 0xFF17191D;     // --txt
    public static int SUB = 0xFF6B7280;     // --sub
    public static int MUT = 0xFF9AA0AA;     // --mut
    public static int ACCENT = 0xFF2F7BFF;  // --accent (tetap)
    public static int GREEN = 0xFF22C55E;   // --green (tetap)
    public static int GREEN_D = 0xFF12805C; // --green-d
    public static int GREEN_BG = 0xFFE5F7EC; // --green-bg
    public static int DANGER = 0xFFF04438;  // --danger (tetap)
    public static int WARN = 0xFFF5B83D;    // --warn (tetap)
    public static int WARN_T = 0xFFA86E00;  // --warn-t

    // Tabel terang (`:root`).
    private static final int[] TERANG = {
            0xFFF2F3F5, 0xFFFFFFFF, 0xFFF7F8FA, 0xFFFAFBFC, 0xFFE7E9EC,
            0xFF17191D, 0xFF6B7280, 0xFF9AA0AA, 0xFF12805C, 0xFFE5F7EC,
            0xFFA86E00,
    };
    // Tabel gelap (`body.dark`).
    private static final int[] GELAP = {
            0xFF17181D, 0xFF1F2126, 0xFF26282F, 0xFF1B1C21, 0xFF2F3138,
            0xFFECEEF2, 0xFFA3A8B0, 0xFF71767F, 0xFF4ADE80, 0xFF1F382E,
            0xFFF5B83D,
    };

    private Tema() {
    }

    /** Terapkan tabel token untuk mode gelap/terang. */
    public static void terapkan(boolean gelap) {
        int[] t = gelap ? GELAP : TERANG;
        BG = t[0]; PANEL = t[1]; PANEL2 = t[2]; SIDE = t[3]; LINE = t[4];
        TXT = t[5]; SUB = t[6]; MUT = t[7]; GREEN_D = t[8]; GREEN_BG = t[9];
        WARN_T = t[10];
    }

    /**
     * Muat preferensi (tema + bahasa) dari berkas bersama dan terapkan.
     * Dipanggil di awal onCreate tiap Activity, di SEMUA proses.
     */
    public static void muat(Context ctx) {
        Preferensi.muat(ctx);
        terapkan(Preferensi.gelap);
        Bahasa.atur(Preferensi.bahasa);
    }

    /** Tanda tangan mode tampilan — untuk mendeteksi perubahan tema/bahasa
     *  saat sebuah Activity yang sudah hidup kembali tampak. */
    public static String tandaMode() {
        return (Preferensi.gelap ? "g" : "t") + "/" + Preferensi.bahasa;
    }

    /**
     * Atur status bar + navigation bar mengikuti mode aktif: latar
     * warnaStatus untuk status bar, --bg untuk navigation bar; ikon
     * terang di mode gelap, ikon gelap di mode terang.
     */
    public static void aturBar(Activity a, int warnaStatus) {
        a.getWindow().setStatusBarColor(warnaStatus);
        a.getWindow().setNavigationBarColor(BG);
        a.getWindow().getDecorView().setSystemUiVisibility(
                Preferensi.gelap ? 0
                        : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    public static int dp(Context ctx, int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    /** Latar kartu/panel: --panel + border --line + ripple --line saat ditekan. */
    public static Drawable latarKartu(Context ctx) {
        GradientDrawable dasar = new GradientDrawable();
        dasar.setColor(PANEL);
        dasar.setCornerRadius(dp(ctx, 14));
        dasar.setStroke(Math.max(1, dp(ctx, 1)), LINE);
        return new RippleDrawable(ColorStateList.valueOf(LINE),
                dasar, null);
    }

    /** Panel polos tanpa ripple (keadaan kosong, disclaimer): radius bisa dipilih. */
    public static Drawable latarPanel(Context ctx, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(PANEL);
        d.setCornerRadius(dp(ctx, radiusDp));
        d.setStroke(Math.max(1, dp(ctx, 1)), LINE);
        return d;
    }

    /** .btn desktop: panel + border line + teks txt, radius 9. */
    public static Drawable latarTombol(Context ctx) {
        GradientDrawable dasar = new GradientDrawable();
        dasar.setColor(PANEL);
        dasar.setCornerRadius(dp(ctx, 9));
        dasar.setStroke(Math.max(1, dp(ctx, 1)), LINE);
        return new RippleDrawable(ColorStateList.valueOf(LINE),
                dasar, null);
    }

    /** .btn.small desktop: radius 8. */
    public static Drawable latarTombolKecil(Context ctx) {
        GradientDrawable dasar = new GradientDrawable();
        dasar.setColor(PANEL);
        dasar.setCornerRadius(dp(ctx, 8));
        dasar.setStroke(Math.max(1, dp(ctx, 1)), LINE);
        return new RippleDrawable(ColorStateList.valueOf(LINE),
                dasar, null);
    }

    /** .btn.primary desktop: latar --accent, teks putih, radius 9. */
    public static Drawable latarTombolUtama(Context ctx) {
        GradientDrawable dasar = new GradientDrawable();
        dasar.setColor(ACCENT);
        dasar.setCornerRadius(dp(ctx, 9));
        return new RippleDrawable(ColorStateList.valueOf(0x4DFFFFFF),
                dasar, null);
    }

    /** Tombol teks bergaya .btn: 13.5sp semibold (bold), padding 8x14. */
    public static TextView tombol(Context ctx, String teks, boolean utama) {
        TextView b = new TextView(ctx);
        b.setText(teks);
        b.setTextSize(13.5f);
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
        b.setGravity(android.view.Gravity.CENTER);
        b.setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8));
        if (utama) {
            b.setTextColor(Color.WHITE);
            b.setBackground(latarTombolUtama(ctx));
        } else {
            b.setTextColor(TXT);
            b.setBackground(latarTombol(ctx));
        }
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** Tombol kecil bergaya .btn.small: 12.5sp, padding 5x10, radius 8. */
    public static TextView tombolKecil(Context ctx, String teks) {
        TextView b = new TextView(ctx);
        b.setText(teks);
        b.setTextSize(12.5f);
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
        b.setGravity(android.view.Gravity.CENTER);
        b.setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5));
        b.setTextColor(TXT);
        b.setBackground(latarTombolKecil(ctx));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** Titik status .dot desktop: lingkaran 7dp, hijau bila ok, mut bila tidak. */
    public static View titikStatus(Context ctx, boolean ok) {
        return titikStatus(ctx, ok ? GREEN : MUT);
    }

    /** Titik status .dot dengan warna eksplisit (semantik StatusAkun). */
    public static View titikStatus(Context ctx, int warna) {
        View v = new View(ctx);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(warna);
        v.setBackground(d);
        return v;
    }

    /**
     * Bar token ala .tokbar desktop: rel --panel2 + border --line,
     * tinggi 4dp (varian ramping sidebar v1.5.9), isi berwarna sampai
     * persen terpakai. Lebar isi dihitung dari bobot LinearLayout —
     * tanpa pengukuran manual. Isi 0 = rel kosong (tidak mengarang).
     */
    public static View barToken(Context ctx, int persen, int warnaIsi) {
        android.widget.LinearLayout rel = new android.widget.LinearLayout(ctx);
        rel.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        GradientDrawable latarRel = new GradientDrawable();
        latarRel.setColor(PANEL2);
        latarRel.setCornerRadius(dp(ctx, 2));
        latarRel.setStroke(Math.max(1, dp(ctx, 1)), LINE);
        rel.setBackground(latarRel);

        int p = Math.max(0, Math.min(100, persen));
        if (p > 0) {
            View isi = new View(ctx);
            GradientDrawable latarIsi = new GradientDrawable();
            latarIsi.setColor(warnaIsi);
            latarIsi.setCornerRadius(dp(ctx, 2));
            isi.setBackground(latarIsi);
            rel.addView(isi, new android.widget.LinearLayout.LayoutParams(
                    0, android.view.ViewGroup.LayoutParams.MATCH_PARENT, p));
        }
        if (p < 100) {
            View sisa = new View(ctx);
            rel.addView(sisa, new android.widget.LinearLayout.LayoutParams(
                    0, android.view.ViewGroup.LayoutParams.MATCH_PARENT, 100 - p));
        }
        return rel;
    }
}
