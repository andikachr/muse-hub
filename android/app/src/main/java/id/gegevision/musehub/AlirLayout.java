package id.gegevision.musehub;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * Wadah alir sederhana (flex-wrap versi tangan): anak-anak ditaruh
 * berderet dan membungkus ke baris baru bila lebar habis — padanan
 * `display:flex; flex-wrap:wrap` desktop untuk barisan tag, pil
 * status, dan chip video di papan. Kerangka Android tidak punya
 * layout seperti ini, jadi ditulis sendiri (nol dependensi).
 */
public class AlirLayout extends ViewGroup {

    private final int celahX;
    private final int celahY;

    public AlirLayout(Context ctx, int celahXDip, int celahYDip) {
        super(ctx);
        celahX = Tema.dp(ctx, celahXDip);
        celahY = Tema.dp(ctx, celahYDip);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int lebarTersedia = MeasureSpec.getSize(widthMeasureSpec)
                - getPaddingLeft() - getPaddingRight();
        int x = 0;
        int tinggiBaris = 0;
        int totalTinggi = 0;
        int lebarMaks = 0;
        int anakTampak = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View anak = getChildAt(i);
            if (anak.getVisibility() == GONE) continue;
            anakTampak++;
            measureChild(anak,
                    MeasureSpec.makeMeasureSpec(lebarTersedia, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int w = anak.getMeasuredWidth();
            int h = anak.getMeasuredHeight();
            if (x > 0 && x + w > lebarTersedia) {
                totalTinggi += tinggiBaris + celahY;
                lebarMaks = Math.max(lebarMaks, x - celahX);
                x = 0;
                tinggiBaris = 0;
            }
            x += w + celahX;
            tinggiBaris = Math.max(tinggiBaris, h);
        }
        if (anakTampak > 0) {
            totalTinggi += tinggiBaris;
            lebarMaks = Math.max(lebarMaks, x - celahX);
        }
        int lebar = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(widthMeasureSpec)
                : lebarMaks + getPaddingLeft() + getPaddingRight();
        int tinggi = totalTinggi + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(lebar, tinggi);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int lebarTersedia = (r - l) - getPaddingLeft() - getPaddingRight();
        int x = getPaddingLeft();
        int y = getPaddingTop();
        int tinggiBaris = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View anak = getChildAt(i);
            if (anak.getVisibility() == GONE) continue;
            int w = anak.getMeasuredWidth();
            int h = anak.getMeasuredHeight();
            if (x > getPaddingLeft() && x - getPaddingLeft() + w > lebarTersedia) {
                x = getPaddingLeft();
                y += tinggiBaris + celahY;
                tinggiBaris = 0;
            }
            anak.layout(x, y, x + w, y + h);
            x += w + celahX;
            tinggiBaris = Math.max(tinggiBaris, h);
        }
    }
}
