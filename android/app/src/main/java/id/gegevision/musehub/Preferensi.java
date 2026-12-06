package id.gegevision.musehub;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Preferensi tampilan aplikasi: mode gelap + bahasa. Disimpan sebagai
 * JSON kecil di filesDir (`preferensi.json`) — pola berkas bersama yang
 * sama dengan StatusAkun/RuangObrolan, karena filesDir dipakai semua
 * proses aplikasi (proses utama menulis dari Pengaturan; proses akun
 * hanya membaca saat jendelanya dibangun). Bawaan mengikuti desktop:
 * tema terang + Bahasa Indonesia (main.js: "no prefs yet: light theme
 * + Bahasa Indonesia are the defaults").
 */
public final class Preferensi {

    public static final String BAHASA_ID = "id";
    public static final String BAHASA_EN = "en";

    public static boolean gelap = false;
    public static String bahasa = BAHASA_ID;

    private static final String NAMA_BERKAS = "preferensi.json";

    private Preferensi() {
    }

    public static void muat(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), NAMA_BERKAS);
            if (!f.isFile()) return;
            byte[] data = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int terbaca = 0;
            while (terbaca < data.length) {
                int n = in.read(data, terbaca, data.length - terbaca);
                if (n < 0) break;
                terbaca += n;
            }
            in.close();
            JSONObject o = new JSONObject(
                    new String(data, 0, terbaca, StandardCharsets.UTF_8));
            gelap = o.optBoolean("gelap", false);
            String b = o.optString("bahasa", BAHASA_ID);
            bahasa = BAHASA_EN.equals(b) ? BAHASA_EN : BAHASA_ID;
        } catch (Throwable ignored) {
            // Berkas rusak -> bawaan terang + ID; jangan bunuh aplikasi.
        }
    }

    public static void simpan(Context ctx) {
        try {
            JSONObject o = new JSONObject();
            o.put("gelap", gelap);
            o.put("bahasa", bahasa);
            File f = new File(ctx.getFilesDir(), NAMA_BERKAS);
            FileOutputStream out = new FileOutputStream(f);
            out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    public static void aturGelap(Context ctx, boolean nilai) {
        gelap = nilai;
        simpan(ctx);
    }

    public static void aturBahasa(Context ctx, String kode) {
        bahasa = BAHASA_EN.equals(kode) ? BAHASA_EN : BAHASA_ID;
        simpan(ctx);
    }
}
