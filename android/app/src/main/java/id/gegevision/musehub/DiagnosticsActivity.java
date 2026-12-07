package id.gegevision.musehub;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Layar Diagnostik probe kuota per slot (Task 10 ATM Musenatix).
 *
 * Membaca berkas `diagnostik/slot<N>.json` yang ditulis proses akun
 * lewat AccountRuntime (tangkapan mentah probe: teks RSC sumber 'aksi'
 * atau teks panel Usage sumber 'dom', cap 24000 karakter).
 *
 * Menampilkan sumber + waktu tangkapan + teks mentah monospace yang
 * bisa digulir, plus tombol Salin. Bila berkas tidak ada (atau tidak
 * valid), menampilkan teks jujur "Belum ada tangkapan probe untuk slot
 * ini." + tombol Tutup — bukan teks kosong yang menyesatkan.
 *
 * Proses utama; tidak menyentuh WebView, room, atau relay. Ikon
 * SVG-line saja di layar ini tidak ada — hanya teks + tombol (aturan
 * desain: zero emoji di UI baru).
 */
public class DiagnosticsActivity extends Activity {

    /** Extra: nomor slot yang diagnostiknya ditampilkan (1..12). */
    public static final String EXTRA_SLOT = "nomor_slot";

    private int slot;
    private String modeAwal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Tema.muat(this);
        Tema.aturBar(this, Tema.BG);
        modeAwal = Tema.tandaMode();
        slot = getIntent().getIntExtra(EXTRA_SLOT, 0);
        bangun();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Preferensi (tema/bahasa) bisa berubah dari jalur lain: bangun
        // ulang bila tanda mode berubah (pola PengaturanActivity).
        if (!Tema.tandaMode().equals(modeAwal)) {
            recreate();
        }
    }

    private void bangun() {
        // Struktur mengikuti Beranda/Pengaturan yang terbukti: ScrollView
        // sebagai akar, satu kolom vertikal berisi bilah atas + garis + isi.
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

        String judul = Bahasa.t("diagJudul");
        if (Diagnostik.slotSah(slot)) judul += " — Slot " + slot;
        isi.addView(teks(judul, 21, true, Tema.TXT));

        final Diagnostik.Tangkapan cap =
                Diagnostik.baca(getFilesDir(), slot);
        if (cap == null) {
            // Jujur: belum ada tangkapan — bukan layar kosong.
            isi.addView(teks(Bahasa.t("diagBelum"), 13, false, Tema.SUB),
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

        isi.addView(teks(Bahasa.t("diagSumber").replace("{s}", cap.sumber),
                12.5f, false, Tema.SUB), marginAtas(10));
        String waktu = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                .format(new Date(cap.ts));
        isi.addView(teks(Bahasa.t("diagWaktu").replace("{w}", waktu),
                12.5f, false, Tema.SUB), marginAtas(4));

        // Teks mentah monospace dalam panel, bisa digulir bersama halaman.
        TextView badan = new TextView(this);
        badan.setText(cap.teks);
        badan.setTypeface(Typeface.MONOSPACE);
        badan.setTextSize(11.5f);
        badan.setTextColor(Tema.TXT);
        badan.setTextIsSelectable(true);
        badan.setPadding(dp(12), dp(10), dp(12), dp(10));
        badan.setBackground(Tema.latarPanel(this, 10));
        isi.addView(badan, marginAtas(12));

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.CENTER_VERTICAL);
        TextView salin = Tema.tombol(this, Bahasa.t("diagSalin"), false);
        salin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText(
                            "diagnostik kuota slot " + slot, cap.teks));
                    Toast.makeText(DiagnosticsActivity.this,
                            Bahasa.t("diagDisalin"), Toast.LENGTH_SHORT).show();
                }
            }
        });
        baris.addView(salin);
        TextView tutup = Tema.tombolKecil(this, Bahasa.t("tutup"));
        tutup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        LinearLayout.LayoutParams lpTutup = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpTutup.leftMargin = dp(10);
        baris.addView(tutup, lpTutup);
        isi.addView(baris, marginAtas(16));

        setContentView(gulir);
    }

    /** Bilah atas seperti Pengaturan: kembali + ikon merek + nama. */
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

        TextView nama = teks("Muse Hub — " + Bahasa.t("diagJudul"),
                14.5f, true, Tema.TXT);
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
