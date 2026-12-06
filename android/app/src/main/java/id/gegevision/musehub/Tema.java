package id.gegevision.musehub;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.TextView;

/**
 * Token desain Muse Hub DESKTOP (tema terang bawaan) — nilai persis dari
 * index.html :root + kelas .btn/.rowitem; lihat DESAIN-DESKTOP.md untuk
 * daftar lengkap + berkas sumbernya. Android mengikuti tema bawaan desktop
 * (terang); varian gelap desktop didokumentasikan di berkas itu tapi belum
 * diporting ke sini.
 */
public final class Tema {

    // Variabel kerangka index.html :root
    public static final int BG = 0xFFF2F3F5;      // --bg
    public static final int PANEL = 0xFFFFFFFF;  // --panel
    public static final int PANEL2 = 0xFFF7F8FA; // --panel2
    public static final int LINE = 0xFFE7E9EC;   // --line
    public static final int TXT = 0xFF17191D;    // --txt
    public static final int SUB = 0xFF6B7280;    // --sub
    public static final int MUT = 0xFF9AA0AA;    // --mut
    public static final int ACCENT = 0xFF2F7BFF; // --accent
    public static final int GREEN = 0xFF22C55E;  // --green
    public static final int DANGER = 0xFFF04438; // --danger
    public static final int WARN = 0xFFF5B83D;   // --warn
    public static final int WARN_T = 0xFFA86E00; // --warn-t

    private Tema() {
    }

    public static int dp(Context ctx, int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    /** Latar kartu/panel: --panel + border --line + ripple --panel2 saat ditekan. */
    public static Drawable latarKartu(Context ctx) {
        GradientDrawable dasar = new GradientDrawable();
        dasar.setColor(PANEL);
        dasar.setCornerRadius(dp(ctx, 14));
        dasar.setStroke(Math.max(1, dp(ctx, 1)), LINE);
        return new RippleDrawable(ColorStateList.valueOf(0xFFE7E9EC),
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
        return new RippleDrawable(ColorStateList.valueOf(0xFFE7E9EC),
                dasar, null);
    }

    /** .btn.small desktop: radius 8. */
    public static Drawable latarTombolKecil(Context ctx) {
        GradientDrawable dasar = new GradientDrawable();
        dasar.setColor(PANEL);
        dasar.setCornerRadius(dp(ctx, 8));
        dasar.setStroke(Math.max(1, dp(ctx, 1)), LINE);
        return new RippleDrawable(ColorStateList.valueOf(0xFFE7E9EC),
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
