package id.gegevision.musehub;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Layar Log Unduhan (Task 14 ATM Musenatix).
 *
 * Membaca berkas `unduhan/log.jsonl` yang ditulis proses akun lewat
 * AccountRuntime (entri DownloadListener: awal `mengunduh`, diperbarui
 * ke `selesai` / `gagal` lewat DownloadManager.Query). Daftar terbaru
 * di atas; tiap baris: nama berkas, lencana status, slot + waktu, URL,
 * dan sebab bila gagal. Bila berkas belum ada / kosong, menampilkan
 * teks jujur "Belum ada unduhan" — bukan daftar palsu.
 *
 * Status disegarkan tiap kali layar dibuka (onResume memanggil
 * `AccountRuntime.segarkanStatusUnduhan`) supaya entri `mengunduh`
 * yang sudah selesai di latar tampil benar.
 *
 * Proses utama; tidak menyentuh WebView, room, atau relay. Ikon
 * SVG-line saja di layar ini tidak ada — hanya teks + tombol (aturan
 * desain: zero emoji di UI baru).
 *
 * Catatan string: teks UI di layar ini literal Indonesia. `Bahasa.java`
 * di luar daftar file Step 5 brief tugas ini, jadi kunci ID/EN belum
 * ditambahkan — paritas bahasa Inggris adalah tindak lanjut satu
 * berkas bila diminta (lihat laporan Task 14).
 */
public class LogUnduhanActivity extends Activity {

    private String modeAwal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tema.muat(this);
        Tema.aturBar(this, Tema.BG);
        modeAwal = Tema.tandaMode();
        bangun();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Segarkan status dari DownloadManager, lalu bangun ulang daftar
        // (pola modeAwal PengaturanActivity juga tercakup: bangun ulang
        // tiap resume, bukan hanya saat tanda mode berubah).
        AccountRuntime.segarkanStatusUnduhan(this);
        bangun();
    }

    private void bangun() {
        ScrollView gulir = new ScrollView(this);
        gulir.setBackgroundColor(Tema.BG);
        gulir.setFillViewport(true);
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        gulir.addView(akar, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        akar.addView(barAtas(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        View garis = new View(this);
        garis.setBackgroundColor(Tema.LINE);
        akar.addView(garis, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        LinearLayout isi = new LinearLayout(this);
        isi.setOrientation(LinearLayout.VERTICAL);
        isi.setPadding(dp(16), dp(16), dp(16), dp(24));
        akar.addView(isi, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        isi.addView(teks("Log Unduhan", 21, true, Tema.TXT));

        List<LogUnduhan.Entri> semua = LogUnduhan.baca(getFilesDir());
        if (semua.isEmpty()) {
            // Jujur: belum ada unduhan — bukan layar kosong.
            isi.addView(teks("Belum ada unduhan", 13, false, Tema.SUB),
                    marginAtas(10));
            TextView tutup = Tema.tombol(this, Bahasa.t("tutup"), false);
            tutup.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
            isi.addView(tutup, marginAtas(16));
            setContentView(gulir);
            return;
        }

        // Terbaru di atas.
        ArrayList<LogUnduhan.Entri> urut = new ArrayList<>(semua);
        Collections.reverse(urut);
        boolean pertama = true;
        for (LogUnduhan.Entri e : urut) {
            isi.addView(barisEntri(e), marginAtas(pertama ? 12 : 10));
            pertama = false;
        }

        TextView tutup = Tema.tombol(this, Bahasa.t("tutup"), false);
        tutup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        isi.addView(tutup, marginAtas(16));
        setContentView(gulir);
    }

    /** Satu baris entri: nama + lencana status, slot + waktu, URL, sebab. */
    private View barisEntri(LogUnduhan.Entri e) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.setBackground(Tema.latarPanel(this, 10));

        LinearLayout barisAtas = new LinearLayout(this);
        barisAtas.setOrientation(LinearLayout.HORIZONTAL);
        barisAtas.setGravity(Gravity.CENTER_VERTICAL);
        TextView nama = teks(e.nama, 14, true, Tema.TXT);
        nama.setSingleLine(true);
        nama.setEllipsize(android.text.TextUtils.TruncateAt.END);
        barisAtas.addView(nama, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView lencana = teks(labelState(e.state), 12, true, warnaState(e.state));
        LinearLayout.LayoutParams lpLencana = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpLencana.leftMargin = dp(8);
        barisAtas.addView(lencana, lpLencana);
        panel.addView(barisAtas);

        String waktu = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                .format(new Date(e.ts));
        panel.addView(teks("Slot " + e.slot + " · " + waktu,
                12, false, Tema.SUB), marginAtas(4));

        TextView url = teks(e.url, 11.5f, false, Tema.MUT);
        url.setSingleLine(true);
        url.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        panel.addView(url, marginAtas(2));

        if (LogUnduhan.STATE_GAGAL.equals(e.state) && e.sebab != null) {
            panel.addView(teks("Sebab: " + e.sebab, 12, false, Tema.DANGER),
                    marginAtas(4));
        }
        return panel;
    }

    private static String labelState(String state) {
        if (LogUnduhan.STATE_SELESAI.equals(state)) return "Selesai";
        if (LogUnduhan.STATE_GAGAL.equals(state)) return "Gagal";
        return "Mengunduh";
    }

    private static int warnaState(String state) {
        if (LogUnduhan.STATE_SELESAI.equals(state)) return Tema.GREEN;
        if (LogUnduhan.STATE_GAGAL.equals(state)) return Tema.DANGER;
        return Tema.ACCENT;
    }

    /** Bilah atas seperti Diagnostik: kembali + ikon merek + nama. */
    private View barAtas() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), 0, dp(12), 0);
        bar.setBackgroundColor(Tema.PANEL);

        TextView kembali = Tema.tombolKecil(this,
                "← " + (Bahasa.inggris() ? "Back" : "Kembali"));
        kembali.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(kembali, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)));

        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams lpIv = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpIv.leftMargin = dp(10);
        bar.addView(iv, lpIv);

        TextView nama = teks("Muse Hub — Log Unduhan", 14.5f, true, Tema.TXT);
        LinearLayout.LayoutParams lpNama = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpNama.leftMargin = dp(9);
        bar.addView(nama, lpNama);
        return bar;
    }

    private TextView teks(String isi, float sp, boolean tebal, int warna) {
        TextView t = new TextView(this);
        t.setText(isi);
        t.setTextSize(sp);
        t.setTextColor(warna);
        if (tebal) t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setLineSpacing(0, 1.25f);
        return t;
    }

    private LinearLayout.LayoutParams marginAtas(int m) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(m);
        return lp;
    }

    private int dp(int v) {
        return Tema.dp(this, v);
    }
}
