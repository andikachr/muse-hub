package id.gegevision.musehub;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Avatar piksel bawaan Muse Hub desktop (v1.5.2) diporting ke Canvas:
 * ubin sudut membulat (rx 48/200) berisi inisial piksel 7x9 dari Font9.
 * Lapisan persis lib/pixel-avatar.js avatarSvg() varian penuh:
 *   ubin c1 -> bayangan keras bentuk huruf (dilasi 3x3, offset 4,
 *   mix(c1,#140b02,.55)) -> outline #221507 -> huruf gradasi per baris
 *   mix(#ffffff, c2, .15+.85*r/8).
 * Geometri viewBox 200: sel 10, grid digeser 1 sel dari tepi ubin huruf.
 */
public class PixelAvatarView extends View {

    private static final int OUTLINE = 0xFF221507;
    private static final int SHADOW_BASE = 0xFF140B02;
    private static final int BARIS = 9;
    private static final int GAP = 1;

    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String[][] glifs = new String[0][];
    private int cols = 0;
    private int c1;
    private int c2;

    public PixelAvatarView(Context ctx) {
        super(ctx);
    }

    /** Inisial ala initialsOf desktop: kata pertama, huruf 1 kapital + huruf 2 kecil. */
    public static String inisialUntuk(String nama) {
        String w = nama == null ? "" : nama.trim().split("\\s+")[0];
        if (w.isEmpty()) return "Mu";
        String s = String.valueOf(Character.toUpperCase(w.charAt(0)));
        if (w.length() > 1) s += Character.toLowerCase(w.charAt(1));
        return s;
    }

    public void setAkun(String nama, int warnaC1, int warnaC2) {
        this.c1 = warnaC1;
        this.c2 = warnaC2;
        String inisial = inisialUntuk(nama);
        java.util.List<String[]> daftar = new java.util.ArrayList<>();
        for (int i = 0; i < inisial.length(); i++) {
            String[] g = Font9.glif(inisial.charAt(i));
            if (g != null) daftar.add(g);
        }
        if (daftar.isEmpty()) {
            daftar.add(Font9.glif('M'));
            daftar.add(Font9.glif('u'));
        }
        glifs = daftar.toArray(new String[0][]);
        cols = glifs.length * 7 + (glifs.length - 1) * GAP;
        invalidate();
    }

    private boolean lit(int r, int c) {
        if (r < 0 || r >= BARIS || c < 0 || c >= cols) return false;
        int perGlif = 7 + GAP;
        int g = c / perGlif;
        int lokal = c % perGlif;
        if (g >= glifs.length || lokal >= 7) return false;
        return glifs[g][r].charAt(lokal) == 'X';
    }

    private boolean dalamBentuk(int r, int c) {
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (lit(r + dr, c + dc)) return true;
            }
        }
        return false;
    }

    /** mixHex desktop: interpolasi linear dua warna, komponen dibulatkan. */
    static int campur(int a, int b, float t) {
        int r = Math.round(android.graphics.Color.red(a)
                + (android.graphics.Color.red(b) - android.graphics.Color.red(a)) * t);
        int g = Math.round(android.graphics.Color.green(a)
                + (android.graphics.Color.green(b) - android.graphics.Color.green(a)) * t);
        int bl = Math.round(android.graphics.Color.blue(a)
                + (android.graphics.Color.blue(b) - android.graphics.Color.blue(a)) * t);
        return android.graphics.Color.rgb(r, g, bl);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int sisi = Math.min(getWidth(), getHeight());
        if (sisi <= 0 || glifs.length == 0) return;
        float s = sisi / 200f;
        float sel = 10f * s;
        float x0 = (200f - (cols + 2) * 10f) / 2f * s;
        float y0 = (200f - (BARIS + 2) * 10f) / 2f * s;

        // Ubin: rect 200x200 rx 48, isi c1.
        cat.setColor(c1);
        RectF ubin = new RectF(0, 0, sisi, sisi);
        canvas.drawRoundRect(ubin, 48f * s, 48f * s, cat);

        // Bayangan keras: bentuk diperluas, digeser (4,4).
        cat.setColor(campur(c1, SHADOW_BASE, 0.55f));
        gambarLapisan(canvas, x0, y0, sel, 4f * s, Lapis.BAYANGAN);
        // Outline huruf.
        cat.setColor(OUTLINE);
        gambarLapisan(canvas, x0, y0, sel, 0, Lapis.OUTLINE);
        // Huruf: gradasi per baris dari putih ke c2.
        for (int r = 0; r < BARIS; r++) {
            cat.setColor(campur(0xFFFFFFFF, c2, 0.15f + 0.85f * (r / (float) (BARIS - 1))));
            for (int c = 0; c < cols; c++) {
                if (lit(r, c)) {
                    canvas.drawRect(x0 + (c + 1) * sel, y0 + (r + 1) * sel,
                            x0 + (c + 2) * sel, y0 + (r + 2) * sel, cat);
                }
            }
        }
    }

    private enum Lapis { BAYANGAN, OUTLINE }

    private void gambarLapisan(Canvas canvas, float x0, float y0, float sel,
                               float geser, Lapis lapis) {
        for (int r = -1; r <= BARIS; r++) {
            for (int c = -1; c <= cols; c++) {
                boolean isi = lapis == Lapis.BAYANGAN
                        ? dalamBentuk(r, c)
                        : (dalamBentuk(r, c) && !lit(r, c));
                if (isi) {
                    canvas.drawRect(x0 + (c + 1) * sel + geser, y0 + (r + 1) * sel + geser,
                            x0 + (c + 2) * sel + geser, y0 + (r + 2) * sel + geser, cat);
                }
            }
        }
    }
}
