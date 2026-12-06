package id.gegevision.musehub;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Ikon garis papan — set SVG desktop (index.html BOARD_ICON_PATHS,
 * viewBox 24, stroke 2, ujung + sambungan bulat) digambar ulang
 * dengan Canvas. Data papan hanya MENAMAI ikonnya (`film`, `image`,
 * `chart`, `book`, `grid`, `layers`); gambarnya milik shell, persis
 * kontrak desktop. Nama tak dikenal jatuh ke `grid`. Tidak ada emoji.
 * Busur pada ikon `book` didekati dengan kurva kuadratik — pada
 * ukuran 17–24dp hasilnya setara.
 */
public class IkonPapan extends View {

    private final String nama;
    private final Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path jalur = new Path();

    public IkonPapan(Context ctx, String nama, int warna) {
        super(ctx);
        this.nama = nama == null ? "grid" : nama;
        cat.setStyle(Paint.Style.STROKE);
        cat.setColor(warna);
        cat.setStrokeCap(Paint.Cap.ROUND);
        cat.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float sisi = Math.min(getWidth(), getHeight());
        if (sisi <= 0) return;
        float skala = sisi / 24f;
        cat.setStrokeWidth(2f * skala);
        canvas.save();
        canvas.translate((getWidth() - sisi) / 2f, (getHeight() - sisi) / 2f);
        canvas.scale(skala, skala);
        gambar(canvas);
        canvas.restore();
    }

    private void gambar(Canvas c) {
        jalur.reset();
        switch (nama) {
            case "film": {
                c.drawRoundRect(new RectF(3, 5, 21, 19), 2, 2, cat);
                jalur.moveTo(8, 5); jalur.lineTo(8, 19);
                jalur.moveTo(16, 5); jalur.lineTo(16, 19);
                jalur.moveTo(3, 10); jalur.lineTo(8, 10);
                jalur.moveTo(3, 14); jalur.lineTo(8, 14);
                jalur.moveTo(16, 10); jalur.lineTo(21, 10);
                jalur.moveTo(16, 14); jalur.lineTo(21, 14);
                c.drawPath(jalur, cat);
                break;
            }
            case "image": {
                c.drawRoundRect(new RectF(3, 5, 21, 19), 2, 2, cat);
                c.drawCircle(9, 10, 1.6f, cat);
                jalur.moveTo(3.5f, 17.5f);
                jalur.lineTo(9, 12);
                jalur.lineTo(12, 15);
                jalur.lineTo(15, 12);
                jalur.lineTo(20.5f, 17.5f);
                c.drawPath(jalur, cat);
                break;
            }
            case "chart": {
                jalur.moveTo(3, 21); jalur.lineTo(21, 21);
                jalur.moveTo(7, 21); jalur.lineTo(7, 14);
                jalur.moveTo(12, 21); jalur.lineTo(12, 5);
                jalur.moveTo(17, 21); jalur.lineTo(17, 10);
                c.drawPath(jalur, cat);
                break;
            }
            case "book": {
                jalur.moveTo(4, 19.5f);
                jalur.quadTo(4, 17, 6.5f, 17);
                jalur.lineTo(20, 17);
                jalur.lineTo(20, 4);
                jalur.lineTo(6.5f, 4);
                jalur.quadTo(4, 4, 4, 6.5f);
                jalur.close();
                jalur.moveTo(4, 19.5f);
                jalur.quadTo(4, 22, 6.5f, 22);
                jalur.lineTo(20, 22);
                jalur.lineTo(20, 17);
                c.drawPath(jalur, cat);
                break;
            }
            case "layers": {
                jalur.moveTo(12, 3);
                jalur.lineTo(21, 8);
                jalur.lineTo(12, 13);
                jalur.lineTo(3, 8);
                jalur.close();
                jalur.moveTo(3.6f, 12.6f);
                jalur.lineTo(12, 17);
                jalur.lineTo(20.4f, 12.6f);
                jalur.moveTo(3.6f, 16.6f);
                jalur.lineTo(12, 21);
                jalur.lineTo(20.4f, 16.6f);
                c.drawPath(jalur, cat);
                break;
            }
            default: { // grid
                c.drawRoundRect(new RectF(4, 4, 11, 11), 1.5f, 1.5f, cat);
                c.drawRoundRect(new RectF(13, 4, 20, 11), 1.5f, 1.5f, cat);
                c.drawRoundRect(new RectF(4, 13, 11, 20), 1.5f, 1.5f, cat);
                c.drawRoundRect(new RectF(13, 13, 20, 20), 1.5f, 1.5f, cat);
                break;
            }
        }
    }
}
