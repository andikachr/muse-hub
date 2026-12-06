package id.gegevision.musehub;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Penyedia berkas keputusan keluar (v1.6.0). Berbagi berkas lewat
 * share sheet di Android modern butuh Uri content:// + izin baca —
 * FileProvider adalah dependensi androidx (dilarang di proyek ini),
 * jadi penyedia minimal ini ditulis langsung di atas ContentProvider
 * kerangka: TIDAK diekspor, hanya melayani satu berkas
 * (hub-decisions-out.jsonl) untuk penerima yang diberi izin lewat
 * FLAG_GRANT_READ_URI_PERMISSION oleh panel Sumber Data Papan.
 */
public class PenyediaBerkas extends ContentProvider {

    public static final String OTORITAS = "id.gegevision.musehub.berkas";
    public static final Uri URI_KEPUTUSAN = Uri.parse(
            "content://" + OTORITAS + "/hub-decisions-out.jsonl");

    private File berkas() {
        return new File(getContext().getFilesDir(), DataPapan.NAMA_KEPUTUSAN);
    }

    private static boolean uriSah(Uri uri) {
        return uri != null && OTORITAS.equals(uri.getAuthority())
                && "/hub-decisions-out.jsonl".equals(uri.getPath());
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        if (!uriSah(uri) || !"r".equals(mode)) {
            throw new FileNotFoundException("uri tidak dilayani: " + uri);
        }
        File f = berkas();
        if (!f.isFile()) throw new FileNotFoundException("berkas keputusan belum ada");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        if (!uriSah(uri)) return null;
        File f = berkas();
        MatrixCursor c = new MatrixCursor(new String[]{
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{DataPapan.NAMA_KEPUTUSAN,
                f.isFile() ? f.length() : 0L});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return uriSah(uri) ? "application/json" : null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("hanya-baca");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("hanya-baca");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        throw new UnsupportedOperationException("hanya-baca");
    }
}
